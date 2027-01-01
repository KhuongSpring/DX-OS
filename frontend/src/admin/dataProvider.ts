// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { HttpError, type DataProvider } from "react-admin";
import { ApiError, json, queryString, request } from "../shell/api";
import { fromPreparation, preparationSettled } from "./api";
import { isCalculated, splitResource, type EntityMeta, type Page } from "./types";

type Row = Record<string, unknown>;

// The most records the server returns in one page.
const MAX_PAGE = 200;

const SYSTEM_FIELDS = [
  "id",
  "created_by",
  "created_at",
  "updated_at",
  "version",
  "status",
  "assignee",
  "decided_by",
  "decided_at",
  "handle_by",
  "overdue",
];

function path(resource: string) {
  const { model, entity } = splitResource(resource);
  return `/data/${model}/${entity}`;
}

// A date typed without an offset becomes an instant in the browser's time zone.
function toApiValue(meta: EntityMeta | undefined, name: string, value: unknown) {
  const type = meta?.fields.find((field) => field.name === name)?.type;
  if (type === "datetime" && typeof value === "string" && value !== "") {
    return new Date(value).toISOString();
  }
  return value === "" ? null : value;
}

// The values to write: only the fields the model declares for the entity, so a key the API adds to a
// record, such as webUrl, is never sent back. Without the description of the entity nothing says which
// keys are fields, so the system columns and webUrl are the only ones left out.
export function body(meta: EntityMeta | undefined, data: Row) {
  const payload: Row = {};
  Object.entries(data).forEach(([name, value]) => {
    const field = meta?.fields.find((field) => field.name === name);
    const declared = meta ? field !== undefined : !SYSTEM_FIELDS.includes(name) && name !== "webUrl";
    if (declared && field?.writable !== false && field?.type !== "file" && field?.type !== "code" && !isCalculated(field)) {
      payload[name] = toApiValue(meta, name, value);
    }
  });
  return payload;
}

// The values of an edit without the numbers nobody changed: the browser rounds a number of too many digits when it reads
// the record, so sending it back would change what is stored.
export function edited(meta: EntityMeta | undefined, payload: Row, previous: Row | undefined): Row {
  const untouched = (name: string) => meta?.fields.find((field) => field.name === name)?.type === "number" && payload[name] === previous?.[name];
  return Object.fromEntries(Object.entries(payload).filter(([name]) => !untouched(name)));
}

// The names of the fields of an entity, or undefined while its description is not loaded.
function namesOf(meta: EntityMeta | undefined, write?: WriteRequest) {
  if (!meta) return undefined;
  const names = new Set(meta.fields.map((field) => field.name));
  for (const [entity, at] of Object.entries(write?.rows ?? {})) {
    for (const row of [...at.create, ...at.update]) names.add(`_lines_${entity}.${row}`);
  }
  return names;
}

// The version of the record the form was opened on; the API refuses the save with 409 when someone else
// changed the record since, so a stale form cannot overwrite it. A record without a version sends none.
function versionOf(previous: Row | undefined) {
  return typeof previous?.version === "number" ? { version: previous.version } : {};
}

// The problem of each field in what the API answers. A refusal carries its code as reason, which is no problem of a
// field that has this name.
function problemsOf(data: unknown): object | undefined {
  if (!data || typeof data !== "object") return undefined;
  const { reason, ...others } = data as Row;
  if (typeof reason !== "string" || !/^[A-Z][A-Z_]+$/.test(reason)) return data;
  return Object.keys(others).length > 0 ? others : undefined;
}

// The API answers a rule that failed with the problem of each field; react-admin shows them on the form.
// When none of the problems belongs to a field of the form, the form has no place to show them, so the
// message of the server is raised as it is instead of the general "the form is not valid".
async function call<T>(action: () => Promise<T>, fields?: Set<string>): Promise<T> {
  try {
    return await action();
  } catch (error) {
    if (error instanceof ApiError) {
      const errors = problemsOf(error.data);
      // A problem of a line is named _lines_entity.row.field, and the form knows its row.
      const known = (name: string) => fields?.has(name.startsWith("_lines_") ? name.split(".").slice(0, 2).join(".") : name);
      const shown = errors && fields ? Object.keys(errors).some(known) : errors !== undefined;
      throw new HttpError(error.message, error.status, shown ? { errors } : undefined);
    }
    throw error;
  }
}

// A filter input named field.op (a range end, a search by part) reaches the provider as {field: {op: value}}.
function addFilter(params: Record<string, string>, name: string, value: unknown) {
  if (value === undefined || value === null || value === "") return;
  if (Array.isArray(value)) params[`filter.${name}.in`] = value.join(",");
  else if (typeof value === "object") Object.entries(value).forEach(([op, inner]) => {
      addFilter(params, `${name}.${op}`, inner);
    });
  else params[`filter.${name}`] = String(value);
}

function filterParams(filter: Row | undefined, extra: Row = {}) {
  const params: Record<string, string> = {};
  Object.entries({ ...filter, ...extra }).forEach(([name, value]) => {
    if (name === "q") {
      if (typeof value === "string" && value.trim() !== "") params.q = value.trim();
      return;
    }
    addFilter(params, name, value);
  });
  return params;
}

// What one request writes besides the fields of the record.
export interface WriteRequest {
  lines: Record<string, { create: Row[]; update: Row[]; delete: unknown[] }>;
  // Each file with the name of its part: the field, or entity.index.field for a new line.
  files: [string, File][];
  // The row of the form behind each line sent, so a problem is shown on it.
  rows: Record<string, { create: number[]; update: number[] }>;
}

function writeInit(method: string, payload: Row, write: WriteRequest | undefined): RequestInit {
  const full = write && Object.keys(write.lines).length > 0 ? { ...payload, _lines: write.lines } : payload;
  if (!write || write.files.length === 0) return json(method, full);
  const form = new FormData();
  form.append("record", JSON.stringify(full));
  for (const [part, file] of write.files) form.append(part, file);
  return { method, body: form };
}

// A save refused because what the agent prepared no longer waits: the form reads it again.
function ended(error: unknown, preparation: number | undefined) {
  if (preparation !== undefined && error instanceof ApiError && (error.status === 404 || error.status === 409)) preparationSettled();
}

// The API names a problem of a line _lines.entity.create.0.field; the form holds it at
// _lines_entity.row.field.
function onRows(error: unknown, write: WriteRequest | undefined) {
  if (!write || !(error instanceof ApiError) || !error.data || typeof error.data !== "object") return error;
  const errors = Object.fromEntries(
    Object.entries(error.data as Record<string, unknown>).map(([name, message]) => {
      const [, entity, kind, index, ...field] = name.startsWith("_lines.") ? name.split(".") : [];
      const row = write.rows[entity]?.[kind as "create" | "update"]?.[Number(index)];
      return [row === undefined ? name : [`_lines_${entity}`, row, ...field].join("."), message];
    }),
  );
  return new ApiError(error.message, error.status, errors);
}

export function createDataProvider(metaOf: (resource: string) => EntityMeta | undefined): DataProvider {
  const list = async (resource: string, params: Record<string, string | number | undefined>) => {
    const page = await call(() => request<Page<Row>>(`${path(resource)}${queryString(params)}`));
    return { data: page.items as never[], total: page.totalElements };
  };

  return {
    getList: (resource, { pagination, sort, filter }) =>
      list(resource, {
        page: (pagination?.page ?? 1) - 1,
        size: pagination?.perPage ?? 25,
        sort: sort?.field,
        order: sort?.order.toLowerCase(),
        ...filterParams(filter),
      }),
    getOne: async (resource, { id }) => ({
      data: (await call(() => request<Row>(`${path(resource)}/${id}`))) as never,
    }),
    // The server answers at most one page of 200 records, so a longer list of ids goes in batches.
    getMany: async (resource, { ids }) => {
      const batches = Array.from({ length: Math.ceil(ids.length / MAX_PAGE) }, (_, at) => ids.slice(at * MAX_PAGE, (at + 1) * MAX_PAGE));
      const pages = await Promise.all(batches.map((batch) => list(resource, { size: MAX_PAGE, ...filterParams({ id: batch }) })));
      return { data: pages.flatMap((page) => page.data) };
    },
    getManyReference: (resource, { target, id, pagination, sort, filter }) =>
      list(resource, {
        page: (pagination?.page ?? 1) - 1,
        size: pagination?.perPage ?? 25,
        sort: sort?.field,
        order: sort?.order.toLowerCase(),
        ...filterParams(filter, { [target]: id }),
      }),
    create: async (resource, { data, meta }) => {
      const { _write: write, ...values } = data as Row & { _write?: WriteRequest };
      return {
        data: (await call(
          () =>
            request<Row>(path(resource), fromPreparation(writeInit("POST", body(metaOf(resource), values), write), meta?.preparation)).catch((error) => {
              ended(error, meta?.preparation);
              throw onRows(error, write);
            }),
          namesOf(metaOf(resource), write),
        )) as never,
      };
    },
    update: async (resource, { id, data, previousData, meta }) => {
      const { _write: write, ...values } = data as Row & { _write?: WriteRequest };
      const payload = { ...edited(metaOf(resource), body(metaOf(resource), values), previousData), ...versionOf(previousData) };
      return {
        data: (await call(
          () =>
            request<Row>(`${path(resource)}/${id}`, fromPreparation(writeInit("PATCH", payload, write), meta?.preparation)).catch((error) => {
              ended(error, meta?.preparation);
              throw onRows(error, write);
            }),
          namesOf(metaOf(resource), write),
        )) as never,
      };
    },
    updateMany: async (resource, { ids, data }) => {
      await Promise.all(
        ids.map((id) =>
          call(() => request<Row>(`${path(resource)}/${id}`, json("PATCH", body(metaOf(resource), data)))),
        ),
      );
      return { data: ids };
    },
    delete: async (resource, { id, previousData }) => {
      await call(() => request<null>(`${path(resource)}/${id}`, { method: "DELETE" }));
      return { data: previousData as never };
    },
    deleteMany: async (resource, { ids }) => {
      await Promise.all(ids.map((id) => call(() => request<null>(`${path(resource)}/${id}`, { method: "DELETE" }))));
      return { data: ids };
    },
  };
}
