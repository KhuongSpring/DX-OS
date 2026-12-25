// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { t } from "../shell/t";
import type { EntityMeta, FieldMeta } from "./types";

// How a calculated field gets its value, in the labels a person reads; an entity the caller cannot
// reach is not named.
export function howCalculated(field: FieldMeta, fields: FieldMeta[], entities: Record<string, EntityMeta>): string {
  const labelOf = (from: FieldMeta[] | undefined, name: string) => from?.find((candidate) => candidate.name === name)?.label;
  if (field.formula) {
    const formula = field.formula.replace(/\b[a-z_][a-z0-9_]*\b/g, (word, at: number, all: string) =>
      word === "round" && /^\s*\(/.test(all.slice(at + word.length)) ? t("làm tròn") : (labelOf(fields, word) ?? word),
    );
    return t("Tự tính: {formula}", { formula });
  }
  if (field.rollup) {
    const [, operation, name, column] = field.rollup.match(/^(sum|count)\((\w+)(?:\.(\w+))?\)$/) ?? [];
    // An entity may bear the name of a property every object has, so only the catalog itself is read.
    const child: EntityMeta | undefined = Object.getOwnPropertyDescriptor(entities, name ?? "")?.value;
    if (!child) return operation === "count" ? t("Tự đếm số dòng") : t("Tự cộng từ các dòng");
    if (operation === "count") return t("Tự đếm số dòng {child}", { child: child.label });
    return t("Tự cộng {column} từ các dòng {child}", { column: labelOf(child.fields, column ?? "") ?? "", child: child.label });
  }
  const [reference = "", column = ""] = (field.copy ?? "").split(".");
  const source = fields.find((candidate) => candidate.name === reference);
  const copiedLabel = labelOf(entities[source?.reference ?? ""]?.fields, column);
  const from = source?.label ?? reference;
  return copiedLabel ? t("Chép {column} của {source} khi nộp", { column: copiedLabel, source: from }) : t("Chép từ {source} khi nộp", { source: from });
}

// Rounds as the server does: half away from zero, on the decimal digits and not on the binary value.
function roundHalfUp(value: number, places: number): number {
  const digits = String(Math.abs(value));
  if (digits.includes("e")) return Math.round(value * 10 ** places) / 10 ** places;
  const scaled = Math.round(Number(`${digits}e${places}`));
  return Math.sign(value) * Number(`${scaled}e-${places}`);
}

// The preview of a calculated field: the same + - * / round(x, n) and ends - starts the server works out.
// The server decides the value; the form only shows it ahead of saving.
export function evaluateFormula(text: string, record: Record<string, unknown>, fields: FieldMeta[]): number | null {
  const tokens = text.match(/[A-Za-z0-9_.]+|[-+*/(),]/g) ?? [];
  let at = 0;
  const date = (name: string) => fields.find((field) => field.name === name)?.type === "date";
  const dateOf = (value: unknown) => (typeof value === "string" && /^\d{4}-\d{2}-\d{2}/.test(value) ? Date.parse(value.slice(0, 10)) : null);

  // A value is a number, or a date held as the day it falls on.
  type Value = { n: number | null; day?: boolean };
  const none: Value = { n: null };

  function sum(): Value {
    let left = product();
    while (tokens[at] === "+" || tokens[at] === "-") {
      const op = tokens[at++];
      const right = product();
      if (left.n === null || right.n === null) left = none;
      else if (left.day && right.day && op === "-") left = { n: Math.round((left.n - right.n) / 86400000) };
      else left = { n: op === "+" ? left.n + right.n : left.n - right.n };
    }
    return left;
  }

  function product(): Value {
    let left = unary();
    while (tokens[at] === "*" || tokens[at] === "/") {
      const op = tokens[at++];
      const right = unary();
      if (left.n === null || right.n === null || (op === "/" && right.n === 0)) left = none;
      else left = { n: op === "*" ? left.n * right.n : left.n / right.n };
    }
    return left;
  }

  function unary(): Value {
    if (tokens[at] === "-") {
      at++;
      const inner = unary();
      return inner.n === null ? none : { n: -inner.n };
    }
    return primary();
  }

  function primary(): Value {
    const token = tokens[at++];
    if (token === "(") {
      const inner = sum();
      at++;
      return inner;
    }
    if (token === "round" && tokens[at] === "(") {
      at++;
      const inner = sum();
      at++;
      const places = Number(tokens[at++]);
      at++;
      if (inner.n === null) return none;
      return { n: roundHalfUp(inner.n, places) };
    }
    if (token !== undefined && /^[0-9]/.test(token)) return { n: Number(token) };
    const held = record[token ?? ""];
    if (held === undefined || held === null || held === "") return none;
    if (date(token)) {
      const day = dateOf(held);
      return day === null ? none : { n: day, day: true };
    }
    const n = Number(held);
    return Number.isNaN(n) ? none : { n };
  }

  try {
    const value = sum().n;
    return value === null || !Number.isFinite(value) ? null : roundHalfUp(value, 6);
  } catch {
    return null;
  }
}

// The record with its formulas worked out in declaration order, as the server judges it.
export function withCalculated(all: Record<string, unknown>, fields: FieldMeta[]): Record<string, unknown> {
  const now = { ...all };
  fields.forEach((field) => {
    if (field.formula) now[field.name] = evaluateFormula(field.formula, now, fields);
  });
  return now;
}

// The names a formula reads; a name before a bracket is the function round.
const formulaNames = (formula: string | null | undefined): string[] => formula?.match(/\b[a-z_][a-z0-9_]*\b(?!\s*\()/g) ?? [];

// The fields that start holds for and the formulas that read them. A formula reads only formulas before it.
function reachedFrom(fields: FieldMeta[], start: (field: FieldMeta) => boolean): Set<string> {
  const names = new Set(fields.filter(start).map((field) => field.name));
  fields.forEach((field) => {
    if (formulaNames(field.formula).some((name) => names.has(name))) names.add(field.name);
  });
  return names;
}

// The fields the server adds up from the lines, and the formulas that read them.
export const addedUp = (fields: FieldMeta[]) => reachedFrom(fields, (field) => Boolean(field.rollup));

// The fields the server copies on save, which a form does not know before, and the formulas that read them.
export const copied = (fields: FieldMeta[]) => reachedFrom(fields, (field) => Boolean(field.copy));
