// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { isMap, isSeq, parse, parseDocument, stringify, type YAMLMap } from "yaml";
import { t } from "../shell/t";
import type { EntityFacts, FieldFacts, ProcessView } from "./api";
import { pascal, readOperation, type TrialContext } from "./trialModel";

// The scenarios a person can write without the Arazzo text: each step is one call with the result
// it must give.
export interface Step {
  id: string;
  role: string;
  operationId: string;
  // The fields of a create; a value may be "$steps.<id>.outputs.id".
  values: Record<string, unknown>;
  // The create step whose record the call acts on.
  on: string | null;
  // The status the answer must have, and the state of the record after it.
  code: number;
  state: string | null;
}

export interface Flow {
  id: string;
  steps: Step[];
}

export const REFUSED = [403, 404, 409];
// The answer to a person who cannot reach the record.
export const OUTSIDE = 404;
const ID_OF = /^\$steps\.([\w.-]+)\.outputs\.id$/;
export const idOf = (step: string) => `$steps.${step}.outputs.id`;

export const nextStepId = (steps: Step[]) => {
  let n = steps.length + 1;
  while (steps.some((step) => step.id === `s${n}`)) n++;
  return `s${n}`;
};

function written(flow: Flow, context: TrialContext) {
  return {
    workflowId: flow.id,
    steps: flow.steps.map((step) => {
      const { verb } = readOperation(step.operationId, context);
      const criteria = [`$statusCode == ${step.code}`, ...(step.state ? [`$response.body#/data/status == '${step.state}'`] : [])];
      const action = verb === "action" ? readOperation(step.operationId, context).action : null;
      const payload = verb === "create" || verb === "update" ? step.values : action?.needsNote ? { note: t("Ghi chú thử") } : null;
      return {
        stepId: step.id,
        operationId: step.operationId,
        "x-dxos-role": step.role,
        ...(step.on ? { parameters: [{ name: "id", in: "path", value: idOf(step.on) }] } : {}),
        ...(payload ? { requestBody: { payload } } : {}),
        successCriteria: criteria.map((condition) => ({ condition })),
        ...(verb === "create" && step.code === 201 ? { outputs: { id: "$response.body#/data/id" } } : {}),
      };
    }),
  };
}

export function toArazzo(flows: Flow[], context: TrialContext): string {
  return stringify(
    {
      arazzo: "1.0.1",
      info: { title: t("Kịch bản kiểm"), version: "1.0.0" },
      sourceDescriptions: [{ name: "api", url: "./openapi.json", type: "openapi" }],
      workflows: flows.map((flow) => written(flow, context)),
    },
    { lineWidth: 0 },
  );
}

// The file with the flows as they now are. What did not change stays as it was written, comments and
// summaries included.
export function rewrite(text: string, flows: Flow[], context: TrialContext): string {
  const before = fromArazzo(text);
  if (!text.trim() || !before) return toArazzo(flows, context);
  const doc = parseDocument(text);
  const workflows = doc.get("workflows");
  if (!isSeq(workflows)) return toArazzo(flows, context);
  const named = (items: unknown[], key: string) => new Map(items.filter(isMap).map((node) => [String(node.get(key)), node]));
  const parts = ["operationId", "x-dxos-role", "parameters", "requestBody", "successCriteria", "outputs"] as const;
  const kept = named(workflows.items, "workflowId");
  workflows.items = flows.map((flow) => {
    const node = kept.get(flow.id);
    const steps = node?.get("steps");
    if (!node || !isSeq(steps)) return doc.createNode(written(flow, context));
    const written1 = (step: Step) => written({ id: flow.id, steps: [step] }, context).steps[0] as Record<string, unknown>;
    const was = new Map(before.find((item) => item.id === flow.id)?.steps.map((step) => [step.id, step]));
    const old = named(steps.items, "stepId");
    steps.items = flow.steps.map((step) => {
      const found = old.get(step.id) as YAMLMap | undefined;
      const prior = was.get(step.id);
      if (!found || !prior) return doc.createNode(written1(step));
      const [from, to] = [written1(prior), written1(step)];
      for (const part of parts) {
        if (JSON.stringify(from[part]) === JSON.stringify(to[part])) continue;
        if (to[part] === undefined) found.delete(part);
        else found.set(part, doc.createNode(to[part]));
      }
      return found;
    });
    return node;
  });
  return doc.toString({ lineWidth: 0 });
}

// Adds one flow to a scenario, keeping the rest of the file as it is written.
export function appendFlow(text: string, flow: Flow, context: TrialContext): string {
  if (!text.trim()) return toArazzo([flow], context);
  const doc = parseDocument(text);
  const taken = new Set(((doc.toJS() as { workflows?: { workflowId?: string }[] })?.workflows ?? []).map((item) => item.workflowId));
  let id = flow.id;
  for (let n = 2; taken.has(id); n++) id = `${flow.id}-${n}`;
  doc.addIn(["workflows"], doc.createNode(written({ ...flow, id }, context)));
  return doc.toString({ lineWidth: 0 });
}

interface WrittenStep {
  stepId?: string;
  operationId?: string;
  "x-dxos-role"?: string;
  parameters?: { name?: string; value?: unknown }[];
  requestBody?: { payload?: Record<string, unknown> };
  successCriteria?: { condition?: string }[];
}

// The flows of a scenario, or null when it holds more than the list of steps can show.
export function fromArazzo(text: string): Flow[] | null {
  if (!text.trim()) return [];
  try {
    const file = parse(text) as { workflows?: { workflowId?: string; "x-dxos-role"?: string; outputs?: unknown; steps?: WrittenStep[] }[] };
    const flows: Flow[] = [];
    for (const workflow of file?.workflows ?? []) {
      if (workflow.outputs) return null;
      const steps: Step[] = [];
      for (const item of workflow.steps ?? []) {
        const role = item["x-dxos-role"] ?? workflow["x-dxos-role"];
        const parameters = item.parameters ?? [];
        const on = parameters.length ? ID_OF.exec(String(parameters[0]?.value))?.[1] : null;
        if (!role || !item.stepId || !item.operationId || parameters.length > 1 || on === undefined) return null;
        if (parameters.length && parameters[0]?.name !== "id") return null;
        let code: number | null = null;
        let state: string | null = null;
        for (const { condition = "" } of item.successCriteria ?? []) {
          const status = /^\$statusCode == (\d{3})$/.exec(condition.trim());
          const after = /^\$response\.body#\/data\/status == '([^']*)'$/.exec(condition.trim());
          if (status) code = Number(status[1]);
          else if (after) state = after[1] ?? null;
          else return null;
        }
        const payload = item.requestBody?.payload ?? {};
        const create = item.operationId.startsWith("create");
        const update = item.operationId.startsWith("update");
        if (!create && !update && Object.keys(payload).some((key) => key !== "note")) return null;
        steps.push({
          id: item.stepId,
          role,
          operationId: item.operationId,
          values: create || update ? payload : {},
          on: on ?? null,
          code: code ?? (create ? 201 : 200),
          state,
        });
      }
      flows.push({ id: workflow.workflowId ?? "flow", steps });
    }
    return flows;
  } catch {
    return null;
  }
}

// A day gone by, so an action that waits for the start of a booking can be taken on the record.
const SAMPLE_DAY = "2026-01-15";

// A value of the type of a field, or undefined when none can be made up. The record number n keeps
// apart the values of a unique field, as all the flows run on the same records.
function sample(field: FieldFacts, hour: number, units: { name: string }[], n: number): unknown {
  if (field.pattern || field.format) return undefined;
  if (field.type === "text") {
    const text = t("Thử {what}", { what: field.label });
    return field.unique ? `${text} ${n}` : text;
  }
  if (field.type === "number") return Number(field.min ?? 1) + (field.unique ? n - 1 : 0);
  if (field.type === "boolean") return true;
  if (field.type === "date") {
    if (field.min && field.min > SAMPLE_DAY) return field.min;
    return field.max && field.max < SAMPLE_DAY ? field.max : SAMPLE_DAY;
  }
  if (field.type === "datetime") return `${SAMPLE_DAY}T${String(9 + hour).padStart(2, "0")}:00:00+07:00`;
  if (field.type === "choice") return field.options?.[0];
  if (field.type === "unit") return units[0]?.name;
  return undefined;
}

const creatorOf = (entity: EntityFacts, handlers: string[]) =>
  Object.keys(entity.access).find((role) => !handlers.includes(role) && entity.access[role] === "own") ??
  Object.keys(entity.access).find((role) => !handlers.includes(role)) ??
  Object.keys(entity.access)[0];

export interface Generated {
  flows: Flow[];
  // What could not be made up and is left for the person to fill in.
  notes: string[];
}

// The flows a process declares: the way to its end, every other action, and a role that may not act.
export function generateFlows(context: TrialContext, units: { name: string }[]): Generated {
  const flows: Flow[] = [];
  const notes = new Set<string>();
  let records = 0;
  for (const process of context.processes) {
    const entity = context.entities.find((item) => item.name === process.entity);
    const creator = entity && creatorOf(entity, process.handlers);
    const handler = process.handlers[0];
    if (!entity || !creator || !handler) continue;

    // The values a condition of an action asks of the new record.
    const asked = new Map<string, unknown>();
    const meet = (condition: NonNullable<ProcessView["actions"][number]["when"]>): boolean => {
      if (!("field" in condition)) return false;
      const { field, op, value } = condition;
      if (op === "!=") return false;
      // The server works a calculated field out, so a request cannot carry the value the condition asks for.
      const asks = entity.fields.find((item) => item.name === field);
      if (asks && (asks.formula || asks.rollup || asks.copy)) return false;
      const step = op === ">" ? 1 : op === "<" ? -1 : 0;
      if (step && typeof value !== "number") return false;
      asked.set(field, typeof value === "number" ? value + step : value);
      return true;
    };

    // The steps that make the record, after those that make what it points at.
    const made = (needed: string[]): Step[] => {
      const steps: Step[] = [];
      const create = (target: EntityFacts, role: string, depth: number): string => {
        const values: Record<string, unknown> = {};
        // What the role cannot fill is written afterwards by a role that can.
        const later = new Map<string, Record<string, unknown>>();
        let hour = 0;
        const n = ++records;
        for (const field of target.fields) {
          const wanted = depth === 0 && (needed.includes(field.name) || asked.has(field.name));
          // A time is always written: one left to its default of now would not go with the others, which are of the
          // sample day.
          const timed = field.type === "datetime" || (field.type === "date" && field.defaultValue !== null);
          if (!wanted && !field.required && !timed) continue;
          if (field.filledBy?.length && !field.filledBy.includes(role)) {
            const filler = field.filledBy[0] as string;
            const value = depth === 0 && asked.has(field.name) ? asked.get(field.name) : sample(field, 0, units, n);
            if (depth === 0 && wanted && value !== undefined) later.set(filler, { ...later.get(filler), [field.name]: value });
            continue;
          }
          if (depth === 0 && asked.has(field.name)) {
            values[field.name] = asked.get(field.name);
            continue;
          }
          if (field.type === "file" || field.type === "code" || field.formula || field.rollup || field.copy || (field.defaultValue !== null && !wanted && !timed)) continue;
          if (field.type === "reference" && field.to && depth < 2) {
            const pointed = context.entities.find((item) => item.name === field.to);
            const writer = pointed && Object.keys(pointed.access).find((name) => pointed.access[name] === "all");
            if (pointed && writer) {
              values[field.name] = idOf(create(pointed, writer, depth + 1));
              continue;
            }
          }
          const value = sample(field, field.type === "datetime" ? hour++ : 0, units, n);
          if (value === undefined) notes.add(t("Điền giá trị cho trường {field} của {entity}.", { field: field.label, entity: target.label }));
          else values[field.name] = value;
        }
        const id = nextStepId(steps);
        const state = context.processes.find((item) => item.entity === target.name)?.initial ?? null;
        steps.push({ id, role, operationId: `create${pascal(target.name)}`, values, on: null, code: 201, state });
        for (const [filler, written] of later) {
          steps.push({ id: nextStepId(steps), role: filler, operationId: `update${pascal(target.name)}`, values: written, on: id, code: 200, state });
        }
        return id;
      };
      create(entity, creator, 0);
      return steps;
    };

    type Action = ProcessView["actions"][number];
    const actor = (action: Action) => (action.by === "OWNER" ? creator : (action.roles[0] ?? handler));
    const act = (steps: Step[], role: string, action: Action, code = 200) => {
      const record = [...steps].reverse().find((step) => step.operationId === `create${pascal(entity.name)}`);
      steps.push({
        id: nextStepId(steps),
        role,
        operationId: `action${pascal(entity.name)}${pascal(action.name)}`,
        values: {},
        on: record?.id ?? null,
        code,
        state: code === 200 ? action.to : null,
      });
    };

    // A flow that takes these actions in turn, or a note when the record cannot be made to allow one.
    const covered = new Set<string>();
    const flow = (name: string, path: Action[], refused?: Action) => {
      asked.clear();
      const blocked = path.find((action) => action.when && !meet(action.when));
      if (blocked) {
        notes.add(t("Thêm tay luồng cho hành động {action}: nó có điều kiện không tự đáp ứng được.", { action: blocked.label }));
        return;
      }
      const steps = made(path.flatMap((action) => action.require ?? []));
      path.forEach((action) => {
        act(steps, actor(action), action);
        covered.add(action.name);
      });
      if (refused) act(steps, creator, refused, 403);
      flows.push({ id: `${entity.name}-${name}`, steps });
    };

    const main: Action[] = [];
    const seen = new Set<string>();
    let state = process.initial;
    while (!seen.has(state)) {
      seen.add(state);
      const action = process.actions.find((item) => item.from.includes(state) && item.by === "HANDLER" && !seen.has(item.to));
      if (!action) break;
      main.push(action);
      state = action.to;
    }
    flow("main", main);

    // The shortest way to each state, so that every other action is taken once.
    const paths = new Map<string, Action[]>([[process.initial, []]]);
    for (const [from, path] of paths) {
      for (const action of process.actions) {
        if (action.from.includes(from) && !paths.has(action.to)) paths.set(action.to, [...path, action]);
      }
    }
    // Longest first: a way that passes through another action takes it along.
    const ways = process.actions.flatMap((action) => {
      const from = action.from.find((name) => paths.has(name));
      return from === undefined ? [] : [{ action, path: [...(paths.get(from) ?? []), action] }];
    });
    for (const { action, path } of ways.sort((a, b) => b.path.length - a.path.length)) {
      if (!covered.has(action.name)) flow(action.name, path);
    }

    const first = process.actions.find((item) => item.from.includes(process.initial) && item.by === "HANDLER");
    if (first && !process.handlers.includes(creator)) flow("forbidden", [], first);

    // A person outside the reach of the record is refused: a second person of the creator's role when rows follow their
    // creator, a handler of another unit when rows follow the unit.
    const outsider = (name: string, who: (steps: Step[]) => string | undefined, action: Action) => {
      asked.clear();
      const steps = made(action.require ?? []);
      const person = who(steps);
      if (!person) return;
      act(steps, person, action, OUTSIDE);
      flows.push({ id: `${entity.name}-${name}`, steps });
    };
    const ownerAction = process.actions.find((item) => item.from.includes(process.initial) && item.by === "OWNER");
    if (ownerAction && ["own", "assigned"].includes(entity.access[creator] ?? "")) outsider("outsider", () => `${creator}#2`, ownerAction);
    const unitField = entity.fields.find((field) => field.type === "unit");
    const unitHandler = process.handlers.find((role) => entity.access[role] === "unit");
    if (first && unitField && unitHandler && units.length > 1) {
      outsider(
        "other-unit",
        (steps) => {
          const target = [...steps].reverse().find((step) => step.operationId === `create${pascal(entity.name)}`);
          const other = units.find((item) => item.name !== target?.values[unitField.name]);
          return other ? `${unitHandler}@${other.name}` : undefined;
        },
        first,
      );
    }
  }
  return { flows, notes: [...notes] };
}

// A call made by hand in a trial.
export interface Call {
  role: string;
  operationId: string;
  values: Record<string, unknown>;
  // The record the call acted on, null for a create.
  recordId: number | null;
  status: number;
  // What a create made and the state of the record after the call.
  createdId: number | null;
  state: string | null;
}

// The calls of a trial as one flow. A call that failed for another reason than a refusal, or that
// acts on a record the flow did not make, is left out.
export function recordedFlow(calls: Call[], context: TrialContext): Flow {
  const steps: Step[] = [];
  const made = new Map<string, string>();
  for (const call of calls) {
    const { verb, entity } = readOperation(call.operationId, context);
    if (!entity || (verb !== "create" && verb !== "action")) continue;
    if (call.status >= 300 && !REFUSED.includes(call.status)) continue;
    const on = call.recordId === null ? null : (made.get(`${entity.name}#${call.recordId}`) ?? null);
    if (verb === "action" && on === null) continue;
    const values = Object.fromEntries(
      Object.entries(call.values).map(([name, value]) => {
        const to = entity.fields.find((field) => field.name === name && field.type === "reference")?.to;
        const step = to ? made.get(`${to}#${value}`) : undefined;
        return [name, step ? idOf(step) : value];
      }),
    );
    const id = nextStepId(steps);
    steps.push({ id, role: call.role, operationId: call.operationId, values: verb === "create" ? values : {}, on, code: call.status, state: call.state });
    if (call.createdId !== null) made.set(`${entity.name}#${call.createdId}`, id);
  }
  return { id: "recorded", steps };
}
