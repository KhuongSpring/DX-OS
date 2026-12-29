// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { describe, expect, it } from "vitest";
import type { FieldFacts, ProcessView } from "./api";
import { removalText } from "./removalText";
import { summarize, type Side } from "./reviewSummary";

const field = (name: string, label: string, more: Partial<FieldFacts> = {}): FieldFacts => ({
  name,
  label,
  type: "text",
  required: false,
  requiredWhen: null,
  unique: false,
  multiple: false,
  options: null,
  to: null,
  renamedFrom: null,
  defaultValue: null,
  min: null,
  max: null,
  pattern: null,
  format: null,
  validWhen: null,
  formula: null,
  rollup: null,
  copy: null,
  ...more,
});

const process = (deadlineSeconds: number): ProcessView => ({
  entity: "request",
  label: "Phiếu xuất",
  family: "approval",
  initial: "pending",
  handlers: ["KEEPER"],
  allowSelfDecision: false,
  deadlineSeconds,
  escalations: [],
  autoCloseSeconds: null,
  autoCloseAction: null,
  booking: null,
  states: [
    { name: "pending", label: "Chờ duyệt", terminal: false, completions: [] },
    { name: "approved", label: "Đã duyệt", terminal: true, completions: [] },
  ],
  actions: [{ name: "approve", label: "Duyệt", from: ["pending"], to: "approved", by: "HANDLER", needsNote: true, roles: [], require: [], when: null }],
  awaiting: ["pending"],
});

const side = (fields: FieldFacts[], access: Record<string, string>, roles: string[], seconds: number): Side => ({
  facts: {
    roles: roles.map((name) => ({ name, description: "", staff: true })),
    units: [],
    entities: [{ name: "request", label: "Phiếu xuất", access, ownerVia: null, addsAfterClose: false, calendar: null, workingDays: false, agents: "none", fields }],
  },
  processes: [process(seconds)],
});

const before = side([field("reason", "Lý do"), field("note", "Ghi chú"), field("place", "Nơi")], { KEEPER: "read", AUDITOR: "read" }, ["KEEPER", "AUDITOR"], 172800);
const after = side(
  [field("reason", "Lý do", { required: true }), field("location", "Nơi nhận", { renamedFrom: "place" }), field("due", "Ngày cần")],
  { KEEPER: "all" },
  ["KEEPER"],
  259200,
);

describe("the summary of a draft", () => {
  it("marks every field against the earlier version and keeps a removed one in its place", () => {
    const [entity] = summarize(before, after).entities;

    expect(entity.mark).toBe("changed");
    expect(entity.fields.map((line) => [line.key, line.mark])).toEqual([
      ["reason", "changed"],
      ["note", "removed"],
      ["location", "changed"],
      ["due", "added"],
    ]);
    expect(entity.fields[0].before).toBe("Lý do: Văn bản");
    expect(entity.fields[0].text).toBe("Lý do: Văn bản, bắt buộc");
    expect(entity.fields[1].losesData).toBe(true);
    expect(entity.fields[2].before).toBe("Nơi: Văn bản");
  });

  it("shows the old and the new deadline and who loses or gains access", () => {
    const summary = summarize(before, after);

    const deadline = summary.entities[0].steps.find((line) => line.key === "deadline");
    expect(deadline).toMatchObject({ mark: "changed", before: "Hạn xử lý: 2 ngày.", text: "Hạn xử lý: 3 ngày." });
    expect(summary.rows.map((row) => [row.role, row.mark, row.cells[0].mark])).toEqual([
      ["KEEPER", "changed", "changed"],
      ["AUDITOR", "removed", "removed"],
    ]);
    expect(summary.counts).toEqual({ added: 1, changed: 4, removed: 2 });
  });

  it("marks nothing for a model without an earlier version", () => {
    const summary = summarize(null, after);

    expect(summary.entities[0].mark).toBe("same");
    expect(summary.entities[0].fields.every((line) => line.mark === "same")).toBe(true);
    expect(summary.rows[0].cells[0]).toMatchObject({ mark: "same", text: "Tất cả, đọc và ghi" });
    expect(summary.counts).toEqual({ added: 0, changed: 0, removed: 0 });
  });

  it("marks nothing when both versions say the same", () => {
    expect(summarize(after, after).counts).toEqual({ added: 0, changed: 0, removed: 0 });
  });

  it("names what is dropped and where", () => {
    expect(removalText({ kind: "FIELD", entity: "item", name: "note", label: "Ghi chú", losesData: true })).toBe("Trường Ghi chú (note) trên item");
    expect(removalText({ kind: "ENTITY", entity: "shelf", name: "shelf", label: "Kệ", losesData: true })).toBe("Loại hồ sơ Kệ (shelf)");
    expect(removalText({ kind: "ROLE", entity: null, name: "AUDITOR", label: "", losesData: false })).toBe("Vai AUDITOR");
  });
});
