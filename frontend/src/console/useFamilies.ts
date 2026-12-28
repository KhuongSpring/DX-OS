// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { useEffect, useSyncExternalStore } from "react";
import { listFamilies, type Family } from "./api";

// families is null until they are read; failed says the last read did not work.
interface Loaded {
  families: Family[] | null;
  failed: boolean;
}

// Stands for the families in a part that can be drawn without them.
export const NO_FAMILIES: Family[] = [];

let loaded: Loaded = { families: null, failed: false };
let reading = false;
const readers = new Set<() => void>();
const publish = (next: Loaded) => {
  loaded = next;
  for (const reader of readers) reader();
};

export function loadFamilies() {
  if (reading || loaded.families) return;
  reading = true;
  if (loaded.failed) publish({ families: null, failed: false });
  listFamilies()
    .then(
      (families) => publish({ families, failed: false }),
      () => publish({ families: null, failed: true }),
    )
    .finally(() => {
      reading = false;
    });
}

const subscribe = (reader: () => void) => {
  readers.add(reader);
  return () => void readers.delete(reader);
};

// The process families, read once and shared, so that every part of the page works on the same answer.
export function useFamilies(): Loaded {
  const current = useSyncExternalStore(subscribe, () => loaded);
  useEffect(loadFamilies, []);
  return current;
}
