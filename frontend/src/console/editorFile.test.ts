// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { beforeEach, describe, expect, it, vi } from "vitest";

const api = vi.hoisted(() => ({ createDraft: vi.fn(), saveDraft: vi.fn() }));
vi.mock("./api", () => api);

import { editorFile, fileHeld, openFile, saveFile } from "./editorFile";

const origin = { source: "file", draft: null, base: null, scenario: null };
const draft = (id: number, revision: number) => ({ id, revision, model: "m", baseVersion: 0, currentVersion: 0, stale: false });

// A save whose answer comes when the test says so.
function slowSave() {
  let answer: (value: unknown) => void = () => undefined;
  api.createDraft.mockReturnValueOnce(new Promise((resolve) => (answer = resolve)));
  openFile("name: m", origin);
  editorFile.set({ text: "name: m\n# sent" });
  const saving = saveFile();
  return { saving, answer: () => answer(draft(7, 1)) };
}

beforeEach(() => {
  api.createDraft.mockReset();
  api.saveDraft.mockReset();
});

describe("the file in the editor", () => {
  it("keeps what is written during a save as unsaved, and saves it into the same draft", async () => {
    const { saving, answer } = slowSave();
    editorFile.set({ text: "name: m\n# sent\n# later" });
    answer();
    expect((await saving).unchanged).toBe(false);
    expect(fileHeld()).toBe(true);

    api.saveDraft.mockResolvedValueOnce(draft(7, 2));
    expect((await saveFile()).unchanged).toBe(true);
    expect(api.saveDraft).toHaveBeenCalledWith(7, "name: m\n# sent\n# later", 1, undefined);
    expect(api.createDraft).toHaveBeenCalledTimes(1);
    expect(fileHeld()).toBe(false);
  });

  it("leaves a file opened during a save alone, even one with the same text", async () => {
    const { saving, answer } = slowSave();
    openFile("name: m", { ...origin, draft: draft(8, 3) });
    answer();
    expect((await saving).unchanged).toBe(false);
    expect(editorFile.get()).toMatchObject({ text: "name: m", baseline: "name: m", draft: { id: 8 } });
  });

  it("can be saved again after a save that failed", async () => {
    openFile("name: m", origin);
    editorFile.set({ text: "name: m\n# kept" });
    api.createDraft.mockRejectedValueOnce(new Error("offline"));
    await expect(saveFile()).rejects.toThrow("offline");
    expect(editorFile.get().sending).toBe(false);
    expect(fileHeld()).toBe(true);
  });
});
