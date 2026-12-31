// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { useEffect, useState } from "react";
import { Navigate, useNavigate, useParams } from "react-router-dom";
import { Alert, Box, ButtonBase, Card, MenuItem, Skeleton, TextField, Typography } from "@mui/material";
import AssignmentOutlinedIcon from "@mui/icons-material/AssignmentOutlined";
import HourglassBottomOutlinedIcon from "@mui/icons-material/HourglassBottomOutlined";
import ReportProblemOutlinedIcon from "@mui/icons-material/ReportProblemOutlined";
import TaskAltOutlinedIcon from "@mui/icons-material/TaskAltOutlined";
import TimerOutlinedIcon from "@mui/icons-material/TimerOutlined";
import { Title, useStore } from "react-admin";
import PageHeader from "../shell/PageHeader";
import { formatDateTime, formatDuration } from "../shell/format";
import { getStats, type EntityStats } from "./api";
import ReportPanel from "./ReportPanel";
import { TONES } from "./StatusChip";
import { allStates, hasDeadline, modelTitles, resourceName, splitResource, statsTargets, unitLabels, type ModelMeta } from "./types";
import { t } from "../shell/t";

type Filter = Record<string, string>;

function Tile({ icon, label, value, tone, onClick }: { icon: JSX.Element; label: string; value: number | string; tone: string; onClick?: () => void }) {
  return (
    <Card sx={{ flex: "1 1 200px" }}>
      <ButtonBase onClick={onClick} disabled={!onClick} sx={{ width: "100%", p: 2, display: "flex", justifyContent: "flex-start", gap: 2, textAlign: "left" }}>
        <Box
          sx={{
            width: 44,
            height: 44,
            borderRadius: 2,
            display: "grid",
            placeItems: "center",
            color: `${tone}.main`,
            bgcolor: (theme) => `${theme.palette[tone as "primary"].main}1a`,
          }}
        >
          {icon}
        </Box>
        <Box>
          <Typography variant="h5" sx={{ lineHeight: 1.1 }}>
            {value}
          </Typography>
          <Typography variant="body2" color="text.secondary">
            {label}
          </Typography>
        </Box>
      </ButtonBase>
    </Card>
  );
}

type BreakdownRow = {
  key: string;
  label: string;
  value: number;
  tone: string;
  filter: Filter;
  display?: string;
  detail?: string;
  badge?: string;
};

// Each row shows a value and a bar proportional to the supplied scale.
function Breakdown({ title, note, rows, scale, onOpen }: { title: string; note?: string; rows: BreakdownRow[]; scale: number; onOpen: (filter: Filter) => void }) {
  return (
    <Card sx={{ p: 2, flex: "1 1 320px" }}>
      <Typography variant="subtitle1" sx={{ fontWeight: 700, mb: note ? 0 : 1 }}>
        {title}
      </Typography>
      {note && (
        <Typography variant="caption" color="text.secondary" sx={{ display: "block", mb: 1 }}>
          {note}
        </Typography>
      )}
      {rows.length === 0 && (
        <Typography variant="body2" color="text.secondary">
          {t("Chưa có hồ sơ nào.")}
        </Typography>
      )}
      {rows.map((row) => (
        <ButtonBase
          key={row.key}
          onClick={() => onOpen(row.filter)}
          sx={{ width: "100%", display: "grid", gridTemplateColumns: "minmax(90px, 160px) 1fr auto", alignItems: "center", columnGap: 1.5, rowGap: 0.25, py: 0.75, textAlign: "left", borderRadius: 1 }}
        >
          <Box sx={{ minWidth: 0 }}>
            <Typography variant="body2" noWrap title={row.label}>
              {row.label}
            </Typography>
            {row.badge && (
              <Typography variant="caption" color="warning.dark" sx={{ display: "block", fontWeight: 700 }}>
                {row.badge}
              </Typography>
            )}
          </Box>
          <Box sx={{ height: 8, borderRadius: 4, bgcolor: "action.hover", overflow: "hidden" }}>
            <Box sx={{ height: "100%", width: `${scale > 0 ? (row.value / scale) * 100 : 0}%`, bgcolor: `${row.tone}.main` }} />
          </Box>
          <Typography variant="body2" sx={{ fontWeight: 700, minWidth: 32, textAlign: "right" }}>
            {row.display ?? row.value}
          </Typography>
          {row.detail && (
            <Typography variant="caption" color="text.secondary" sx={{ gridColumn: "1 / -1" }}>
              {row.detail}
            </Typography>
          )}
        </ButtonBase>
      ))}
    </Card>
  );
}

const listPath = (resource: string, filter: Filter) =>
  Object.keys(filter).length ? `/${resource}?filter=${encodeURIComponent(JSON.stringify(filter))}` : `/${resource}`;

// The counts of an entity with a process, over the records the user may see.
export default function StatsPage({ models }: { models: ModelMeta[] }) {
  const { resource = "" } = useParams();
  const navigate = useNavigate();
  const { model: modelName, entity: entityName } = splitResource(resource);
  const model = models.find((candidate) => candidate.name === modelName);
  const entity = model?.entities.find((candidate) => candidate.name === entityName);
  const [stats, setStats] = useState<EntityStats | null>(null);
  const [error, setError] = useState<string | null>(null);
  const targets = statsTargets(models);
  const [last, setLast] = useStore<string>("dxos.stats.resource", "");
  const [, setView] = useStore(`dxos.view.${resource}`, "list");
  // A number opens the records behind it, which only the table can filter.
  const openList = (filter: Filter) => {
    setView("list");
    navigate(listPath(resource, filter));
  };

  useEffect(() => {
    if (entity?.hasProcess) setLast(resource);
  }, [resource, entity?.hasProcess, setLast]);

  useEffect(() => {
    if (!entity?.hasProcess) return;
    // A slower answer for the record type picked before is dropped.
    let current = true;
    setStats(null);
    setError(null);
    getStats(modelName, entityName).then(
      (loaded) => {
        if (current) setStats(loaded);
      },
      (e: unknown) => {
        if (current) setError(e instanceof Error ? e.message : t("Không đọc được số liệu"));
      },
    );
    return () => {
      current = false;
    };
  }, [modelName, entityName, entity?.hasProcess]);

  const names = targets.map((target) => resourceName(target.model, target.entity.name));
  if (!resource && names.length > 0) return <Navigate to={`/stats/${names.includes(last) ? last : names[0]}`} replace />;
  if (!model || !entity?.hasProcess) return <Typography sx={{ p: 2 }}>{t("Loại hồ sơ này không có thống kê.")}</Typography>;

  const what = entity.label.charAt(0).toLowerCase() + entity.label.slice(1);
  const stateLabel = (status: string) => t(allStates(entity).find((state) => state.name === status)?.label ?? status);
  const units = unitLabels(model);
  const unitLabel = (unit: string) => units[unit] ?? unit;
  const timeInStatus = stats?.timeInStatus ?? [];
  const tone = (status: string) => {
    const value = TONES[status];
    return value && value !== "default" ? value : "secondary";
  };

  return (
    <Box>
      <Title title={t("Thống kê {what}", { what })} />
      <PageHeader
        title={t("Thống kê {what}", { what })}
        subtitle={
          stats
            ? t("Tính trên các hồ sơ bạn được xem, lúc {time}. Bấm vào một số để mở danh sách tương ứng.", { time: formatDateTime(stats.computedAt) })
            : t("Tính trên các hồ sơ bạn được xem.")
        }
        actions={
          names.length > 1 && (
            <TextField select size="small" margin="none" label={t("Loại hồ sơ")} value={resource} sx={{ width: 280, maxWidth: "100%" }} onChange={(event) => navigate(`/stats/${event.target.value}`, { replace: true })}>
              {targets.map((target) => (
                <MenuItem key={resourceName(target.model, target.entity.name)} value={resourceName(target.model, target.entity.name)}>
                  {target.entity.label} · {modelTitles(models)(target.model)}
                </MenuItem>
              ))}
            </TextField>
          )
        }
      />
      {error && <Alert severity="error">{error}</Alert>}
      {!stats && !error && <Skeleton variant="rounded" height={160} />}
      {stats && (
        <Box sx={{ display: "flex", flexDirection: "column", gap: 2 }}>
          <Box sx={{ display: "flex", gap: 2, flexWrap: "wrap" }}>
            <Tile icon={<AssignmentOutlinedIcon />} label={t("Tổng số hồ sơ")} value={stats.total} tone="primary" onClick={() => openList({})} />
            {hasDeadline(entity.process) && (
              <Tile
                icon={<ReportProblemOutlinedIcon />}
                label={t("Quá hạn")}
                value={stats.overdue}
                tone="error"
                onClick={() => openList({ "handle_by.lt": stats.computedAt })}
              />
            )}
            {stats.closedOnTime != null && stats.closedLate != null && stats.closedOnTime + stats.closedLate > 0 && (
              <Tile
                icon={<TaskAltOutlinedIcon />}
                label={t("Đúng hạn, {on}/{all} hồ sơ đã đóng", { on: stats.closedOnTime, all: stats.closedOnTime + stats.closedLate })}
                value={`${Math.round((100 * stats.closedOnTime) / (stats.closedOnTime + stats.closedLate))}%`}
                tone="success"
              />
            )}
            {stats.avgDecisionSeconds != null && (
              <Tile icon={<TimerOutlinedIcon />} label={t("Thời gian xử lý trung bình")} value={formatDuration(stats.avgDecisionSeconds)} tone="success" />
            )}
            {stats.avgOpenAgeSeconds != null && (
              <Tile icon={<HourglassBottomOutlinedIcon />} label={t("Tuổi trung bình hồ sơ đang mở")} value={formatDuration(stats.avgOpenAgeSeconds)} tone="info" />
            )}
            {stats.oldestOpenAgeSeconds != null && (
              <Tile icon={<HourglassBottomOutlinedIcon />} label={t("Hồ sơ đang mở lâu nhất")} value={formatDuration(stats.oldestOpenAgeSeconds)} tone="warning" />
            )}
          </Box>
          <Box sx={{ display: "flex", gap: 2, flexWrap: "wrap" }}>
            <Breakdown
              onOpen={openList}
              title={t("Theo trạng thái")}
              scale={stats.total}
              rows={stats.byStatus.map((row) => ({
                key: row.status,
                label: stateLabel(row.status),
                value: row.count,
                tone: tone(row.status),
                filter: { status: row.status },
              }))}
            />
            {entity.unitField && stats.byUnit && (
              <Breakdown
              onOpen={openList}
                title={t("Theo đơn vị")}
                scale={stats.total}
                rows={stats.byUnit.map((row) => ({
                  key: row.unit ?? "",
                  label: row.unit ? unitLabel(row.unit) : t("Chưa có đơn vị"),
                  value: row.count,
                  tone: "info",
                  filter: row.unit ? { [entity.unitField as string]: row.unit } : {},
                }))}
              />
            )}
            {timeInStatus.length > 0 && (
              <Breakdown
              onOpen={openList}
                title={t("Thời gian trung bình ở từng trạng thái")}
                note={t("Tính từ lúc hồ sơ vào trạng thái đến lúc rời đi; không tính trạng thái cuối.")}
                scale={timeInStatus[0].avgSeconds}
                rows={timeInStatus.map((row, index) => ({
                  key: row.status,
                  label: stateLabel(row.status),
                  value: row.avgSeconds,
                  display: formatDuration(row.avgSeconds),
                  detail: t("Lượt lâu nhất {max} · {visits} lượt", { max: formatDuration(row.maxSeconds), visits: row.visits }),
                  badge: index === 0 ? t("Chờ lâu nhất") : undefined,
                  tone: index === 0 ? "warning" : tone(row.status),
                  filter: { status: row.status },
                }))}
              />
            )}
          </Box>
          <ReportPanel key={resource} model={model} entity={entity} />
        </Box>
      )}
    </Box>
  );
}
