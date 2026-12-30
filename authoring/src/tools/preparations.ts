// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { ApiError } from '../errors.js';
import type { Core } from '../core/client.js';
import { explained, id, model, NAME, type } from './records.js';
import { input, type Property, type Tool } from './tool.js';

// The tools the agent of a person prepares work with. The core keeps what they save apart from the records, judges it by
// the roles of the person, and changes a record only when that person submits it on the web.
const TEXT = 2000;
const fields: Property = { type: 'object', keys: NAME, anyValue: true,
  description: 'Values by field name, as describe_record_type names them: a date as YYYY-MM-DD, a reference as the number '
    + 'of a record, a person as an account id, several values as a list. Files cannot be given; the person adds them' };
const why: Record<string, Property> = {
  grounds: { type: 'string', maxLength: TEXT, description: 'The fields or records the proposal rests on, with their values' },
  unsure: { type: 'string', maxLength: TEXT, description: 'What you could not settle and the person has to check' },
  replaces: { type: 'integer', minimum: 1, description: 'Number of a waiting preparation of the same kind and target that this one corrects' },
};
const version: Property = { type: 'integer', minimum: 0,
  description: 'The version of the record you read, so that a record changed since is refused' };

type Row = Record<string, unknown>;
type Kept = Row & { id: number; kind: string; model: string; entity: string; recordId: number | null; action: string | null };

// A core without the web app gives no webUrl.
const NOT_SENT = 'Nothing is sent yet. ';
const reminder = (kept: Kept) => NOT_SENT + (kept.webUrl
  ? 'The person opens webUrl, looks at it and submits it.' : 'The person looks at it and submits it in the application they work in.');
const present = (kept: Kept): Row => ({ ...Object.fromEntries(Object.entries(kept).filter(([, value]) => value !== null)), reminder: reminder(kept) });

async function save(core: Core, args: Row, target: Row, proposal: Row): Promise<Row> {
  const body = { ...proposal, grounds: args.grounds, unsure: args.unsure, version: args.version };
  if (args.replaces === undefined) return present(await core.call<Kept>('POST', '/preparations', { json: { ...target, ...body } }));
  const at = `/preparations/${args.replaces}`;
  const held = await core.call<Kept>('GET', at);
  // What a preparation is for never changes, so one for something else is not overwritten by mistake.
  if (Object.entries(target).some(([key, value]) => (held[key] ?? undefined) !== value))
    throw new ApiError(409, 'ERR_INVALID_STATE', `Preparation ${args.replaces} is for something else; leave replaces out`);
  return present(await core.call<Kept>('PUT', at, { json: body }));
}

const tools: Tool[] = [
  {
    name: 'prepare_record', readOnly: false,
    description: 'Prepares a new record, with its lines, for the person to submit. Creates no record.',
    input: input({ model, type, fields, lines: { type: 'object', keys: NAME, anyValue: true,
      description: 'Lines by their record type, each a list of objects of values by field; the field that names the record is left out' }, ...why },
    ['model', 'type', 'fields', 'grounds']),
    run: (core, args) => {
      const lines = Object.entries((args.lines ?? {}) as Row).map(([name, rows]) => [name, { create: rows }]);
      return save(core, args, { kind: 'create', model: args.model, entity: args.type },
        { fields: { ...args.fields as Row, ...(lines.length ? { _lines: Object.fromEntries(lines) } : {}) } });
    },
  },
  {
    name: 'prepare_change', readOnly: false,
    description: 'Prepares a change of some fields of a record for the person to submit. Changes no record.',
    input: input({ model, type, id, fields, version, ...why }, ['model', 'type', 'id', 'fields', 'grounds']),
    run: (core, args) => save(core, args,
      { kind: 'change', model: args.model, entity: args.type, recordId: args.id }, { fields: args.fields }),
  },
  {
    name: 'prepare_action', readOnly: false,
    description: 'Prepares one step of the process of a record, with its note, for the person to take. read_record says which '
      + 'steps they can take now. Takes no step.',
    input: input({ model, type, id, step: { type: 'string', description: 'Name of the step', pattern: NAME },
      note: { type: 'string', maxLength: TEXT, description: 'The note of the step, required by the steps that say needsNote' },
      version, ...why }, ['model', 'type', 'id', 'step', 'grounds']),
    run: (core, args) => save(core, args,
      { kind: 'action', model: args.model, entity: args.type, recordId: args.id, action: args.step }, { note: args.note }),
  },
  {
    name: 'list_preparations', readOnly: true,
    description: 'What was prepared and still waits for the person, the newest first. outdated means the record or its model '
      + 'changed since; missing names the fields that still need a value.',
    input: input({ model, type, id }),
    run: async (core, args) => {
      const given = Object.entries({ model: args.model, entity: args.type, recordId: args.id }).filter(([, value]) => value !== undefined);
      const query = new URLSearchParams(given.map(([key, value]) => [key, String(value)]));
      return { preparations: await core.call<Row[]>('GET', `/preparations${given.length ? `?${query}` : ''}`) };
    },
  },
  {
    name: 'discard_preparation', readOnly: false,
    description: 'Discards a waiting preparation that is wrong or no longer needed. Records stay as they are.',
    input: input({ preparation: { type: 'integer', minimum: 1, description: 'Number of the preparation' } }, ['preparation']),
    run: async (core, args) => {
      await core.call('DELETE', `/preparations/${args.preparation}`);
      return { discarded: args.preparation };
    },
  },
];

export const preparationsTools: Tool[] = tools.map(explained);
