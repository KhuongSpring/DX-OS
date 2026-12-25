// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { describe, expect, it, vi } from "vitest";
import { newValues, startingValues } from "./defaults";
import type { FieldMeta } from "./types";

// Half past midnight of the first day of the year in Vietnam, still the last day of the year before in UTC.
vi.mock("../shell/api", () => ({ serverNow: () => Date.parse("2026-12-31T17:30:00Z") }));

const field = (name: string, type: string, defaultValue: unknown = null) => ({ name, type, defaultValue }) as FieldMeta;
const fields = [
  field("title", "text"),
  field("level", "choice", "Vừa"),
  field("tags", "choice", ["a", "b"]),
  field("amount", "number", "0"),
  field("long", "number", "9007199254740993"),
  field("fine", "number", "0.12345678901234567"),
  field("urgent", "boolean", false),
  field("day", "date", "today"),
  field("at", "datetime", "now"),
  field("owner", "user", "me"),
];

describe("startingValues", () => {
  it("shows each default, the day as the server counts it, and leaves out the moment of saving and a number the browser would round", () => {
    expect(startingValues(fields, "u1")).toEqual({
      level: "Vừa",
      tags: ["a", "b"],
      amount: 0,
      urgent: false,
      day: "2027-01-01",
      owner: "u1",
    });
  });
});

describe("newValues", () => {
  it("empties a default the person cleared and leaves the other empty values to the server", () => {
    expect(newValues(fields, { title: null, level: null, amount: 0, long: null, urgent: false, day: "", at: null, owner: "u2", _lines_item: [] })).toEqual({
      level: null,
      amount: 0,
      urgent: false,
      day: "",
      owner: "u2",
      _lines_item: [],
    });
  });
});
