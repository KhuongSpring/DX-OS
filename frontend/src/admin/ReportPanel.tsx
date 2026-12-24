// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { useEffect, useMemo, useState } from "react";
import { Alert, Box, Button, Card, MenuItem, Skeleton, Table, TableBody, TableCell, TableHead, TableRow, TextField, Typography } from "@mui/material";
import { dayRange, isDay } from "./dayRange";
import { getReport, type EntityReport, type ReportGroup } from "./api";
import { allStates, optionLabel, unitLabels, type EntityMeta, type ModelMeta } from "./types";
import { formatNumber } from "../shell/format";
import { t } from "../shell/t";

const FUNCTIONS = {
  sum: (label: string) => t("Tổng của {label}", { label }),
  avg: (label: string) => t("Trung bình của {label}", { label }),
  min: (label: string) => t("Nhỏ nhất của {label}", { label }),
  max: (label: string) => t("Lớn nhất của {label}", { label }),
};

const chosen = <T extends { value: string }>(options: T[], value: string) => options.find((option) => option.value === value) ?? options[0];

// The width of a choice and of a date; on a phone the two dates share a line.
const WIDE = { width: { xs: "100%", sm: 280 } };
const NARROW = { width: { xs: "calc(50% - 8px)", sm: 170 } };

// Enough for a small figure not to read as 0.
const DECIMALS = 10;

// How long the panel waits for the rest of a date being typed.
const TYPING_MS = 300;

// The records grouped by one field with a figure over a number field, for the rows the person may see.
export default function ReportPanel({ model, entity }: { model: ModelMeta; entity: EntityMeta }) {
  const groupings = useMemo(() => {
    const options: { value: string; label: string }[] = [];
    if (entity.hasProcess) options.push({ value: "status", label: t("Trạng thái") });
    for (const field of entity.fields) {
      if (["choice", "unit", "boolean", "user", "reference"].includes(field.type) && !field.multiple) options.push({ value: field.name, label: field.label });
      if (field.type === "date" || field.type === "datetime") options.push({ value: `${field.name}:month`, label: t("{label}, theo tháng", { label: field.label }) });
    }
    options.push({ value: "created_by", label: t("Người tạo") });
    if (entity.hasProcess) {
      options.push({ value: "assignee", label: t("Người được giao") }, { value: "decided_by", label: t("Người quyết định") });
    }
    options.push({ value: "created_at:month", label: t("Ngày tạo, theo tháng") });
    return options;
  }, [entity]);
  const figures = useMemo(() => {
    const options: { value: string; label: string }[] = [{ value: "count", label: t("Số hồ sơ") }];
    for (const field of entity.fields.filter((candidate) => candidate.type === "number")) {
      for (const [fn, describe] of Object.entries(FUNCTIONS)) {
        options.push({ value: `${fn}(${field.name})`, label: describe(field.label) });
      }
    }
    return options;
  }, [entity]);

  // The dates a range can be put on: those of the entity, then those every record has.
  const days = useMemo(
    () => [
      ...entity.fields.filter((field) => field.type === "date" || field.type === "datetime").map(({ name, label, type }) => ({ value: name, label, moment: type === "datetime" })),
      { value: "created_at", label: t("Ngày tạo"), moment: true },
      ...(entity.hasProcess ? [{ value: "decided_at", label: t("Ngày quyết định"), moment: true }] : []),
    ],
    [entity],
  );
  const states = allStates(entity);

  // What the person picked; a choice the model no longer has falls back to the first one.
  const [picked, setPicked] = useState({ groupBy: "", figure: "", day: "", statuses: [] as string[], from: "", to: "" });
  const pick = (change: Partial<typeof picked>) => setPicked((now) => ({ ...now, ...change }));
  const groupBy = chosen(groupings, picked.groupBy).value;
  const figure = chosen(figures, picked.figure).value;
  const day = chosen(days, picked.day);
  const statuses = picked.statuses.filter((name) => states.some((state) => state.name === name));
  const { from, to } = picked;
  // A range stays on the date it was typed for, also when the model gets a new first date.
  const pickRange = (change: Partial<typeof picked>) => pick({ day: day.value, ...change });
  const backwards = isDay(from) && isDay(to) && from > to;
  const filters = JSON.stringify({
    ...(statuses.length > 0 && { "filter.status.in": statuses.join(",") }),
    ...dayRange(day.value, day.moment, from, to),
  });
  // The answer is kept with its question, so a report is never read under another choice.
  const question = JSON.stringify([model.name, entity.name, groupBy, figure, filters]);
  const [answer, setAnswer] = useState<{ question: string; report?: EntityReport; error?: string } | null>(null);
  const { report, error } = answer?.question === question ? answer : {};

  useEffect(() => {
    if (backwards) return;
    let live = true;
    const read = () =>
      getReport(model.name, entity.name, groupBy, figure === "count" ? ["count"] : ["count", figure], JSON.parse(filters)).then(
        (report) => live && setAnswer({ question, report }),
        (e: unknown) => live && setAnswer({ question, error: e instanceof Error ? e.message : t("Không đọc được báo cáo") }),
      );
    const timer = setTimeout(read, TYPING_MS);
    return () => {
      live = false;
      clearTimeout(timer);
    };
  }, [model.name, entity.name, groupBy, figure, filters, question, backwards]);

  // Two records can have the same name, so those also show their number.
  const twice = (name: string) => (report?.groups.filter((group) => group.name === name).length ?? 0) > 1;
  const keyLabel = ({ key, name }: ReportGroup) => {
    if (key === null) return t("Chưa có giá trị");
    if (typeof key === "number") return name ? `${name}${twice(name) ? ` (#${key})` : ""}` : `#${key}`;
    if (typeof key === "boolean") return key ? t("Có") : t("Không");
    if (name !== undefined) return name ?? (key === "system" ? t("Hệ thống") : key);
    if (groupBy === "status") return t(states.find((state) => state.name === key)?.label ?? key);
    return optionLabel(entity.fields.find((field) => field.name === groupBy), key, unitLabels(model));
  };
  const figureLabel = figures.find((option) => option.value === figure)?.label ?? figure;
  const show = (value: number | string | boolean | null | undefined) => (value === null || value === undefined ? "—" : formatNumber(value, DECIMALS));

  return (
    <Card sx={{ p: 2 }}>
      <Typography variant="subtitle1" sx={{ fontWeight: 700, mb: 1.5 }}>
        {t("Báo cáo theo trường")}
      </Typography>
      <Box sx={{ display: "flex", gap: 2, flexWrap: "wrap", mb: 2 }}>
        <TextField select size="small" label={t("Nhóm theo")} value={groupBy} onChange={(e) => pick({ groupBy: e.target.value })} margin="none" sx={WIDE}>
          {groupings.map((option) => (
            <MenuItem key={option.value} value={option.value}>
              {option.label}
            </MenuItem>
          ))}
        </TextField>
        <TextField select size="small" label={t("Tính")} value={figure} onChange={(e) => pick({ figure: e.target.value })} margin="none" sx={WIDE}>
          {figures.map((option) => (
            <MenuItem key={option.value} value={option.value}>
              {option.label}
            </MenuItem>
          ))}
        </TextField>
      </Box>
      <Box sx={{ display: "flex", gap: 2, flexWrap: "wrap", alignItems: "flex-start", mb: 2 }}>
        {entity.hasProcess && (
          <TextField
            select
            size="small"
            label={t("Trạng thái")}
            value={statuses}
            onChange={(e) => pick({ statuses: e.target.value as unknown as string[] })}
            margin="none"
            sx={WIDE}
            slotProps={{
              inputLabel: { shrink: true },
              select: { multiple: true, displayEmpty: true, renderValue: () => states.filter((state) => statuses.includes(state.name)).map((state) => t(state.label)).join(", ") || t("Tất cả") },
            }}
          >
            {states.map((state) => (
              <MenuItem key={state.name} value={state.name}>
                {t(state.label)}
              </MenuItem>
            ))}
          </TextField>
        )}
        <TextField select size="small" label={t("Khoảng ngày theo")} value={day.value} onChange={(e) => pick({ day: e.target.value })} margin="none" sx={WIDE}>
          {days.map((option) => (
            <MenuItem key={option.value} value={option.value}>
              {option.label}
            </MenuItem>
          ))}
        </TextField>
        <TextField type="date" size="small" margin="none" sx={NARROW} label={t("Từ")} value={from} onChange={(e) => pickRange({ from: e.target.value })} slotProps={{ inputLabel: { shrink: true }, htmlInput: { max: "9999-12-31" } }} />
        <TextField
          type="date"
          size="small"
          margin="none"
          sx={NARROW}
          label={t("Đến hết")}
          value={to}
          onChange={(e) => pickRange({ to: e.target.value })}
          error={backwards}
          helperText={backwards && t("Phải từ ngày bắt đầu trở đi")}
          slotProps={{ inputLabel: { shrink: true }, htmlInput: { max: "9999-12-31" } }}
        />
        {(statuses.length > 0 || from || to) && (
          <Button onClick={() => pick({ statuses: [], from: "", to: "" })}>{t("Bỏ lọc")}</Button>
        )}
      </Box>
      {error && <Alert severity="error">{error}</Alert>}
      {!report && !error && !backwards && <Skeleton variant="rounded" height={120} />}
      {report && (
        <Box sx={{ overflowX: "auto" }}>
          <Table size="small">
            <TableHead>
              <TableRow>
                <TableCell>{t("Nhóm")}</TableCell>
                <TableCell align="right" sx={{ whiteSpace: "nowrap" }}>{t("Số hồ sơ")}</TableCell>
                {figure !== "count" && <TableCell align="right">{figureLabel}</TableCell>}
              </TableRow>
            </TableHead>
            <TableBody>
              {report.groups.map((group) => (
                // As JSON, so no value and the text "null" stay two rows.
                <TableRow key={JSON.stringify(group.key)}>
                  <TableCell sx={{ overflowWrap: "anywhere" }}>{keyLabel(group)}</TableCell>
                  <TableCell align="right">{show(group.count)}</TableCell>
                  {figure !== "count" && <TableCell align="right">{show(group[figure])}</TableCell>}
                </TableRow>
              ))}
              <TableRow>
                <TableCell sx={{ fontWeight: 700 }}>{t("Tất cả")}</TableCell>
                <TableCell align="right" sx={{ fontWeight: 700 }}>
                  {show(report.totals.count)}
                </TableCell>
                {figure !== "count" && (
                  <TableCell align="right" sx={{ fontWeight: 700 }}>
                    {show(report.totals[figure])}
                  </TableCell>
                )}
              </TableRow>
            </TableBody>
          </Table>
          {report.truncated && (
            <Typography variant="caption" color="text.secondary">
              {t("Chỉ hiện {n} nhóm đầu.", { n: report.groups.length })}
            </Typography>
          )}
        </Box>
      )}
    </Card>
  );
}
