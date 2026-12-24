// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { useState } from "react";
import { Menu, MenuItem } from "@mui/material";
import DownloadOutlinedIcon from "@mui/icons-material/DownloadOutlined";
import { Button, useDataProvider, useListContext, useNotify, useResourceContext } from "react-admin";
import { peopleByIds } from "./api";
import { download, toCsv } from "./csvExport";
import { allStates, optionLabel, resourceName, splitResource, type EntityMeta, type FieldMeta } from "./types";
import { formatDateTime } from "../shell/format";
import { t } from "../shell/t";

// A list is written out through the same calls the screen makes, so a person gets the rows they may see.
const PAGE = 200;
const MAX_ROWS = 10000;
// A request the gateway refuses for lack of quota (429) is asked again after these waits, which end after the minute
// its quota counts over; a request that is still refused ends the export.
const WAITS = [3000, 10000, 20000, 30000];

type Row = Record<string, unknown>;

const refused = (error: unknown) => (error as { status?: number } | null)?.status === 429;

async function untilAccepted<T>(call: () => Promise<T>, waiting: () => void): Promise<T> {
  for (let attempt = 0; ; attempt += 1) {
    try {
      return await call();
    } catch (error) {
      if (!refused(error) || attempt >= WAITS.length) throw error;
      waiting();
      await new Promise((resolve) => setTimeout(resolve, WAITS[attempt]));
    }
  }
}

// Exports the rows of the list with its filters and sort, as a CSV file a spreadsheet can open.
interface Props {
  entity: EntityMeta;
  units: Record<string, string>;
  lines?: EntityMeta[];
  // The field that names a record of an entity, for the columns that refer to one.
  titleOf: (entity: string) => string;
}

export default function ExportCsvButton({ entity, units, lines = [], titleOf }: Props) {
  const resource = useResourceContext() ?? "";
  const { filterValues, sort } = useListContext();
  const dataProvider = useDataProvider();
  const notify = useNotify();
  const [busy, setBusy] = useState(false);
  // With lines, the button asks first whether to write the records alone or with one kind of line.
  const [asking, setAsking] = useState<HTMLElement | null>(null);

  const run = async (child?: EntityMeta) => {
    setAsking(null);
    setBusy(true);
    let told = false;
    const waiting = () => {
      if (told) return;
      told = true;
      notify(t("Hệ thống đang giới hạn tốc độ, đang chờ để xuất tiếp"), { type: "info" });
    };
    try {
      const rows: Row[] = [];
      let total = 0;
      for (let page = 1; rows.length < MAX_ROWS; page += 1) {
        const result = await untilAccepted(() => dataProvider.getList(resource, { pagination: { page, perPage: PAGE }, sort, filter: filterValues }), waiting);
        total = result.total ?? 0;
        rows.push(...(result.data as Row[]));
        if (result.data.length < PAGE || rows.length >= total) break;
      }
      const records = rows.slice(0, MAX_ROWS);
      const found = child ? await linesOf(child, records, waiting) : new Map<unknown, Row[]>();
      // One row for each line, with its record repeated; a record without lines keeps one row.
      const joined = records.flatMap((row) => (child ? (found.get(row.id) ?? [undefined]) : [undefined]).map((line) => ({ row, line })));
      const kept = joined.slice(0, MAX_ROWS);
      const fields = entity.fields.filter((field) => field.type !== "file");
      const childFields = child?.fields.filter((field) => field.type !== "file" && field.name !== child.ownerVia) ?? [];
      const people = (list: FieldMeta[]) => list.filter((field) => field.type === "user").map((field) => field.name);
      const { names, missing } = await personNames(
        [
          ...records.flatMap((row) => ["created_by", ...people(fields)].map((name) => row[name])),
          ...kept.flatMap(({ line }) => people(childFields).map((name) => line?.[name])),
        ],
        waiting,
      );
      const referred = await recordNames(
        [
          { fields, rows: records },
          { fields: childFields, rows: kept.flatMap(({ line }) => (line ? [line] : [])) },
        ],
        waiting,
      );
      const stateLabel = (status: unknown) => t(allStates(entity).find((state) => state.name === status)?.label ?? String(status ?? ""));
      const header = [
        t("Mã"),
        ...fields.map((field) => field.label),
        ...(entity.hasProcess ? [t("Trạng thái")] : []),
        t("Người tạo"),
        t("Tạo lúc"),
        t("Cập nhật lúc"),
        ...childFields.map((field) => `${child?.label}: ${field.label}`),
      ].map((text) => ({ text }));
      const cell = (field: FieldMeta, value: unknown): { text: string; keepAsIs?: boolean } => {
        if (value === null || value === undefined) return { text: "" };
        if (field.multiple && Array.isArray(value)) {
          const name = (item: unknown) => (field.type === "reference" ? (referred[`${field.reference}/${item}`] ?? String(item)) : optionLabel(field, item, units));
          return { text: value.map(name).join("; ") };
        }
        switch (field.type) {
          case "boolean":
            return { text: value === true ? t("Có") : t("Không") };
          case "datetime":
            return { text: formatDateTime(String(value)) };
          case "number":
            return { text: String(value), keepAsIs: true };
          case "unit":
            return { text: optionLabel(field, value, units) };
          case "user":
            return { text: names[String(value)] ?? String(value) };
          case "reference":
            return { text: referred[`${field.reference}/${value}`] ?? String(value) };
          default:
            return { text: String(value) };
        }
      };
      const body = kept.map(({ row, line }) => [
        { text: String(row.id ?? ""), keepAsIs: true },
        ...fields.map((field) => cell(field, row[field.name])),
        ...(entity.hasProcess ? [{ text: stateLabel(row.status) }] : []),
        { text: row.created_by ? (names[String(row.created_by)] ?? String(row.created_by)) : "" },
        { text: row.created_at ? formatDateTime(String(row.created_at)) : "" },
        { text: row.updated_at ? formatDateTime(String(row.updated_at)) : "" },
        ...childFields.map((field) => cell(field, line?.[field.name])),
      ]);
      const name = child ? `${entity.name}-${child.name}` : entity.name;
      download(`${name}-${new Date().toISOString().slice(0, 10)}.csv`, toCsv([header, ...body]));
      const cut = total > records.length || joined.length > kept.length;
      const written = new Set(kept.map(({ row }) => row.id)).size;
      const done = cut ? t("Đã xuất {n} hồ sơ đầu tiên trong {total}", { n: written, total }) : t("Đã xuất {n} hồ sơ", { n: written });
      notify(missing ? `${done}. ${t("Một số tên người không tra được nên được ghi bằng mã.")}` : done, { type: cut || missing ? "warning" : "success" });
    } catch (error) {
      notify(error instanceof Error ? error.message : t("Không xử lý được"), { type: "error" });
    } finally {
      setBusy(false);
    }
  };

  // The lines of the records, asked for a hundred records at a time, by the record they belong to.
  const linesOf = async (child: EntityMeta, records: Row[], waiting: () => void) => {
    const childResource = resourceName(splitResource(resource).model, child.name);
    const via = child.ownerVia as string;
    const found = new Map<unknown, Row[]>();
    let count = 0;
    for (let start = 0; start < records.length && count < MAX_ROWS; start += 100) {
      const ids = records.slice(start, start + 100).map((row) => row.id);
      for (let page = 1; count < MAX_ROWS; page += 1) {
        const result = await untilAccepted(
          () => dataProvider.getList(childResource, { pagination: { page, perPage: PAGE }, sort: { field: "id", order: "ASC" }, filter: { [via]: ids } }),
          waiting,
        );
        for (const line of result.data as Row[]) found.set(line[via], [...(found.get(line[via]) ?? []), line]);
        count += result.data.length;
        if (result.data.length < PAGE) break;
      }
    }
    return found;
  };

  // The names of the records the reference columns point to, by entity and id. A record that cannot be read stays
  // written as its id, as on screen.
  const recordNames = async (tables: { fields: FieldMeta[]; rows: Row[] }[], waiting: () => void) => {
    const wanted = new Map<string, Set<unknown>>();
    for (const { fields, rows } of tables) {
      for (const field of fields.filter((candidate) => candidate.type === "reference" && candidate.reference)) {
        const ids = wanted.get(field.reference as string) ?? new Set();
        for (const row of rows) {
          const held = row[field.name];
          if (Array.isArray(held)) for (const id of held) ids.add(id);
          else if (held != null) ids.add(held);
        }
        wanted.set(field.reference as string, ids);
      }
    }
    const found: Record<string, string> = {};
    for (const [target, set] of wanted) {
      const ids = [...set];
      const title = titleOf(target);
      for (let start = 0; start < ids.length; start += PAGE) {
        try {
          const result = await untilAccepted(
            () => dataProvider.getMany(resourceName(splitResource(resource).model, target), { ids: ids.slice(start, start + PAGE) as number[] }),
            waiting,
          );
          for (const record of result.data as Row[]) if (record[title] != null) found[`${target}/${record.id}`] = String(record[title]);
        } catch {
          break;
        }
      }
    }
    return found;
  };

  return (
    <>
      <Button label={t("Xuất CSV")} disabled={busy} onClick={(event) => (lines.length > 0 ? setAsking(event.currentTarget) : run())}>
        <DownloadOutlinedIcon />
      </Button>
      <Menu anchorEl={asking} open={asking !== null} onClose={() => setAsking(null)}>
        <MenuItem onClick={() => run()}>{t("Chỉ hồ sơ")}</MenuItem>
        {lines.map((child) => (
          <MenuItem key={child.name} onClick={() => run(child)}>
            {t("Kèm {what}", { what: child.label })}
          </MenuItem>
        ))}
      </Menu>
    </>
  );
}

// The names of the people a user field holds, looked up fifty at a time. A lookup that still fails leaves those people
// written as their ids, and the export says so.
async function personNames(held: unknown[], waiting: () => void): Promise<{ names: Record<string, string>; missing: boolean }> {
  const ids = [...new Set(held.filter((id): id is string => typeof id === "string" && id !== ""))];
  const names: Record<string, string> = {};
  let missing = false;
  for (let start = 0; start < ids.length; start += 50) {
    const chunk = ids.slice(start, start + 50);
    try {
      (await untilAccepted(() => peopleByIds(chunk), waiting)).forEach((person) => {
        names[person.id] = person.name;
      });
    } catch {
      missing = true;
    }
  }
  return { names, missing };
}
