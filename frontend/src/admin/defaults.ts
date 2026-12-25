// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
// The values a new record starts with, as the model file declares them.
import { serverNow } from "../shell/api";
import { serverDay } from "./dayRange";
import type { FieldMeta } from "./types";

type Row = Record<string, unknown>;

const hasDefault = (field: FieldMeta | undefined) => field?.defaultValue !== null && field?.defaultValue !== undefined;

// The defaults a form names instead of showing: the moment the record is created is known only on saving, and a number
// of more digits than the browser holds would be saved rounded. The server fills both when the input stays empty.
export const leftToServer = (field: FieldMeta) =>
  hasDefault(field) &&
  (field.type === "datetime" ? field.defaultValue === "now" : field.type === "number" && String(Number(field.defaultValue)) !== field.defaultValue);

// The defaults a form shows on a new record or line. The fields without an input are in it too, since the conditions
// and formulas of the others read them; they are never sent.
export function startingValues(fields: FieldMeta[], me: string | undefined): Row {
  const values: Row = {};
  for (const field of fields) {
    if (!hasDefault(field) || leftToServer(field)) continue;
    if (field.type === "date" && field.defaultValue === "today") values[field.name] = serverDay(serverNow());
    else if (field.type === "number") values[field.name] = Number(field.defaultValue);
    else if (field.type !== "user") values[field.name] = field.defaultValue;
    else if (me) values[field.name] = me;
  }
  return values;
}

// What a new record sends: a default the person emptied goes as null, so the field stays empty; any other empty value
// is left out, so the server fills what only it knows.
export function newValues(fields: FieldMeta[], values: Row): Row {
  return Object.fromEntries(
    Object.entries(values).filter(([name, value]) => {
      const field = fields.find((candidate) => candidate.name === name);
      return !field || (value !== null && value !== undefined && value !== "") || (hasDefault(field) && !leftToServer(field));
    }),
  );
}
