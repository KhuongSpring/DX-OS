// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { Fragment, useCallback, useEffect, useRef, useState } from "react";
import {
  Autocomplete,
  Avatar,
  Box,
  Alert,
  Button,
  Card,
  Chip,
  createFilterOptions,
  Dialog,
  DialogActions,
  DialogContent,
  DialogContentText,
  DialogTitle,
  IconButton,
  TextField as MuiTextField,
  Tooltip,
  Typography,
  type ButtonProps,
} from "@mui/material";
import AttachFileIcon from "@mui/icons-material/AttachFile";
import DeleteOutlineIcon from "@mui/icons-material/DeleteOutline";
import SmartToyOutlinedIcon from "@mui/icons-material/SmartToyOutlined";
import UploadFileIcon from "@mui/icons-material/UploadFile";
import { EditButton, useGetIdentity, useNotify, useRecordContext, useRefresh } from "react-admin";
import { ApiError } from "../shell/api";
import { translateBackend } from "../shell/backendMessages";
import { formatDateTime, timeAgo } from "../shell/format";
import { onLiveChange } from "../shell/liveChanges";
import { StatusChip, TONES } from "./StatusChip";
import { conditionMet, conditionText, missingFields } from "./condition";
import { useNames } from "./people";
import { useServerClock } from "./serverClock";
import { MAX_UPLOAD_BYTES, assignRecord, fileLink, listApprovals, listDesignation, listEvents, listFiles, listHandlers, preparationSettled, removeFile, takeAction, uploadFile } from "./api";
import type { EscalationLevel } from "../console/api";
import { type AttachmentItem, type EntityMeta, type Waiting, type FieldMeta, isClosed, isEditLocked, opensAt, own, type Person, type Preparation, type ProcessAction, processOf, type RecordEvent } from "./types";
import { t, ta } from "../shell/t";

interface Props {
  model: string;
  entity: EntityMeta;
}

const message = (error: unknown) => (error instanceof Error ? error.message : t("Không xử lý được"));

// The API answers 409 when the record or the model is no longer the one the screen read, so the screen reads it again.
const changed = (error: unknown) => error instanceof ApiError && error.status === 409;

// A titled card; a panel that has nothing to show returns null before it gets here.
export function Section({ title, action, children }: { title: string; action?: JSX.Element; children: React.ReactNode }) {
  return (
    <Card sx={{ p: 2.5 }}>
      <Box sx={{ display: "flex", alignItems: "center", justifyContent: "space-between", mb: 1.5 }}>
        <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
          {title}
        </Typography>
        {action}
      </Box>
      {children}
    </Card>
  );
}

// A decision reads by what it leads to: approving is the main button, rejecting is red.
function actionStyle(action: ProcessAction): Pick<ButtonProps, "variant" | "color"> {
  const tone = TONES[action.to];
  const color = tone === "success" || tone === "error" || tone === "warning" ? tone : "primary";
  return { variant: tone === "success" ? "contained" : "outlined", color };
}

// Withdrawing ends the record for good, so it asks for a confirmation and takes an optional reason.
const WITHDRAW = "withdraw";

// Sent after an action, which can add an agreement or a history row without changing the record.
const ACTION_TAKEN = "dxos:action-taken";

function useActionTick(): number {
  const [tick, setTick] = useState(0);
  useEffect(() => {
    const bump = () => setTick((value) => value + 1);
    window.addEventListener(ACTION_TAKEN, bump);
    return () => window.removeEventListener(ACTION_TAKEN, bump);
  }, []);
  return tick;
}

export interface Loaded<T> {
  data: T;
  failed: boolean;
  retry: () => void;
}

// What a call answers for the record shown; the moment is what the answer depends on, such as the version.
// An answer that comes after the record, the moment or an action has moved on is dropped.
function useLoaded<T>(id: number | string | undefined, moment: unknown, empty: T, load: () => Promise<T>): Loaded<T> {
  const [data, setData] = useState<T>(empty);
  const [failed, setFailed] = useState(false);
  const [attempt, setAttempt] = useState(0);
  const tick = useActionTick();
  // biome-ignore lint/correctness/useExhaustiveDependencies: the call is made again when the record, the moment, an action or a retry changes
  useEffect(() => {
    if (id === undefined) return;
    void tick;
    let current = true;
    setFailed(false);
    load().then(
      (value) => current && setData(value),
      () => {
        if (!current) return;
        setData(empty);
        setFailed(true);
      },
    );
    return () => {
      current = false;
    };
  }, [id, moment, tick, attempt]);
  return { data: id === undefined ? empty : data, failed: id !== undefined && failed, retry: () => setAttempt((value) => value + 1) };
}

// What the actions that need several parties still wait for; a process without one is not asked.
// An agreement leaves the version as it was but adds a line to the history, so more lines ask again.
export function useApprovals(model: string, entity: EntityMeta, historyLines: number | undefined): Loaded<Waiting[]> {
  const record = useRecordContext();
  const needed = processOf(entity, record)?.actions.some((action) => (action.approvals?.length ?? 0) > 0) === true;
  return useLoaded(needed ? record?.id : undefined, `${record?.version}/${historyLines}`, [], () => listApprovals(model, entity.name, record?.id as number));
}

// Who has agreed to an action that needs several parties and who is still awaited.
export function ApprovalsPanel({ approvals }: { approvals: Loaded<Waiting[]> }) {
  const { data: waiting, failed, retry } = approvals;
  const names = useNames(waiting.flatMap((item) => item.parties.flatMap((party) => (party.expected && !party.done ? [party.expected] : []))));
  if (failed) {
    return (
      <Section title={t("Các bên cần đồng ý")}>
        <Alert
          severity="warning"
          action={
            <Button color="inherit" size="small" onClick={retry}>
              {t("Thử lại")}
            </Button>
          }
        >
          {t("Không tải được các bên cần đồng ý.")}
        </Alert>
      </Section>
    );
  }
  if (waiting.length === 0) return null;
  return (
    <Section title={t("Các bên cần đồng ý")}>
      <Box sx={{ display: "grid", gap: 1.5 }}>
        {waiting.map((item) => (
          <Box key={item.action}>
            <Typography variant="body2" sx={{ fontWeight: 600, mb: 0.5 }}>
              {ta(item.label)}
            </Typography>
            {item.parties.map((party) => (
              <Typography key={party.party} variant="body2" color={party.done ? "text.primary" : "text.secondary"}>
                {party.done
                  ? t("{party}: {name} đã đồng ý, {when}", { party: party.label, name: party.name ?? "", when: timeAgo(party.at ?? "") })
                  : party.expected
                    ? t("{party}: đang chờ {name}", { party: party.label, name: names[party.expected] ?? party.expected })
                    : t("{party}: đang chờ", { party: party.label })}
              </Typography>
            ))}
          </Box>
        ))}
      </Box>
    </Section>
  );
}

// Whether the signed-in user may take each action of the record's state that names a user field, by
// action; an action not in it has not been answered yet.
function useDesignation(model: string, entity: EntityMeta): Loaded<Record<string, boolean>> {
  const record = useRecordContext();
  const needed = processOf(entity, record)?.actions.some((action) => action.byField) === true;
  return useLoaded(needed ? record?.id : undefined, record?.version, {} as Record<string, boolean>, () =>
    listDesignation(model, entity.name, record?.id as number).then((items) => Object.fromEntries(items.map((item) => [item.action, item.allowed]))),
  );
}

// The actions of the process the signed-in user can take on this record now, and the one whose note is being written.
export function useSteps(model: string, entity: EntityMeta, approvals: Loaded<Waiting[]>) {
  const record = useRecordContext();
  const { data: identity } = useGetIdentity();
  // The action whose note is being written, and the version of the record it was opened on: a change that comes
  // behind the dialog has not been seen, so the decision must be refused rather than taken for the new version.
  // preparation is what the agent of the person prepared for it.
  const [writing, setWriting] = useState<{ action: ProcessAction; version: unknown; preparation?: { id?: number; note: string } } | null>(null);
  // Held here, since a step can be opened from outside the buttons and what is sent clears the notes.
  const [busy, setBusy] = useState(false);
  // The notes by action, kept until an action is taken: the record may have to be read again before that. What an agent
  // wrote is kept under the name of its preparation, so it is never sent as a note the person wrote.
  const [notes, setNotes] = useState<Record<string, string>>({});
  const process = processOf(entity, record);
  const now = useServerClock(process?.actions.map((action) => opensAt(entity, action, record)) ?? []);
  const { data: waiting } = approvals;
  const { data: designation, failed: designationFailed, retry: retryDesignation } = useDesignation(model, entity);
  const me = identity?.id;
  // Only a clear no hides the button, so a server that does not answer this yet still judges the action itself.
  const awaited = (action: ProcessAction) => waiting.some((item) => item.action === action.name && item.awaitsCaller !== false);
  const allowed = (record ? (process?.actions ?? []) : []).filter((action) => {
    if (!record || !process || !action.from.includes(record.status) || opensAt(entity, action, record) > now) return false;
    if (action.by === "OWNER") return record.created_by === me;
    if (!entity.canHandle || entity.handlerActions?.includes(action.name) === false) return false;
    if (!process.allowSelfDecision && record.created_by === me) return false;
    // The person named in a field of the record takes the action; while it is empty, or the person no
    // longer holds the role, anyone with the role does, as the server answers.
    if (action.byField && !(own(designation, action.name) ?? (!record[action.byField] || record[action.byField] === me))) return false;
    if ((action.approvals?.length ?? 0) > 0) return awaited(action);
    return !record.assignee || record.assignee === me;
  });
  // Opens the note of a step as the agent of the person wrote it.
  const open = (action: ProcessAction, preparation: Preparation) => {
    const note = `${preparation.id}@${preparation.updatedAt}`;
    setNotes((held) => ({ ...held, [note]: held[note] ?? preparation.note ?? "" }));
    setWriting({ action, version: record?.version, preparation: { id: preparation.id, note } });
  };
  return { allowed, designationFailed, retryDesignation, writing, setWriting, notes, setNotes, busy, setBusy, open };
}

export function ActionButtons({ model, entity, approvals, steps, canFill }: Props & {
  approvals: Loaded<Waiting[]>;
  steps: ReturnType<typeof useSteps>;
  canFill?: boolean;
}) {
  const record = useRecordContext();
  const notify = useNotify();
  const refresh = useRefresh();
  const { allowed, designationFailed, retryDesignation, writing, setWriting, notes, setNotes, busy, setBusy } = steps;
  const { failed: approvalsFailed, retry: retryApprovals } = approvals;
  if (!record || !processOf(entity, record)) return null;

  // What the actions this user could take still wait for, by label, to point at the edit form.
  const fill = [...new Set(allowed.flatMap((action) => missingFields(action, entity.fields, record).map((field) => field.label)))];

  const noteFor = writing?.action;
  const noteKey = writing?.preparation?.note ?? noteFor?.name ?? "";
  const note = notes[noteKey] ?? "";
  const closeNote = () => setWriting(null);

  const send = async (action: ProcessAction, version: unknown, text?: string, preparation?: number) => {
    setBusy(true);
    try {
      await takeAction(model, entity.name, record.id, action.name, text, { version, modelVersion: entity.modelVersion }, preparation);
      notify(t("{action}: xong", { action: ta(action.label) }), { type: "success" });
      window.dispatchEvent(new Event(ACTION_TAKEN));
      if (preparation !== undefined) preparationSettled();
      closeNote();
      setNotes({});
      refresh();
    } catch (error) {
      notify(message(error), { type: "error" });
      if (preparation !== undefined) preparationSettled();
      if (changed(error)) {
        closeNote();
        refresh();
      } else if (error instanceof ApiError && error.status === 404) {
        // The preparation is gone; its note stays, to be sent as one the person wrote.
        setWriting((held) => held && { ...held, preparation: held.preparation && { note: held.preparation.note } });
      }
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      {allowed.map((action) => {
        const waiting = !conditionMet(action.when, record);
        const missing = missingFields(action, entity.fields, record);
        const button = (
          // biome-ignore lint/correctness/useJsxKeyInIterable: the key is set on the wrapper that holds the button
          <Button
            {...actionStyle(action)}
            sx={{ ml: 1 }}
            disabled={busy || waiting || missing.length > 0}
            onClick={() => (action.needsNote || action.name === WITHDRAW ? setWriting({ action, version: record.version }) : void send(action, record.version))}
          >
            {ta(action.label)}
          </Button>
        );
        if (missing.length > 0) {
          return (
            <Tooltip key={action.name} title={t("Còn thiếu: {fields}", { fields: missing.map((field) => field.label).join(", ") })}>
              {/* biome-ignore lint/a11y/noNoninteractiveTabindex: a disabled button takes no focus, so the wrapper opens the note of the missing fields from the keyboard */}
              <span tabIndex={0}>{button}</span>
            </Tooltip>
          );
        }
        return waiting && action.when ? (
          <Tooltip key={action.name} title={t("Chỉ thực hiện khi {condition}", { condition: conditionText(action.when, entity.fields) })}>
            <span>{button}</span>
          </Tooltip>
        ) : (
          <Fragment key={action.name}>{button}</Fragment>
        );
      })}
      {(approvalsFailed || designationFailed) && (
        <Tooltip title={t("Không tải được ai được thực hiện hành động; bấm để thử lại.")}>
          <Button
            color="warning"
            sx={{ ml: 1 }}
            onClick={() => {
              retryApprovals();
              retryDesignation();
            }}
          >
            {t("Thử lại")}
          </Button>
        </Tooltip>
      )}
      {canFill && fill.length > 0 && (
        <Tooltip title={t("Còn thiếu: {fields}", { fields: fill.join(", ") })}>
          <span>
            <EditButton label={t("Điền trường còn thiếu")} />
          </span>
        </Tooltip>
      )}
      <Dialog open={writing !== null} onClose={closeNote} fullWidth>
        <DialogTitle>{noteFor ? ta(noteFor.label) : null}</DialogTitle>
        <DialogContent>
          {noteFor?.name === WITHDRAW && (
            <DialogContentText sx={{ mb: 2 }}>{t("Hồ sơ đã rút lại sẽ dừng xử lý và không nộp lại được.")}</DialogContentText>
          )}
          <MuiTextField
            autoFocus
            fullWidth
            multiline
            minRows={3}
            label={noteFor?.needsNote ? t("Ghi chú") : noteFor?.name === WITHDRAW ? t("Lý do (không bắt buộc)") : t("Ghi chú (không bắt buộc)")}
            helperText={writing?.preparation !== undefined && note ? t("Agent của bạn viết ghi chú này; sửa lại trước khi gửi nếu cần.") : undefined}
            value={note}
            onChange={(event) => noteFor && setNotes({ ...notes, [noteKey]: event.target.value })}
          />
        </DialogContent>
        <DialogActions>
          <Button onClick={closeNote}>{t("Hủy")}</Button>
          <Button
            disabled={busy || (noteFor?.needsNote === true && !note.trim())}
            onClick={() => writing && void send(writing.action, writing.version, note.trim() || undefined, writing.preparation?.id)}
          >
            {noteFor?.name === WITHDRAW ? t("Rút lại") : writing?.preparation !== undefined && noteFor ? ta(noteFor.label) : t("Gửi")}
          </Button>
        </DialogActions>
      </Dialog>
    </>
  );
}

// Only this many matches are drawn, so a list of thousands of people stays quick; typing narrows it.
const FIRST_PEOPLE = createFilterOptions<Person>({ limit: 50 });

// Who holds this record, for the users who can assign it.
export function AssignPanel({ model, entity }: Props) {
  const record = useRecordContext();
  const { data: identity } = useGetIdentity();
  const notify = useNotify();
  const refresh = useRefresh();
  const [people, setPeople] = useState<Person[]>([]);
  const closed = isClosed(entity, record);
  const id = record?.id;

  useEffect(() => {
    if (entity.canAssign && id !== undefined && !closed) {
      listHandlers(model, entity.name, id).then(setPeople, () => setPeople([]));
    }
  }, [model, entity.name, entity.canAssign, id, closed]);

  if (!record || !entity.canAssign || closed) return null;

  const assign = async (assignee: string | null) => {
    try {
      await assignRecord(model, entity.name, record.id, assignee, { version: record.version, modelVersion: entity.modelVersion });
      refresh();
    } catch (error) {
      notify(message(error), { type: "error" });
      if (changed(error)) refresh();
    }
  };

  const me = identity?.id;
  const holder = people.find((person) => person.id === record.assignee)?.name;
  const canClaim = people.some((person) => person.id === me) && record.assignee !== me;
  return (
    <Section title={t("Người xử lý")}>
      <Box sx={{ display: "flex", alignItems: "center", gap: 1.5, mb: 2 }}>
        <Avatar sx={{ width: 36, height: 36, bgcolor: record.assignee ? "primary.main" : "action.disabledBackground" }}>
          {record.assignee ? (holder ?? "?").charAt(0).toUpperCase() : "–"}
        </Avatar>
        <Box>
          <Typography sx={{ fontWeight: 600 }}>{record.assignee ? (holder ?? t("Đã giao")) : t("Chưa giao ai")}</Typography>
          <Typography variant="caption" color="text.secondary">
            {record.assignee ? t("Đang giữ hồ sơ này") : t("Cả vai xử lý đều nhận được")}
          </Typography>
        </Box>
      </Box>
      <Box sx={{ display: "flex", gap: 1, alignItems: "center", flexWrap: "wrap" }}>
        {canClaim && (
          <Button variant="contained" onClick={() => assign(String(me))}>
            {t("Nhận việc")}
          </Button>
        )}
        <Autocomplete<Person>
          size="small"
          sx={{ minWidth: 200, flex: 1 }}
          options={people}
          value={people.find((person) => person.id === record.assignee) ?? null}
          filterOptions={FIRST_PEOPLE}
          getOptionLabel={(person) => person.name}
          isOptionEqualToValue={(a, b) => a.id === b.id}
          onChange={(_, person) => person && assign(person.id)}
          noOptionsText={t("Không có ai khớp")}
          renderInput={(params) => <MuiTextField {...params} label={t("Giao cho")} placeholder={t("Gõ tên để tìm")} />}
        />
        {record.assignee && <Button onClick={() => assign(null)}>{t("Bỏ giao")}</Button>}
      </Box>
    </Section>
  );
}

// A label for each line the platform writes itself; the names are HISTORY_NAMES of ProcessSyntax.java.
// Read by the action names of a model, so nothing is inherited: an action may be named "constructor".
export const EVENT_LABELS: Record<string, string> = Object.assign(Object.create(null), {
  created: t("Tạo hồ sơ"),
  updated: t("Sửa thông tin"),
  deleted: t("Xóa"),
  assigned: t("Giao việc"),
  file_added: t("Thêm tệp"),
  file_removed: t("Gỡ tệp"),
  due_soon: t("Sắp đến hạn xử lý"),
  overdue: t("Quá hạn xử lý"),
  completion_skipped: t("Bỏ qua hành động hoàn tất"),
  auto_closed: t("Tự đóng do người nộp chưa xác nhận"),
  escalated: t("Báo leo thang do quá hạn"),
  lines_changed: t("Sửa dòng"),
  approval: t("Đồng ý"),
  check_denied: t("Dịch vụ kiểm tra từ chối"),
  check_unavailable: t("Không hỏi được dịch vụ kiểm tra"),
  check_skipped: t("Đi tiếp không qua dịch vụ kiểm tra"),
} satisfies Record<string, string>);

const OPERATION_LABEL: Record<string, string> = {
  add_to_group: t("Thêm vào nhóm"),
  remove_from_group: t("Gỡ khỏi nhóm"),
};

// Who an escalation told and which notice of its level it was, from the "level:round" the backend records.
export function escalatedDetail(detail: string, levels: EscalationLevel[]): string | null {
  const match = /^(\d+):(\d+)$/.exec(detail);
  if (!match) return null;
  const level = Number(match[1]);
  const round = Number(match[2]) + 1;
  const step = levels[level - 1];
  const roles = (step?.toLabels ?? step?.to)?.join(", ") ?? "";
  if (!step) return t("Cấp {level}, lần {round}", { level, round });
  return step.times > 1
    ? t("Báo {roles}: cấp {level}, lần {round}/{times}", { roles, level, round, times: step.times })
    : t("Báo {roles}: cấp {level}", { roles, level });
}

// Why a completion action was skipped, as the backend records it: "<operation> skipped: the record has no <what>".
export function skippedReason(detail: string, fieldLabel: (name: string) => string): string {
  const match = /^(\S+) skipped: the record has no (?:user in field (\S+)|group in field (\S+)|group)$/.exec(detail);
  if (!match) return translateBackend(detail);
  const [, operation, userField, groupField] = match;
  const what = userField
    ? t('chưa có người dùng ở trường "{field}"', { field: fieldLabel(userField) })
    : groupField
      ? t('chưa có nhóm ở trường "{field}"', { field: fieldLabel(groupField) })
      : t("chưa có nhóm");
  return t("{operation} bị bỏ qua: hồ sơ {what}", { operation: OPERATION_LABEL[operation] ?? operation, what });
}

// What an "updated" event changed. A detail that is a JSON object maps each field to [old, new];
// an older one is just the list of field names.
export function updatedDetail(
  detail: string | null,
  fields: FieldMeta[],
  fieldLabel: (name: string) => string,
  personNames: Record<string, string>,
): string | null {
  if (!detail) return null;
  if (!detail.startsWith("{")) return detail.split(", ").map(fieldLabel).join(", ");
  let changes: Record<string, [string | null, string | null]>;
  try {
    changes = JSON.parse(detail);
  } catch {
    return detail;
  }
  const show = (name: string, value: string | null) => {
    if (value === null || value === undefined || value === "") return "—";
    const type = fields.find((field) => field.name === name)?.type;
    if (type === "user") return personNames[value] ?? value;
    return type === "datetime" && !Number.isNaN(Date.parse(value)) ? formatDateTime(value) : value;
  };
  return Object.entries(changes)
    .map(([name, [before, after]]) => `${fieldLabel(name)}: ${show(name, before)} → ${show(name, after)}`)
    .join("\n");
}

interface LineHistory {
  id: number;
  name?: string;
  changes?: Record<string, [string | null, string | null]>;
}

type LinesHistory = Record<string, { added?: LineHistory[]; changed?: LineHistory[]; removed?: LineHistory[] }>;

function parsedLines(detail: string | null): LinesHistory {
  try {
    return detail ? (JSON.parse(detail) as LinesHistory) : {};
  } catch {
    return {};
  }
}

// A "lines_changed" event, one row of text for what was added, changed and removed of each kind of line.
export function linesDetail(detail: string | null, lines: EntityMeta[], personNames: Record<string, string>): string | null {
  const written = Object.entries(parsedLines(detail)).flatMap(([name, kinds]) => {
    const child = lines.find((candidate) => candidate.name === name);
    const fields = child?.fields ?? [];
    const label = (field: string) => fields.find((candidate) => candidate.name === field)?.label ?? field;
    const title = (line: LineHistory) => line.name ?? `#${line.id}`;
    const row = (verb: string, items: string[]) => (items.length > 0 ? `${child?.label ?? name}: ${verb} ${items.join("; ")}` : null);
    return [
      row(t("thêm"), (kinds.added ?? []).map(title)),
      row(
        t("đổi"),
        (kinds.changed ?? []).map((line) => {
          const changes = updatedDetail(JSON.stringify(line.changes ?? {}), fields, label, personNames);
          return changes ? `${title(line)} (${changes.split("\n").join(", ")})` : title(line);
        }),
      ),
      row(t("xóa"), (kinds.removed ?? []).map(title)),
    ].filter((text): text is string => text !== null);
  });
  return written.length > 0 ? written.join("\n") : null;
}

// The account ids an "updated" event, or a change of lines, moved between in user fields.
export function userIdsOf(event: RecordEvent, userFields: Set<string>, lines: EntityMeta[] = []): string[] {
  const ids = (changes: Record<string, [string | null, string | null]>, fields: Set<string>) =>
    Object.entries(changes)
      .filter(([name]) => fields.has(name))
      .flatMap(([, pair]) => pair.filter((value): value is string => typeof value === "string" && value !== ""));
  if (event.action === "lines_changed") {
    return Object.entries(parsedLines(event.detail)).flatMap(([name, kinds]) => {
      const fields = new Set(
        lines.find((child) => child.name === name)?.fields.filter((field) => field.type === "user").map((field) => field.name),
      );
      return (kinds.changed ?? []).flatMap((line) => ids(line.changes ?? {}, fields));
    });
  }
  if (event.action !== "updated" || !event.detail?.startsWith("{") || userFields.size === 0) return [];
  try {
    return ids(JSON.parse(event.detail), userFields);
  } catch {
    return [];
  }
}

// The history of the record shown, null while the first load runs. An agreement, a passed deadline or a refused
// check adds a line and leaves the version as it was, so a change of any record reads the history again.
export function useHistory(model: string, entity: EntityMeta): Loaded<RecordEvent[] | null> {
  const record = useRecordContext();
  const [events, setEvents] = useState<RecordEvent[] | null>(null);
  const [failed, setFailed] = useState(false);
  const asked = useRef(0);
  const settled = useRef(0);
  const id = record?.id;

  const read = useCallback(() => {
    if (id === undefined) return;
    const turn = ++asked.current;
    // An answer that comes after a later one is dropped. One that a new read has overtaken still counts:
    // changes can follow each other faster than a slow connection answers.
    const settle = (apply: () => void) => {
      if (turn < settled.current) return;
      settled.current = turn;
      apply();
    };
    listEvents(model, entity.name, id).then(
      (items) =>
        settle(() => {
          setEvents(items);
          setFailed(false);
        }),
      () => settle(() => setFailed(true)),
    );
  }, [model, entity.name, id]);

  // biome-ignore lint/correctness/useExhaustiveDependencies: a new version of the record is read as well
  useEffect(read, [read, record?.version]);
  useEffect(() => {
    window.addEventListener(ACTION_TAKEN, read);
    const off = onLiveChange(read);
    return () => {
      window.removeEventListener(ACTION_TAKEN, read);
      off();
    };
  }, [read]);

  const retry = () => {
    setFailed(false);
    read();
  };
  return { data: events, failed, retry };
}

// What happened to this record, newest first, as a timeline; a failed load says so instead of looking like
// an empty history.
export function HistoryPanel({ entity, history, lines = [] }: { entity: EntityMeta; history: Loaded<RecordEvent[] | null>; lines?: EntityMeta[] }) {
  const record = useRecordContext();
  const { data: events, failed, retry } = history;
  const process = processOf(entity, record);
  const actionLabel = (name: string) =>
    EVENT_LABELS[name] ?? ta(process?.actions.find((action) => action.name === name)?.label ?? name);
  const fieldLabel = (name: string) => entity.fields.find((field) => field.name === name)?.label ?? name;
  const ordered = [...(events ?? [])].reverse();
  const userFields = new Set(entity.fields.filter((field) => field.type === "user").map((field) => field.name));
  const personNames = useNames(ordered.flatMap((event) => userIdsOf(event, userFields, lines)));

  return (
    <Section title={t("Lịch sử xử lý")}>
      {failed ? (
        <Box sx={{ display: "flex", alignItems: "center", gap: 1, mb: 1 }}>
          <Typography variant="body2" color="error">
            {t("Không tải được lịch sử xử lý.")}
          </Typography>
          <Button size="small" onClick={retry}>
            {t("Thử lại")}
          </Button>
        </Box>
      ) : (
        ordered.length === 0 && (
          <Typography variant="body2" color="text.secondary">
            {events === null ? t("Đang tải...") : t("Chưa có hoạt động nào.")}
          </Typography>
        )
      )}
      <Box sx={{ position: "relative", pl: 3 }}>
        <Box sx={{ position: "absolute", left: 7, top: 6, bottom: 6, width: 2, bgcolor: "divider" }} />
        {ordered.map((event, index) => {
          const detail =
            (event.action === "check_denied"
              ? [event.note, event.detail].filter(Boolean).join("\n") || null
              : event.note) ??
            (event.action === "updated"
              ? updatedDetail(event.detail, entity.fields, fieldLabel, personNames)
              : event.action === "lines_changed"
                ? linesDetail(event.detail, lines, personNames)
                : event.action === "completion_skipped" && event.detail
                ? skippedReason(event.detail, fieldLabel)
                : event.action === "escalated" && event.detail
                  ? escalatedDetail(event.detail, process?.escalations ?? [])
                  : event.action === "file_added" || event.action === "file_removed"
                    ? event.detail
                    : null);
          const tone = event.to_status ? TONES[event.to_status] : undefined;
          const color = !tone || tone === "default" ? "text.disabled" : `${tone}.main`;
          return (
            <Box key={event.id} sx={{ position: "relative", pb: index === ordered.length - 1 ? 0 : 2.25 }}>
              <Box
                sx={{ position: "absolute", left: -24, top: 5, width: 12, height: 12, borderRadius: "50%", bgcolor: color, border: 2, borderColor: "background.paper" }}
              />
              <Box sx={{ display: "flex", alignItems: "center", gap: 1, flexWrap: "wrap" }}>
                <Typography sx={{ fontWeight: 600 }}>{actionLabel(event.action)}</Typography>
                {event.to_status && event.to_status !== event.from_status && (
                  <StatusChip entity={entity} status={event.to_status} />
                )}
                {event.prepared && (
                  <Chip size="small" variant="outlined" icon={<SmartToyOutlinedIcon />}
                    label={event.prepared === "edited" ? t("Agent soạn sẵn, người gửi đã sửa") : t("Agent soạn sẵn")} />
                )}
              </Box>
              <Typography variant="body2" color="text.secondary">
                {event.actor === "system" ? t("Hệ thống") : event.actor_name} · {timeAgo(event.at)}
                <Tooltip title={formatDateTime(event.at)}>
                  <span> · {formatDateTime(event.at)}</span>
                </Tooltip>
              </Typography>
              {(detail || (event.action === "assigned" && !event.detail)) && (
                <Typography variant="body2" sx={{ mt: 0.5, p: 1, bgcolor: "action.hover", borderRadius: 1, whiteSpace: "pre-line", overflowWrap: "anywhere" }}>
                  {event.action === "assigned" ? (event.detail ?? t("Bỏ giao")) : detail}
                </Typography>
              )}
            </Box>
          );
        })}
      </Box>
    </Section>
  );
}

// The files attached to this record, with a way to add one for each file field.
export function FilesPanel({ model, entity, parentClosed = false }: Props & { parentClosed?: boolean }) {
  const record = useRecordContext();
  const { data: identity } = useGetIdentity();
  const notify = useNotify();
  const refresh = useRefresh();
  const [files, setFiles] = useState<AttachmentItem[]>([]);
  const [busy, setBusy] = useState(false);
  const id = record?.id;
  const version = record?.version;
  const fileFields = entity.fields.filter((field) => field.type === "file");

  const load = () => {
    if (id !== undefined) listFiles(model, entity.name, id).then(setFiles, () => setFiles([]));
  };
  useEffect(load, [model, entity.name, id, version]);

  if (fileFields.length === 0 || id === undefined) return null;
  const closed = isClosed(entity, record) || isEditLocked(entity, record, entity, identity?.id as string | undefined) || parentClosed;
  const canAdd = entity.canWrite && !closed;

  const run = async (work: () => Promise<unknown>) => {
    setBusy(true);
    try {
      await work();
      load();
      refresh();
    } catch (error) {
      notify(message(error), { type: "error" });
    } finally {
      setBusy(false);
    }
  };

  const open = (item: AttachmentItem) =>
    run(async () => {
      const link = await fileLink(model, entity.name, id, item.id);
      window.open(link.url, "_blank", "noopener");
    });

  return (
    <>
      {fileFields.map((field) => {
        const own = files.filter((item) => item.field === field.name);
        return (
          <Section
            key={field.name}
            title={field.label}
            action={
              canAdd ? (
                <Button component="label" size="small" variant="outlined" startIcon={<UploadFileIcon />} disabled={busy}>
                  {t("Tải lên")}
                  <input
                    hidden
                    type="file"
                    onChange={(event) => {
                      const chosen = event.target.files?.[0];
                      event.target.value = "";
                      if (!chosen) return;
                      if (chosen.size > MAX_UPLOAD_BYTES) {
                        notify(t("Tệp vượt quá {limit} MB, hãy chọn tệp nhỏ hơn.", { limit: MAX_UPLOAD_BYTES / (1024 * 1024) }), { type: "error" });
                        return;
                      }
                      run(() => uploadFile(model, entity.name, id, field.name, chosen));
                    }}
                  />
                </Button>
              ) : undefined
            }
          >
            {own.length === 0 && (
              <Typography variant="body2" color="text.secondary">
                {t("Chưa có tệp nào.")}
              </Typography>
            )}
            {own.map((item) => (
              <Box key={item.id} sx={{ display: "flex", alignItems: "center", gap: 1, py: 0.75 }}>
                <AttachFileIcon fontSize="small" color="action" />
                <Box sx={{ flex: 1, minWidth: 0 }}>
                  <Button size="small" disabled={busy} onClick={() => open(item)} sx={{ p: 0, minWidth: 0, textAlign: "left" }}>
                    <Typography noWrap sx={{ fontWeight: 600 }}>
                      {item.name}
                    </Typography>
                  </Button>
                  <Typography variant="caption" color="text.secondary" display="block">
                    {Math.max(1, Math.round(item.size / 1024))} KB
                  </Typography>
                </Box>
                {canAdd && item.uploaded_by === identity?.id && (
                  <Tooltip title={t("Gỡ tệp")}>
                    <IconButton size="small" color="error" disabled={busy} onClick={() => run(() => removeFile(model, entity.name, id, item.id))}>
                      <DeleteOutlineIcon fontSize="small" />
                    </IconButton>
                  </Tooltip>
                )}
              </Box>
            ))}
          </Section>
        );
      })}
    </>
  );
}
