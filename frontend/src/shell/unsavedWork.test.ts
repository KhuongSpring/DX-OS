// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { beforeEach, describe, expect, it, vi } from "vitest";

const listeners = new Set<(event: { preventDefault: () => void }) => void>();
vi.stubGlobal("window", {
  addEventListener: (_: string, listener: () => void) => listeners.add(listener),
  removeEventListener: (_: string, listener: () => void) => listeners.delete(listener),
});

import { guardUnsavedWork, hasUnsavedWork, leaveWithoutAsking } from "./unsavedWork";

// Whether the browser would ask before the page goes.
function asks() {
  const preventDefault = vi.fn();
  for (const listener of listeners) listener({ preventDefault });
  return preventDefault.mock.calls.length > 0;
}

beforeEach(() => listeners.clear());

describe("work that is not saved", () => {
  it("is asked about only while there is some", () => {
    expect(hasUnsavedWork()).toBe(false);
    let dirty = true;
    guardUnsavedWork(() => dirty);
    expect(hasUnsavedWork()).toBe(true);
    expect(asks()).toBe(true);
    dirty = false;
    expect(hasUnsavedWork()).toBe(false);
    expect(asks()).toBe(false);
  });

  it("does not hold a page that has to go, and asks again when it could not go", async () => {
    guardUnsavedWork(() => true);
    await leaveWithoutAsking(() => undefined);
    expect(asks()).toBe(false);
    await expect(leaveWithoutAsking(() => Promise.reject(new Error("offline")))).rejects.toThrow("offline");
    expect(asks()).toBe(true);
  });
});
