// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { describe, expect, it } from "vitest";
import { dayRange } from "./dayRange";

describe("dayRange", () => {
  it("covers both days whole, for a date and for a moment, and waits for the year to be typed", () => {
    expect(dayRange("due", false, "2026-12-01", "2026-12-31")).toEqual({ "filter.due.gte": "2026-12-01", "filter.due.lte": "2026-12-31" });
    expect(dayRange("paid_at", true, "2026-12-01", "2026-12-31")).toEqual({
      "filter.paid_at.gte": new Date(2026, 11, 1).toISOString(),
      "filter.paid_at.lt": new Date(2027, 0, 1).toISOString(),
    });
    expect(dayRange("due", false, "0202-12-01", "")).toEqual({});
  });
});
