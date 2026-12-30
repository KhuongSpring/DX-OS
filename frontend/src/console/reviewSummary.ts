// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import type { EntityFacts, FieldFacts, ModelFacts, ProcessView } from "./api";
import { FIELD_TYPE_LABEL, SCOPE_LABEL } from "./formGuide";
import { conditionText } from "../admin/condition";
import { formatDuration } from "../shell/format";
import { t, ta } from "../shell/t";

// The sentences a person reads to check a draft, built from the facts the core read from the draft
// and from the version it is compared with.

export type Mark = "same" | "added" | "changed" | "removed";

// One sentence of the summary; before is the earlier sentence of a changed one.
export interface Line {
  key: string;
  mark: Mark;
  text: string;
  before?: string;
  losesData?: boolean;
}

export interface EntitySummary {
  name: string;
  title: string;
  mark: Mark;
  fields: Line[];
  steps: Line[];
}

export interface AccessRow {
  role: string;
  description: string;
  mark: Mark;
  // One cell per entity, in the order of the columns.
  cells: Line[];
}

export interface Summary {
  label: Line[];
  units: Line[];
  columns: { name: string; label: string; mark: Mark }[];
  rows: AccessRow[];
  entities: EntitySummary[];
  counts: Record<Exclude<Mark, "same">, number>;
}

export interface Side {
  facts: ModelFacts;
  processes: ProcessView[];
}

interface Sentence {
  key: string;
  text: string;
  // The key the same thing had before it was renamed.
  was?: string | null;
}

export function fieldText(field: FieldFacts): string {
  const kind = field.type === "code" ? t("Mã tự sinh") : (FIELD_TYPE_LABEL[field.type] ?? field.type);
  const traits = [
    field.to ? t("{type} tới {to}", { type: kind, to: field.to }) : kind,
    ...(field.multiple ? [t("chọn nhiều")] : []),
    ...(field.required ? [t("bắt buộc")] : []),
    ...(field.requiredWhen ? [t("bắt buộc khi {condition}", { condition: field.requiredWhen })] : []),
    ...(field.validWhen ? [t("hợp lệ khi {condition}", { condition: field.validWhen })] : []),
    ...(field.formula ? [t("tự tính: {formula}", { formula: field.formula })] : []),
    ...(field.rollup ? [t("tự cộng: {rollup}", { rollup: field.rollup })] : []),
    ...(field.copy ? [t("chép từ {copy}", { copy: field.copy })] : []),
    ...(field.filledBy?.length ? [t("chỉ vai {roles} điền", { roles: field.filledBy.join(", ") })] : []),
    ...(field.fromMyUnits ? [t("chỉ nhận đơn vị của người nộp")] : []),
    ...(field.unique ? [t("không trùng")] : []),
    ...(field.options?.length ? [t("lựa chọn: {list}", { list: field.options.join(", ") })] : []),
    ...(field.defaultValue ? [t("mặc định {value}", { value: field.defaultValue })] : []),
    ...(field.min ? [t("nhỏ nhất {value}", { value: field.min })] : []),
    ...(field.max ? [t("lớn nhất {value}", { value: field.max })] : []),
    ...(field.pattern ? [t("theo mẫu {value}", { value: field.pattern })] : []),
    ...(field.format ? [t("định dạng mã {value}", { value: field.format })] : []),
  ];
  return `${field.label}: ${traits.join(", ")}`;
}

function deadlineText(process: ProcessView, entity: EntityFacts): string | null {
  const seconds = process.deadlineSeconds;
  if (seconds === null) return null;
  if (entity.workingDays) return t("Hạn xử lý: {n} ngày làm việc (lịch {calendar}).", { n: Math.round(seconds / 86400), calendar: entity.calendar ?? "" });
  if (entity.calendar) return t("Hạn xử lý: {time} trong giờ làm việc (lịch {calendar}).", { time: formatDuration(seconds), calendar: entity.calendar });
  return t("Hạn xử lý: {time}.", { time: formatDuration(seconds) });
}

export function processSteps(process: ProcessView, entity: EntityFacts): Sentence[] {
  const state = (name: string) => t(process.states.find((item) => item.name === name)?.label ?? name);
  const action = (name: string) => ta(process.actions.find((item) => item.name === name)?.label ?? name);
  const steps: Sentence[] = [{ key: "initial", text: t("Hồ sơ mới ở trạng thái “{state}”.", { state: state(process.initial) }) }];

  for (const item of process.actions) {
    const who = item.by === "OWNER" ? t("người nộp") : (item.roles.length ? item.roles : process.handlers).join(", ");
    const parts = [
      t("“{action}”: {who} chuyển từ {from} sang “{to}”", {
        action: ta(item.label),
        who,
        from: item.from.map((name) => `“${state(name)}”`).join(", "),
        to: state(item.to),
      }),
      ...(item.when ? [t("chỉ khi {condition}", { condition: conditionText(item.when) })] : []),
      ...(item.needsNote ? [t("phải ghi chú")] : []),
      ...(item.require.length ? [t("cần điền {fields}", { fields: item.require.join(", ") })] : []),
    ];
    steps.push({ key: `action:${item.name}`, text: `${parts.join("; ")}.` });
  }

  const deadline = deadlineText(process, entity);
  if (deadline) steps.push({ key: "deadline", text: deadline });
  const rules = process.deadlineRules;
  if (rules?.by) {
    const values = Object.entries(rules.values).map(([option, seconds]) => `${option}: ${entity.calendar && rules.days.includes(option) ? t("{n} ngày làm việc", { n: Math.round(seconds / 86400) }) : formatDuration(seconds)}`);
    steps.push({ key: "deadlineBy", text: t("Hạn theo trường {field} ({values}); giá trị khác dùng hạn trên.", { field: rules.by, values: values.join(", ") }) });
  }
  Object.entries(rules?.at ?? {}).forEach(([name, field]) => {
    steps.push({ key: `dueAt:${name}`, text: t("Ở trạng thái “{state}”, hạn là giờ ghi ở trường {field}.", { state: state(name), field }) });
  });
  process.escalations.forEach((level, index) => {
    const notice = t("Quá hạn thêm {time}: báo {roles}.", { time: formatDuration(level.afterSeconds), roles: level.to.join(", ") });
    const repeat = level.everySeconds === null ? "" : ` ${t("Nhắc lại mỗi {time}, tổng {n} lần.", { time: formatDuration(level.everySeconds), n: level.times })}`;
    steps.push({ key: `escalation:${index}`, text: notice + repeat });
  });
  if (process.autoCloseSeconds !== null && process.autoCloseAction) {
    steps.push({
      key: "autoClose",
      text: t("Người nộp không phản hồi sau {time}: hệ thống tự thực hiện “{action}”.", { time: formatDuration(process.autoCloseSeconds), action: action(process.autoCloseAction) }),
    });
  }
  if (process.booking) {
    const { resource, starts, ends, capacity } = process.booking;
    steps.push({ key: "booking", text: t("Đặt chỗ theo {resource}, từ {starts} đến {ends}, tối đa {n} lượt trùng giờ.", { resource, starts, ends, n: capacity }) });
  }
  for (const item of process.states) {
    item.completions.forEach((completion, index) => {
      const group = completion.group ?? t("ghi trong trường {field}", { field: completion.groupField ?? "" });
      const params = { state: t(item.label), user: completion.user ?? "", group };
      steps.push({
        key: `completion:${item.name}:${index}`,
        text:
          completion.operation === "remove_from_group"
            ? t("Khi tới “{state}”: đưa {user} ra khỏi nhóm {group}.", params)
            : t("Khi tới “{state}”: thêm {user} vào nhóm {group}.", params),
      });
    });
  }
  if (process.editableIn?.length) {
    steps.push({ key: "editableIn", text: t("Người nộp chỉ sửa được hồ sơ ở: {states}.", { states: process.editableIn.map((name) => `“${state(name)}”`).join(", ") }) });
  }
  steps.push({ key: "selfDecision", text: process.allowSelfDecision ? t("Người tạo được tự xử lý hồ sơ của mình.") : t("Người tạo không được tự xử lý hồ sơ của mình.") });
  return steps;
}

// The new items in their order, each removed one after the item it used to follow. Without an
// earlier list nothing is marked.
function merge<T extends { key: string; was?: string | null }>(before: T[] | null, after: T[]) {
  type Pair = { key: string; before?: T; after?: T };
  if (before === null) return after.map((item): Pair => ({ key: item.key, before: item, after: item }));
  const earlier = new Map(before.map((item) => [item.key, item]));
  const present = new Set(after.map((item) => item.key));
  const taken = new Set<string>();
  const pairs = after.map((item): Pair => {
    const renamed = !earlier.has(item.key) && item.was && !present.has(item.was) ? item.was : null;
    const old = earlier.get(renamed ?? item.key);
    if (old) taken.add(old.key);
    return { key: item.key, before: old, after: item };
  });
  before.forEach((item, index) => {
    if (taken.has(item.key)) return;
    const previous = before[index - 1];
    const at = previous ? pairs.findIndex((pair) => pair.before?.key === previous.key) : -1;
    pairs.splice(at + 1, 0, { key: item.key, before: item });
  });
  return pairs;
}

function lines(before: Sentence[] | null, after: Sentence[]): Line[] {
  return merge(before, after).map(({ key, before: old, after: now }): Line => {
    if (!now) return { key, mark: "removed", text: old?.text ?? "" };
    if (!old) return { key, mark: "added", text: now.text };
    return old.text === now.text ? { key, mark: "same", text: now.text } : { key, mark: "changed", text: now.text, before: old.text };
  });
}

const fieldSentences = (entity: EntityFacts): Sentence[] => entity.fields.map((field) => ({ key: field.name, text: fieldText(field), was: field.renamedFrom }));

function stepSentences(side: Side, entity: EntityFacts): Sentence[] {
  const process = side.processes.find((item) => item.entity === entity.name);
  const owner = entity.ownerVia ? [{ key: "ownerVia", text: t("Chủ sở hữu lấy theo hồ sơ cha qua trường {field}", { field: entity.ownerVia }) }] : [];
  const closed =
    entity.ownerVia && !process
      ? [{ key: "afterClose", text: entity.addsAfterClose ? t("Hồ sơ cha đã đóng thì vẫn thêm được, nhưng không sửa hay xóa.") : t("Hồ sơ cha đã đóng thì không thêm, sửa hay xóa được.") }]
      : [];
  const agents =
    entity.agents === "none"
      ? []
      : [
          { key: "agents", text: t("Agent của người xem được hồ sơ cũng đọc được; nội dung tới dịch vụ AI mà mỗi người dùng.") },
          ...(entity.agents === "prepare" ? [{ key: "agentsPrepare", text: t("Agent soạn sẵn hồ sơ mới, việc sửa hoặc một bước; nội dung soạn chỉ vào hồ sơ khi chính người đó xem và bấm.") }] : []),
        ];
  return [...(process ? processSteps(process, entity) : []), ...owner, ...closed, ...agents];
}

const unitSentences = (facts: ModelFacts): Sentence[] => facts.units.map((unit) => ({ key: unit.name, text: `${unit.label} (${unit.name})` }));

const labelSentences = (facts: ModelFacts): Sentence[] => (facts.label ? [{ key: "label", text: facts.label }] : []);

const title = (entity: EntityFacts) => (entity.label === entity.name ? entity.name : `${entity.label} (${entity.name})`);

const scope = (entity: EntityFacts | undefined, role: string) => {
  const value = entity?.access[role];
  return value ? (SCOPE_LABEL[value] ?? value) : "";
};

// before is null for a model that has no earlier version; nothing is marked then.
export function summarize(before: Side | null, after: Side): Summary {
  const keyed = <T extends { name: string }>(items: T[]) => items.map((item) => ({ key: item.name, item }));
  const entityPairs = merge(before ? keyed(before.facts.entities) : null, keyed(after.facts.entities));
  const rolePairs = merge(before ? keyed(before.facts.roles) : null, keyed(after.facts.roles));
  const markOf = (pair: { before?: unknown; after?: unknown }): Mark => (!pair.after ? "removed" : !pair.before ? "added" : "same");

  const entities = entityPairs.map((pair): EntitySummary => {
    const old = pair.before?.item;
    const now = pair.after?.item;
    const side = (entity: EntityFacts | undefined, of: Side | null, read: (side: Side, entity: EntityFacts) => Sentence[]) => (entity && of ? read(of, entity) : []);
    const compared = (read: (side: Side, entity: EntityFacts) => Sentence[]) => lines(before ? side(old, before, read) : null, side(now, after, read));
    const fields = compared((_, entity) => fieldSentences(entity)).map((line) => ({ ...line, losesData: line.mark === "removed" }));
    const steps = compared(stepSentences);
    const entity = (now ?? old) as EntityFacts;
    const renamedTitle = old && now && title(old) !== title(now);
    const mark = markOf(pair) !== "same" ? markOf(pair) : renamedTitle || [...fields, ...steps].some((line) => line.mark !== "same") ? "changed" : "same";
    return { name: entity.name, title: renamedTitle ? `${title(old)} → ${title(now)}` : title(entity), mark, fields, steps };
  });

  const rows = rolePairs.map((pair): AccessRow => {
    const role = (pair.after ?? pair.before)?.item as ModelFacts["roles"][number];
    const cells = entityPairs.map((column): Line => {
      const was = pair.before ? scope(column.before?.item, role.name) : "";
      const is = pair.after ? scope(column.after?.item, role.name) : "";
      if (!before || was === is) return { key: column.key, mark: "same", text: is };
      if (!was) return { key: column.key, mark: "added", text: is };
      return is ? { key: column.key, mark: "changed", text: is, before: was } : { key: column.key, mark: "removed", text: was };
    });
    const described = pair.before && pair.after && (pair.before.item.description ?? "") !== (pair.after.item.description ?? "");
    const mark = markOf(pair) !== "same" ? markOf(pair) : described || cells.some((cell) => cell.mark !== "same") ? "changed" : "same";
    return { role: role.name, description: role.description ?? "", mark, cells };
  });

  const units = lines(before ? unitSentences(before.facts) : null, unitSentences(after.facts));
  const label = lines(before ? labelSentences(before.facts) : null, labelSentences(after.facts));
  const columns = entityPairs.map((pair) => {
    const entity = (pair.after ?? pair.before)?.item as EntityFacts;
    return { name: entity.name, label: entity.label, mark: markOf(pair) };
  });

  const counts = { added: 0, changed: 0, removed: 0 };
  const count = (mark: Mark) => {
    if (mark !== "same") counts[mark] += 1;
  };
  const marks = [
    ...label.map((line) => line.mark),
    ...units.map((line) => line.mark),
    ...rolePairs.map(markOf),
    // The access of a new or removed role is counted with the role.
    ...rows.filter((row) => row.mark === "changed").flatMap((row) => row.cells.map((cell) => cell.mark)),
    // A new or removed entity counts once, its lines with it.
    ...entities.flatMap((entity) => (entity.mark === "added" || entity.mark === "removed" ? [entity.mark] : [...entity.fields, ...entity.steps].map((line) => line.mark))),
  ];
  for (const mark of marks) count(mark);
  return { label, units, columns, rows, entities, counts };
}
