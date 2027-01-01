// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
// The lines of a record: the records of the entities without a process that belong to it. They are
// typed on the form of the record and listed on its page.
import { createContext, useContext, useEffect, useState, type ReactNode } from "react";
import { ArrayInput, Button, Datagrid, ReferenceManyField, SimpleFormIterator, useDataProvider, useGetIdentity, useGetOne, useInput, useRecordContext, useSimpleFormIterator, type Validator } from "react-admin";
import { Box, Button as MuiButton, Card, FormHelperText, Typography } from "@mui/material";
import AddIcon from "@mui/icons-material/Add";
import AttachFileIcon from "@mui/icons-material/AttachFile";
import { Link } from "react-router-dom";
import { MAX_UPLOAD_BYTES } from "./api";
import { body, edited, type WriteRequest } from "./dataProvider";
import { newValues, startingValues } from "./defaults";
import { copied, withCalculated } from "./formula";
import { isClosed, isEditLocked, own, resourceName, type EntityMeta, type FieldMeta, type ModelMeta } from "./types";
import { t } from "../shell/t";

type Row = Record<string, unknown>;

// How many lines one form takes, as many as the API writes in one request.
const MAX_LINES = 200;

export const lineSource = (entity: string) => `_lines_${entity}`;

function belongsTo(child: EntityMeta, parent: EntityMeta) {
  return child.fields.some((field) => field.name === child.ownerVia && field.reference === parent.name);
}

// The entities whose records belong to a record of this one.
export function childEntities(model: ModelMeta, parent: EntityMeta) {
  return model.entities.filter((child) => belongsTo(child, parent));
}

// A record that only lives inside another one is reached from the page of that record, not from the menu.
export function inMenu(model: ModelMeta, entity: EntityMeta) {
  return entity.hasProcess || !model.entities.some((parent) => belongsTo(entity, parent));
}

// The child entities typed on the form of the record.
export function lineEntities(model: ModelMeta, parent: EntityMeta) {
  return childEntities(model, parent).filter((child) => !child.hasProcess && child.canWrite);
}

function AddLine({ child }: { child: EntityMeta }) {
  const { add } = useSimpleFormIterator();
  const { data: identity } = useGetIdentity();
  return (
    // Not the button of react-admin, which drops its text on a phone.
    <MuiButton size="small" startIcon={<AddIcon />} onClick={() => add(startingValues(child.fields, identity?.id as string | undefined))}>
      {t("Thêm dòng")}
    </MuiButton>
  );
}

// The file of a new line, as a small button: a drop area on every line would make a long form.
export function LineFileInput({ source, label, hint, validate }: { source: string; label: string; hint?: string; validate?: Validator }) {
  const small: Validator = (value) =>
    ((value as { rawFile?: File } | undefined)?.rawFile?.size ?? 0) > MAX_UPLOAD_BYTES
      ? t("Tệp vượt quá {limit} MB, hãy chọn tệp nhỏ hơn.", { limit: MAX_UPLOAD_BYTES / (1024 * 1024) })
      : undefined;
  const { field, fieldState, isRequired } = useInput({ source, validate: validate ? [validate, small] : small });
  const chosen = field.value as { title?: string } | undefined;
  return (
    <Box sx={{ mb: 2, minWidth: 0 }}>
      <MuiButton component="label" variant="outlined" size="small" startIcon={<AttachFileIcon />} color={fieldState.error ? "error" : "primary"} sx={{ maxWidth: "100%", textTransform: "none", height: 40 }}>
        <Box component="span" sx={{ overflow: "hidden", textOverflow: "ellipsis", whiteSpace: "nowrap" }}>
          {chosen?.title ?? (isRequired ? `${label} *` : label)}
        </Box>
        <input
          hidden
          type="file"
          onChange={(event) => {
            const file = event.target.files?.[0];
            field.onChange(file ? { rawFile: file, title: file.name } : null);
            field.onBlur();
          }}
        />
      </MuiButton>
      {(fieldState.error?.message || hint) && (
        <FormHelperText error={!!fieldState.error}>{fieldState.error?.message ?? hint}</FormHelperText>
      )}
    </Box>
  );
}

// A line that exists takes files on its own page only, so the form says so and shows what the API answers.
export function LineFileMissing({ source, label, needed }: { source: string; label: string; needed: boolean }) {
  const { fieldState } = useInput({ source });
  const problem = fieldState.error?.message;
  if (!needed && !problem) return null;
  return (
    <FormHelperText error sx={{ mb: 2 }}>
      {[problem, t("{label} *: tải tệp ở trang của dòng trước khi lưu", { label })].filter(Boolean).join(" · ")}
    </FormHelperText>
  );
}

export function LineInputs({ child, inputs }: { child: EntityMeta; inputs: ReactNode }) {
  return (
    <Box sx={{ width: "100%", mt: 1 }}>
      <Typography variant="subtitle2" sx={{ fontWeight: 700, mb: 0.5 }}>
        {child.label}
      </Typography>
      <ArrayInput source={lineSource(child.name)} label={false}>
        <SimpleFormIterator
          disableReordering
          disableClear
          addButton={<AddLine child={child} />}
          // The remove button shows without pointing at the line first.
          sx={{ "& .RaSimpleFormIterator-action": { visibility: "visible" } }}
        >
          <Box sx={{ display: "grid", columnGap: 2, width: "100%", gridTemplateColumns: "repeat(auto-fill, minmax(180px, 1fr))" }}>{inputs}</Box>
        </SimpleFormIterator>
      </ArrayInput>
    </Box>
  );
}

// The lines the record holds now, by entity; undefined until they are read.
export function useLines(model: string, lines: EntityMeta[], id: unknown) {
  const dataProvider = useDataProvider();
  const names = lines.map((child) => child.name).join();
  // Kept with what it was read for: lines read for another set or record would open the form short of rows,
  // and saving it would remove them.
  const [loaded, setLoaded] = useState<{ names: string; id: unknown; rows: Record<string, Row[]> }>();
  // biome-ignore lint/correctness/useExhaustiveDependencies: the list of entities is rebuilt on every render; their names say when it changes.
  useEffect(() => {
    if (id === undefined) return;
    let current = true;
    Promise.all(
      lines.map(async (child) => {
        const found = await dataProvider.getList(resourceName(model, child.name), {
          filter: { [child.ownerVia as string]: id },
          pagination: { page: 1, perPage: MAX_LINES },
          sort: { field: "id", order: "ASC" },
        });
        return [child.name, found.data as Row[]] as const;
      }),
    ).then(
      (entries) => current && setLoaded({ names, id, rows: Object.fromEntries(entries) }),
      () => current && setLoaded({ names, id, rows: {} }),
    );
    return () => {
      current = false;
    };
  }, [dataProvider, model, names, id]);
  return loaded && loaded.names === names && loaded.id === id ? loaded.rows : undefined;
}

// The values of a form with each total as the lines typed would leave it: what the record holds, moved by
// the lines added, changed and removed, so a line the form does not show still counts.
export function lineTotals(fields: FieldMeta[], lines: EntityMeta[], values: Row, before: Record<string, Row[]>, record: Row | undefined): Row {
  const now = { ...values };
  const saved = record?.id !== undefined;
  for (const field of fields) {
    const [, , name, column] = field.rollup?.match(/^(sum|count)\((\w+)(?:\.(\w+))?\)$/) ?? [];
    const child = lines.find((candidate) => candidate.name === name);
    const typed = child ? (values[lineSource(child.name)] as Row[] | undefined) : undefined;
    // A list that was not read, or a total the form cannot work out, keeps what the record holds.
    if (!child || (saved && !typed) || (column && copied(child.fields).has(column))) continue;
    const add = (rows: Row[]) => rows.reduce((total, row) => total + (column ? Number(withCalculated(row ?? {}, child.fields)[column]) || 0 : 1), 0);
    const held = saved ? Number(record?.[field.name]) || 0 : 0;
    now[field.name] = Math.round((held + add(typed ?? []) - add(own(before, child.name) ?? [])) * 1e6) / 1e6;
  }
  return now;
}

const LineContext = createContext<{ lines: EntityMeta[]; before: Record<string, Row[]> }>({ lines: [], before: {} });
// The lines a form has: the entities typed on it and the rows it was opened with.
export const LineValues = LineContext.Provider;

export function useTotals(fields: FieldMeta[]) {
  const { lines, before } = useContext(LineContext);
  const record = useRecordContext();
  return (values: Row) => lineTotals(fields, lines, values, before, record);
}

const chosenFile = (value: unknown) => (value as { rawFile?: File } | null | undefined)?.rawFile;

// Turns the values of a form into what one request writes: the lines added, changed and removed
// compared with those the form was opened with, and the files chosen.
export function prepareWrite(entity: EntityMeta, lines: EntityMeta[], data: Row, before: Record<string, Row[]> = {}): Row {
  const write: WriteRequest = { lines: {}, files: [], rows: {} };
  entity.fields
    .filter((field) => field.type === "file")
    .forEach((field) => {
      const file = chosenFile(data[field.name]);
      if (file) write.files.push([field.name, file]);
    });
  lines.forEach((child) => {
    // A list that was not read is left alone.
    const typed = data[lineSource(child.name)] as Row[] | undefined;
    if (!typed) return;
    const old = new Map((own(before, child.name) ?? []).map((row) => [row.id, row]));
    const change = { create: [] as Row[], update: [] as Row[], delete: [] as unknown[] };
    const at = { create: [] as number[], update: [] as number[] };
    typed.forEach((row, index) => {
      const values = body(child, row ?? {});
      delete values[child.ownerVia as string];
      const original = old.get(row?.id);
      if (!original) {
        child.fields
          .filter((field) => field.type === "file")
          .forEach((field) => {
            const file = chosenFile(row?.[field.name]);
            if (file) write.files.push([`${child.name}.${change.create.length}.${field.name}`, file]);
          });
        at.create.push(index);
        change.create.push(newValues(child.fields, values));
        return;
      }
      old.delete(row.id);
      const earlier = body(child, original);
      delete earlier[child.ownerVia as string];
      if (JSON.stringify(values) !== JSON.stringify(earlier)) {
        at.update.push(index);
        change.update.push({ id: row.id, version: original.version, ...edited(child, values, earlier) });
      }
    });
    change.delete = [...old.keys()];
    if (change.create.length + change.update.length + change.delete.length > 0) {
      write.lines[child.name] = change;
      write.rows[child.name] = at;
    }
  });
  return { ...data, _write: write };
}

// What the records above a line say: whether the one that rules it is final, and whether its lock holds who
// writes the line. A line of a line reads the same one. undefined until the records above are read.
export type Above = { final: boolean; holds: (writer: EntityMeta) => boolean };
const FREE: Above = { final: false, holds: () => false };

export function useRecordsAbove(model: ModelMeta, entity: EntityMeta, record: Row | undefined): Above | undefined {
  const dataProvider = useDataProvider();
  const { data: identity } = useGetIdentity();
  const me = identity?.id as string | undefined;
  const [ruling, setRuling] = useState<{ entity: EntityMeta; record: Row } | null>();
  const owned = !entity.hasProcess && !!entity.ownerVia;
  const first = owned ? record?.[entity.ownerVia as string] : undefined;
  const linked = owned && first !== null && first !== undefined;
  const reference = entity.fields.find((field) => field.name === entity.ownerVia)?.reference;
  // The record above is a query, so it is read again whenever the page is, and the records over it with it.
  const above = useGetOne(resourceName(model.name, reference ?? entity.name), { id: first as number }, { enabled: linked, retry: false });
  // biome-ignore lint/correctness/useExhaustiveDependencies: only the record above and the entity decide the answer; the other values are rebuilt on every render.
  useEffect(() => {
    if (!linked || above.isPending) return;
    let current = true;
    const walk = async () => {
      let parent = model.entities.find((candidate) => candidate.name === reference);
      let values = above.data as Row | undefined;
      for (let step = 0; step < model.entities.length && parent && values; step++) {
        const child: EntityMeta = parent;
        if (child.hasProcess) return { entity: child, record: values };
        const id = child.ownerVia ? values[child.ownerVia] : undefined;
        if (id === null || id === undefined) return null;
        const next = child.fields.find((field) => field.name === child.ownerVia)?.reference;
        parent = model.entities.find((candidate) => candidate.name === next);
        if (parent) values = (await dataProvider.getOne(resourceName(model.name, parent.name), { id: id as number })).data as Row;
      }
      return null;
    };
    walk().then(
      (result) => current && setRuling(result),
      // A record above that cannot be read is left to the API to judge.
      () => current && setRuling(null),
    );
    return () => {
      current = false;
    };
  }, [dataProvider, linked, first, entity.name, model.name, above.data, above.dataUpdatedAt, above.isPending]);
  if (!linked || ruling === null) return FREE;
  if (ruling === undefined) return undefined;
  const final = isClosed(ruling.entity, ruling.record);
  return { final, holds: (writer) => !final && isEditLocked(ruling.entity, ruling.record, writer, me) };
}

// The child records of a record, one card for each entity.
export function ChildPanels({ model, entity, columns }: { model: ModelMeta; entity: EntityMeta; columns: (child: EntityMeta) => ReactNode }) {
  const record = useRecordContext();
  const above = useRecordsAbove(model, entity, record);
  const { data: identity } = useGetIdentity();
  const me = identity?.id as string | undefined;
  if (!record) return null;
  const final = isClosed(entity, record) || !!above?.final;
  // Lines of a record the person can change are added on its edit form.
  const editable = entity.canWrite && !!above && !final && !above.holds(entity) && !isEditLocked(entity, record, entity, me);
  return (
    <>
      {childEntities(model, entity).map((child) => {
        const resource = resourceName(model.name, child.name);
        // A line is held by the lock as its own writer is, whoever the writer of the record is.
        // A final record takes only the lines their entity adds after closing; the lock does not come into it.
        const held = !final && (isEditLocked(entity, record, child, me) || !!above?.holds(child));
        const adds = child.canWrite && (child.hasProcess || (!!above && !held && (final ? child.addsAfterClose : !editable)));
        const preset = encodeURIComponent(JSON.stringify({ [child.ownerVia as string]: record.id }));
        return (
          <Card key={child.name} sx={{ p: 2.5 }}>
            <Box sx={{ display: "flex", alignItems: "center", justifyContent: "space-between", gap: 1, mb: 1 }}>
              <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
                {child.label}
              </Typography>
              {adds && (
                <Button component={Link} to={`/${resource}/create?source=${preset}`} label={t("Thêm")}>
                  <AddIcon />
                </Button>
              )}
            </Box>
            <Box sx={{ overflowX: "auto" }}>
              <ReferenceManyField reference={resource} target={child.ownerVia as string} perPage={MAX_LINES} sort={{ field: "id", order: "ASC" }}>
                <Datagrid
                  rowClick="show"
                  bulkActionButtons={false}
                  empty={
                    <Typography variant="body2" color="text.secondary">
                      {t("Chưa có dòng nào.")}
                    </Typography>
                  }
                >
                  {columns(child)}
                </Datagrid>
              </ReferenceManyField>
            </Box>
          </Card>
        );
      })}
    </>
  );
}
