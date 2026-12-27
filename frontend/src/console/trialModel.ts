// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { parse } from "yaml";
import { t } from "../shell/t";
import type { EntityFacts, FieldFacts, ProcessView, ScenarioReport, ScenarioStep } from "./api";

// What the model declares, to name a call in words.
export interface TrialContext {
  entities: EntityFacts[];
  processes: ProcessView[];
}

// An operation that names one record needs its id; a list or a create does not.
export const needsId = (operation: string) => /^(get|update|delete|assign|handlers|events|action)/.test(operation);

// An operation that sends a JSON body.
export const needsBody = (operation: string) => /^(create|update|assign|action)/.test(operation);

// The body of a call as typed; an empty text is an empty object, anything else must be JSON.
export function parseBody(text: string): unknown {
  return JSON.parse(text.trim() === "" ? "{}" : text);
}

// The same words as the operation ids of the generated API.
export const pascal = (name: string) =>
  name
    .split(/[^A-Za-z0-9]+/)
    .map((part) => part.charAt(0).toUpperCase() + part.slice(1))
    .join("");

export interface Operation {
  verb: "create" | "update" | "get" | "list" | "delete" | "action" | "other";
  entity: EntityFacts | null;
  action: ProcessView["actions"][number] | null;
}

export function readOperation(operationId: string, context: TrialContext): Operation {
  for (const entity of context.entities) {
    const type = pascal(entity.name);
    for (const verb of ["create", "update", "get", "list", "delete"] as const) {
      if (operationId === verb + type) return { verb, entity, action: null };
    }
    const actions = context.processes.find((process) => process.entity === entity.name)?.actions ?? [];
    const action = actions.find((item) => operationId === `action${type}${pascal(item.name)}`);
    if (action) return { verb: "action", entity, action };
  }
  return { verb: "other", entity: null, action: null };
}

export function callTitle(operationId: string, role: string, context: TrialContext): string {
  const { verb, entity, action } = readOperation(operationId, context);
  if (verb === "create" && entity) return t("{role} tạo {entity}", { role, entity: entity.label });
  if (verb === "action" && action) return t("{role} bấm {action}", { role, action: action.label });
  if (verb === "update" && entity) return t("{role} sửa {entity}", { role, entity: entity.label });
  if (verb === "get" && entity) return t("{role} xem {entity}", { role, entity: entity.label });
  return t("{role} gọi {operation}", { role, operation: operationId });
}

export function statusLabel(value: unknown, entity: string | undefined, context: TrialContext): string {
  const states = context.processes.find((process) => process.entity === entity)?.states ?? [];
  return states.find((state) => state.name === value)?.label ?? String(value ?? "—");
}

// A failed step of a scenario as a sentence a person reads; step counts from 1.
export function stepSentence(step: ScenarioStep, number: number, context: TrialContext): string {
  const title = t("Bước {number}, {call}", { number, call: callTitle(step.operationId, step.role, context) });
  const { entity } = readOperation(step.operationId, context);
  const mismatch = step.mismatch;
  if (mismatch?.operator === "==" && mismatch.expression.endsWith("/data/status") && step.status < 300) {
    return t("{title}: mong đợi trạng thái {expected}, thực tế là {actual}.", {
      title,
      expected: statusLabel(mismatch.expected, entity?.name, context),
      actual: statusLabel(mismatch.actual, entity?.name, context),
    });
  }
  if (step.status === 403) return t("{title}: vai này không được phép.", { title });
  if (step.status === 503) return t("{title}: chưa hỏi được dịch vụ kiểm tra.", { title });
  if (step.status >= 300) return t("{title}: bị từ chối (mã {status}).", { title, status: step.status });
  if (mismatch) {
    return t("{title}: mong đợi {expected}, thực tế là {actual}.", {
      title,
      expected: String(mismatch.expected),
      actual: String(mismatch.actual),
    });
  }
  return t("{title}: không chạy được.", { title });
}

// The failed steps of a report, each as a sentence.
export function failedSteps(report: ScenarioReport, context: TrialContext): string[] {
  return report.workflows.flatMap((workflow) =>
    workflow.steps.flatMap((step, index) => (step.ok ? [] : [stepSentence(step, index + 1, context)])),
  );
}

export interface Suggestion {
  role: string;
  operationId: string;
  // The values of a create that the scenario gives as they are.
  values: Record<string, unknown>;
}

interface ArazzoStep {
  operationId?: string;
  "x-dxos-role"?: string;
  requestBody?: { payload?: unknown };
}

// The calls to try: those of the first workflow of the scenario, else the way through the process.
export function suggestedSteps(scenario: string, context: TrialContext): Suggestion[] {
  const written = scenarioSteps(scenario);
  return written.length ? written : processSteps(context);
}

function scenarioSteps(scenario: string): Suggestion[] {
  try {
    const workflow = (parse(scenario) as { workflows?: { "x-dxos-role"?: string; steps?: ArazzoStep[] }[] } | null)?.workflows?.[0];
    return (workflow?.steps ?? []).flatMap((step) => {
      const role = step["x-dxos-role"] ?? workflow?.["x-dxos-role"];
      if (!role || !step.operationId) return [];
      const payload = step.requestBody?.payload;
      const literal = Object.entries(typeof payload === "object" && payload ? payload : {}).filter(
        ([, value]) => !String(value).includes("$"),
      );
      return [{ role, operationId: step.operationId, values: Object.fromEntries(literal) }];
    });
  } catch {
    return [];
  }
}

// One record from its creation to an end: the first action of each state, taken by the handler.
function processSteps({ entities, processes }: TrialContext): Suggestion[] {
  const process = processes[0];
  const entity = entities.find((item) => item.name === process?.entity);
  if (!process || !entity) return [];
  const creator = Object.keys(entity.access).find((role) => !process.handlers.includes(role)) ?? process.handlers[0];
  if (!creator) return [];
  const type = pascal(entity.name);
  const steps: Suggestion[] = [{ role: creator, operationId: `create${type}`, values: {} }];
  const seen = new Set<string>();
  let state = process.initial;
  while (!seen.has(state)) {
    seen.add(state);
    const action = process.actions.find((item) => item.from.includes(state) && item.by === "HANDLER");
    const role = action?.roles[0] ?? process.handlers[0];
    if (!action || !role) break;
    steps.push({ role, operationId: `action${type}${pascal(action.name)}`, values: {} });
    state = action.to;
  }
  return steps;
}

// The fields a person types when creating a record; the system fills the rest.
export const inputFields = (entity: EntityFacts) => entity.fields.filter((field) => field.type !== "file" && field.type !== "code" && !field.formula && !field.rollup && !field.copy);

// The body of a create from what was typed: a blank is left out.
export function payloadOf(fields: FieldFacts[], values: Record<string, unknown>): Record<string, unknown> {
  const body: Record<string, unknown> = {};
  for (const field of fields) {
    const value = values[field.name];
    if (value === undefined || value === "" || (Array.isArray(value) && value.length === 0)) continue;
    if (field.type === "number" || field.type === "reference") body[field.name] = Number(value);
    else if (field.type === "datetime") body[field.name] = new Date(String(value)).toISOString();
    else body[field.name] = value;
  }
  return body;
}

// The people a trial plays, as the server names them: each role, a second person of a role whose rows
// follow their creator or assignee or that handle what they create (ROLE#2), and a person per unit of a role whose rows follow the unit (ROLE@UNIT).
export function peopleOf(context: TrialContext, roles: string[], units: string[]): string[] {
  const entities = context.entities;
  return roles.flatMap((role) => {
    const scopes = entities.map((entity) => entity.access[role]);
    // A handler who may also create the records cannot decide on their own, so another person of the role is needed.
    const decidesOwn = context.processes.some((process) => {
      const scope = entities.find((entity) => entity.name === process.entity)?.access[role];
      return !process.allowSelfDecision && process.handlers.includes(role) && scope !== undefined && scope !== "read";
    });
    return [
      role,
      ...(decidesOwn || scopes.some((scope) => scope === "own" || scope === "assigned") ? [`${role}#2`] : []),
      ...(scopes.includes("unit") && units.length > 1 ? units.map((unit) => `${role}@${unit}`) : []),
    ];
  });
}
