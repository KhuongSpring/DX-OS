// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { readFileSync } from 'node:fs';
import { ApiError } from '../errors.js';
import type { Core } from '../core/client.js';

// The tools an AI authors models with. The MCP server and the chat of the console offer this one list.
type Property = {
  type: 'string' | 'integer'; description: string; enum?: string[]; pattern?: string; maxLength?: number;
  minimum?: number;
};
export type InputSchema = {
  type: 'object'; properties: Record<string, Property>; required: string[]; additionalProperties: false;
};
export type Tool = {
  name: string; description: string; input: InputSchema; readOnly: boolean;
  run(core: Core, args: Record<string, unknown>): Promise<unknown>;
};

const input = (properties: Record<string, Property> = {}, required: string[] = []): InputSchema =>
  ({ type: 'object', properties, required, additionalProperties: false });

const model: Property = { type: 'string', description: 'Name of an applied model', pattern: '^[a-z][a-z0-9_]{0,39}$' };
const content: Property = { type: 'string', description: 'The whole model file in YAML', maxLength: 262144 };
const id: Property = { type: 'integer', description: 'Number of the draft', minimum: 1 };
const request: Property = { type: 'string', description: 'What the person asked for, in their words', maxLength: 4000 };
const base: Property = {
  type: 'integer', description: 'Version of the model the file was written on; left out for the version that runs now',
  minimum: 0,
};

const scenario: Property = {
  type: 'string', maxLength: 262144,
  description: 'The Arazzo file that tests the model; left out, a new draft takes the one of the running version. x-dxos-role of a step is a role or a person of it (REQUESTER#2, OFFICER@UNIT), to test that one person cannot reach the records of another',
};

type Applied = { model: string; version: number };
type Template = Record<string, unknown> & { id: string; content?: string };

// Where a person reviews a draft: its page of the console, or the command on the server when there is no web app.
export const reviewPath = (draft: number) => `/console?draft=${draft}`;
export const reviewCommand = (draft: number) => `dxos model draft show ${draft}`;

export function authoringTools(guideFile: string, web = true): Tool[] {
  const withReview = (draft: { id: number }) =>
    ({ ...draft, ...(web ? { reviewPath: reviewPath(draft.id) } : { reviewCommand: reviewCommand(draft.id) }) });
  return [
    {
      name: 'read_spec', readOnly: true, input: input(),
      description: 'The format of a model file: its JSON Schema and the written guide. Read it before writing a file.',
      run: async core => ({ schema: await core.call('GET', '/models/schema'), guide: readFileSync(guideFile, 'utf8') }),
    },
    {
      name: 'list_models', readOnly: true, input: input(),
      description: 'The applied models with the version each one runs.',
      // Without the summary of each model: the chat cuts a long result, and read_model gives the file.
      run: async core => (await core.call<(Applied & { summary?: unknown })[]>('GET', '/models'))
        .map(({ summary: _summary, ...rest }) => rest),
    },
    {
      name: 'read_model', readOnly: true,
      description: 'One applied version of a model with its file. Change a running model by starting from this file.',
      input: input({ model, version: { type: 'integer', description: 'Left out for the newest version', minimum: 1 } },
        ['model']),
      run: async (core, args) => {
        let version = args.version as number | undefined;
        if (version === undefined) {
          const versions = await core.call<Applied[]>('GET', `/models/${args.model}/versions`);
          version = versions[0]?.version;
          if (version === undefined) throw new ApiError(404, 'ERR_NOT_FOUND', 'The model has no applied version');
        }
        return core.call('GET', `/models/${args.model}/versions/${version}`);
      },
    },
    {
      name: 'list_families', readOnly: true, input: input(),
      description: 'The process families a process can follow, with their states, actions and parameters.',
      run: core => core.call('GET', '/models/families'),
    },
    {
      name: 'list_templates', readOnly: true, input: input(),
      description: 'The ready model templates, without their files. A file can extend one of them.',
      run: async core => (await core.call<Template[]>('GET', '/models/templates'))
        .map(({ content: _content, ...rest }) => rest),
    },
    {
      name: 'read_template', readOnly: true,
      description: 'One template with its file.',
      input: input({ id: { type: 'string', description: 'Id of the template', pattern: '^[a-z][a-z0-9_]{0,39}$' } }, ['id']),
      run: async (core, args) => {
        const found = (await core.call<Template[]>('GET', '/models/templates')).find(item => item.id === args.id);
        if (!found) throw new ApiError(404, 'ERR_NOT_FOUND', 'There is no such template');
        return found;
      },
    },
    {
      name: 'check_model', readOnly: true, input: input({ content }, ['content']),
      description: 'Checks a model file and shows what applying it would change, by level of risk, and what would be refused. '
        + 'A file with problems answers valid false with each problem by line and column. Nothing is changed.',
      run: async (core, args) => {
        try {
          return { valid: true, plan: await core.call('POST', '/models/plan', { yaml: args.content as string }) };
        } catch (error) {
          if (error instanceof ApiError && error.errorCode === 'ERR_MODEL_INVALID')
            return { valid: false, problems: error.data };
          throw error;
        }
      },
    },
    {
      name: 'show_process', readOnly: true, input: input({ content }, ['content']),
      description: 'The states, actions, handlers and deadlines of the processes that a model file declares.',
      run: (core, args) => core.call('POST', '/models/diagram', { yaml: args.content as string }),
    },
    {
      name: 'list_drafts', readOnly: true,
      description: 'The saved drafts, newest first, without their files.',
      input: input({ status: { type: 'string', description: 'Left out for every status', enum: ['open', 'applied', 'discarded'] },
        model, page: { type: 'integer', description: 'Starts at 0', minimum: 0 } }),
      run: (core, args) => {
        const query = new URLSearchParams(Object.entries(args).map(([key, value]) => [key, String(value)]));
        return core.call('GET', `/model-drafts?${query}`);
      },
    },
    {
      name: 'read_draft', readOnly: true, input: input({ id }, ['id']),
      description: 'One draft with its file.',
      run: async (core, args) => withReview(await core.call<{ id: number }>('GET', `/model-drafts/${args.id}`)),
    },
    {
      name: 'save_draft', readOnly: false, input: input({ content, request, base, scenario }, ['content']),
      description: 'Saves a new draft for a person to review and apply; the answer says where. It does not apply anything.',
      run: async (core, args) => withReview(await core.call<{ id: number }>('POST', '/model-drafts',
        { json: { ...args, source: core.caller.source } })),
    },
    {
      name: 'update_draft', readOnly: false,
      description: 'Changes an open draft. revision is the revision that was read; a draft changed since then is refused.',
      input: input({ id, revision: { type: 'integer', description: 'Revision that was read', minimum: 1 }, content, request, base, scenario },
        ['id', 'revision', 'content']),
      run: async (core, args) => {
        const { id: draft, ...change } = args;
        return withReview(await core.call<{ id: number }>('PUT', `/model-drafts/${draft}`, { json: change }));
      },
    },
    {
      name: 'run_scenario', readOnly: true, input: input({ id }, ['id']),
      description: 'Runs the scenario of a draft in a temporary copy of the model and says which step failed. Nothing is applied.',
      run: (core, args) => core.call('POST', `/model-drafts/${args.id}/scenario/run`),
    },
  ];
}

// Refuses arguments that the input schema of a tool does not allow, before anything reaches the core.
export function checkArguments(schema: InputSchema, args: unknown): Record<string, unknown> {
  const refuse = (problem: string): never => { throw new ApiError(400, 'ERR_ARGUMENTS', problem); };
  if (typeof args !== 'object' || args === null || Array.isArray(args)) return refuse('Arguments must be an object');
  const given = args as Record<string, unknown>;
  for (const name of schema.required) if (given[name] === undefined) refuse(`${name} is required`);
  for (const [name, value] of Object.entries(given)) {
    const rule = Object.hasOwn(schema.properties, name) ? schema.properties[name]! : refuse(`${name} is not an argument`);
    if (rule.type === 'integer') {
      if (!Number.isSafeInteger(value) || (value as number) < (rule.minimum ?? 0)) refuse(`${name} must be a whole number from ${rule.minimum ?? 0}`);
    } else {
      if (typeof value !== 'string') refuse(`${name} must be text`);
      const text = value as string;
      if (rule.maxLength !== undefined && text.length > rule.maxLength) refuse(`${name} is too long`);
      if (rule.pattern && !new RegExp(rule.pattern).test(text)) refuse(`${name} is not a valid name`);
      if (rule.enum && !rule.enum.includes(text)) refuse(`${name} must be one of ${rule.enum.join(', ')}`);
    }
  }
  return given;
}

export async function runTool(tools: Tool[], name: string, core: Core, args: unknown): Promise<unknown> {
  const tool = tools.find(item => item.name === name);
  if (!tool) throw new ApiError(404, 'ERR_UNKNOWN_TOOL', 'There is no such tool');
  return tool.run(core, checkArguments(tool.input, args));
}
