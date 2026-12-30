// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { ApiError } from '../errors.js';
import type { Core } from '../core/client.js';
import { input, type Property, type Tool } from './tool.js';

// The tools the agent of a person reads records with. They name no business: what a model holds is read from the core
// at every call, so a model that is applied later works at once. Nothing here writes.
export const NAME = '^[a-z][a-z0-9_]{0,39}$';
export const model: Property = { type: 'string', description: 'Name of the model, from list_record_types', pattern: NAME };
export const type: Property = { type: 'string', description: 'Name of the record type, from list_record_types', pattern: NAME };
export const id: Property = { type: 'integer', description: 'Number of the record', minimum: 1 };
const page: Property = { type: 'integer', description: 'Page, from 0', minimum: 0 };
const filters: Property = {
  type: 'object', keys: '^[a-z][a-z0-9_]{0,62}(\\.(eq|ne|lt|lte|gt|gte|like|in|contains))?$',
  description: 'Conditions that must all hold, as field: value or field.op: value. Ops: eq, ne, lt, lte, gt, gte, like '
    + '(part of a text), in (values separated by commas), contains (a field with several values). Besides the fields '
    + 'of the type: id, status, created_by, assignee, created_at, updated_at, handle_by',
};

const PAGE = 20;
const LINES = 50;
const TEXT = 400;
const ANSWER = 60000;

type Row = Record<string, unknown>;
type Page = { items: Row[]; page: number; totalElements: number; totalPages: number };
type Field = Row & { name: string; label: string | null; type: string; reference: string | null };
type Action = { name: string; label: string; from: string[]; to: string; by: string; needsNote: boolean };
type Entity = {
  name: string; label: string | null; fields: Field[]; hasProcess: boolean; ownerVia: string | null;
  process: { states: Row[]; actions: Action[] } | null; handlerActions: string[]; unitField: string | null;
  agents?: string;
};
type Model = { name: string; label: string | null; entities: Entity[]; held: boolean; retired: boolean };

const query = (values: Record<string, string | number | undefined>) => {
  const given = Object.entries(values).filter(([, value]) => value !== undefined);
  return given.length ? `?${new URLSearchParams(given.map(([key, value]) => [key, String(value)]))}` : '';
};
const conditions = (given: unknown) => Object.fromEntries(
  Object.entries((given ?? {}) as Record<string, string>).map(([key, value]) => [`filter.${key}`, value]));
const path = (args: Row) => `/data/${args.model}/${args.type}`;

// A long text is cut in a list; the record itself has all of it.
const short = (row: Row): Row => Object.fromEntries(Object.entries(row).map(([key, value]) =>
  [key, typeof value === 'string' && value.length > TEXT ? `${value.slice(0, TEXT)}… (cut)` : value]));

// Rows are left out from the end until the answer is small enough, and the answer says how many.
function fitted(answer: Row, list: string): Row {
  const rows = answer[list] as unknown[];
  let size = JSON.stringify(answer).length;
  let kept = rows.length;
  while (size > ANSWER && kept > 1) size -= JSON.stringify(rows[--kept]).length + 1;
  return kept === rows.length ? answer
    : { ...answer, [list]: rows.slice(0, kept), truncated: `${rows.length - kept} more left out; narrow the request` };
}

type Lines = { type: string; label: string | null; total: number; records: Row[]; linesOfTheirOwn?: string[] };

// Cuts the longest text of the record in half until the answer is small enough; the names of the texts it cut.
function cutTexts(record: Row, size: () => number): string[] {
  const cut = new Set<string>();
  while (size() > ANSWER) {
    const [name, text] = Object.entries(record).reduce<[string, string]>((most, [key, value]) =>
      typeof value === 'string' && value.length > most[1].length ? [key, value] : most, ['', '']);
    if (text.length <= TEXT) break;
    record[name] = `${text.slice(0, Math.floor(text.length / 2))}… (cut)`;
    cut.add(name);
  }
  return [...cut];
}

// A record with its lines, without the last ones of the longest type while the answer is too large, then with its own
// texts cut. What is left out here or by the page the lines came in is said, so the agent never takes a part for the whole.
function withLines(whole: Row & { record: Row }, lines: Lines[]): Row {
  const answer = { ...whole, record: { ...whole.record } };
  let size = JSON.stringify({ ...answer, lines }).length;
  while (size > ANSWER) {
    const longest = lines.reduce<Lines | undefined>((most, kind) =>
      kind.records.length > (most?.records.length ?? 0) ? kind : most, undefined);
    if (!longest) break;
    size -= JSON.stringify(longest.records.pop()).length + 1;
  }
  const cut = cutTexts(answer.record, () => JSON.stringify({ ...answer, lines }).length);
  const missing = lines.reduce((sum, kind) => sum + kind.total - kind.records.length, 0);
  const left = [
    ...(missing > 0 ? [`${missing} lines left out; find_records of their type gives them, filtered by the field that names this record`] : []),
    ...(cut.length ? [`these texts of the record are cut, the person reads them whole on the web: ${cut.join(', ')}`] : []),
  ];
  return { ...answer, lines, ...(left.length ? { truncated: left.join('. ') } : {}) };
}

const isAccount = (value: unknown): value is string => typeof value === 'string' && /^[0-9a-f-]{36}$/.test(value);

// The names of the accounts in these fields of the rows; without them the ids still stand.
async function people(core: Core, rows: Row[], fields: string[]): Promise<Record<string, string>> {
  const ids = [...new Set(rows.flatMap(row => fields.map(field => row[field])).filter(isAccount))].slice(0, 50);
  if (!ids.length) return {};
  try {
    const found = await core.call<{ id: string; name: string }[]>('GET', `/people${query({ ids: ids.join(',') })}`);
    return Object.fromEntries(found.map(person => [person.id, person.name]));
  } catch { return {}; }
}
const HOLDERS = ['created_by', 'assignee', 'decided_by'];
const accountFields = (entity: Entity) =>
  [...HOLDERS, ...entity.fields.filter(field => field.type === 'user').map(field => field.name)];

const describe = (core: Core, args: Row) => core.call<Entity>('GET', `/meta/models/${args.model}/entities/${args.type}`);
const models = async (core: Core) => (await core.call<Model[]>('GET', '/meta/models')).filter(item => !item.held);
const compact = (row: Row): Row => Object.fromEntries(Object.entries(row).filter(([, value]) =>
  value !== null && value !== undefined && value !== false && !(Array.isArray(value) && !value.length)));

const NOTHING = 'No record type is open to agents for this person. An administrator opens one with ai.agents in the '
  + 'model file, and the person needs a role that reads it.';

function recordTools(): Tool[] {
  return [
    {
      name: 'list_work', readOnly: true,
      description: 'The records waiting for the person, overdue first, or with box mine the records they created. '
        + 'Start here when they ask what they have to do.',
      input: input({ box: { type: 'string', description: 'waiting (default) or mine', enum: ['waiting', 'mine'] }, page }),
      run: async (core, args) => {
        const box = args.box === 'mine' ? '/inbox/mine' : '/inbox';
        const found = await core.call<Page & { overdue?: number }>('GET', `${box}${query({ page: args.page as number, size: PAGE })}`);
        const result = { ...found, items: found.items.map(short), people: await people(core, found.items, ['createdBy', 'assignee']) };
        return found.totalElements === 0 && !(await models(core)).length ? { ...result, note: NOTHING } : result;
      },
    },
    {
      name: 'list_record_types', readOnly: true, input: input(),
      description: 'The record types the person can read that are open to agents, by model. prepare marks the types '
        + 'you can also prepare work for. lineOf names the type whose '
        + 'records hold the rows.',
      run: async core => {
        const open = (await models(core)).map(item => compact({ model: item.name, label: item.label, retired: item.retired,
          types: item.entities.map(entity => compact({ name: entity.name, label: entity.label, hasProcess: entity.hasProcess, prepare: entity.agents === 'prepare',
            lineOf: entity.fields.find(field => field.name === entity.ownerVia)?.reference })) }));
        return open.length ? { models: open } : { models: [], note: NOTHING };
      },
    },
    {
      name: 'describe_record_type', readOnly: true, input: input({ model, type }, ['model', 'type']),
      description: 'The fields, states and steps of a record type, and the steps the roles of the person may take. '
        + 'Read it before filtering or adding up records.',
      run: async (core, args) => {
        const entity = await describe(core, args);
        return { name: entity.name, label: entity.label,
          fields: entity.fields.map(({ writable: _writable, writableUnits: _units, formerOptions: _former, ...field }) => compact(field)),
          states: entity.process?.states ?? [], steps: (entity.process?.actions ?? []).map(step => compact(step)),
          stepsOfThisPerson: entity.handlerActions, unitField: entity.unitField, lineOfField: entity.ownerVia };
      },
    },
    {
      name: 'find_records', readOnly: true,
      description: `Records of one type that match, ${PAGE} a page, the newest first unless sort says otherwise. Long texts are cut; `
        + 'read_record gives them whole. A person is an account id: people maps the ids of the answer to names.',
      input: input({ model, type, filters, words: { type: 'string', description: 'Words to find in the texts, codes and choices', maxLength: 200 },
        sort: { type: 'string', description: 'Field to sort by', pattern: NAME },
        order: { type: 'string', description: 'asc or desc', enum: ['asc', 'desc'] }, page }, ['model', 'type']),
      run: async (core, args) => {
        const [entity, found] = await Promise.all([describe(core, args), core.call<Page>('GET', path(args) + query({
          ...conditions(args.filters), q: args.words as string, sort: (args.sort ?? 'id') as string,
          order: (args.order ?? (args.sort ? 'asc' : 'desc')) as string,
          page: args.page as number, size: PAGE }))]);
        return fitted({ total: found.totalElements, page: found.page, pages: found.totalPages,
          people: await people(core, found.items, accountFields(entity)), records: found.items.map(short) }, 'records');
      },
    },
    {
      name: 'read_record', readOnly: true, input: input({ model, type, id }, ['model', 'type', 'id']),
      description: 'One record with its lines, what its files are (not what is in them), and every step of its state: whether the person '
        + 'could take it now, the reason when not, and the fields still missing. A reference is the number of a record: '
        + 'read that one, of the type the field names, when it is open to agents. linesOfTheirOwn names types whose records hang under these '
        + 'lines and are not in the answer: read a line to see them.',
      run: async (core, args) => {
        const at = `${path(args)}/${args.id}`;
        const all = await models(core);
        const entities = all.find(item => item.name === args.model)?.entities ?? [];
        const entity = entities.find(item => item.name === args.type) ?? await describe(core, args);
        const record = await core.call<Row>('GET', at);
        const linesOf = (name: unknown) => entities.filter(item =>
          item.fields.some(field => field.name === item.ownerVia && field.reference === name));
        const [steps, parties, files, ...lines] = await Promise.all([
          entity.hasProcess ? core.call<unknown[]>('GET', `${at}/actions`) : [],
          entity.hasProcess ? core.call<unknown[]>('GET', `${at}/approvals`) : [],
          entity.fields.some(field => field.type === 'file') ? core.call<Row[]>('GET', `${at}/files`) : [],
          ...linesOf(args.type).map(async line => {
            const found = await core.call<Page>('GET', `/data/${args.model}/${line.name}`
              + query({ [`filter.${line.ownerVia}`]: args.id as number, sort: 'id', order: 'asc', size: LINES }));
            const deeper = linesOf(line.name).map(item => item.name);
            return { type: line.name, label: line.label, total: found.totalElements, records: found.items.map(short),
              ...(deeper.length ? { linesOfTheirOwn: deeper } : {}) };
          }),
        ]);
        return withLines({ record, people: await people(core, [record, ...files], [...accountFields(entity), 'uploaded_by']), steps, parties, files }, lines);
      },
    },
    {
      name: 'read_history', readOnly: true, input: input({ model, type, id }, ['model', 'type', 'id']),
      description: 'What happened to a record, the newest last: who did what, when, and the note they gave.',
      run: async (core, args) => {
        const events = await core.call<Row[]>('GET', `${path(args)}/${args.id}/events`);
        // The newest events matter most, so the oldest are the ones left out.
        const kept = fitted({ events: events.map(short).reverse() }, 'events');
        return { ...kept, events: (kept.events as Row[]).reverse() };
      },
    },
    {
      name: 'summarize_records', readOnly: true,
      description: 'Counts, sums and averages over the records the person can read, by group, to compare one record with '
        + 'the others or answer a question about many. The figures cover only what this person can read.',
      input: input({ model, type, filters,
        group_by: { type: 'string', description: 'A choice, unit, boolean, user or reference field, status, created_by, '
          + 'assignee or decided_by, or a date field by month as field:month', pattern: '^[a-z][a-z0-9_]{0,62}(:month)?$' },
        figures: { type: 'string', maxLength: 400, pattern: '^[a-z0-9_(), ]+$',
          description: 'Separated by commas: count, sum(field), avg(field), min(field), max(field); count when left out' },
      }, ['model', 'type']),
      run: (core, args) => core.call('GET', `${path(args)}/report${query({ ...conditions(args.filters),
        groupBy: args.group_by as string, metrics: args.figures as string, limit: 50 })}`),
    },
  ];
}

// A closed type answers as one the person has no role for, so the agent is told both reasons.
export const explained = (tool: Tool): Tool => ({ ...tool, run: async (core, args) => {
  try { return await tool.run(core, args); } catch (error) {
    if (error instanceof ApiError && error.status === 403
      && (error.data as { reason?: unknown } | null | undefined)?.reason === 'NO_ROLE_FOR_ENTITY')
      throw new ApiError(403, error.errorCode,
        'Not readable: either the person has no role for this record type, or it is not open to agents', error.data);
    throw error;
  }
} });

export const recordsTools: Tool[] = recordTools().map(explained);
