// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { parse } from "yaml";
import type { Family, Template } from "./api";
import { holds, list, rec, text, type Rec } from "./formParts";

// The top-level lists the backend merges item by item; every other list is replaced whole.
const BY_NAME = ["roles", "units"];
const STEPS = ["states", "actions"];

const isMapping = (value: unknown): value is Rec => value !== null && typeof value === "object" && !Array.isArray(value);
const at = (source: Rec, name: string): unknown => (holds(source, name) ? source[name] : undefined);
const same = (a: unknown, b: unknown) => JSON.stringify(a) === JSON.stringify(b);

// The template a file extends: null when it extends none, undefined when the library has no such template.
export function templateOf(id: unknown, templates: Template[]): Rec | null | undefined {
  if (id === undefined) return null;
  const found = templates.find((template) => template.id === id);
  return found && rec(parse(found.content));
}

// Whether a state or an action comes with the process family, so that null turns it off.
type OfFamily = (family: string, part: string, step: string) => boolean;
const ofFamily =
  (families: Family[]): OfFamily =>
  (name, part, step) => {
    const family = families.find((item) => item.name === name);
    return (part === "states" ? family?.states : family?.actions)?.some((item) => item.name === step) ?? false;
  };

function merge(template: Rec, file: Rec, has: OfFamily, key = ""): Rec {
  const merged: Rec = { ...template };
  Object.entries(file).forEach(([name, value]) => {
    const base = at(template, name);
    if (value === undefined) return;
    if (value === null) delete merged[name];
    else merged[name] = isMapping(base) && isMapping(value) ? merge(base, value, has, name) : value;
  });
  if (key !== "process") return merged;
  STEPS.forEach((part) => {
    const declared = template[part];
    const changed = file[part];
    if (!isMapping(declared) || !isMapping(changed)) return;
    const off = Object.keys(changed).filter((step) => changed[step] === null && (!holds(declared, step) || has(text(merged.family), part, step)));
    merged[part] = { ...rec(merged[part]), ...Object.fromEntries(off.map((step) => [step, null])) };
  });
  return merged;
}

const named = (items: unknown, name: string) => list(items).map(rec).find((item) => text(item.name) === name);

function mergeByName(template: unknown[], file: unknown[], has: OfFamily): unknown[] {
  const known = template.map((item) => text(rec(item).name));
  return [
    ...template.map((item) => merge(rec(item), named(file, text(rec(item).name)) ?? {}, has)),
    ...file.filter((item) => !known.includes(text(rec(item).name))),
  ];
}

// The model a file stands for: the file laid over its template, by the rules of ModelExtends in the backend.
export function completeModel(template: Rec, file: Rec, families: Family[]): Rec {
  const has = ofFamily(families);
  const { name: _, ...base } = template;
  const { extends: id, name, ...own } = file;
  const merged = merge(base, own, has);
  BY_NAME.forEach((key) => {
    if (Array.isArray(template[key]) && Array.isArray(file[key])) merged[key] = mergeByName(template[key], file[key], has);
  });
  return { extends: id, ...(name === undefined ? {} : { name }), ...merged };
}

// The file after an edit of the model it stands for. What did not change stays as it is written; what
// changed is written as a difference from the template.
export function writeBack(file: Rec, template: Rec, before: Rec, after: Rec, families: Family[]): Rec {
  const has = ofFamily(families);
  // The file always names its model, also when that is the name in the template.
  const { name: _, ...shared } = template;
  const next = differences(file, shared, before, after, has);
  BY_NAME.forEach((key) => {
    const base = template[key];
    if (Array.isArray(base) && Array.isArray(after[key]) && !same(before[key], after[key])) {
      const shown = list(before[key]).map((item) => text(rec(item).name));
      const written = list(file[key]).map((item) => text(rec(item).name));
      // An item of the file keeps its place, also when it is renamed, because its comments stay at that place.
      const place = (name: string, i: number) => {
        const found = written.indexOf(shown.includes(name) || shown.length !== list(after[key]).length ? name : shown[i]);
        return found < 0 ? written.length : found;
      };
      next[key] = after[key]
        .map(rec)
        .flatMap((item, i) => {
          const name = text(item.name);
          const from = named(base, name);
          const own = named(file[key], name);
          if (!from) return [{ item, at: place(name, i) }];
          const changed = differences(own ?? {}, from, merge(from, own ?? {}, has), item, has);
          return own || Object.keys(changed).length > 0 ? [{ item: { name, ...changed }, at: place(name, i) }] : [];
        })
        .sort((a, b) => a.at - b.at)
        .map(({ item }) => item);
    }
  });
  return next;
}

// The differences of one mapping. inFamily tells the states and actions of the process family apart: they
// stay when the key goes, so one the template changes gives back only what it changed.
function differences(file: Rec, template: Rec, before: Rec, after: Rec, has: OfFamily, key = "", inFamily: (step: string) => boolean = () => false): Rec {
  const next: Rec = { ...file };
  new Set([...Object.keys(before), ...Object.keys(after)]).forEach((name) => {
    const was = at(before, name);
    const value = at(after, name);
    if (same(was, value)) return;
    const base = at(template, name);
    if (value === undefined) {
      if (inFamily(name) && isMapping(base) && was !== null) next[name] = Object.fromEntries(Object.keys(base).map((part) => [part, null]));
      else if (base !== undefined && !inFamily(name)) next[name] = null;
      else delete next[name];
    } else if (same(value, base)) delete next[name];
    else if (isMapping(base) && isMapping(value)) {
      const steps = key === "process" && STEPS.includes(name) ? (step: string) => has(text(after.family), name, step) : undefined;
      next[name] = differences(rec(at(file, name)), base, isMapping(was) ? was : base, value, has, name, steps);
    } else next[name] = value;
  });
  // A key written for the first time comes after the key it follows in the model, not at the end.
  const order = Object.keys(next).filter((name) => holds(file, name));
  Object.keys(after).forEach((name, i, all) => {
    if (!holds(next, name) || holds(file, name)) return;
    const previous = all.slice(0, i).reverse().find((item) => order.includes(item));
    order.splice(previous === undefined ? 0 : order.indexOf(previous) + 1, 0, name);
  });
  const added = Object.keys(next).filter((name) => !order.includes(name));
  return Object.fromEntries([...order, ...added].map((name) => [name, next[name]]));
}
