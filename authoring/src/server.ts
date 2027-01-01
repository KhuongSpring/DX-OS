// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import Fastify from 'fastify';
import swagger from '@fastify/swagger';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { ApiError } from './errors.js';
import { identityVerifier } from './auth/identity.js';
import { TokenExchange } from './auth/exchange.js';
import { CoreClient } from './core/client.js';
import { authoringGroup, mcpEndpoint, preparationsGroup, recordsGroup } from './mcp/server.js';
import { authoringTools } from './tools/authoring.js';
import { preparationsTools } from './tools/preparations.js';
import { recordsTools } from './tools/records.js';
import { callLimit } from './chat/limit.js';
import { llmConfig, type LlmProblem } from './chat/llm.js';
import { chatRoutes, type ChatConfig } from './chat/routes.js';

// publicUrl is the address of the gateway that people and agents use; issuer signs their tokens; web is false in core
// mode, which has no console; records reaches the core for the record tools of an agent, and callsPerMinute is how many
// requests one person makes to the MCP server; chat is left out when no language model is configured,
// and chatProblem says why when its settings cannot be used; agent is the client agents sign
// in with and the port of its callback.
export type Services = {
  verify: ReturnType<typeof identityVerifier>; exchange: TokenExchange; core: CoreClient;
  publicUrl: URL; issuer: string; guideFile: string; web?: boolean; chat?: ChatConfig | undefined;
  records: { exchange: TokenExchange; core: CoreClient }; callsPerMinute: number;
  agent: { clientId: string; callbackPort: number }; chatProblem?: LlmProblem | undefined;
};

export async function createServer({ verify, exchange, core, records, callsPerMinute, publicUrl, issuer, guideFile, web, chat, chatProblem, agent }: Services) {
  const resource = new URL('/mcp', publicUrl).toString();
  const app = Fastify({ bodyLimit: 1048576, requestTimeout: 60000, logger: false });
  await app.register(swagger, { openapi: {
    info: { title: 'DX-OS Model Authoring API', version: '2.4.2',
      description: 'Authors model files with an AI on behalf of an administrator. It keeps no data; drafts live in the core.' },
    components: { securitySchemes: { bearerAuth: { type: 'http', scheme: 'bearer', bearerFormat: 'JWT' } } },
    security: [{ bearerAuth: [] }],
  } });
  app.setErrorHandler((error, _request, reply) => {
    const known = error instanceof ApiError;
    const status = known ? error.status : typeof error === 'object' && error !== null && 'statusCode' in error
      && typeof error.statusCode === 'number' && error.statusCode >= 400 && error.statusCode < 500 ? error.statusCode : 500;
    return reply.code(status).send({ success: false,
      errorCode: known ? error.errorCode : status < 500 ? 'ERR_INVALID_REQUEST' : 'ERR_INTERNAL',
      message: known ? error.message : status < 500 ? 'Invalid request' : 'The request could not be completed',
      data: known ? error.data ?? null : null });
  });
  app.get('/health', { schema: { hide: true } }, async () => ({ status: 'UP' }));
  app.get('/authoring-api/v1/features', { schema: {
    summary: 'Whether model authoring runs; ready is false until the identity service client is set up', security: [],
    description: 'agent is what an agent needs to connect: the address of the MCP server, the client it signs in with and '
      + 'the port of its callback.',
  } }, async () => ({ enabled: true, ready: exchange.ready(), agent: { url: resource, ...agent } }));
  app.get('/authoring-api/v1/openapi.json', { schema: { summary: 'This document' } }, async request => {
    await verify(request.headers.authorization);
    return app.swagger();
  });
  app.get('/authoring-api/v1/me', { schema: {
    summary: 'The caller, checked all the way to the core',
    description: 'Exchanges the token and lists the applied models with it. source is console or agent; models is their count.',
  } }, async request => {
    const caller = await verify(request.headers.authorization);
    const models = await core.as(caller).call<unknown[]>('GET', '/models');
    return { success: true, message: 'OK', data: { subject: caller.subject, source: caller.source, models: models.length } };
  });

  chatRoutes(app, { chat, chatProblem, verify, core, tools: authoringTools(guideFile), guideFile });

  // How an agent finds where to sign in (RFC 9728). offline_access gives the agent a session it can renew.
  const metadataUrl = new URL('/.well-known/oauth-protected-resource/mcp', publicUrl).toString();
  const metadata = { resource, resource_name: 'DX-OS', authorization_servers: [issuer],
    scopes_supported: ['openid', 'offline_access'], bearer_methods_supported: ['header'] };
  for (const path of ['/.well-known/oauth-protected-resource', '/.well-known/oauth-protected-resource/mcp'])
    app.get(path, { schema: { summary: 'Where an agent signs in to use the MCP server', security: [] } },
      async () => metadata);

  const mcp = mcpEndpoint([authoringGroup(authoringTools(guideFile, web), core),
    recordsGroup(recordsTools, records.core), preparationsGroup(preparationsTools, records.core)], publicUrl);
  const waitFor = callLimit(callsPerMinute);
  app.addHook('onClose', () => mcp.close());
  app.route({ method: ['GET', 'POST', 'DELETE'], url: '/mcp', schema: {
    summary: 'MCP server over streamable HTTP: the record tools for any agent, the authoring tools for administrators',
    description: 'Follows the Model Context Protocol. A request without a valid token, or of a session that was ended, '
      + 'answers 401 and names the metadata document in WWW-Authenticate.',
  }, handler: async (request, reply) => {
    // A browser page of another origin must not reach the server with the session of its visitor.
    const origin = request.headers.origin;
    if (origin !== undefined && origin !== publicUrl.origin)
      throw new ApiError(403, 'ERR_FORBIDDEN', 'This origin may not use the MCP server');
    let caller;
    try {
      caller = await verify(request.headers.authorization, true);
      // Counted per person, so the people of one office do not use up each other's calls.
      const wait = waitFor(caller.subject);
      if (wait) {
        reply.header('Retry-After', String(wait));
        throw new ApiError(429, 'ERR_TOO_MANY_REQUESTS', `Too many requests of this person; wait ${wait} seconds`);
      }
      // The token outlives its session for some minutes, so the identity service is asked at every request: an agent
      // that was cut off is refused at once, whatever it asks for.
      await (caller.source === 'agent' ? records.exchange : exchange).coreToken(caller);
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) reply.header('WWW-Authenticate',
        `Bearer ${request.headers.authorization ? 'error="invalid_token", ' : ''}resource_metadata="${metadataUrl}", `
        + 'scope="openid offline_access"');
      throw error;
    }
    reply.hijack();
    await mcp.serve(request.raw, reply.raw, caller, request.body);
  } });
  return app;
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  const required = (name: string) => {
    const value = process.env[name];
    if (!value) throw new Error(`Missing configuration: ${name}`);
    return value;
  };
  const issuer = required('AUTHORING_OIDC_ISSUER');
  const jwksUrl = new URL(required('AUTHORING_OIDC_JWKS_URL'));
  const clientId = required('AUTHORING_CLIENT_ID');
  const agentClient = required('AUTHORING_AGENT_CLIENT');
  const callbackPort = Number(process.env.AUTHORING_AGENT_CALLBACK_PORT || 18792);
  if (!Number.isInteger(callbackPort) || callbackPort < 1 || callbackPort > 65535) throw new Error('Invalid callback port');
  const verify = identityVerifier({ issuer, jwksUrl, audience: clientId,
    consoleClient: required('AUTHORING_CONSOLE_CLIENT'), agentClient });
  const exchange = new TokenExchange({ issuer, jwksUrl, clientId, tokenUrl: new URL(required('AUTHORING_OIDC_TOKEN_URL')),
    secretFile: required('AUTHORING_CLIENT_SECRET_FILE'), coreAudience: required('AUTHORING_CORE_AUDIENCE') });
  const recordsExchange = new TokenExchange({ issuer, jwksUrl, clientId: required('AUTHORING_RECORDS_CLIENT_ID'),
    tokenUrl: new URL(required('AUTHORING_OIDC_TOKEN_URL')), secretFile: required('AUTHORING_RECORDS_SECRET_FILE'),
    coreAudience: required('AUTHORING_CORE_AUDIENCE') });
  const callsPerMinute = Number(process.env.AUTHORING_AGENT_MINUTE_LIMIT?.trim() || 120);
  if (!Number.isInteger(callsPerMinute) || callsPerMinute < 1) throw new Error('AUTHORING_AGENT_MINUTE_LIMIT must be a whole number from 1');
  let chatProblem: LlmProblem | undefined;
  const llm = llmConfig(process.env, (text, problem) => { chatProblem = problem; console.warn(text); });
  const perHour = Number(process.env.AUTHORING_LLM_HOURLY_LIMIT?.trim() || 60);
  if (!Number.isInteger(perHour) || perHour < 1) throw new Error('AUTHORING_LLM_HOURLY_LIMIT must be a whole number from 1');
  const app = await createServer({ verify, exchange, chat: llm && { ...llm, perHour }, chatProblem, core: new CoreClient(new URL(required('AUTHORING_CORE_URL')), exchange),
    records: { exchange: recordsExchange, core: new CoreClient(new URL(required('AUTHORING_CORE_URL')), recordsExchange) },
    callsPerMinute, publicUrl: new URL(required('AUTHORING_PUBLIC_URL')), issuer, agent: { clientId: agentClient, callbackPort },
    web: process.env.AUTHORING_WEB_MODE?.trim() !== 'core',
    guideFile: fileURLToPath(new URL('../guide/MODEL.md', import.meta.url)) });
  const port = Number(required('AUTHORING_PORT'));
  if (!Number.isInteger(port) || port < 1 || port > 65535) throw new Error('Invalid authoring port');
  for (const signal of ['SIGTERM', 'SIGINT'] as const) process.once(signal, () => { void app.close(); });
  await app.listen({ host: required('AUTHORING_HOST'), port });
}
