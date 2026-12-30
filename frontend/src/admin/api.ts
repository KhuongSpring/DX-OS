// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { json, queryString, request, requestFile } from "../shell/api";
import type { AttachmentItem, Designation, EntityMeta, InboxItem, ModelMeta, Page, Person, Preparation, PrintableDocument, RecordEvent, Waiting } from "./types";

export const listModels = () => request<ModelMeta[]>("/meta/models");
// Sent after the console changes what runs, so the menu and the screens read the models again.
export const MODELS_CHANGED = "dxos:models-changed";
export const modelsChanged = () => window.dispatchEvent(new Event(MODELS_CHANGED));
// Every applied model, whether or not the caller holds a role of it; for administrators.
export const countAppliedModels = () => request<unknown[]>("/models").then((models) => models.length);

export const getEntityMeta = (model: string, entity: string) =>
  request<EntityMeta>(`/meta/models/${model}/entities/${entity}`);

export const listInbox = (page: number, size: number) => request<Page<InboxItem> & { overdue: number }>(`/inbox?page=${page}&size=${size}`);
export const listMine = (page: number, size: number) => request<Page<InboxItem>>(`/inbox/mine?page=${page}&size=${size}`);

export interface EntityStats {
  total: number;
  byStatus: { status: string; count: number }[];
  overdue: number;
  // Records that reached a final state without ever going overdue, and those that did; only for an entity with a deadline.
  closedOnTime?: number | null;
  closedLate?: number | null;
  byUnit?: { unit: string | null; count: number }[] | null;
  avgDecisionSeconds?: number | null;
  avgOpenAgeSeconds?: number | null;
  oldestOpenAgeSeconds?: number | null;
  timeInStatus?: { status: string; visits: number; avgSeconds: number; maxSeconds: number }[] | null;
  computedAt: string;
}

export interface ReportGroup {
  // A number when the groups are records of another entity.
  key: string | number | boolean | null;
  // The display name when the groups are people or records; null for an id no account holds, or a record that
  // cannot be read or has no name.
  name?: string | null;
  [figure: string]: string | number | boolean | null | undefined;
}

export interface EntityReport {
  groupBy: string | null;
  metrics: string[];
  groups: ReportGroup[];
  totals: Record<string, number | null>;
  truncated: boolean;
  computedAt: string;
}

// The most groups the API gives at once.
const REPORT_GROUPS = "200";

export const getReport = (model: string, entity: string, groupBy: string, metrics: string[], filters: Record<string, string> = {}) =>
  request<EntityReport>(`/data/${model}/${entity}/report${queryString({ groupBy, metrics: metrics.join(","), limit: REPORT_GROUPS, ...filters })}`);

export const getStats = (model: string, entity: string) => request<EntityStats>(`/data/${model}/${entity}/stats`);

const recordPath = (model: string, entity: string, id: number | string) => `/data/${model}/${entity}/${id}`;

// The versions a decision rests on: the record as the screen read it and the model it was read under.
// The API answers 409 when either has changed since, so nobody decides on content they have not seen.
export interface Seen {
  version?: unknown;
  modelVersion?: number | null;
}

const seenBody = ({ version, modelVersion }: Seen) => ({
  ...(typeof version === "number" ? { version } : {}),
  ...(typeof modelVersion === "number" ? { modelVersion } : {}),
});

// The write of a person that comes from what their agent prepared names it, so it is used once and the history says so.
export const fromPreparation = (init: RequestInit, preparation: number | undefined): RequestInit =>
  preparation === undefined ? init : { ...init, headers: { ...(init.headers as Record<string, string> | undefined), "Dxos-Preparation": String(preparation) } };

export interface PreparationTarget {
  model: string;
  entity: string;
  recordId: number;
}
// Sent once a preparation was submitted or discarded, or turned out to be, so what shows it is read again.
export const PREPARATION_SETTLED = "dxos:preparation-settled";
export const preparationSettled = () => window.dispatchEvent(new Event(PREPARATION_SETTLED));
export const listPreparations = (target?: PreparationTarget) => request<Preparation[]>(`/preparations${queryString({ ...target })}`);
export const getPreparation = (id: string) => request<Preparation>(`/preparations/${encodeURIComponent(id)}`);
export const discardPreparation = (id: number) => request<null>(`/preparations/${id}`, { method: "DELETE" });

export const takeAction = (model: string, entity: string, id: number | string, action: string, note: string | undefined, seen: Seen, preparation?: number) =>
  request<Record<string, unknown>>(`${recordPath(model, entity, id)}/actions/${action}`, fromPreparation(json("POST", { note, ...seenBody(seen) }), preparation));

export const assignRecord = (model: string, entity: string, id: number | string, assignee: string | null, seen: Seen) =>
  request<Record<string, unknown>>(`${recordPath(model, entity, id)}/assign`, json("POST", { assignee, ...seenBody(seen) }));

export const listHandlers = (model: string, entity: string, id: number | string) =>
  request<Person[]>(`${recordPath(model, entity, id)}/handlers`);

export const listFiles = (model: string, entity: string, id: number | string) =>
  request<AttachmentItem[]>(`${recordPath(model, entity, id)}/files`);

// The most characters a text field takes (the backend refuses a longer value).
export const MAX_TEXT_LENGTH = 10000;

// The largest file the backend takes (spring.servlet.multipart.max-file-size); a larger one is refused before it is sent.
export const MAX_UPLOAD_BYTES = 10 * 1024 * 1024;

export const uploadFile = (model: string, entity: string, id: number | string, field: string, file: File) => {
  const form = new FormData();
  form.append("file", file);
  return request<AttachmentItem>(`${recordPath(model, entity, id)}/files?field=${encodeURIComponent(field)}`, {
    method: "POST",
    body: form,
  });
};

export const listDocuments = (model: string, entity: string, id: number | string) =>
  request<PrintableDocument[]>(`${recordPath(model, entity, id)}/documents`);

export const printDocument = (model: string, entity: string, id: number | string, name: string) =>
  requestFile(`${recordPath(model, entity, id)}/documents/${encodeURIComponent(name)}`);

export const fileLink = (model: string, entity: string, id: number | string, fileId: number) =>
  request<{ name: string; url: string }>(`${recordPath(model, entity, id)}/files/${fileId}/link`);

export const removeFile = (model: string, entity: string, id: number | string, fileId: number) =>
  request<null>(`${recordPath(model, entity, id)}/files/${fileId}`, { method: "DELETE" });

export const listEvents = (model: string, entity: string, id: number | string) =>
  request<RecordEvent[]>(`${recordPath(model, entity, id)}/events`);

export const listApprovals = (model: string, entity: string, id: number | string) =>
  request<Waiting[]>(`${recordPath(model, entity, id)}/approvals`);

export const listDesignation = (model: string, entity: string, id: number | string) =>
  request<Designation[]>(`${recordPath(model, entity, id)}/designation`);

export const searchPeople = (text: string, model?: string) =>
  request<Person[]>(`/people?q=${encodeURIComponent(text)}${model ? `&model=${encodeURIComponent(model)}` : ""}`);

export const peopleByIds = (ids: string[]) => request<Person[]>(`/people?ids=${ids.map(encodeURIComponent).join(",")}`);
