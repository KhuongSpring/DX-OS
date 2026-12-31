// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import type { EscalationLevel } from "../console/api";

export interface FieldMeta {
  name: string;
  label: string;
  type: "text" | "number" | "boolean" | "date" | "datetime" | "choice" | "reference" | "user" | "unit" | "file" | "code";
  required: boolean;
  unique: boolean;
  options: string[];
  reference: string | null;
  // Several of the options at once (a choice or a unit).
  multiple?: boolean;
  // Bounds of a number or a date, as text; a pattern the whole text must match.
  min?: string | null;
  max?: string | null;
  pattern?: string | null;
  // The field is required while the comparison holds.
  requiredWhen?: ProcessCondition | null;
  // The pattern a code field is made from, such as HS-{year}-{seq:5}.
  format?: string | null;
  // The value is accepted only while the condition holds, such as ends >= starts.
  validWhen?: ProcessCondition | null;
  // A calculated field: the server works the number out from other fields; a form shows it and never sends it.
  formula?: string | null;
  // A number the server adds up or counts from the records that belong to this one, as sum(line.amount).
  rollup?: string | null;
  // A value the server copies once from a field of the record a reference names, as item.unit_price.
  copy?: string | null;
  // The roles that fill the field, and whether the caller holds one; a form has no input for a field the caller cannot fill.
  filledBy?: string[];
  writable?: boolean;
  // The units the caller may give for a unit field that takes only the units of its writer; null when any unit may be given.
  writableUnits?: string[] | null;
  // The choices or units that closed records still hold though the model no longer offers them.
  formerOptions?: UnitMeta[];
  // What a new record holds when the field is not given: a value of the field, a number as text, or today, now or me.
  defaultValue?: unknown;
  // A write may not leave it empty; required is false for such a field when a default fills it.
  mandatory?: boolean;
}

// A field the server fills: a form shows it and never sends it.
export const isCalculated = (field: FieldMeta | undefined) => Boolean(field?.formula || field?.rollup || field?.copy);

// How an entity looks on screen, as the model file declares it; every part is optional.
export interface EntityUi {
  icon?: string | null;
  menu?: { group: string | null; order: number } | null;
  list?: { columns: string[] | null; sort: string | null } | null;
  form?: { groups: { label: string; fields: string[] }[] } | null;
  hints?: Record<string, string> | null;
}

export interface ProcessState {
  name: string;
  label: string;
  terminal: boolean;
}

// What an action waits for or a field is required for: one comparison of a record field with a value or
// with another field of the record ({ field }), or comparisons joined by and, or and not.
export interface ProcessComparison {
  field: string;
  op: "==" | "!=" | "<" | "<=" | ">" | ">=";
  value: number | string | { field: string };
}

export interface ProcessGroup {
  op: "and" | "or" | "not";
  conditions: ProcessCondition[];
}

export type ProcessCondition = ProcessComparison | ProcessGroup;

export interface ProcessAction {
  name: string;
  label: string;
  from: string[];
  to: string;
  by: "HANDLER" | "OWNER";
  needsNote: boolean;
  // Fields that must hold a value before the action can be taken.
  require?: string[];
  // The user field whose person takes the action, and the parties that must all agree to it.
  byField?: string | null;
  approvals?: string[];
  when?: ProcessCondition | null;
}

export interface ProcessInfo {
  family: string;
  handlers: string[];
  allowSelfDecision: boolean;
  // The states in which a person who writes only their own records may edit; empty when no state is held back.
  editableIn?: string[];
  deadlineSeconds: number | null;
  deadlineRules?: DeadlineRules | null;
  escalations: EscalationLevel[];
  booking: { resource: string; starts: string; ends: string; capacity: number } | null;
  states: ProcessState[];
  actions: ProcessAction[];
  // The actions of a booking taken only once its time has started.
  afterStart?: string[];
}

export interface AiTask {
  label: string; inputFields: string[]; outputField: string; classifier: string;
}

export interface EntityMeta {
  // The field that points to the record this one belongs to.
  ownerVia?: string | null;
  // New records are still taken once that record is closed.
  addsAfterClose?: boolean;
  aiTasks?: Record<string, AiTask>;
  name: string;
  label: string;
  fields: FieldMeta[];
  hasProcess: boolean;
  process: ProcessInfo | null;
  unitField: string | null;
  canRead: boolean;
  canWrite: boolean;
  // What the AI agents of the people who read it may do, none, read or prepare.
  agents?: string;
  // Whether the person writes only the records they own, so editableIn holds them.
  writesOwnOnly?: boolean;
  canHandle: boolean;
  canAssign: boolean;
  // The applied version of the model, sent with a decision so a changed model is refused.
  modelVersion?: number | null;
  // Names of the process actions the roles of the user may take.
  handlerActions?: string[];
  // The version of the process rules that new records carry, and the earlier versions that records
  // still carry, by version number.
  processVersion?: number | null;
  processVersions?: Record<string, ProcessInfo>;
  ui?: EntityUi | null;
  // The print templates of the entity; when lists the states a template is limited to.
  documents?: { name: string; label: string; when: string[] }[];
}

export interface UnitMeta {
  name: string;
  label: string;
}

export interface ModelMeta {
  name: string;
  label?: string | null;
  units: UnitMeta[];
  entities: EntityMeta[];
  // True while the model is being applied or needs reconciliation; it has no entities then.
  held?: boolean;
  // True for a model that can be read but not written.
  retired?: boolean;
}

export interface Person {
  id: string;
  name: string;
}

// A party an action waits for, and whether it has agreed.
export interface WaitingParty {
  party: string;
  label: string;
  done: boolean;
  by: string | null;
  name: string | null;
  at: string | null;
  expected: string | null;
}

// Whether the signed-in user may take an action that names a user field of the record.
export interface Designation {
  action: string;
  allowed: boolean;
}

// An action of the state of a record that needs several parties, and whether it still awaits the signed-in user.
export interface Waiting {
  action: string;
  label: string;
  awaitsCaller: boolean;
  parties: WaitingParty[];
}

export interface RecordEvent {
  id: number;
  action: string;
  actor: string;
  actor_name: string | null;
  at: string;
  from_status: string | null;
  to_status: string | null;
  note: string | null;
  detail: string | null;
  // Whether an agent prepared it: agent as it was submitted, edited when the person changed it first.
  prepared?: "agent" | "edited" | null;
}

// What the AI agent of the signed-in person proposes for them to submit. fields holds the values of a new record or of a
// change, with its lines under _lines; action and note are those of a step.
export interface Preparation {
  id: number;
  kind: "create" | "change" | "action";
  model: string;
  entity: string;
  recordId?: number | null;
  action?: string | null;
  fields?: Record<string, unknown> | null;
  note?: string | null;
  grounds: string;
  unsure?: string | null;
  missing: { name: string; label: string }[];
  status: "open" | "used";
  outdated: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface PrintableDocument {
  name: string;
  label: string;
  file: string;
  available: boolean;
}

export interface AttachmentItem {
  id: number;
  field: string;
  name: string;
  size: number;
  content_type: string;
  uploaded_by: string;
  uploaded_at: string;
}

export interface InboxItem {
  model: string;
  entity: string;
  entityLabel: string;
  id: number;
  title: string | null;
  status: string;
  createdBy: string;
  assignee: string | null;
  overdue: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface Page<T> {
  items: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

// react-admin resource names join the model and the entity with a hyphen, which names never contain.
// A record opens at /<resourceName>/<id>/show; docs/03_integrate/EXTENSIONS.md names this address and the backend builds it for webUrl.
export const resourceName = (model: string, entity: string) => `${model}-${entity}`;

// Reads a table by a name a model writes: a plain object answers "constructor" with what every object has.
export const own = <T>(table: Record<string, T> | null | undefined, name: string): T | undefined =>
  table ? Object.getOwnPropertyDescriptor(table, name)?.value : undefined;

export function splitResource(resource: string): { model: string; entity: string } {
  const at = resource.indexOf("-");
  return { model: resource.slice(0, at), entity: resource.slice(at + 1) };
}

// The label of a model, or its name made readable when it has none.
export const modelTitle = (name: string, label?: string | null) => label || name.replace(/_/g, " ").replace(/^./, (first) => first.toUpperCase());

// The titles of models listed together: two that read the same also show their names.
export function modelTitles(models: { name: string; label?: string | null }[]) {
  const titles = new Map(models.map((model) => [model.name, modelTitle(model.name, model.label)]));
  const read = (title: string) => title.toLocaleLowerCase("vi");
  const times = new Map<string, number>();
  for (const title of titles.values()) times.set(read(title), (times.get(read(title)) ?? 0) + 1);
  return (name: string) => {
    const title = titles.get(name) ?? modelTitle(name);
    return (times.get(read(title)) ?? 0) > 1 ? `${title} (${name})` : title;
  };
}

// The entities a person can see counts of: those with a process that they may read.
export const statsTargets = (models: ModelMeta[]) =>
  models.flatMap((model) => model.entities.filter((entity) => entity.canRead && entity.hasProcess).map((entity) => ({ model: model.name, entity })));

// A record as the list and the show page hold it; the process rules it runs follow its version.
type RuledRecord = Record<string, unknown> | null | undefined;

// The process rules a record runs: those of the version it carries, or the latest ones.
export function processOf(entity: EntityMeta, record?: RuledRecord): ProcessInfo | null {
  const version = record?.process_version;
  const earlier = typeof version === "number" ? entity.processVersions?.[String(version)] : undefined;
  return earlier ?? entity.process;
}

// When the action opens on the record, for one that waits for the start of a booking; NaN for any other. The rules name
// the action, and the fields of the booking are those the entity has now.
export function opensAt(entity: EntityMeta, action: ProcessAction, record?: RuledRecord): number {
  const waits = processOf(entity, record)?.afterStart?.includes(action.name);
  return waits ? Date.parse(String(record?.[entity.process?.booking?.starts ?? ""])) : Number.NaN;
}

// Whether the state is final in the rules the record runs.
export function isClosed(entity: EntityMeta, record?: RuledRecord): boolean {
  return processOf(entity, record)?.states.find((state) => state.name === record?.status)?.terminal ?? false;
}

// Whether the person may not edit the record in its state: one who writes with this entity only their own records,
// or the one who created it when the process does not let them decide it. A person not yet known is held.
export function isEditLocked(entity: EntityMeta, record?: RuledRecord, writer: EntityMeta = entity, me?: string): boolean {
  const rules = processOf(entity, record);
  const editable = rules?.editableIn ?? [];
  if (editable.length === 0 || editable.includes(record?.status as string)) return false;
  return !!writer.writesOwnOnly || (!rules?.allowSelfDecision && (me === undefined || record?.created_by === me));
}

// The labels of the units by name, those that only closed records still hold included.
export const unitLabels = (model: ModelMeta): Record<string, string> =>
  Object.fromEntries(
    [...model.entities.flatMap((entity) => entity.fields.filter((field) => field.type === "unit").flatMap((field) => field.formerOptions ?? [])), ...model.units].map(
      (unit) => [unit.name, unit.label],
    ),
  );

// What people read for an option a record holds: the label of a unit, the text of a choice as it is.
export const optionLabel = (field: Pick<FieldMeta, "type"> | undefined, value: unknown, units: Record<string, string>): string =>
  (field?.type === "unit" ? units[String(value)] : undefined) ?? String(value);

// Every state records can be in: those of the latest rules, then those only an earlier version has.
export function allStates(entity: EntityMeta): ProcessState[] {
  const states = [...(entity.process?.states ?? [])];
  for (const rules of Object.values(entity.processVersions ?? {})) {
    for (const state of rules.states) {
      if (!states.some((known) => known.name === state.name)) states.push(state);
    }
  }
  return states;
}

// The states a record is still open in, under the latest rules or under those an earlier version left on records.
export function openStates(entity: EntityMeta): string[] {
  const rules = [entity.process, ...Object.values(entity.processVersions ?? {})];
  return [...new Set(rules.flatMap((each) => each?.states ?? []).filter((state) => !state.terminal).map((state) => state.name))];
}

// How the time differs between records: by is the choice field whose value picks the seconds of values, days lists the values written in days, and at names the datetime field that is the deadline in a waiting state.
export interface DeadlineRules {
  by: string | null;
  values: Record<string, number>;
  days: string[];
  at: Record<string, string>;
}

export const hasDeadline = (process: { deadlineSeconds: number | null; deadlineRules?: DeadlineRules | null } | null | undefined): boolean =>
  process != null && (process.deadlineSeconds != null || process.deadlineRules != null);
