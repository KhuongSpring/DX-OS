// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { Box, Button, IconButton, MenuItem, TextField, Tooltip, Typography } from "@mui/material";
import CloseIcon from "@mui/icons-material/Close";
import { t } from "../shell/t";
import FieldInput from "./FieldInput";
import { idOf, nextStepId, type Flow, type Step } from "./scenarioModel";
import { inputFields, pascal, peopleOf, readOperation, type TrialContext } from "./trialModel";

interface Props {
  flows: Flow[];
  context: TrialContext;
  roles: { name: string }[];
  units: { name: string; label: string }[];
  onChange: (flows: Flow[]) => void;
}

// A date and time input shows local time without a zone; the file holds the moment with its zone.
const shown = (value: unknown) => {
  const at = new Date(String(value));
  return Number.isNaN(at.getTime()) ? value : new Date(at.getTime() - at.getTimezoneOffset() * 60000).toISOString().slice(0, 16);
};

const newFlowId = (flows: Flow[]) => {
  let n = flows.length + 1;
  while (flows.some((flow) => flow.id === `flow-${n}`)) n++;
  return `flow-${n}`;
};

// A scenario as lists of steps: who does what, and what must come of it, all picked from lists.
export default function ScenarioSteps({ flows, context, roles, units, onChange }: Props) {
  const calls = context.entities.flatMap((entity) => [
    { id: `create${pascal(entity.name)}`, label: t("Tạo {what}", { what: entity.label }) },
    // A field that only some roles fill is written by an edit of one of them.
    ...(entity.fields.some((field) => field.filledBy?.length)
      ? [{ id: `update${pascal(entity.name)}`, label: t("Sửa {what}", { what: entity.label }) }]
      : []),
    ...(context.processes.find((process) => process.entity === entity.name)?.actions ?? []).map((action) => ({
      id: `action${pascal(entity.name)}${pascal(action.name)}`,
      label: context.entities.length > 1 ? `${action.label} (${entity.label})` : action.label,
    })),
  ]);
  const role = roles[0]?.name ?? "";
  const people = peopleOf(context, roles.map((item) => item.name), units.map((item) => item.name));

  const setSteps = (index: number, steps: Step[]) => onChange(flows.map((flow, at) => (at === index ? { ...flow, steps } : flow)));

  // The new step creates a record, or acts on the last one created of its kind.
  const stepFor = (steps: Step[], operationId: string, previous: Pick<Step, "id" | "role">): Step => {
    const { verb, entity, action } = readOperation(operationId, context);
    const record = [...steps].reverse().find((step) => entity && step.operationId === `create${pascal(entity.name)}`);
    const create = verb === "create";
    const process = context.processes.find((item) => item.entity === entity?.name);
    return {
      id: previous.id,
      role: previous.role,
      operationId,
      values: {},
      on: create ? null : (record?.id ?? null),
      code: create ? 201 : 200,
      state: create ? (process?.initial ?? null) : (action?.to ?? null),
    };
  };

  const add = (index: number) => {
    const steps = flows[index]?.steps ?? [];
    const operationId = calls[0]?.id;
    if (operationId) setSteps(index, [...steps, stepFor(steps, operationId, { id: nextStepId(steps), role: steps[steps.length - 1]?.role ?? role })]);
  };

  return (
    <Box sx={{ display: "grid", gap: 2 }}>
      {flows.map((flow, index) => (
        <Box key={flow.id} sx={{ display: "grid", gap: 1, border: 1, borderColor: "divider", borderRadius: 1, p: 1.5 }}>
          <Box sx={{ display: "flex", alignItems: "center", gap: 1 }}>
            <Typography variant="subtitle2" sx={{ flexGrow: 1 }}>
              {t("Luồng {n}: {name}", { n: index + 1, name: flow.id })}
            </Typography>
            <Button size="small" color="error" onClick={() => onChange(flows.filter((_, at) => at !== index))}>
              {t("Bỏ luồng")}
            </Button>
          </Box>
          {flow.steps.map((step, at) => {
            const { verb, entity } = readOperation(step.operationId, context);
            const states = context.processes.find((item) => item.entity === entity?.name)?.states ?? [];
            const refused = step.code >= 300;
            const success = verb === "create" ? 201 : 200;
            const change = (next: Partial<Step>) => setSteps(index, flow.steps.map((item) => (item.id === step.id ? { ...item, ...next } : item)));
            const earlier = flow.steps.slice(0, at);
            return (
              <Box key={step.id} sx={{ display: "grid", gap: 1 }}>
                <Box sx={{ display: "flex", gap: 1, alignItems: "center", flexWrap: "wrap" }}>
                  <Typography variant="body2" sx={{ width: 20 }}>
                    {at + 1}.
                  </Typography>
                  <TextField select size="small" label={t("Vai thực hiện")} value={step.role} onChange={(e) => change({ role: e.target.value })} sx={{ width: 170 }}>
                    {people.map((name) => (
                      <MenuItem key={name} value={name}>
                        {name}
                      </MenuItem>
                    ))}
                  </TextField>
                  <TextField select size="small" label={t("Làm gì")} value={step.operationId} onChange={(e) => change(stepFor(earlier, e.target.value, step))} sx={{ width: 190 }}>
                    {calls.map((item) => (
                      <MenuItem key={item.id} value={item.id}>
                        {item.label}
                      </MenuItem>
                    ))}
                  </TextField>
                  <TextField
                    select
                    size="small"
                    label={t("Kết quả mong đợi")}
                    value={step.code}
                    onChange={(e) => {
                      const code = Number(e.target.value);
                      change(code >= 300 ? { code, state: null } : { ...stepFor(earlier, step.operationId, step), values: step.values });
                    }}
                    sx={{ width: 180 }}
                  >
                    <MenuItem value={success}>{t("Được")}</MenuItem>
                    <MenuItem value={400}>{t("Bị từ chối: dữ liệu chưa hợp lệ")}</MenuItem>
                    <MenuItem value={403}>{t("Bị từ chối: không có quyền")}</MenuItem>
                    <MenuItem value={404}>{t("Bị từ chối: không thấy hồ sơ")}</MenuItem>
                    <MenuItem value={409}>{t("Bị từ chối: sai trạng thái")}</MenuItem>
                    {![success, 400, 403, 404, 409].includes(step.code) && <MenuItem value={step.code}>{t("Trả mã {code}", { code: step.code })}</MenuItem>}
                  </TextField>
                  {!refused && states.length > 0 && (
                    <TextField select size="small" label={t("Trạng thái sau đó")} value={step.state ?? ""} onChange={(e) => change({ state: e.target.value || null })} sx={{ width: 170 }}>
                      <MenuItem value="">{t("Không kiểm")}</MenuItem>
                      {states.map((state) => (
                        <MenuItem key={state.name} value={state.name}>
                          {state.label}
                        </MenuItem>
                      ))}
                    </TextField>
                  )}
                  <Tooltip title={t("Bỏ bước")}>
                    <IconButton size="small" aria-label={t("Bỏ bước")} onClick={() => setSteps(index, flow.steps.filter((item) => item.id !== step.id))}>
                      <CloseIcon fontSize="small" />
                    </IconButton>
                  </Tooltip>
                </Box>
                {(verb === "create" || verb === "update") && entity && (
                  <Box sx={{ display: "grid", gap: 1, pl: 3.5, gridTemplateColumns: { xs: "minmax(0, 1fr)", md: "repeat(3, minmax(0, 1fr))" } }}>
                    {inputFields(entity).map((field) => (
                      <FieldInput
                        key={field.name}
                        field={field}
                        value={field.type === "datetime" && step.values[field.name] ? shown(step.values[field.name]) : step.values[field.name]}
                        options={
                          field.type === "choice"
                            ? (field.options ?? []).map((value) => ({ value, label: value }))
                            : field.type === "unit"
                              ? units.map((unit) => ({ value: unit.name, label: unit.label }))
                              : field.type === "reference"
                                ? earlier.flatMap((item, n) => (item.operationId === `create${pascal(field.to ?? "")}` ? [{ value: idOf(item.id), label: t("Hồ sơ ở bước {n}", { n: n + 1 }) }] : []))
                                : null
                        }
                        onChange={(value) => {
                          const values = { ...step.values, [field.name]: field.type === "number" && value !== "" ? Number(value) : field.type === "datetime" && value !== "" ? new Date(String(value)).toISOString() : value };
                          if (value === "") delete values[field.name];
                          change({ values });
                        }}
                      />
                    ))}
                  </Box>
                )}
              </Box>
            );
          })}
          <Box>
            <Button size="small" onClick={() => add(index)}>
              {t("Thêm bước")}
            </Button>
          </Box>
        </Box>
      ))}
      <Box>
        <Button size="small" variant="outlined" onClick={() => onChange([...flows, { id: newFlowId(flows), steps: [] }])}>
          {t("Thêm luồng")}
        </Button>
      </Box>
    </Box>
  );
}
