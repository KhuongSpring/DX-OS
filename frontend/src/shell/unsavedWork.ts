// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
// Work that lives only in the memory of the page. The screen that holds some registers a check; the interface
// asks it before an action that reloads the page, and the browser asks before a reload or a closed tab.
let unsavedCheck: (() => boolean) | null = null;

const ask = (event: BeforeUnloadEvent) => {
  if (hasUnsavedWork()) event.preventDefault();
};

export function guardUnsavedWork(check: () => boolean) {
  unsavedCheck = check;
  window.addEventListener("beforeunload", ask);
}

export const hasUnsavedWork = (): boolean => unsavedCheck?.() ?? false;

// For a page that has to go: the person has already answered, or the session is over.
export function leaveWithoutAsking() {
  window.removeEventListener("beforeunload", ask);
}
