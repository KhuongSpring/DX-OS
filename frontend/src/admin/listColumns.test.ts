// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { describe, expect, it } from "vitest";
import { inDeclaredOrder, type ListColumn } from "./listColumns";

const table = (...sources: string[]): ListColumn[] => sources.map((source, at) => ({ index: String(at), source }));
const shown = (columns: ListColumn[]) => columns.map((column) => `${column.index}:${column.source}`);

describe("inDeclaredOrder", () => {
  it("follows the model file and keeps the position each column is stored by", () => {
    const columns = table("id", "title", "amount", "status", "created_by");
    const declared = inDeclaredOrder(columns, ["created_by", "title"]);
    expect(shown(declared)).toEqual(["0:id", "4:created_by", "1:title", "2:amount", "3:status"]);
    // Without a choice in the file, an order kept from an earlier version goes back to the usual one.
    expect(inDeclaredOrder(declared, null)).toEqual(columns);
  });

  it("leaves the record code before the id", () => {
    expect(shown(inDeclaredOrder(table("code", "id", "title", "status"), ["code", "status", "title"]))).toEqual(["0:code", "1:id", "3:status", "2:title"]);
  });
});
