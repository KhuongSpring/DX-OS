// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
// The file in the editor, kept while other pages show, and the requests that save or apply it.
import * as YAML from "yaml";
import { t } from "../shell/t";
import { createDraft, saveDraft, type Draft } from "./api";
import { heldState } from "../shell/heldState";

export interface EditedDraft {
  id: number;
  revision: number;
  baseVersion: number;
  currentVersion: number;
  stale: boolean;
}

interface Origin {
  source: string;
  // The draft whose file is in the editor, if it came from one.
  draft: EditedDraft | null;
  // The running version the file was opened from.
  base: { model: string; version: number } | null;
  // The scenario of the template in the editor, kept with the draft or the model it becomes.
  scenario: string | null;
}

interface EditorFile extends Origin {
  text: string;
  // The text as it was loaded, or last saved or applied; a different text in the editor is work not yet kept.
  baseline: string;
  // Counts the files opened, so an answer that comes late is not taken for another file.
  opening: number;
  // One request at a time, also after the person has left the editor and come back.
  sending: boolean;
}

export const editorFile = heldState<EditorFile>({ text: "", baseline: "", source: "", draft: null, base: null, scenario: null, opening: 0, sending: false });

export const fileHeld = () => editorFile.get().text !== editorFile.get().baseline;

export function openFile(content: string, origin: Origin) {
  editorFile.set({ ...origin, text: content, baseline: content, opening: editorFile.get().opening + 1, sending: false });
}

// The draft as the origin of the file in the editor.
export const fromDraft = (draft: Draft): Pick<Origin, "source" | "draft"> => ({
  source: t("Bản nháp #{id}: {model}", { id: draft.id, model: draft.model }),
  draft: { id: draft.id, revision: draft.revision, baseVersion: draft.baseVersion, currentVersion: draft.currentVersion, stale: draft.stale },
});

// Sends the file and records the answer for that file only; what is written in the meantime stays unsaved.
// unchanged: the editor still holds exactly what was sent.
export async function sendFile<T>(work: (file: EditorFile) => Promise<T>, origin: (answer: T) => Partial<Origin>): Promise<{ answer: T; unchanged: boolean }> {
  const file = editorFile.get();
  const same = () => editorFile.get().opening === file.opening;
  editorFile.set({ sending: true });
  try {
    const answer = await work(file);
    if (same()) editorFile.set({ ...origin(answer), baseline: file.text });
    return { answer, unchanged: same() && !fileHeld() };
  } finally {
    if (same()) editorFile.set({ sending: false });
  }
}

// Saves into the draft the file came from, or into a new one. rebased: the writer has checked a stale draft
// against the version that runs now.
export const saveFile = (rebased = false) =>
  sendFile(
    ({ text, draft, base, scenario }) =>
      draft
        ? saveDraft(draft.id, text, draft.revision, draft.stale && rebased ? draft.currentVersion : undefined)
        : createDraft(text, writtenOn(text, base), scenario ?? undefined),
    fromDraft,
  );

// The version a new draft of this file was written on: none once it names another model than the one opened.
function writtenOn(text: string, base: Origin["base"]) {
  try {
    return base && (YAML.parse(text) as { name?: unknown } | null)?.name === base.model ? base.version : undefined;
  } catch {
    return undefined;
  }
}
