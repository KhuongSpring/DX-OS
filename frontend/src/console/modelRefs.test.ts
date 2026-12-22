// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { describe, expect, it } from "vitest";
import { entityUses, fieldUses, renameEntityIn, renameFieldAcross, fieldUsesAcross, renameFieldIn, renameInCondition, renameRoleIn, roleUses } from "./modelRefs";

describe("renameInCondition", () => {
  it("renames the field before an operator", () => {
    expect(renameInCondition("kind == a and level >= 3", "kind", "type")).toBe("type == a and level >= 3");
  });

  it("keeps a value or a quoted text that equals the name", () => {
    expect(renameInCondition('note == "kind" and other == kind', "kind", "type")).toBe('note == "kind" and other == kind');
  });

  it("leaves a name that only contains the field", () => {
    expect(renameInCondition("kinds == 1", "kind", "type")).toBe("kinds == 1");
  });

  it("returns a value that is not text as it is", () => {
    expect(renameInCondition(undefined, "kind", "type")).toBeUndefined();
  });
});

describe("fieldUses and renameFieldIn", () => {
  const entity = {
    owner_via: "parent",
    fields: { parent: { type: "reference" }, reason: { type: "text", required_when: "parent == x" } },
    process: { after: { DONE: [{ user: "parent" }] } },
    ui: { list: { columns: ["parent", "reason"], sort: "-parent" }, form: { groups: [{ fields: ["parent"] }] }, hints: { parent: "text" } },
    documents: { slip: { file: "slip-{{parent}}", body: [{ fields: ["parent"], text: "for {{parent}}" }] } },
    ai: { tasks: { fill: { input_fields: ["parent"], output_field: "reason" } } },
  };

  it("lists every place that uses a field", () => {
    expect(fieldUses(entity, "parent", undefined)).toHaveLength(8);
  });

  it("lists nothing for a field no place uses", () => {
    expect(fieldUses(entity, "unused", undefined)).toEqual([]);
  });

  it("follows the new name in every place it lists", () => {
    const next = renameFieldIn(entity, "parent", "case_ref", undefined);
    expect(Object.keys(next.fields as object)).toEqual(["case_ref", "reason"]);
    expect(next.owner_via).toBe("case_ref");
    expect(JSON.stringify(next)).not.toContain('"parent"');
    expect(JSON.stringify(next)).not.toContain("{{parent}}");
    expect(fieldUses({ ...entity, ...next }, "parent", undefined)).toEqual([]);
  });
});

describe("a key of several fields", () => {
  const entity = { fields: { course: { type: "text" }, person: { type: "text" } }, unique: [["course", "person"]] };

  it("counts as a use of each of its fields", () => {
    expect(fieldUses(entity, "course", undefined)).toHaveLength(1);
    expect(fieldUses(entity, "person", undefined)).toHaveLength(1);
  });

  it("follows the new name of a field", () => {
    const next = renameFieldIn(entity, "course", "class_id", undefined);
    expect(next.unique).toEqual([["class_id", "person"]]);
  });
});

describe("entityUses", () => {
  it("lists the fields of other entities that point at one entity", () => {
    const entities = { a: { label: "A" }, b: { label: "B", fields: { link: { to: "a" } } }, c: { fields: { x: { to: "b" } } } };
    expect(entityUses(entities, "a")).toHaveLength(1);
    expect(entityUses(entities, "a")[0]).toContain("B");
    expect(entityUses(entities, "c")).toEqual([]);
  });
});

describe("roleUses and renameRoleIn", () => {
  const entities = {
    case: {
      access: { OFFICER: "all", STAFF: "own" },
      process: { handler: ["OFFICER", "BOSS"], actions: { approve: { role: "OFFICER" }, close: { role: ["OFFICER", "STAFF"] } }, escalate: [{ to: "OFFICER" }, { to: ["BOSS"] }] },
    },
  };

  it("lists the access, the handler, the actions and the escalation that name a role", () => {
    expect(roleUses(entities, "OFFICER")).toHaveLength(5);
    expect(roleUses(entities, "NOBODY")).toEqual([]);
  });

  it("renames a role everywhere and keeps a single name single and a list a list", () => {
    const next = renameRoleIn(entities, "OFFICER", "CLERK").case as typeof entities.case;
    expect(Object.keys(next.access)).toEqual(["CLERK", "STAFF"]);
    expect(next.process.handler).toEqual(["CLERK", "BOSS"]);
    expect(next.process.actions.approve.role).toBe("CLERK");
    expect(next.process.actions.close.role).toEqual(["CLERK", "STAFF"]);
    expect(next.process.escalate[0].to).toBe("CLERK");
    expect(roleUses({ case: next }, "OFFICER")).toEqual([]);
  });
});

describe("renaming a field that another field reads", () => {
  it("renames the word after == or != only when the field before it is a number or a date", () => {
    const types = { amount: "number", kind: "text" };
    expect(renameInCondition("amount == approved", "approved", "granted", types)).toBe("amount == granted");
    expect(renameInCondition("kind == approved", "approved", "granted", types)).toBe("kind == approved");
  });

  it("renames what a copy and a rollup of another entity read", () => {
    const entities = {
      item: { fields: { unit_price: { type: "number" } } },
      line: { fields: { item: { type: "reference", to: "item" }, price: { type: "number", copy: "item.unit_price" } } },
      order: { fields: { total: { type: "number", rollup: "sum(item.unit_price)" } } },
    };
    const next = renameFieldAcross(entities, "item", "unit_price", "price_each", undefined) as typeof entities;
    expect(next.line.fields.price.copy).toBe("item.price_each");
    expect(next.order.fields.total.rollup).toBe("sum(item.price_each)");
    expect(Object.keys(next.item.fields)).toEqual(["price_each"]);
  });

  it("keeps a printed table of lines and number words in step with a rename", () => {
    const entities = {
      claim: { fields: { total: { type: "number" } }, documents: { slip: { body: [{ text: "{{total|words}}" }, { lines: { entity: "line", fields: ["item", "amount"], total: ["amount"] } }] } } },
      line: { owner_via: "claim", fields: { claim: { type: "reference", to: "claim" }, item: { type: "text" }, amount: { type: "number" } } },
    };
    const body = (next: unknown) => (next as typeof entities).claim.documents.slip.body;
    expect(body(renameFieldAcross(entities, "line", "amount", "cost", undefined))[1].lines).toEqual({ entity: "line", fields: ["item", "cost"], total: ["cost"] });
    expect(body(renameFieldAcross(entities, "claim", "total", "sum", undefined))[0].text).toBe("{{sum|words}}");
    expect(body(renameEntityIn(entities, "line", "row"))[1].lines?.entity).toBe("row");
    expect(fieldUsesAcross(entities, "line", "item", undefined)).toHaveLength(1);
  });
});
