// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { describe, expect, it, vi } from "vitest";
import { t } from "./t";

vi.mock("./locale", () => ({ getLocale: () => "en" }));

describe("the text of the interface in English", () => {
  // A model writes its own labels, and they pass through the same lookup.
  it("shows a label named like a property of every object as written", () => {
    expect(t("constructor")).toBe("constructor");
    expect(t("toString")).toBe("toString");
  });
});
