// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { translateBackend } from "../shell/backendMessages";
import { API_BASE, json, queryString, request } from "../shell/api";
import type { DeadlineRules, ProcessCondition } from "../admin/types";

export interface Change {
  level: string;
  kind: string;
  entity: string;
  field: string | null;
  detail: string | null;
}

export interface Violation {
  entity: string;
  field: string | null;
  rule: string;
  rows: number;
  sample: number[];
}

// An action that now requires fields, and the records waiting for it that lack one of them.
export interface Impact {
  entity: string;
  action: string;
  states: string[];
  fields: string[];
  rows: number;
}

export interface Plan {
  model: string;
  fromVersion: number;
  version: number;
  action: string;
  level: string;
  changes: Change[];
  rejections: string[];
  questions: string[];
  violations: Violation[];
  // Closed records that do not meet a rule of the model; they keep their values and do not stop the change.
  closedRows: Violation[];
  openRecords: Record<string, number>;
  labels: Record<string, string>;
  impacts: Impact[];
  statements: string[];
}

export interface Applied {
  model: string;
  version: number;
  status: string;
  runId: number;
}

// The family is custom when the file declares the process itself, null without a process.
export interface ModelSummary {
  // agents is what AI agents may do with the records, none, read or prepare.
  entities: { name: string; label: string; family: string | null; agents: string }[];
  roles: number;
  units: number;
}

export interface AppliedModel {
  model: string;
  // Null when the model gives none, is left out or has no version yet.
  label?: string | null;
  // What the version declares, when asked for; null when the model is left out or has no version yet.
  summary?: ModelSummary | null;
  version: number;
  hash: string;
  applied_by: string;
  applied_by_name: string | null;
  applied_at: string;
  // An apply of the model runs or stopped before it finished, so its users cannot use it.
  held: boolean;
  // The model can be read but not written until it is reopened.
  retired: boolean;
  // The project the model belongs to; null while it is unclassified.
  project: string | null;
  // The stored version fails the checks of this release, so the model is not running; problems says why.
  leftOut: boolean;
  problems?: string[];
  // What a running model was read without, for a check made stricter after the version was stored.
  warnings: string[];
}

export interface AppliedVersion {
  version: number;
  hash: string;
  applied_by: string;
  applied_by_name: string | null;
  applied_at: string;
}

export interface Template {
  id: string;
  name: string;
  family: string;
  description: string;
  content: string;
  scenario: string | null;
}

export interface FamilyState {
  name: string;
  label: string;
  terminal: boolean;
}

export interface FamilyAction {
  name: string;
  label: string;
  from: string[];
  to: string;
  by: "HANDLER" | "OWNER";
  needsNote: boolean;
  // The roles this action is limited to (empty: the handlers of the process) and the fields it requires.
  roles: string[];
  require: string[];
  when?: ProcessCondition | null;
  // The user field whose person takes the action, and the parties that must all agree to it.
  byField?: string | null;
  approvals?: string[];
}

export interface FamilyParam {
  name: string;
  required: boolean;
  description: string;
}

export interface Family {
  name: string;
  initial: string;
  states: FamilyState[];
  actions: FamilyAction[];
  params: FamilyParam[];
}

export interface Completion {
  operation: string;
  user: string | null;
  group: string | null;
  groupField: string | null;
}

// A notice to other roles while an overdue record stays unhandled; everySeconds is null for one notice.
export interface EscalationLevel {
  afterSeconds: number;
  to: string[];
  // What people read for each role of to.
  toLabels?: string[];
  everySeconds: number | null;
  times: number;
}

export interface DiagramState extends FamilyState {
  completions: Completion[];
}

// The process of one entity as its model file declares it: the states and actions of its family and
// what the file adds to them.
export interface ProcessView {
  entity: string;
  label: string;
  family: string;
  initial: string;
  handlers: string[];
  allowSelfDecision: boolean;
  editableIn?: string[];
  deadlineSeconds: number | null;
  deadlineRules?: DeadlineRules | null;
  escalations: EscalationLevel[];
  autoCloseSeconds: number | null;
  autoCloseAction: string | null;
  booking: { resource: string; starts: string; ends: string; capacity: number } | null;
  states: DiagramState[];
  actions: FamilyAction[];
  // The states where the deadline runs.
  awaiting: string[];
}

export interface DiagramProblem {
  line: number;
  column: number;
  message: string;
}

export interface DiagramResult {
  valid: boolean;
  errors: DiagramProblem[];
  processes: ProcessView[];
  // The file with its template merged in, whose lines the errors name; left out when nothing was merged.
  merged?: string;
}

export interface Run {
  id: number;
  status: string;
  actor: string;
  started_at: string;
  finished_at: string | null;
  // A JSON list of the steps: seq, kind, target, status, error.
  steps: string;
}

export interface OutboxMessage {
  id: number;
  topic: string;
  model: string;
  entity: string;
  record_id: number | null;
  attempts: number;
  last_error: string | null;
  created_at: string;
  stopped: boolean;
  next_attempt_at: string | null;
  delivered_at: string | null;
  payload: string;
}

export type OutboxStatus = "failed" | "stopped" | "pending" | "delivered";

export interface OutboxPage {
  counts: Record<OutboxStatus, number>;
  page: { items: OutboxMessage[]; page: number; size: number; totalElements: number; totalPages: number };
}

export interface DataPoint {
  kind: string;
  name: string;
  detail: string | null;
  // The project of an application; null for an application without one and for other kinds.
  project: string | null;
}

export interface DataCatalog {
  model: string;
  project: string | null;
  origins: DataPoint[];
  destinations: DataPoint[];
  links: { from: string; via: string; to: string; kind: string }[];
  entities: {
    name: string;
    label: string;
    rows: number;
    hasProcess: boolean;
    family: string | null;
    handlers: string[];
    access: Record<string, string>;
    fields: { name: string; label: string; type: string; required: boolean; unique: boolean; multiple: boolean; reference: string | null }[];
  }[];
}

export interface LineageEdge {
  kind: string;
  name: string;
  detail: string | null;
}

export interface FieldLineage {
  entity: string;
  field: string;
  label: string;
  type: string;
  origins: LineageEdge[];
  uses: LineageEdge[];
  destinations: LineageEdge[];
}

export interface DataLineage {
  model: string;
  version: number;
  fields: FieldLineage[];
}

export interface DataQuality {
  model: string;
  entity: string;
  measuredAt: string;
  sampleSize: number;
  metrics: {
    completeness?: { fields: { field: string; required: boolean; filled: number; missing: number; rate: number | null }[] };
    requiredWhen?: { fields: { field: string; when: string; applicable: number; missing: number }[] };
    constraints?: { fields: { field: string; rules: string[]; violating: number }[] };
    freshness?: { staleDays: number; oldest: string | null; newest: string | null; stale: number };
  };
}

const yaml = (method: string, text: string): RequestInit => ({
  method,
  headers: { "Content-Type": "application/yaml" },
  body: text,
});

const query = (params: Record<string, string | number | undefined>) => {
  const entries = Object.entries(params).filter(([, value]) => value !== undefined);
  return entries.length ? `?${new URLSearchParams(entries.map(([k, v]) => [k, String(v)])).toString()}` : "";
};

export const listApplied = (summary = false) => request<AppliedModel[]>(summary ? "/models?summary=true" : "/models");
export const getSchema = () => request<Record<string, unknown>>("/models/schema");
export const getDataCatalog = (model: string) => request<DataCatalog>(`/models/${model}/data-catalog`);
export const getDataLineage = (model: string) => request<DataLineage>(`/models/${model}/data-lineage`);
export const getDataQuality = (model: string, entity: string, staleDays: number) =>
  request<DataQuality>(`/data/${model}/${entity}/quality${query({ staleDays })}`);
export const listFamilies =() => request<Family[]>("/models/families");
export const listTemplates = () => request<Template[]>("/models/templates");
export const listVersions = (model: string) =>
  request<AppliedVersion[]>(`/models/${model}/versions`);
export const getVersion = (model: string, version: number) =>
  request<{ version: number; content: string; scenario: string | null }>(`/models/${model}/versions/${version}`);
export const listRuns = (model: string) => request<Run[]>(`/models/${model}/runs`);

// The texts of a plan are the backend's own; they are read in the language of the interface.
const readable = (plan: Plan): Plan => ({
  ...plan,
  rejections: plan.rejections.map((text) => translateBackend(text)),
  questions: plan.questions.map((text) => translateBackend(text)),
  changes: plan.changes.map((change) => ({ ...change, detail: change.detail ? translateBackend(change.detail) : change.detail })),
});

// What the process diagrams of a model file show; a file with problems answers valid false.
export const previewDiagram = (text: string) => request<DiagramResult>("/models/diagram?merged=true", yaml("POST", text));

export const planModel = async (text: string) => readable(await request<Plan>("/models/plan", yaml("POST", text)));
export const applyModel = (text: string, base?: number, accept?: string) =>
  request<Applied>(`/models/apply${query({ base, accept })}`, yaml("POST", text));

export const resumeModel = (model: string) => request<Applied>(`/models/${model}/resume`, { method: "POST" });
export const abandonModel = (model: string) => request<Applied>(`/models/${model}/abandon`, { method: "POST" });

// What removing a model would take away; rejections lists what stands in the way.
export interface RemovalPlan {
  model: string;
  version: number;
  retired: boolean;
  records: Record<string, number>;
  openRecords: Record<string, number>;
  files: number;
  clients: string[];
  holders: number;
  drafts: number;
  rejections: string[];
  // The label of each entity of the model, by name.
  labels: Record<string, string>;
}

export const retireModel = (model: string) => request<Applied>(`/models/${model}/retire`, { method: "POST" });
export const reopenModel = (model: string) => request<Applied>(`/models/${model}/reopen`, { method: "POST" });
export const planRemove = async (model: string): Promise<RemovalPlan> => {
  const plan = await request<RemovalPlan>(`/models/${model}/remove/plan`, { method: "POST" });
  return { ...plan, rejections: plan.rejections.map((text) => translateBackend(text)) };
};
export const removeModel = (model: string) =>
  request<Applied>(`/models/${model}/remove${query({ confirm: model })}`, { method: "POST" });

export const planRollback = async (model: string) =>
  readable(await request<Plan>(`/models/${model}/rollback/plan`, { method: "POST" }));
export const rollbackModel = (model: string, base: number, accept?: string) =>
  request<Applied>(`/models/${model}/rollback${query({ base, accept })}`, { method: "POST" });

export const listOutbox = async (status: OutboxStatus, page: number, size: number) => {
  const loaded = await request<OutboxPage>(`/outbox${query({ status, page, size })}`);
  loaded.page.items = loaded.page.items.map((item) => ({
    ...item,
    last_error: item.last_error ? translateBackend(item.last_error) : item.last_error,
  }));
  return loaded;
};
export const retryOutbox = (id: number) => request<null>(`/outbox/${id}/retry`, { method: "POST" });

export interface UserView {
  id: string;
  username: string;
  name: string;
  email: string;
  enabled: boolean;
}

export interface UserPage {
  items: UserView[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface UserDetail {
  user: UserView;
  // The roles the user holds, by model.
  roles: Record<string, string[]>;
  units: string[];
}

export interface UserOptions {
  // unitScoped: the role reaches only the rows of the units the person belongs to; units: the units the model declares.
  models: { model: string; label?: string | null; roles: { name: string; description: string; unitScoped: boolean }[]; units: string[] }[];
  units: { name: string; label: string }[];
}

export const listUsers = (search: string, page: number, size: number) =>
  request<UserPage>(`/users${queryString({ search, page, size })}`);
export const getUser = (id: string) => request<UserDetail>(`/users/${id}`);
export const getUserOptions = () => request<UserOptions>("/users/options");
export const grantRole = (id: string, model: string, role: string) =>
  request<null>(`/users/${id}/roles/${model}/${role}`, { method: "PUT" });
export const revokeRole = (id: string, model: string, role: string) =>
  request<null>(`/users/${id}/roles/${model}/${role}`, { method: "DELETE" });
export const addUnit = (id: string, unit: string) => request<null>(`/users/${id}/units/${unit}`, { method: "PUT" });
export const removeUnit = (id: string, unit: string) =>
  request<null>(`/users/${id}/units/${unit}`, { method: "DELETE" });
export const createUser = (username: string, fullName: string, email: string) =>
  request<{ id: string; username: string; temporaryPassword: string }>("/users", json("POST", { username, fullName, email }));
export const setUserEnabled = (id: string, enabled: boolean) =>
  request<null>(`/users/${id}/enabled`, json("PUT", { enabled }));
export const resetUserPassword = (id: string) =>
  request<{ temporaryPassword: string }>(`/users/${id}/password`, { method: "POST" });

// One audit record about an account: who changed what, and when.
export interface UserHistoryItem {
  id: number;
  occurredAt: string;
  actorName: string | null;
  action: string;
  metadata: Record<string, unknown> | null;
}

export interface UserHistoryPage {
  items: UserHistoryItem[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export const listUserHistory = (id: string, page: number, size: number) =>
  request<UserHistoryPage>(`/audit-logs${queryString({ targetType: "USER", targetId: id, page, size })}`);

export interface AppClient {
  name: string;
  clientId: string;
  model: string;
  role: string;
  enabled: boolean;
  project: string | null;
}

// The answer to registering an application or giving it a new secret; the secret is shown only now.
export interface AppSecret {
  name: string;
  clientId: string;
  model?: string;
  role?: string;
  project?: string | null;
  secret: string;
}

export const listApps = () => request<AppClient[]>("/clients");
export const registerApp = (name: string, model: string, role: string, project: string | null) =>
  request<AppSecret>("/clients", json("POST", { name, model, role, project }));
export const renewAppSecret = (name: string) => request<AppSecret>(`/clients/${name}/secret`, { method: "POST" });
export const changeAppRole = (name: string, role: string) => request<AppClient>(`/clients/${name}`, json("PUT", { role }));
export const removeApp =(name: string) => request<null>(`/clients/${name}`, { method: "DELETE" });

// A named group of the models and applications that one integration uses. It grants no access.
export interface Project {
  name: string;
  label: string;
  description: string | null;
  models: string[];
  clients: { name: string; model: string; role: string }[];
  memberCount: number;
}

// What the signed-in user administers: all of it for the platform administrator, else the projects
// where the account is a member, with its level.
export interface ProjectScope {
  global: boolean;
  projects: { name: string; label: string; level: "MEMBER" | "ADMIN" }[];
}

export interface ProjectMember {
  userId: string;
  username: string;
  name: string;
  level: "MEMBER" | "ADMIN";
}

export const listProjects = () => request<Project[]>("/projects");
export const createProject = (name: string, label: string, description: string) =>
  request<Project>("/projects", json("POST", { name, label, description }));
export const updateProject = (name: string, label: string, description: string) =>
  request<Project>(`/projects/${name}`, json("PUT", { label, description }));
export const deleteProject = (name: string) => request<null>(`/projects/${name}`, { method: "DELETE" });
export const setModelProject = (model: string, project: string | null) =>
  request<{ model: string; project: string | null }>(`/models/${model}/project`, json("PUT", { project }));
export const setAppProject = (name: string, project: string | null) =>
  request<AppClient>(`/clients/${name}/project`, json("PUT", { project }));

export const getProjectScope = () => request<ProjectScope>("/projects/mine");
export const listProjectMembers = (project: string) => request<ProjectMember[]>(`/projects/${project}/members`);
export const setProjectMember = (project: string, userId: string, level: "MEMBER" | "ADMIN") =>
  request<ProjectMember>(`/projects/${project}/members/${userId}`, json("PUT", { level }));
export const removeProjectMember = (project: string, userId: string) =>
  request<null>(`/projects/${project}/members/${userId}`, { method: "DELETE" });

export type DraftStatus = "open" | "applied" | "discarded";

// A model file saved to be looked at before it is applied. content is left out of lists.
export interface Draft {
  id: number;
  model: string;
  status: DraftStatus;
  baseVersion: number;
  // The version the model runs, 0 when it does not.
  currentVersion: number;
  // An open draft written on another version than the one that runs.
  stale: boolean;
  revision: number;
  source: "console" | "agent";
  request: string | null;
  createdByName: string | null;
  createdAt: string;
  updatedByName: string | null;
  updatedAt: string;
  closedByName: string | null;
  closedAt: string | null;
  appliedVersion: number | null;
  content: string | null;
  // The Arazzo file that tests the model, null when there is none.
  scenario: string | null;
}

export interface DraftPage {
  items: Draft[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface FieldFacts {
  name: string;
  label: string;
  type: string;
  required: boolean;
  requiredWhen: string | null;
  unique: boolean;
  multiple: boolean;
  options: string[] | null;
  to: string | null;
  // The name the field takes its values over from.
  renamedFrom: string | null;
  defaultValue: string | null;
  min: string | null;
  max: string | null;
  pattern: string | null;
  format: string | null;
  // The condition the record must meet for the field to hold a value.
  validWhen: string | null;
  // The text that works out a calculated field.
  formula: string | null;
  // What a field adds up or counts from the records that belong to this one, and where a field copies from.
  rollup: string | null;
  copy: string | null;
  // The roles that fill the field; empty when every role that writes the entity does.
  filledBy?: string[];
  // The unit field takes only the units of the person who writes it.
  fromMyUnits?: boolean;
}

export interface EntityFacts {
  name: string;
  label: string;
  fields: FieldFacts[];
  // The scope of every role that reaches the entity.
  access: Record<string, string>;
  ownerVia: string | null;
  // Records are still added after the record it belongs to is closed.
  addsAfterClose: boolean;
  // The working calendar of the deadline, null for round the clock.
  calendar: string | null;
  workingDays: boolean;
  // What the agents of the people who reach it may do, none, read or prepare.
  agents: string;
}

export interface ModelFacts {
  label?: string | null;
  roles: { name: string; description: string | null; staff: boolean }[];
  units: { name: string; label: string }[];
  entities: EntityFacts[];
}

// Something the running version declares and the draft no longer does.
export interface Removal {
  kind: string;
  entity: string | null;
  name: string;
  label: string | null;
  losesData: boolean;
}

// The warnings a language model gave on a draft; current is false once what it read has changed.
export interface AiReview {
  findings: { kind: "removed" | "access" | "process" | "request" | "other"; entity: string | null; message: string }[];
  reviewer: string;
  requestedByName: string | null;
  reviewedAt: string;
  current: boolean;
}

export interface DraftReview {
  draft: Draft;
  // The file with its template merged in.
  content: string;
  facts: ModelFacts | null;
  processes: ProcessView[];
  plan: Plan | null;
  // The version compared with: the running one for an open draft, the one a closed draft was written on.
  previous: { version: number; content: string; facts: ModelFacts; processes: ProcessView[] } | null;
  removed: Removal[];
  problems: string[];
  aiReview: AiReview | null;
}

// Sent on the window when a draft is saved, applied or discarded here.
export const DRAFTS_CHANGED = "dxos:drafts-changed";

export const listDrafts = (status: DraftStatus | undefined, page: number, size: number, search?: string) =>
  request<DraftPage>(`/model-drafts${query({ status, search: search || undefined, page, size })}`);
export const reviewDraft = async (id: number) => {
  const review = await request<DraftReview>(`/model-drafts/${id}/review`);
  return {
    ...review,
    plan: review.plan ? readable(review.plan) : null,
    problems: review.problems.map((text) => translateBackend(text)),
  };
};
// base is the version of the model the file was written on; left out, the one that runs now.
// A scenario that no longer fits the file is left out, so the draft is still saved.
export async function createDraft(content: string, base?: number, scenario?: string): Promise<Draft> {
  const create = (kept?: string) => request<Draft>("/model-drafts", json("POST", { content, source: "console", base, scenario: kept }));
  if (!scenario) return create();
  try {
    return await create(scenario);
  } catch {
    return create();
  }
}
export const saveModelScenario = (model: string, scenario: string) =>
  request<void>(`/models/${model}/scenario`, yaml("PUT", scenario));
// base left out keeps the version the draft was written on.
export const saveDraft = (id: number, content: string, revision: number, base?: number, scenario?: string) =>
  request<Draft>(`/model-drafts/${id}`, json("PUT", { content, revision, base, scenario }));
export const discardDraft = (id: number) => request<Draft>(`/model-drafts/${id}`, { method: "DELETE" });
export const applyDraft = (id: number, revision: number, accept?: string) =>
  request<Applied>(`/model-drafts/${id}/apply${query({ revision, accept })}`, { method: "POST" });

// A session an agent keeps to work for a person. sharesBrowser: ending it also signs out the
// browser that connected the agent; current: that browser is this one.
export interface AgentSession {
  id: string;
  userId: string;
  username: string;
  connectedAt: string;
  lastUsedAt: string;
  sharesBrowser: boolean;
  current: boolean;
}

// What an agent needs to connect, as the agent service tells it; null while it cannot take agents.
export interface AgentConnection {
  url: string;
  clientId: string;
  callbackPort: number;
}

export async function getAgentConnection(): Promise<AgentConnection | null> {
  try {
    const response = await fetch(`${API_BASE}/authoring-api/v1/features`, { signal: AbortSignal.timeout(5000) });
    if (!response.ok) return null;
    const features = (await response.json()) as { ready?: boolean; agent?: AgentConnection };
    return features.ready && features.agent ? features.agent : null;
  } catch {
    return null;
  }
}

// Those of the caller, or with all, for an administrator, those of everyone.
export const listAgentSessions = (all: boolean) => request<{ items: AgentSession[]; more: boolean }>(`/agent-sessions?all=${all}`);

export const endAgentSession = (session: AgentSession) =>
  request<void>(`/agent-sessions/${encodeURIComponent(session.id)}?user=${encodeURIComponent(session.userId)}`, { method: "DELETE" });

export const disconnectAgents = (userId: string) => request<void>(`/agent-sessions?user=${encodeURIComponent(userId)}`, { method: "DELETE" });

// A trial run of a draft: the draft built under a temporary name, thrown away when it ends.
export interface Trial {
  id: string;
  model: string;
  expiresAt: string;
  roles: string[];
  // The operationId of each entity.
  operations: Record<string, string[]>;
}

export interface TrialCall {
  status: number;
  success: boolean;
  message: string | null;
  reason: string | null;
  data: unknown;
}

export interface ScenarioStep {
  id: string;
  operationId: string;
  role: string;
  status: number;
  ok: boolean;
  problem: string | null;
  // The comparison of a criterion that did not hold, null for any other failure.
  mismatch: { expression: string; operator: string; expected: unknown; actual: unknown } | null;
}

export interface ScenarioReport {
  ok: boolean;
  workflows: { id: string; ok: boolean; steps: ScenarioStep[] }[];
}

// revision is the revision on the screen, so what runs is what is looked at.
export const startTrial = (draftId: number, revision: number) => request<Trial>(`/model-drafts/${draftId}/trials${query({ revision })}`, { method: "POST" });
export const closeTrial = (id: string) => request<null>(`/model-trials/${id}`, { method: "DELETE" });
export const callTrial = (id: string, role: string, operationId: string, parameters: Record<string, string>, body: unknown) =>
  request<TrialCall>(`/model-trials/${id}/calls`, json("POST", { role, operationId, parameters, body }));
export const runDraftScenario = (draftId: number, revision: number) =>
  request<ScenarioReport>(`/model-drafts/${draftId}/scenario/run${query({ revision })}`, { method: "POST" });
