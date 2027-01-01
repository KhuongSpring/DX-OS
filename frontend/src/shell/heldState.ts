// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { useSyncExternalStore } from "react";

// State kept outside the screens that show it, so leaving a screen does not lose it. It lives in the memory of
// the page only: nothing is written to the browser, and a reload or another sign-in starts empty.
export function heldState<T extends object>(initial: T) {
  let value = initial;
  const listeners = new Set<() => void>();
  const get = () => value;
  const subscribe = (listener: () => void) => {
    listeners.add(listener);
    return () => {
      listeners.delete(listener);
    };
  };
  return {
    get,
    set: (change: Partial<T>) => {
      value = { ...value, ...change };
      for (const listener of listeners) listener();
    },
    use: () => useSyncExternalStore(subscribe, get),
  };
}
