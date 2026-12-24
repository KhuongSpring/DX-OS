// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { describe, expect, it } from "vitest";
import { dayRange } from "./dayRange";

describe("dayRange", () => {
  it("covers both days whole, in Vietnam time for a moment, and waits for the year to be typed", () => {
    expect(dayRange("due", false, "2026-12-01", "2026-12-31")).toEqual({ "filter.due.gte": "2026-12-01", "filter.due.lte": "2026-12-31" });
    expect(dayRange("paid_at", true, "2026-12-01", "2026-12-31")).toEqual({
      "filter.paid_at.gte": "2026-11-30T17:00:00.000Z",
      "filter.paid_at.lt": "2026-12-31T17:00:00.000Z",
    });
    expect(dayRange("due", false, "0202-12-01", "")).toEqual({});
  });
});
