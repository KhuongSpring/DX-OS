// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { describe, expect, it } from "vitest";
import { parse } from "yaml";
import type { Family } from "./api";
import { completeModel, writeBack } from "./modelExtends";
import { localIssues } from "./navModel";
import type { Rec } from "./formParts";

const families = [{ name: "approval", states: [{ name: "rejected" }], actions: [{ name: "approve" }, { name: "reject" }] }] as unknown as Family[];

const template: Rec = parse(`
format: 1
name: base
label: Mẫu
roles:
  - {name: STAFF, description: Nhân viên}
  - {name: BOSS}
entities:
  slip:
    fields:
      title: {type: text, required: true}
      kind: {type: choice, options: [a, b]}
    access: {STAFF: own, BOSS: all}
    process:
      family: approval
      handler: BOSS
      actions:
        reject: {label: Trả}
        file: {label: Lưu, from: [approved], to: archived}
`);

const file: Rec = parse(`
extends: base
name: mine
roles:
  - {name: AUDITOR}
entities:
  slip:
    fields: {title: null, code: {type: text}}
    access: {AUDITOR: read}
    process: {handler: BOSS, actions: {approve: null, file: null}}
`);

// The file after the form changes the model it shows.
function edit(change: (model: Rec) => void, source = file): Rec {
  const before = completeModel(template, source, families);
  const after = structuredClone(before);
  change(after);
  return writeBack(source, template, before, after, families);
}

// biome-ignore lint/suspicious/noExplicitAny: reaches into the model of the test
const slip = (model: Rec) => (model.entities as any).slip;

describe("completeModel", () => {
  it("lays the file over the template by the rules of the backend", () => {
    const model = completeModel(template, file, families);
    expect((model.roles as Rec[]).map((role) => role.name)).toEqual(["STAFF", "BOSS", "AUDITOR"]);
    expect(Object.keys(slip(model).fields)).toEqual(["kind", "code"]);
    expect(slip(model).access).toEqual({ STAFF: "own", BOSS: "all", AUDITOR: "read" });
    // approve comes from the family and stays off; file is only of the template and goes.
    expect(slip(model).process.actions).toEqual({ reject: { label: "Trả" }, approve: null });
    expect([model.name, model.label]).toEqual(["mine", "Mẫu"]);
  });

  it("leaves nothing to warn about in a file the plan accepts", () => {
    expect(localIssues(file)).not.toEqual([]);
    expect(localIssues(completeModel(template, file, families))).toEqual([]);
  });
});

describe("writeBack", () => {
  it("keeps the file as it is written when the form changes nothing", () => {
    expect(edit(() => undefined)).toEqual(file);
  });

  it("keeps the name in the file when it becomes the one of the template", () => {
    const next = edit((model) => {
      model.name = "base";
    });
    expect(next).toEqual({ ...file, name: "base" });
  });

  it("writes only what differs from the template", () => {
    const next = edit((model) => {
      slip(model).access.STAFF = "all";
      slip(model).fields.kind.label = "Loại";
      (model.roles as Rec[])[0].description = "Người nộp";
    }, { extends: "base", name: "mine" });
    expect(next).toEqual({
      extends: "base",
      name: "mine",
      roles: [{ name: "STAFF", description: "Người nộp" }],
      entities: { slip: { fields: { kind: { label: "Loại" } }, access: { STAFF: "all" } } },
    });
  });

  it("keeps the roles in the order of the file, a renamed one too, and adds the others after them", () => {
    const source: Rec = parse("{extends: base, name: mine, roles: [{name: AUDITOR}, {name: STAFF, description: a}]}");
    const next = edit((model) => {
      const [, boss, auditor] = model.roles as Rec[];
      boss.description = "b";
      auditor.name = "CHECKER";
    }, source);
    expect((next.roles as Rec[]).map((role) => role.name)).toEqual(["CHECKER", "STAFF", "BOSS"]);
  });

  it("writes null for what the form removes from the template, and drops a value put back", () => {
    const next = edit((model) => {
      delete slip(model).fields.kind;
      delete slip(model).fields.code;
      slip(model).fields.title = { type: "text", required: true };
    });
    expect(slip(next).fields).toEqual({ kind: null });
  });

  it("gives an action of the family back its own words", () => {
    const next = edit((model) => {
      delete slip(model).process.actions.reject;
      delete slip(model).process.actions.approve;
    });
    expect(slip(next).process.actions).toEqual({ file: null, reject: { label: null } });
  });
});
