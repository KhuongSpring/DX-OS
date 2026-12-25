// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { describe, expect, it } from "vitest";
import { type EntityMeta, isClosed, isEditLocked, modelTitles, openStates, opensAt, optionLabel, type ProcessAction, type ProcessInfo, processOf, resourceName, splitResource } from "./types";

describe("resource names", () => {
  it("joins the model and the entity with a hyphen and splits them back", () => {
    expect(resourceName("support", "ticket")).toBe("support-ticket");
    expect(splitResource("support-ticket")).toEqual({ model: "support", entity: "ticket" });
  });

  it("splits at the first hyphen only", () => {
    expect(splitResource("a-b-c")).toEqual({ model: "a", entity: "b-c" });
  });
});

describe("the rules of a record", () => {
  const rules = (terminal: string): ProcessInfo =>
    ({
      states: [
        { name: "open", label: "Open", terminal: false },
        { name: terminal, label: terminal, terminal: true },
      ],
      actions: [],
    }) as unknown as ProcessInfo;
  const entity = {
    name: "order",
    process: rules("done"),
    processVersion: 3,
    processVersions: { "1": rules("old_done") },
  } as unknown as EntityMeta;

  it("takes the rules of the version a record carries, and the latest ones otherwise", () => {
    expect(processOf(entity, { process_version: 1 })).toBe(entity.processVersions?.["1"]);
    expect(processOf(entity, { process_version: 3 })).toBe(entity.process);
    expect(processOf(entity, { process_version: 2 })).toBe(entity.process);
    expect(processOf(entity, null)).toBe(entity.process);
  });

  it("opens an action that waits for the start of a booking then, by the rules the record runs", () => {
    const booking = { ...entity, process: { ...rules("done"), afterStart: ["no_show"], booking: { starts: "from" } } } as unknown as EntityMeta;
    const missed = { name: "no_show" } as ProcessAction;
    const from = "2026-12-25T09:00:00Z";
    expect(opensAt(booking, missed, { process_version: 3, from })).toBe(1798189200000);
    expect(opensAt(booking, { name: "start" } as ProcessAction, { process_version: 3, from })).toBeNaN();
    expect(opensAt(booking, missed, { process_version: 1, from })).toBeNaN();
  });

  it("judges a final state by the rules the record runs", () => {
    expect(isClosed(entity, { process_version: 1, status: "old_done" })).toBe(true);
    expect(isClosed(entity, { process_version: 3, status: "old_done" })).toBe(false);
    expect(isClosed(entity, { process_version: 3, status: "done" })).toBe(true);
  });

  it("counts a state as open while the rules of any version keep it open", () => {
    const reopened = { process: rules("done"), processVersions: { "1": rules("open") } } as unknown as EntityMeta;
    const closing = { process: { states: [{ name: "held", label: "Held", terminal: true }] }, processVersions: { "1": { states: [{ name: "held", label: "Held", terminal: false }] } } } as unknown as EntityMeta;
    expect(openStates(reopened)).toEqual(["open"]);
    expect(openStates(closing)).toEqual(["held"]);
  });
});

describe("the lock on editing", () => {
  const entity = (allowSelfDecision: boolean, writesOwnOnly = false) =>
    ({
      name: "claim",
      writesOwnOnly,
      process: { editableIn: ["returned"], allowSelfDecision, states: [], actions: [] },
    }) as unknown as EntityMeta;
  const record = { status: "submitted", created_by: "me" };

  it("holds the one who created the record even when they write every record", () => {
    expect(isEditLocked(entity(false), record, entity(false), "me")).toBe(true);
    expect(isEditLocked(entity(false), record, entity(false), "other")).toBe(false);
    expect(isEditLocked(entity(false), { ...record, status: "returned" }, entity(false), "me")).toBe(false);
    // Before the person is known no button of a locked record shows.
    expect(isEditLocked(entity(false), record, entity(false))).toBe(true);
  });

  it("lets the creator edit when the process lets them decide, but keeps holding one who writes only their own", () => {
    expect(isEditLocked(entity(true), record, entity(true), "me")).toBe(false);
    expect(isEditLocked(entity(true, true), record, entity(true, true), "other")).toBe(true);
  });
});

describe("the label of an option a record holds", () => {
  it("reads a unit by its label and leaves a choice with the same code as it is", () => {
    const units = { WEST: "West office" };
    expect(optionLabel({ type: "unit" }, "WEST", units)).toBe("West office");
    expect(optionLabel({ type: "choice" }, "WEST", units)).toBe("WEST");
    expect(optionLabel({ type: "choice" }, "constructor", units)).toBe("constructor");
  });
});

describe("the titles of models listed together", () => {
  it("adds the name only where two read the same, so a role is not given in the wrong one", () => {
    const titleOf = modelTitles([{ name: "lab_a", label: "Mượn thiết bị" }, { name: "lab_b", label: "mượn Thiết bị" }, { name: "notes" }]);
    expect(titleOf("lab_a")).toBe("Mượn thiết bị (lab_a)");
    expect(titleOf("lab_b")).toBe("mượn Thiết bị (lab_b)");
    expect(titleOf("notes")).toBe("Notes");
  });
});
