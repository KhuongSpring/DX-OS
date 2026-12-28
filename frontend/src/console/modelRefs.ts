// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import type { Family } from "./api";
import { asList, holds, list, mentions, rec, renameKey, text, texts, type Rec } from "./formParts";
import { processRows } from "./processModel";
import { t } from "../shell/t";

const nameOf = (entities: Rec, key: string) => text(rec(entities[key]).label) || key;

// The places of one entity that use one of its fields.
export function fieldUses(entity: Rec, field: string, family: Family | undefined): string[] {
  const uses: string[] = [];
  if (entity.owner_via === field) uses.push(t("Kế thừa quyền từ hồ sơ liên quan"));
  if (list(entity.unique).some((key) => texts(key).includes(field))) uses.push(t("Khóa không trùng nhiều trường"));
  Object.entries(rec(entity.fields)).forEach(([name, raw]) => {
    if (name !== field && mentions(rec(raw).required_when, field)) uses.push(t("Trường dữ liệu {name}: điều kiện bắt buộc", { name }));
    if (name !== field && mentions(rec(raw).valid_when, field)) uses.push(t("Trường dữ liệu {name}: điều kiện hợp lệ", { name }));
    if (name !== field && mentions(rec(raw).formula, field)) uses.push(t("Trường dữ liệu {name}: công thức", { name }));
    if (name !== field && rec(raw).copy !== undefined && text(rec(raw).copy).trim().split(".")[0] === field) uses.push(t("Trường dữ liệu {name}: chép giá trị", { name }));
  });
  if (entity.process !== undefined) {
    const process = rec(entity.process);
    if (Object.values(rec(process.booking)).includes(field)) uses.push(t("Quy trình: cấu hình đặt chỗ"));
    Object.entries(rec(process.after)).forEach(([state, items]) => {
      if (list(items).some((item) => rec(item).user === field || rec(item).group_from === field)) {
        uses.push(t("Quy trình: hành động hoàn tất ở trạng thái {state}", { state }));
      }
    });
    processRows(process, family).actions
      .filter((action) => !action.removed)
      .forEach((action) => {
        if (action.require.includes(field)) uses.push(t("Hành động {name}: bắt buộc điền", { name: action.name }));
        if (mentions(action.when, field)) uses.push(t("Hành động {name}: điều kiện thực hiện", { name: action.name }));
        if (action.byField === field || action.approvals.includes(`field:${field}`)) uses.push(t("Hành động {name}: người thực hiện", { name: action.name }));
      });
  }
  Object.entries(rec(rec(entity.ai).tasks)).forEach(([name, raw]) => {
    const task = rec(raw);
    if (texts(task.input_fields).includes(field) || task.output_field === field) uses.push(t("Trợ lý nghiệp vụ: nhiệm vụ {name}", { name }));
  });
  const ui = rec(entity.ui);
  const listView = rec(ui.list);
  if (texts(listView.columns).includes(field) || text(listView.sort).replace(/^-/, "") === field) uses.push(t("Giao diện: cột hoặc cách sắp xếp của danh sách"));
  if (list(rec(ui.form).groups).some((group) => texts(rec(group).fields).includes(field))) uses.push(t("Giao diện: nhóm trường trên form"));
  if (holds(rec(ui.hints), field)) uses.push(t("Giao diện: gợi ý của trường"));
  const placeholders = [`{{${field}}}`, `{{${field}|words}}`];
  Object.entries(rec(entity.documents)).forEach(([name, raw]) => {
    const document = rec(raw);
    const written = [text(document.file), text(document.title)];
    const named = list(document.body).some((block) => {
      const item = rec(block);
      written.push(text(item.heading), text(item.text), ...texts(item.signatures));
      return texts(item.fields).includes(field);
    });
    if (named || written.some((line) => placeholders.some((placeholder) => line.includes(placeholder)))) uses.push(t("Mẫu in {name}", { name }));
  });
  return uses;
}

const swap = (value: unknown, from: string, to: string) => (value === from ? to : value);
// A name, or a list of names, with one name replaced; a single name stays a single name.
const swapIn = (value: unknown, from: string, to: string) => (Array.isArray(value) ? value.map((item) => swap(item, from, to)) : swap(value, from, to));
const inText = (value: unknown, from: string, to: string) =>
  typeof value === "string" ? value.split(`{{${from}}}`).join(`{{${to}}}`).split(`{{${from}|words}}`).join(`{{${to}|words}}`) : value;

// A condition is written `field operator value`, joined by and, or, not and brackets.
// Only the word before an operator is a field, so a value or a quoted text that equals the name stays as it is.
// A word after == or != is a field only when the field before it is a number or a date, as in amount == approved.
// As the server reads it, a word after an operator runs to the next space or bracket, so a>b there is one value.
const OPERATORS = ["==", "!=", "<=", ">=", "<", ">"];

type Piece = { text: string; start: number; quoted: boolean };

function pieces(condition: string): Piece[] {
  const out: Piece[] = [];
  let at = 0;
  while (at < condition.length) {
    const c = condition[at] ?? "";
    if (/\s/.test(c)) {
      at++;
    } else if (c === "(" || c === ")") {
      out.push({ text: c, start: at, quoted: false });
      at++;
    } else if (c === '"' || c === "'") {
      const end = condition.indexOf(c, at + 1);
      const stop = end < 0 ? condition.length : end + 1;
      out.push({ text: condition.slice(at, stop), start: at, quoted: true });
      at = stop;
    } else {
      const op = OPERATORS.find((item) => condition.startsWith(item, at));
      if (op) {
        out.push({ text: op, start: at, quoted: false });
        at += op.length;
      } else {
        const value = OPERATORS.includes(out[out.length - 1]?.text ?? "");
        let end = at;
        while (end < condition.length && !/[\s()]/.test(condition[end] ?? "") && (value || !OPERATORS.some((item) => condition.startsWith(item, end)))) end++;
        out.push({ text: condition.slice(at, end), start: at, quoted: false });
        at = end;
      }
    }
  }
  return out;
}

export function renameInCondition(condition: unknown, from: string, to: string, types: Record<string, string> = {}): unknown {
  if (typeof condition !== "string") return condition;
  const tokens = pieces(condition);
  let written = "";
  let last = 0;
  tokens.forEach((token, at) => {
    const before = tokens[at - 1]?.text ?? "";
    // A word after <, <=, > or >= is another field, since a number or a date cannot be named like one.
    const comparesFields = /^(==|!=)$/.test(before) && ["number", "date"].includes(types[tokens[at - 2]?.text ?? ""] ?? "");
    const afterOperator = comparesFields || /^(<=|>=|<|>)$/.test(before);
    const name = token.quoted && afterOperator ? token.text.slice(1, -1) : token.text;
    const field = (!token.quoted && /^(==|!=|<=|>=|<|>)$/.test(tokens[at + 1]?.text ?? "")) || afterOperator;
    if (name === from && field && (!token.quoted || afterOperator)) {
      written += condition.slice(last, token.start) + (token.quoted ? `${token.text[0]}${to}${token.text[0]}` : to);
      last = token.start + token.text.length;
    }
  });
  return written + condition.slice(last);
}

// The changes to one entity when a field is renamed: every place fieldUses lists follows the new name.
export function renameFieldIn(entity: Rec, from: string, to: string, family: Family | undefined): Rec {
  const types = Object.fromEntries(Object.entries(rec(entity.fields)).map(([name, raw]) => [name, text(rec(raw).type)]));
  const fields = Object.fromEntries(
    Object.entries(rec(entity.fields)).map(([name, raw]) => {
      const spec = rec(raw);
      const next = { ...spec };
      if (spec.required_when !== undefined) next.required_when = renameInCondition(spec.required_when, from, to, types);
      if (spec.valid_when !== undefined) next.valid_when = renameInCondition(spec.valid_when, from, to, types);
      if (typeof spec.copy === "string" && spec.copy.trim().split(".")[0] === from) next.copy = `${to}.${spec.copy.trim().split(".").slice(1).join(".")}`;
      if (typeof spec.formula === "string") next.formula = spec.formula.replace(new RegExp(`(^|[^a-z0-9_])${from}(?![a-z0-9_])(?!\\s*\\()`, "g"), `$1${to}`);
      return [name, spec.required_when === undefined && spec.valid_when === undefined && spec.formula === undefined && spec.copy === undefined ? raw : next];
    }),
  );
  const next: Rec = { fields: renameKey(fields, from, to) };
  if (entity.owner_via === from) next.owner_via = to;
  if (entity.unique !== undefined) next.unique = list(entity.unique).map((key) => texts(key).map((name) => swap(name, from, to)));
  if (entity.process) {
    const process = { ...rec(entity.process) };
    const booking = rec(process.booking);
    if (Object.keys(booking).length > 0) process.booking = Object.fromEntries(Object.entries(booking).map(([key, value]) => [key, swap(value, from, to)]));
    if (rec(process.deadline).by === from) process.deadline = { ...rec(process.deadline), by: to };
    const dueAt = rec(process.due_at);
    if (Object.keys(dueAt).length > 0) process.due_at = Object.fromEntries(Object.entries(dueAt).map(([state, field]) => [state, swap(field, from, to)]));
    const after = rec(process.after);
    if (Object.keys(after).length > 0) {
      process.after = Object.fromEntries(
        Object.entries(after).map(([state, items]) => [
          state,
          list(items).map((item) => ({ ...rec(item), ...Object.fromEntries(["user", "group_from"].filter((key) => rec(item)[key] === from).map((key) => [key, to])) })),
        ]),
      );
    }
    // An action of the template that requires the field or waits on it is written into the file with the new name.
    const actions = { ...rec(process.actions) };
    processRows(process, family).actions
      .filter((action) => !action.removed)
      .forEach((action) => {
        const spec = { ...rec(actions[action.name]) };
        const when = renameInCondition(typeof spec.when === "string" ? spec.when : action.when, from, to, types);
        const waits = when !== (typeof spec.when === "string" ? spec.when : action.when);
        const requires = action.require.includes(from);
        const named = action.byField === from;
        const agrees = action.approvals.includes(`field:${from}`);
        if (!waits && !requires && !named && !agrees) return;
        if (requires) spec.require = action.require.map((name) => swap(name, from, to));
        if (named) spec.by_field = to;
        if (agrees) spec.approvals = action.approvals.map((party) => (party === `field:${from}` ? `field:${to}` : party));
        if (waits) spec.when = when;
        actions[action.name] = spec;
      });
    if (Object.keys(actions).length > 0) process.actions = actions;
    next.process = process;
  }
  const ai = rec(entity.ai);
  const tasks = rec(ai.tasks);
  if (Object.keys(tasks).length > 0) {
    next.ai = {
      ...ai,
      tasks: Object.fromEntries(
        Object.entries(tasks).map(([name, raw]) => {
          const task = rec(raw);
          return [name, { ...task, input_fields: texts(task.input_fields).map((item) => swap(item, from, to)), output_field: swap(task.output_field, from, to) }];
        }),
      ),
    };
  }
  if (entity.ui !== undefined) {
    const ui = { ...rec(entity.ui) };
    if (ui.list !== undefined) {
      const view = { ...rec(ui.list) };
      if (view.columns !== undefined) view.columns = texts(view.columns).map((column) => swap(column, from, to));
      if (typeof view.sort === "string") view.sort = view.sort.replace(/^(-?)(.+)$/, (_all, sign: string, column: string) => `${sign}${swap(column, from, to)}`);
      ui.list = view;
    }
    if (ui.form !== undefined) {
      ui.form = { ...rec(ui.form), groups: list(rec(ui.form).groups).map((group) => ({ ...rec(group), fields: texts(rec(group).fields).map((item) => swap(item, from, to)) })) };
    }
    if (holds(rec(ui.hints), from)) ui.hints = renameKey(rec(ui.hints), from, to);
    next.ui = ui;
  }
  if (entity.documents !== undefined) {
    next.documents = Object.fromEntries(
      Object.entries(rec(entity.documents)).map(([name, raw]) => {
        const document = rec(raw);
        const body = list(document.body).map((block) => {
          const item = rec(block);
          return Object.fromEntries(
            Object.entries(item).map(([key, value]) => [
              key,
              key === "fields" ? texts(value).map((field) => swap(field, from, to)) : key === "signatures" ? texts(value).map((line) => inText(line, from, to)) : inText(value, from, to),
            ]),
          );
        });
        return [name, { ...document, file: inText(document.file, from, to), title: inText(document.title, from, to), ...(document.body === undefined ? {} : { body }) }];
      }),
    );
  }
  return next;
}

// The places of the whole model that point at one entity.
export function entityUses(entities: Rec, key: string): string[] {
  const uses: string[] = [];
  Object.entries(entities).forEach(([other, raw]) => {
    if (other === key) return;
    Object.entries(rec(rec(raw).fields)).forEach(([field, spec]) => {
      if (rec(spec).to === key) uses.push(t("{entity}: trường {field} tham chiếu tới", { entity: nameOf(entities, other), field }));
    });
    Object.entries(rec(rec(raw).documents)).forEach(([name, document]) => {
      if (list(rec(document).body).some((block) => rec(rec(block).lines).entity === key)) uses.push(t("{entity}: mẫu in {name} có bảng dòng của loại này", { entity: nameOf(entities, other), name }));
    });
  });
  return uses;
}

// The places of the whole model that name one field of an entity: its own, and the tables of lines
// another entity prints it in.
export function fieldUsesAcross(entities: Rec, key: string, field: string, family: Family | undefined): string[] {
  const uses = fieldUses(rec(entities[key]), field, family);
  Object.entries(entities).forEach(([other, raw]) => {
    Object.entries(rec(rec(raw).documents)).forEach(([name, document]) => {
      const printed = list(rec(document).body).some((block) => {
        const lines = rec(rec(block).lines);
        return lines.entity === key && texts(lines.fields).includes(field);
      });
      if (printed) uses.push(t("{entity}: mẫu in {name} in trường này trong bảng dòng", { entity: nameOf(entities, other), name }));
    });
  });
  return uses;
}

// The places of the whole model that name one role.
export function roleUses(entities: Rec, role: string): string[] {
  const uses: string[] = [];
  Object.keys(entities).forEach((key) => {
    const entity = rec(entities[key]);
    const name = nameOf(entities, key);
    if (role in rec(entity.access)) uses.push(t("{entity}: quyền truy cập", { entity: name }));
    Object.entries(rec(entity.fields)).forEach(([field, spec]) => {
      if (asList(rec(spec).filled_by).includes(role)) uses.push(t("{entity}: điền trường {field}", { entity: name, field }));
    });
    if (entity.process === undefined) return;
    const process = rec(entity.process);
    if (asList(process.handler).includes(role)) uses.push(t("{entity}: vai trò xử lý", { entity: name }));
    Object.entries(rec(process.actions)).forEach(([action, spec]) => {
      if (asList(rec(spec).role).includes(role) || asList(rec(spec).approvals).includes(role)) uses.push(t("{entity}: hành động {action}", { entity: name, action }));
    });
    if (list(process.escalate).some((level) => asList(rec(level).to).includes(role))) uses.push(t("{entity}: báo khi quá hạn", { entity: name }));
  });
  return uses;
}

// The places the form follows when a role is renamed: the access of every entity, its handlers, the roles of its actions and who is told when it is overdue.
export function renameRoleIn(entities: Rec, from: string, to: string): Rec {
  const renamed: Rec = {};
  Object.entries(entities).forEach(([key, raw]) => {
    const item = { ...rec(raw) };
    const access = rec(item.access);
    if (from in access) item.access = Object.fromEntries(Object.entries(access).map(([name, scope]) => [name === from ? to : name, scope]));
    const fields = rec(item.fields);
    if (Object.values(fields).some((spec) => asList(rec(spec).filled_by).includes(from))) {
      item.fields = Object.fromEntries(Object.entries(fields).map(([name, spec]) => [name, rec(spec).filled_by === undefined ? spec : { ...rec(spec), filled_by: swapIn(rec(spec).filled_by, from, to) }]));
    }
    if (item.process !== undefined) {
      const process = { ...rec(item.process) };
      const handler = process.handler;
      if (handler === from) process.handler = to;
      else if (Array.isArray(handler)) process.handler = handler.map((name) => (name === from ? to : name));
      const actions = rec(process.actions);
      if (Object.keys(actions).length > 0) {
        process.actions = Object.fromEntries(
          Object.entries(actions).map(([name, spec]) => {
            const next = { ...rec(spec) };
            if (next.role !== undefined) next.role = swapIn(next.role, from, to);
            if (Array.isArray(next.approvals)) next.approvals = swapIn(next.approvals, from, to);
            return [name, next.role === undefined && next.approvals === undefined ? spec : next];
          }),
        );
      }
      if (Array.isArray(process.escalate)) {
        process.escalate = process.escalate.map((level) => (rec(level).to === undefined ? level : { ...rec(level), to: swapIn(rec(level).to, from, to) }));
      }
      item.process = process;
    }
    renamed[key] = item;
  });
  return renamed;
}

// The documents of an entity with each table of lines changed.
function mapLines(entity: Rec, change: (lines: Rec) => Rec): Rec {
  if (entity.documents === undefined) return entity;
  const documents = Object.fromEntries(
    Object.entries(rec(entity.documents)).map(([name, raw]) => {
      const document = rec(raw);
      if (document.body === undefined) return [name, document];
      const body = list(document.body).map((block) => (rec(block).lines === undefined ? block : { lines: change(rec(rec(block).lines)) }));
      return [name, { ...document, body }];
    }),
  );
  return { ...entity, documents };
}

// An entity renamed, with the references and the tables of lines that name it.
export function renameEntityIn(entities: Rec, from: string, to: string): Rec {
  return Object.fromEntries(
    Object.entries(renameKey(entities, from, to)).map(([key, raw]) => {
      const entity = mapLines(rec(raw), (lines) => (lines.entity === from ? { ...lines, entity: to } : lines));
      const fields = Object.fromEntries(
        Object.entries(rec(entity.fields)).map(([name, spec]) => [name, rec(spec).to === from ? { ...rec(spec), to } : spec]),
      );
      return [key, { ...entity, fields }];
    }),
  );
}

// A field renamed in one entity, and the copy, rollup and tables of lines of other entities that read it by its old name.
export function renameFieldAcross(entities: Rec, key: string, from: string, to: string, family: Family | undefined): Rec {
  const entity = rec(entities[key]);
  const renamed: Rec = { ...entities, [key]: { ...entity, ...renameFieldIn(entity, from, to, family) } };
  return Object.fromEntries(
    Object.entries(renamed).map(([name, before]) => {
      const raw = mapLines(rec(before), (lines) =>
        lines.entity !== key
          ? lines
          : {
              ...lines,
              fields: texts(lines.fields).map((column) => swap(column, from, to)),
              ...(lines.total === undefined ? {} : { total: texts(lines.total).map((column) => swap(column, from, to)) }),
            },
      );
      const fields = rec(raw.fields);
      let changed = false;
      const next = Object.fromEntries(
        Object.entries(fields).map(([fieldName, fieldRaw]) => {
          const spec = rec(fieldRaw);
          const copy = typeof spec.copy === "string" ? spec.copy.match(/^\s*(\w+)\.(\w+)\s*$/) : null;
          if (copy && copy[2] === from && rec(fields[copy[1]]).to === key) {
            changed = true;
            return [fieldName, { ...spec, copy: `${copy[1]}.${to}` }];
          }
          const sum = typeof spec.rollup === "string" ? spec.rollup.match(/^\s*sum\(\s*(\w+)\.(\w+)\s*\)\s*$/) : null;
          if (sum && sum[1] === key && sum[2] === from) {
            changed = true;
            return [fieldName, { ...spec, rollup: `sum(${key}.${to})` }];
          }
          return [fieldName, fieldRaw];
        }),
      );
      return [name, changed ? { ...raw, fields: next } : raw];
    }),
  );
}
