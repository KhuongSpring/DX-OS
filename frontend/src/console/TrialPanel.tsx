// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { useEffect, useRef, useState } from "react";
import {
  Accordion,
  AccordionDetails,
  AccordionSummary,
  Alert,
  Box,
  Button,
  Card,
  List,
  ListItemButton,
  MenuItem,
  TextField,
  Typography,
} from "@mui/material";
import ExpandMoreIcon from "@mui/icons-material/ExpandMore";
import { errorMessageFor } from "../shell/errorMessages";
import { formatDateTime } from "../shell/format";
import { t } from "../shell/t";
import FieldInput from "./FieldInput";
import { recordedFlow, type Call, type Flow } from "./scenarioModel";
import { callTrial, closeTrial, startTrial, type Draft, type FieldFacts, type Trial, type TrialCall } from "./api";
import {
  callTitle,
  inputFields,
  needsBody,
  needsId,
  parseBody,
  pascal,
  payloadOf,
  peopleOf,
  readOperation,
  statusLabel,
  suggestedSteps,
  type Suggestion,
  type TrialContext,
} from "./trialModel";

const message = (error: unknown) => (error instanceof Error ? error.message : t("Không xử lý được"));

type Row = Record<string, unknown> & { id: number; status?: string };

const rowsOf = (answer: TrialCall) => ((answer.data as { items?: Row[] } | null)?.items ?? []) as Row[];

interface Props {
  draft: Draft;
  context: TrialContext;
  roles: { name: string; description: string | null }[];
  units: { name: string; label: string }[];
  // Called with the calls made so far, to keep them as a scenario.
  onRecord: (flow: Flow) => void;
}

// Try an open draft before it is applied: act as one of its roles in a temporary copy. Nothing
// reaches the real records, history or webhooks.
export default function TrialPanel({ draft, context, roles, units, onRecord }: Props) {
  const [trial, setTrial] = useState<Trial | null>(null);
  const [role, setRole] = useState("");
  const [entityName, setEntityName] = useState(context.entities[0]?.name ?? "");
  const [values, setValues] = useState<Record<string, unknown>>({});
  const [rows, setRows] = useState<Row[]>([]);
  const [refs, setRefs] = useState<Record<string, Row[]>>({});
  const [selected, setSelected] = useState<number | null>(null);
  const [note, setNote] = useState("");
  const [answer, setAnswer] = useState<{ title: string; call: TrialCall } | null>(null);
  const [operation, setOperation] = useState("");
  const [recordId, setRecordId] = useState("");
  const [body, setBody] = useState("{}");
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const open = useRef<string | null>(null);
  const [calls, setCalls] = useState<Call[]>([]);

  const entity = context.entities.find((item) => item.name === entityName) ?? context.entities[0];
  const process = context.processes.find((item) => item.entity === entity?.name);
  const row = rows.find((item) => item.id === selected) ?? null;
  const steps = suggestedSteps(draft.scenario ?? "", context);

  // The copy is thrown away when the person leaves the page.
  useEffect(
    () => () => {
      if (open.current) void closeTrial(open.current).catch(() => undefined);
    },
    [],
  );

  const run = async (work: () => Promise<void>) => {
    setBusy(true);
    setProblem(null);
    try {
      await work();
    } catch (error) {
      setProblem(message(error));
    } finally {
      setBusy(false);
    }
  };

  // Reads the records the role sees, and those a reference of the form may point at.
  const read = async (id: string, as: string, of: string) => {
    const listed = await callTrial(id, as, `list${pascal(of)}`, {}, undefined);
    setRows(rowsOf(listed));
    const fields = context.entities.find((item) => item.name === of)?.fields ?? [];
    const targets = fields.flatMap((field) => (field.type === "reference" && field.to ? [field.to] : []));
    const found = await Promise.all(targets.map(async (target) => [target, rowsOf(await callTrial(id, as, `list${pascal(target)}`, {}, undefined))] as const));
    setRefs(Object.fromEntries(found));
  };

  const start = () =>
    run(async () => {
      const started = await startTrial(draft.id, draft.revision);
      open.current = started.id;
      const first = steps[0]?.role ?? started.roles[0] ?? "";
      setTrial(started);
      setRole(first);
      setOperation(started.operations[entityName]?.[0] ?? "");
      setAnswer(null);
      setSelected(null);
      setCalls([]);
      await read(started.id, first, entityName);
    });

  const stop = () =>
    run(async () => {
      if (trial) await closeTrial(trial.id);
      open.current = null;
      setTrial(null);
      setAnswer(null);
      setRows([]);
      setCalls([]);
    });

  const show = (as: string, of: string) => {
    setRole(as);
    setEntityName(of);
    if (of !== entityName) {
      setValues({});
      setSelected(null);
    }
    if (trial) void run(() => read(trial.id, as, of));
  };

  const perform = (as: string, of: string, operationId: string, id: number | null, payload: unknown) =>
    run(async () => {
      if (!trial) return;
      const call = await callTrial(trial.id, as, operationId, id === null ? {} : { id: String(id) }, payload);
      setAnswer({ title: callTitle(operationId, as, context), call });
      const made = (call.data as Row | null)?.id;
      const state = (call.data as Row | null)?.status ?? null;
      setCalls((current) => [
        ...current,
        {
          role: as,
          operationId,
          values: id === null ? (payload as Record<string, unknown>) : {},
          recordId: id,
          status: call.status,
          createdId: id === null && call.success ? (made ?? null) : null,
          state: call.success ? state : null,
        },
      ]);
      if (call.success && made !== undefined) setSelected(made);
      await read(trial.id, as, of);
    });

  const follow = (step: Suggestion) => {
    const { verb, entity: target } = readOperation(step.operationId, context);
    if (!target) return;
    setRole(step.role);
    setEntityName(target.name);
    if (verb === "create") {
      setValues(step.values);
      setSelected(null);
      if (trial) void run(() => read(trial.id, step.role, target.name));
    } else if (verb === "action" && selected !== null) {
      void perform(step.role, target.name, step.operationId, selected, note ? { note } : {});
    } else {
      show(step.role, target.name);
    }
  };

  const raw = () =>
    run(async () => {
      if (!trial) return;
      let payload: unknown;
      if (needsBody(operation)) {
        try {
          payload = parseBody(body);
        } catch {
          throw new Error(t("Nội dung gọi phải là JSON hợp lệ"));
        }
      }
      const call = await callTrial(trial.id, role, operation, needsId(operation) ? { id: recordId } : {}, payload);
      setAnswer({ title: callTitle(operation, role, context), call });
    });

  // A record is called by its number and its first text field.
  const nameOf = (item: Row, of: string) => {
    const field = context.entities.find((candidate) => candidate.name === of)?.fields.find((candidate) => candidate.type === "text");
    const text = field ? item[field.name] : undefined;
    return text ? `#${item.id} ${String(text)}` : `#${item.id}`;
  };

  const optionsOf = (field: FieldFacts) => {
    if (field.type === "choice") return (field.options ?? []).map((value) => ({ value, label: value }));
    if (field.type === "unit") return units.map((unit) => ({ value: unit.name, label: unit.label }));
    if (field.type === "reference" && field.to) {
      return (refs[field.to] ?? []).map((item) => ({ value: String(item.id), label: nameOf(item, field.to ?? "") }));
    }
    return null;
  };
  const actions = (process?.actions ?? []).filter((action) => row?.status !== undefined && action.from.includes(row.status));
  const data = answer?.call.data as Row | null | undefined;

  return (
    <Card component="section" aria-label={t("Chạy thử bản nháp")} sx={{ p: 2.5, display: "grid", gap: 2 }} data-testid="trial-panel">
      <Typography variant="body2" color="text.secondary">
        {t("Thử quy trình với từng vai. Không ảnh hưởng dữ liệu thật.")}
      </Typography>
      {problem && <Alert severity="error">{problem}</Alert>}
      {!trial ? (
        <Box>
          <Button variant="contained" disabled={busy} onClick={start}>
            {t("Chạy thử")}
          </Button>
        </Box>
      ) : (
        <>
          <Box sx={{ display: "flex", gap: 1.5, flexWrap: "wrap", alignItems: "center" }}>
            <TextField select size="small" label={t("Đóng vai")} value={role} onChange={(e) => show(e.target.value, entityName)} sx={{ width: 240 }}>
              {peopleOf(context, roles.map((item) => item.name), units.map((item) => item.name)).map((name) => {
                const description = roles.find((item) => item.name === name)?.description;
                return (
                  <MenuItem key={name} value={name}>
                    {description ? `${name} (${description})` : name}
                  </MenuItem>
                );
              })}
            </TextField>
            {context.entities.length > 1 && (
              <TextField select size="small" label={t("Loại hồ sơ")} value={entityName} onChange={(e) => show(role, e.target.value)} sx={{ width: 240 }}>
                {context.entities.map((item) => (
                  <MenuItem key={item.name} value={item.name}>
                    {item.label}
                  </MenuItem>
                ))}
              </TextField>
            )}
            <Box sx={{ flexGrow: 1 }} />
            <Typography variant="caption" color="text.secondary">
              {t("Phiên thử kết thúc lúc {time}", { time: formatDateTime(trial.expiresAt) })}
            </Typography>
            <Button disabled={busy} onClick={stop}>
              {t("Kết thúc chạy thử")}
            </Button>
          </Box>
          {steps.length > 0 && (
            <Box>
              <Typography variant="subtitle2">{t("Gợi ý các bước")}</Typography>
              <Box sx={{ display: "flex", gap: 1, flexWrap: "wrap", mt: 0.5 }}>
                {steps.map((step, index) => (
                  // biome-ignore lint/suspicious/noArrayIndexKey: the same call may come twice
                  <Button key={index} size="small" variant="outlined" disabled={busy} onClick={() => follow(step)}>
                    {index + 1}. {callTitle(step.operationId, step.role, context)}
                  </Button>
                ))}
              </Box>
            </Box>
          )}
          {answer && (
            <Alert severity={answer.call.success ? "success" : "warning"}>
              <strong>{answer.title}: </strong>
              {answer.call.success
                ? data?.status !== undefined
                  ? t("được, hồ sơ #{id} ở trạng thái {status}.", { id: data.id, status: statusLabel(data.status, entity?.name, context) })
                  : t("được.")
                : `${errorMessageFor(undefined, answer.call.message ?? "", answer.call.reason ?? undefined)} (${answer.call.status})`}
            </Alert>
          )}
          {recordedFlow(calls, context).steps.length > 0 && (
            <Box>
              <Button variant="outlined" onClick={() => onRecord(recordedFlow(calls, context))}>
                {t("Lưu lần thử này thành kịch bản")}
              </Button>
            </Box>
          )}
          <Box sx={{ display: "grid", gap: 2, alignItems: "start", gridTemplateColumns: { xs: "minmax(0, 1fr)", md: "minmax(0, 1fr) minmax(0, 1fr)" } }}>
            {entity && (
              <Box sx={{ display: "grid", gap: 1.5 }}>
                <Typography variant="subtitle2">{t("Tạo {what}", { what: entity.label })}</Typography>
                {inputFields(entity).map((field) => (
                  <FieldInput key={field.name} field={field} options={optionsOf(field)} value={values[field.name]} onChange={(value) => setValues((current) => ({ ...current, [field.name]: value }))} />
                ))}
                <Box>
                  <Button variant="contained" disabled={busy} onClick={() => perform(role, entity.name, `create${pascal(entity.name)}`, null, payloadOf(inputFields(entity), values))}>
                    {t("Tạo hồ sơ")}
                  </Button>
                </Box>
              </Box>
            )}
            <Box>
              <Typography variant="subtitle2">{t("Hồ sơ vai này thấy")}</Typography>
              {rows.length === 0 ? (
                <Typography variant="body2" color="text.secondary">
                  {t("Chưa có hồ sơ nào.")}
                </Typography>
              ) : (
                <List dense sx={{ maxHeight: 220, overflow: "auto" }}>
                  {rows.map((item) => (
                    <ListItemButton key={item.id} selected={item.id === selected} onClick={() => setSelected(item.id)} sx={{ gap: 1, borderRadius: 1 }}>
                      <Typography variant="body2" sx={{ flexGrow: 1 }} noWrap>
                        {nameOf(item, entityName)}
                      </Typography>
                      {item.status !== undefined && (
                        <Typography variant="caption" color="text.secondary">
                          {statusLabel(item.status, entity?.name, context)}
                        </Typography>
                      )}
                    </ListItemButton>
                  ))}
                </List>
              )}
              {row && entity && actions.length > 0 && (
                <Box sx={{ display: "grid", gap: 1, mt: 1 }}>
                  {actions.some((action) => action.needsNote) && <TextField size="small" label={t("Ghi chú")} value={note} onChange={(e) => setNote(e.target.value)} />}
                  <Box sx={{ display: "flex", gap: 1, flexWrap: "wrap" }}>
                    {actions.map((action) => (
                      <Button key={action.name} variant="outlined" disabled={busy} onClick={() => perform(role, entity.name, `action${pascal(entity.name)}${pascal(action.name)}`, row.id, note ? { note } : {})}>
                        {action.label}
                      </Button>
                    ))}
                  </Box>
                </Box>
              )}
            </Box>
          </Box>
          <Accordion disableGutters variant="outlined">
            <AccordionSummary expandIcon={<ExpandMoreIcon />}>
              <Typography variant="body2">{t("Nâng cao: gọi thao tác bằng JSON")}</Typography>
            </AccordionSummary>
            <AccordionDetails sx={{ display: "grid", gap: 1.5 }}>
              <TextField select size="small" label={t("Thao tác")} value={operation} onChange={(e) => setOperation(e.target.value)}>
                {(trial.operations[entityName] ?? []).map((name) => (
                  <MenuItem key={name} value={name}>
                    {name}
                  </MenuItem>
                ))}
              </TextField>
              {needsId(operation) && <TextField size="small" label={t("Mã hồ sơ (id)")} value={recordId} onChange={(e) => setRecordId(e.target.value)} />}
              {needsBody(operation) && (
                <TextField size="small" multiline minRows={3} label={t("Nội dung gọi (JSON)")} value={body} onChange={(e) => setBody(e.target.value)} slotProps={{ htmlInput: { style: { fontFamily: "monospace" } } }} />
              )}
              <Box>
                <Button variant="outlined" disabled={busy || !role || !operation} onClick={raw}>
                  {t("Thực hiện")}
                </Button>
              </Box>
              {answer && (
                <Box component="pre" sx={{ m: 0, p: 1, maxHeight: 260, overflow: "auto", bgcolor: "action.hover", borderRadius: 1, fontSize: 12 }}>
                  {JSON.stringify(answer.call.data, null, 2)}
                </Box>
              )}
            </AccordionDetails>
          </Accordion>
        </>
      )}
    </Card>
  );
}
