// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { describe, expect, it, vi } from "vitest";
import { prepareWrite } from "./lines";
import { preparedLines } from "./preparations";
import type { EntityMeta } from "./types";

// The request layer and the translator read the browser address when they load; the lines use neither.
vi.mock("../shell/api", () => ({ ApiError: class extends Error {}, json: () => ({}), queryString: () => "", request: () => undefined }));
vi.mock("../shell/liveChanges", () => ({ onLiveChange: () => () => undefined }));
vi.mock("../shell/t", () => ({ t: (text: string) => text, ta: (text: string) => text }));
vi.mock("./api", () => ({ MAX_UPLOAD_BYTES: 1 }));

describe("the lines an agent prepared", () => {
  const field = { name: "item", label: "Item", type: "text", required: true };
  const child = { name: "line", label: "Line", ownerVia: "claim", fields: [field] } as unknown as EntityMeta;
  const entity = { name: "claim", label: "Claim", fields: [] } as unknown as EntityMeta;
  const held = { line: [{ id: 1, version: 3, item: "Lamp" }, { id: 2, version: 5, item: "Desk" }, { id: 4, version: 1, item: "Chair" }] };

  it("are sent as it proposed them, and a line it left alone is not touched", () => {
    const change = { line: { create: [{ item: "Sofa" }], update: [{ id: 2, item: "Table" }], delete: [4] } };
    const rows = preparedLines({ _lines: change }, held, () => ({}));
    const sent = prepareWrite(entity, [child], rows, held)._write as { lines: unknown };
    expect(sent.lines).toEqual({ line: { create: [{ item: "Sofa" }], update: [{ id: 2, version: 5, item: "Table" }], delete: [4] } });
  });
});

it("adds the lines of an entity named like a property of every object to a new form", () => {
  const rows = preparedLines({ _lines: { constructor: { create: [{ name: "added" }] } } }, {}, () => ({}));
  expect(rows._lines_constructor).toEqual([{ name: "added" }]);
});
