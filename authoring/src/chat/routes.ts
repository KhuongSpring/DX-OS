// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { readFileSync } from 'node:fs';
import { PassThrough } from 'node:stream';
import type { FastifyInstance, FastifyReply, FastifyRequest } from 'fastify';
import type { Caller, identityVerifier } from '../auth/identity.js';
import type { Core, CoreClient } from '../core/client.js';
import { ApiError } from '../errors.js';
import { reviewDraft, type Language, type Reviewed } from '../review/draft.js';
import type { Tool } from '../tools/tool.js';
import { llmClient, type LlmConfig, type LlmProblem, type ToolSpec } from './llm.js';
import { turnLimit } from './limit.js';
import { author, type DraftRef, type History } from './loop.js';

export type ChatConfig = LlmConfig & { perHour: number };

// The longest turn; the token of the caller may end it earlier, because every call to the core needs it.
const TURN_MS = 600000;
const PING_MS = 15000;
const HISTORY_LENGTH = 100000;
const MESSAGES = 60;
const MESSAGE_LENGTH = 20000;
// A test of the connection offers a tool, so a service that cannot call tools fails it too.
const TEST_TOOL: ToolSpec = { type: 'function', function: { name: 'ping', description: 'Checks the connection',
  parameters: { type: 'object', properties: {} } } };

type Body = { messages: History[]; draft?: number };

type Services = {
  chat: ChatConfig | undefined; chatProblem?: LlmProblem | undefined; verify: ReturnType<typeof identityVerifier>; core: CoreClient; tools: Tool[];
  guideFile: string;
};

// What the console asks of the language model: turns of the chat, and the review of a draft. The answer is lines of
// JSON: step for every tool of the chat, ping while the model works, then done or error. The service keeps nothing.
export function chatRoutes(app: FastifyInstance, { chat, chatProblem, verify, core, tools, guideFile }: Services) {
  const callers = new WeakMap<FastifyRequest, Caller>();
  // Only the web app: an agent brings its own language model and does not use the one of the installation.
  const signedIn = async (request: FastifyRequest) => {
    const caller = await verify(request.headers.authorization);
    if (caller.source !== 'console') throw new ApiError(403, 'ERR_FORBIDDEN', 'The chat is for the web app');
    callers.set(request, caller);
  };

  app.get('/authoring-api/v1/chat', { preValidation: signedIn, schema: {
    summary: 'Whether a language model is configured, and which service receives the conversation',
    description: 'keySet tells whether a key is sent, never the key; hourlyLimit is the turns of a person in an hour; '
      + 'problem is incomplete or address when the settings cannot be used.',
  } }, async () => ({ success: true, message: 'OK', data: chat
    ? { enabled: true, service: chat.baseUrl.host, model: chat.model, keySet: Boolean(chat.apiKey),
      hourlyLimit: chat.perHour, problem: null }
    : { enabled: false, service: null, model: null, keySet: false, hourlyLimit: null, problem: chatProblem ?? null } }));

  const llm = chat && llmClient(chat);
  // A test answers at once instead of waiting for a service without capacity.
  const probe = chat && llmClient({ ...chat, waitsMs: [] });
  const limit = turnLimit(chat?.perHour ?? 1);
  const running = new Set<AbortController>();
  app.addHook('preClose', async () => { for (const turn of running) turn.abort('closed'); });

  type Send = (event: Record<string, unknown>) => void;
  type Work = (signal: AbortSignal, send: Send) => Promise<Record<string, unknown>>;
  // One turn of a person. prepare reads the core first, so a session or a request that cannot be served is answered
  // before the stream starts; extra goes with an error.
  const streamed = async (request: FastifyRequest, reply: FastifyReply, prepare: (session: Core) => Promise<Work>,
      extra: () => Record<string, unknown> = () => ({})) => {
    const caller = callers.get(request)!;
    const done = limit(caller.subject);
    let work: Work;
    try {
      work = await prepare(core.as(caller));
    } catch (error) {
      done();
      throw error;
    }
    const turn = new AbortController();
    running.add(turn);
    const stream = new PassThrough();
    const send: Send = event => { if (!stream.writableEnded && !stream.destroyed) stream.write(`${JSON.stringify(event)}\n`); };
    const deadline = setTimeout(() => turn.abort('timeout'),
      Math.max(0, Math.min(TURN_MS, caller.expiresAt * 1000 - Date.now() - 5000)));
    const ping = setInterval(() => send({ type: 'ping' }), PING_MS);
    reply.raw.once('close', () => turn.abort('closed'));
    // The browser may have left while the core was read.
    if (request.raw.socket.destroyed) turn.abort('closed');
    void Promise.resolve().then(() => { turn.signal.throwIfAborted(); return work(turn.signal, send); })
      .then(result => send({ type: 'done', ...result }), (error: unknown) => {
        if (turn.signal.reason === 'timeout') {
          send({ type: 'error', errorCode: 'ERR_LLM_TIMEOUT', message: 'The language model did not finish in time', ...extra() });
        } else if (error instanceof ApiError) {
          send({ type: 'error', errorCode: error.errorCode, message: error.message, data: error.data ?? null, ...extra() });
        } else if (!turn.signal.aborted) {
          console.error(error);
          send({ type: 'error', errorCode: 'ERR_INTERNAL', message: 'The request could not be completed', ...extra() });
        }
      }).finally(() => {
        clearTimeout(deadline);
        clearInterval(ping);
        running.delete(turn);
        done();
        stream.end();
      });
    return reply.header('content-type', 'application/x-ndjson; charset=utf-8').header('cache-control', 'no-store')
      .header('x-accel-buffering', 'no').send(stream);
  };

  app.post('/authoring-api/v1/chat', { preValidation: signedIn, schema: {
    summary: 'One turn of authoring by conversation',
    description: 'messages is the whole conversation, ending with the person; draft is the draft it works on. The answer '
      + 'is application/x-ndjson with one event a line: step, ping, then done or error.',
    body: { type: 'object', required: ['messages'], additionalProperties: false, properties: {
      messages: { type: 'array', minItems: 1, items: { type: 'object', required: ['role', 'content'],
        additionalProperties: false, properties: { role: { type: 'string', enum: ['user', 'assistant'] },
          content: { type: 'string', minLength: 1 } } } },
      draft: { type: 'integer', minimum: 1 },
    } },
  } }, async (request, reply) => {
    if (!llm) throw new ApiError(503, 'ERR_CHAT_OFF', 'No language model is configured');
    const { messages, draft } = request.body as Body;
    if (messages.at(-1)!.role !== 'user') throw new ApiError(400, 'ERR_INVALID_REQUEST', 'The last message must be of the person');
    if (messages.length > MESSAGES || messages.some(item => item.content.length > MESSAGE_LENGTH)
        || messages.reduce((total, item) => total + item.content.length, 0) > HISTORY_LENGTH)
      throw new ApiError(413, 'ERR_CHAT_TOO_LONG', 'The conversation is too long; start a new one');
    let saved: DraftRef | null = null;
    return streamed(request, reply, async session => {
      await session.call('GET', '/models');
      return (signal, send) => author({ llm, tools, core: session, guide: readFileSync(guideFile, 'utf8'),
        history: messages, draft, signal, onStep: tool => send({ type: 'step', tool }), onDraft: item => { saved = item; },
      });
    }, () => ({ draft: saved }));
  });

  app.post('/authoring-api/v1/chat/test', { preValidation: signedIn, schema: {
    summary: 'A short call that shows whether the language model service answers',
    description: 'Counts as a turn of the person. Nothing of the installation is sent. The answer is application/x-ndjson '
      + 'with one event a line: ping, then done or error.',
  } }, async (request, reply) => {
    if (!probe) throw new ApiError(503, 'ERR_CHAT_OFF', 'No language model is configured');
    return streamed(request, reply, async () => async signal => {
      await probe([{ role: 'user', content: 'Reply with OK.' }], [TEST_TOOL], signal);
      return {};
    });
  });

  app.post('/authoring-api/v1/drafts/:id/review', { preValidation: signedIn, schema: {
    summary: 'A review of an open draft by the language model',
    description: 'language is vi (default) or en. The warnings are kept with the draft in the core. The answer is '
      + 'application/x-ndjson with one event a line: ping, then done with review, or error.',
    params: { type: 'object', required: ['id'], properties: { id: { type: 'integer', minimum: 1 } } },
    body: { type: 'object', additionalProperties: false, properties: { language: { type: 'string', enum: ['vi', 'en'] } } },
  } }, async (request, reply) => {
    if (!llm) throw new ApiError(503, 'ERR_CHAT_OFF', 'No language model is configured');
    const { id } = request.params as { id: number };
    const language = (request.body as { language?: Language }).language ?? 'vi';
    return streamed(request, reply, async session => {
      const read = await session.call<Reviewed>('GET', `/model-drafts/${id}/review`);
      if (read.draft.status !== 'open') throw new ApiError(409, 'ERR_INVALID_STATE', 'The draft is closed');
      return async signal => ({ review: await reviewDraft({ llm, core: session, id, read, language, signal,
        reviewer: chat.model, guide: readFileSync(guideFile, 'utf8') }) });
    });
  });
}
