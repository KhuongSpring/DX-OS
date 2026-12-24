// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { useEffect } from "react";
import { useStore } from "react-admin";

export interface ListColumn {
  // The position of the column in the table; the browser keeps a person's choice as these numbers.
  index: string;
  source?: string;
  label?: string;
}

// The columns in the order the model file names them, then the others in their usual order. The id is always shown:
// it comes first, or second after a record code.
export function inDeclaredOrder(columns: ListColumn[], declared: string[] | null): ListColumn[] {
  const place = (column: ListColumn) => Number(column.index);
  const lead = columns.find((column) => column.source === declared?.[0]);
  const rank = (column: ListColumn) => {
    if (!declared) return 0;
    if (column.source === "id") return lead && place(lead) < place(column) ? 0.5 : -1;
    const at = declared.indexOf(column.source ?? "");
    return at < 0 ? declared.length : at;
  };
  return [...columns].sort((a, b) => rank(a) - rank(b) || place(a) - place(b));
}

// Opens the list with the columns of the model file as it is now, until the person picks their own.
export function useModelColumns(resource: string, declared: string[] | null, omit: string[]) {
  const key = `preferences.${resource}.datagrid`;
  const [picked] = useStore<string[] | undefined>(`${key}.columns`);
  const [columns, setColumns] = useStore<ListColumn[]>(`${key}.availableColumns`, []);
  const [hidden, setHidden] = useStore<string[]>(`${key}.omit`, omit);
  useEffect(() => {
    if (picked) return;
    const ordered = inDeclaredOrder(columns, declared);
    if (ordered.some((column, at) => column.index !== columns[at].index)) setColumns(ordered);
    if (hidden.join() !== omit.join()) setHidden(omit);
  }, [picked, columns, declared, hidden, omit, setColumns, setHidden]);
}
