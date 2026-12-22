// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { useEffect, useState } from "react";
import {
  Alert,
  Box,
  Button,
  Card,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  IconButton,
  MenuItem,
  Skeleton,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  TextField,
  Tooltip,
  Typography,
} from "@mui/material";
import { useStore } from "react-admin";
import HistoryIcon from "@mui/icons-material/History";
import LayersOutlinedIcon from "@mui/icons-material/LayersOutlined";
import { formatDateTime, timeAgo } from "../shell/format";
import {
  abandonModel,
  getVersion,
  listApplied,
  listProjects,
  planRemove,
  reopenModel,
  removeModel,
  retireModel,
  listRuns,
  listVersions,
  planRollback,
  resumeModel,
  rollbackModel,
  setModelProject,
  type AppliedModel,
  type AppliedVersion,
  type Plan,
  type Project,
  type RemovalPlan,
  type Run,
} from "./api";
import { FAMILY_LABEL, RUN_STATUS, STEP_KIND, label, summarize, type ModelSummary } from "./labels";
import PlanPanel from "./PlanPanel";
import { ALL, ProjectFilter, ProjectSelect, inFilter } from "./ProjectFilter";
import { useAddress, useAddressSearch } from "../shell/back";
import { modelTitle } from "../admin/types";
import { t } from "../shell/t";

interface Props {
  refresh: number;
  onBrowse: () => void;
  onOpen: (model: string, content: string, version: number) => void;
  onChanged: (message: string) => void;
}

const message = (error: unknown) => (error instanceof Error ? error.message : t("Không xử lý được"));
const shortId = (id: string) => (id.length > 12 ? `${id.slice(0, 8)}…` : id);
// The name of who applied a version, or a short form of the user id for versions without one.
const applier = (version: { applied_by: string; applied_by_name: string | null }) =>
  version.applied_by_name || shortId(version.applied_by);

type Order = "recent" | "oldest" | "name" | "entities";

const ORDERS: Record<Order, string> = {
  recent: t("Sửa gần nhất"),
  oldest: t("Sửa lâu nhất"),
  name: t("Tên A đến Z"),
  entities: t("Nhiều loại hồ sơ nhất"),
};

// A model that does not run, stopped half way or has warnings waits for the administrator.
const troubled = (model: AppliedModel) => model.leftOut || model.held || model.warnings.length > 0;
// Compared without case and accents, so "ho tro" finds "Hỗ trợ".
const plain = (text: string) => text.normalize("NFD").replace(/\p{M}/gu, "").replace(/đ/gi, "d").toLowerCase();

// The models running now, with their history and the way back to the version before.
export default function ModelsTab({ refresh, onBrowse, onOpen, onChanged }: Props) {
  const [models, setModels] = useState<AppliedModel[] | null>(null);
  const [summaries, setSummaries] = useState<Record<string, ModelSummary | null>>({});
  const [error, setError] = useState<string | null>(null);
  const [history, setHistory] = useState<string | null>(null);
  const [working, setWorking] = useState<string | null>(null);
  const [giveUp, setGiveUp] = useState<AppliedModel | null>(null);
  const [retiring, setRetiring] = useState<AppliedModel | null>(null);
  // The model being removed, what removing it takes away, and the name typed to confirm.
  const [removal, setRemoval] = useState<{ model: AppliedModel; plan: RemovalPlan | null; typed: string; error: string | null } | null>(null);
  const [problem, setProblem] = useState<string | null>(null);
  const [projects, setProjects] = useState<Project[]>([]);
  const [params, change] = useAddress();
  const filter = params.get("project") ?? ALL;
  const setFilter = (next: string) => change({ project: next === ALL ? null : next });
  const [words, setWords] = useAddressSearch("q");
  const onlyTroubled = params.get("troubled") === "1";
  const setOnlyTroubled = (next: boolean) => change({ troubled: next ? "1" : null });
  const [order, setOrder] = useStore<Order>("dxos.models.order", "recent");
  // A change of project waits here until the administrator confirms it.
  const [moving, setMoving] = useState<{ model: AppliedModel; project: string | null } | null>(null);

  useEffect(() => {
    listProjects().then(setProjects, (e: unknown) => setProblem(message(e)));
    listApplied().then(
      (loaded) => {
        setModels(loaded);
        loaded.filter((model) => model.version > 0).forEach((model) => {
          void getVersion(model.model, model.version).then(
            (version) => setSummaries((current) => ({ ...current, [model.model]: summarize(version.content) })),
            () => undefined,
          );
        });
      },
      (e: unknown) => setError(message(e)),
    );
  }, [refresh]);

  const moveToProject = async (model: AppliedModel, project: string | null) => {
    setProblem(null);
    try {
      await setModelProject(model.model, project);
      setModels((current) => current?.map((item) => (item.model === model.model ? { ...item, project } : item)) ?? null);
      setProjects(await listProjects());
    } catch (e) {
      setProblem(message(e));
    }
  };

  const open = async (model: AppliedModel) => {
    try {
      const version = await getVersion(model.model, model.version);
      onOpen(model.model, version.content, model.version);
    } catch (e) {
      setError(message(e));
    }
  };

  // Finishes or gives up the apply of a model that stopped before it finished.
  const settle = async (model: AppliedModel, action: typeof resumeModel, done: string) => {
    setWorking(model.model);
    setProblem(null);
    try {
      await action(model.model);
      setGiveUp(null);
      onChanged(done);
    } catch (e) {
      setGiveUp(null);
      setProblem(message(e));
    } finally {
      setWorking(null);
    }
  };

  const startRemoval = async (model: AppliedModel) => {
    setRemoval({ model, plan: null, typed: "", error: null });
    try {
      const plan = await planRemove(model.model);
      setRemoval((current) => current && { ...current, plan });
    } catch (e) {
      setRemoval((current) => current && { ...current, error: message(e) });
    }
  };

  const confirmRemoval = async () => {
    if (!removal) return;
    setWorking(removal.model.model);
    try {
      await removeModel(removal.model.model);
      setRemoval(null);
      onChanged(t("Đã gỡ {model}", { model: removal.model.model }));
    } catch (e) {
      setRemoval((current) => current && { ...current, error: message(e) });
    } finally {
      setWorking(null);
    }
  };

  if (error) return <Alert severity="error">{error}</Alert>;
  if (!models) {
    return (
      <Box sx={{ display: "grid", gap: 2, gridTemplateColumns: "repeat(auto-fill, minmax(min(360px, 100%), 1fr))" }}>
        <Skeleton variant="rounded" height={170} />
        <Skeleton variant="rounded" height={170} />
      </Box>
    );
  }
  if (models.length === 0) {
    return (
      <Card sx={{ py: 8, textAlign: "center" }}>
        <LayersOutlinedIcon sx={{ fontSize: 48, color: "text.disabled", mb: 1 }} />
        <Typography variant="h6">{t("Chưa có mô hình nào được áp dụng")}</Typography>
        <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
          {t("Chọn một mẫu ở thư viện mẫu để có ngay một hệ thống chạy được.")}
        </Typography>
        <Button variant="contained" onClick={onBrowse}>
          {t("Xem thư viện mẫu")}
        </Button>
      </Card>
    );
  }

  const wanted = plain(words.trim());
  const count = models.filter(troubled).length;
  const size = (model: AppliedModel) => summaries[model.model]?.entities.length ?? 0;
  const shown = models
    .filter((model) => inFilter(filter, model.project))
    .filter((model) => !onlyTroubled || troubled(model))
    .filter((model) => !wanted || plain([model.model, modelTitle(model.model, model.label), ...(summaries[model.model]?.entities ?? []).map((entity) => entity.label)].join(" ")).includes(wanted))
    .sort((a, b) => {
      if (order === "name") return modelTitle(a.model, a.label).localeCompare(modelTitle(b.model, b.label), "vi");
      if (order === "entities") return size(b) - size(a) || a.model.localeCompare(b.model);
      const newer = Date.parse(b.applied_at) - Date.parse(a.applied_at);
      return order === "oldest" ? -newer : newer;
    });

  return (
    <Box>
      {problem && (
        <Alert severity="error" onClose={() => setProblem(null)} sx={{ mb: 2 }}>
          {problem}
        </Alert>
      )}
      <Box sx={{ mb: 2, display: "flex", gap: 1.5, alignItems: "center", flexWrap: "wrap" }}>
        <TextField size="small" type="search" label={t("Tìm mô hình")} placeholder={t("Tên mô hình hoặc loại hồ sơ")} value={words} onChange={(event) => setWords(event.target.value)} sx={{ width: 300, maxWidth: "100%" }} />
        <TextField select size="small" label={t("Sắp xếp")} value={order} onChange={(event) => setOrder(event.target.value as Order)} sx={{ width: 210 }}>
          {(Object.keys(ORDERS) as Order[]).map((key) => (
            <MenuItem key={key} value={key}>
              {ORDERS[key]}
            </MenuItem>
          ))}
        </TextField>
        {projects.length > 0 && <ProjectFilter projects={projects} value={filter} onChange={setFilter} />}
        {(count > 0 || onlyTroubled) && (
          <Chip color="warning" variant={onlyTroubled ? "filled" : "outlined"} label={t("Cần xử lý ({n})", { n: count })} onClick={() => setOnlyTroubled(!onlyTroubled)} aria-pressed={onlyTroubled} />
        )}
        <Box sx={{ flexGrow: 1 }} />
        <Typography variant="body2" color="text.secondary">
          {t("{shown}/{total} mô hình", { shown: shown.length, total: models.length })}
        </Typography>
      </Box>
      {shown.length === 0 && (
        <Typography variant="body2" color="text.secondary">
          {t("Không có mô hình nào khớp.")}
        </Typography>
      )}
      <Box sx={{ display: "grid", gap: 2, gridTemplateColumns: "repeat(auto-fill, minmax(min(360px, 100%), 1fr))" }}>
        {shown.map((model) => {
          const summary = summaries[model.model];
          return (
            <Card key={model.model} sx={{ p: 2.5, display: "flex", flexDirection: "column", gap: 1.5 }}>
              <Box sx={{ display: "flex", alignItems: "center", justifyContent: "space-between", gap: 1 }}>
                <Typography variant="h6" noWrap>
                  {modelTitle(model.model, model.label)}
                </Typography>
                <Box sx={{ display: "flex", gap: 0.75 }}>
                  {model.leftOut && <Chip size="small" color="error" label={t("Không chạy")} />}
                  {model.retired && (
                    <Tooltip title={t("Chỉ xem được. Mở lại để dùng tiếp.")}>
                      <Chip size="small" label={t("Đã ngừng")} />
                    </Tooltip>
                  )}
                  {model.held && <Chip size="small" color="warning" label={t("Đang dừng dở")} />}
                  <Chip size="small" color="primary" label={model.version > 0 ? t("Phiên bản {version}", { version: model.version }) : t("Chưa có phiên bản")} />
                </Box>
              </Box>
              {model.leftOut && (
                <Alert severity="error" sx={{ py: 0 }}>
                  {t("Phiên bản đã lưu không qua được các kiểm tra của bản này nên mô hình chưa chạy: {problems}. Dữ liệu và các phiên bản đã lưu còn nguyên; mô hình chạy lại khi phiên bản đã lưu qua được kiểm tra.", { problems: (model.problems ?? []).join("; ") })}
                </Alert>
              )}
              {model.warnings.length > 0 && (
                <Alert severity="warning" sx={{ py: 0 }}>
                  {t("Mô hình đang chạy, nhưng tệp còn chỗ không qua được kiểm tra của bản này: {problems}. Sửa tệp rồi áp dụng lại để khai báo đúng.", { problems: model.warnings.join("; ") })}
                </Alert>
              )}
              {model.held && (
                <Alert severity="warning" sx={{ py: 0 }}>
                  {model.version > 0
                    ? t("Lần áp dụng gần nhất dừng giữa chừng nên người dùng chưa vào được mô hình này. Tiếp tục để hoàn tất, hoặc hủy bỏ để đưa các bảng về phiên bản {version}.", { version: model.version })
                    : t("Lần áp dụng đầu tiên dừng giữa chừng nên mô hình chưa dùng được. Tiếp tục để hoàn tất, hoặc hủy bỏ để xóa những gì lần đó đã tạo.")}
                </Alert>
              )}
              <Typography variant="body2" color="text.secondary">
                {model.version > 0 ? t("Áp dụng {time}", { time: timeAgo(model.applied_at) }) : t("Bắt đầu áp dụng {time}", { time: timeAgo(model.applied_at) })}
                <Tooltip title={t("{time} · người dùng {user}", { time: formatDateTime(model.applied_at), user: model.applied_by })}>
                  <span>{t(" · bởi {name}", { name: applier(model) })}</span>
                </Tooltip>
              </Typography>
              {(projects.length > 0 || model.project !== null) && (
                <ProjectSelect projects={projects} value={model.project} onChange={(project) => setMoving({ model, project })} />
              )}
              {summary ? (
                <>
                  <Box sx={{ display: "flex", gap: 0.75, flexWrap: "wrap" }}>
                    {summary.entities.map((entity) => (
                      <Tooltip key={entity.name} title={FAMILY_LABEL[entity.family] ?? entity.family}>
                        <Chip size="small" variant="outlined" label={entity.label} />
                      </Tooltip>
                    ))}
                  </Box>
                  <Typography variant="caption" color="text.secondary">
                    {t("{entities} loại hồ sơ · {roles} vai · {units} đơn vị", { entities: summary.entities.length, roles: summary.roles, units: summary.units })}
                  </Typography>
                </>
              ) : model.version > 0 ? (
                <Skeleton height={48} />
              ) : null}
              <Box sx={{ display: "flex", gap: 1, mt: "auto", pt: 0.5, flexWrap: "wrap" }}>
                {model.held && (
                  <>
                    <Button
                      variant="contained"
                      color="warning"
                      disabled={working === model.model}
                      onClick={() => settle(model, resumeModel, t("Đã hoàn tất việc áp dụng {model}", { model: model.model }))}
                    >
                      {t("Tiếp tục áp dụng")}
                    </Button>
                    <Button color="error" disabled={working === model.model} onClick={() => setGiveUp(model)}>
                      {t("Hủy bỏ")}
                    </Button>
                  </>
                )}
                {model.version > 0 && (
                  <Button variant={model.held ? "outlined" : "contained"} onClick={() => open(model)}>
                    {model.retired ? t("Xem mô hình") : t("Sửa mô hình")}
                  </Button>
                )}
                <Tooltip title={t("Lịch sử")}>
                  <IconButton aria-label={t("Lịch sử")} onClick={() => setHistory(model.model)}>
                    <HistoryIcon fontSize="small" />
                  </IconButton>
                </Tooltip>
                {model.version > 0 && !model.held && !model.leftOut && (
                  <Box sx={{ ml: "auto", display: "flex", gap: 0.5, whiteSpace: "nowrap" }}>
                    {model.retired ? (
                      <>
                        <Button disabled={working === model.model} onClick={() => settle(model, reopenModel, t("Đã mở lại {model}", { model: model.model }))}>
                          {t("Mở lại")}
                        </Button>
                        <Button color="error" onClick={() => void startRemoval(model)}>
                          {t("Gỡ hẳn")}
                        </Button>
                      </>
                    ) : (
                      <Button onClick={() => setRetiring(model)}>{t("Ngừng dùng")}</Button>
                    )}
                  </Box>
                )}
              </Box>
            </Card>
          );
        })}
      </Box>
      {moving && (
        <Dialog open onClose={() => setMoving(null)} maxWidth="sm" fullWidth>
          <DialogTitle>{t("Đổi dự án của {model}?", { model: modelTitle(moving.model.model, moving.model.label) })}</DialogTitle>
          <DialogContent>
            <Typography variant="body2">
              {t("Quản trị viên của dự án cũ không còn gán được vai của mô hình này, còn quản trị viên của dự án mới thì gán được cho thành viên của dự án mới. Các vai đã gán cho tài khoản vẫn giữ nguyên, kể cả với người không thuộc dự án mới.")}
            </Typography>
          </DialogContent>
          <DialogActions>
            <Button onClick={() => setMoving(null)}>{t("Giữ nguyên")}</Button>
            <Button
              variant="contained"
              onClick={() => {
                void moveToProject(moving.model, moving.project);
                setMoving(null);
              }}
            >
              {t("Đổi dự án")}
            </Button>
          </DialogActions>
        </Dialog>
      )}
      {retiring && (
        <Dialog open onClose={() => setRetiring(null)} maxWidth="sm" fullWidth>
          <DialogTitle>{t("Ngừng dùng {model}?", { model: modelTitle(retiring.model, retiring.label) })}</DialogTitle>
          <DialogContent>
            <Typography variant="body2">
              {t("Người dùng chỉ còn xem được, không tạo hay xử lý hồ sơ. Dữ liệu giữ nguyên, mở lại lúc nào cũng được.")}
            </Typography>
          </DialogContent>
          <DialogActions>
            <Button onClick={() => setRetiring(null)}>{t("Giữ nguyên")}</Button>
            <Button
              variant="contained"
              disabled={working === retiring.model}
              onClick={() => {
                const target = retiring;
                setRetiring(null);
                void settle(target, retireModel, t("Đã ngừng dùng {model}", { model: target.model }));
              }}
            >
              {t("Ngừng dùng")}
            </Button>
          </DialogActions>
        </Dialog>
      )}
      {removal && (
        <Dialog open onClose={() => setRemoval(null)} maxWidth="sm" fullWidth>
          <DialogTitle>{t("Gỡ hẳn {model}?", { model: modelTitle(removal.model.model, removal.model.label) })}</DialogTitle>
          <DialogContent>
            {removal.error && (
              <Alert severity="error" sx={{ mb: 2 }}>
                {removal.error}
              </Alert>
            )}
            {!removal.plan && !removal.error && <Skeleton height={80} />}
            {removal.plan && <RemovalSummary plan={removal.plan} />}
            {removal.plan && removal.plan.rejections.length === 0 && (
              <TextField
                size="small"
                fullWidth
                sx={{ mt: 2 }}
                label={t("Gõ tên mô hình ({model}) để xác nhận", { model: removal.model.model })}
                value={removal.typed}
                onChange={(event) => setRemoval({ ...removal, typed: event.target.value })}
              />
            )}
          </DialogContent>
          <DialogActions>
            <Button onClick={() => setRemoval(null)}>{t("Giữ nguyên")}</Button>
            <Button
              color="error"
              variant="contained"
              disabled={!removal.plan || removal.plan.rejections.length > 0 || removal.typed !== removal.model.model || working === removal.model.model}
              onClick={() => void confirmRemoval()}
            >
              {t("Gỡ hẳn")}
            </Button>
          </DialogActions>
        </Dialog>
      )}
      {giveUp && (
        <Dialog open onClose={() => setGiveUp(null)} maxWidth="sm" fullWidth>
          <DialogTitle>{t("Hủy bỏ lần áp dụng dở của {model}?", { model: modelTitle(giveUp.model, giveUp.label) })}</DialogTitle>
          <DialogContent>
            <Typography variant="body2">
              {giveUp.version > 0
                ? t("Các bảng được đưa về phiên bản {version}. Cột và bảng mà lần áp dụng dở đã thêm sẽ bị xóa cùng dữ liệu trong đó, còn những gì nó đã xóa thì không quay lại. Hãy sao lưu bằng deploy/backup.sh trước nếu cần.", { version: giveUp.version })
                : t("Lược đồ và các bảng mà lần áp dụng đầu tiên đã tạo sẽ bị xóa cùng dữ liệu trong đó.")}
            </Typography>
          </DialogContent>
          <DialogActions>
            <Button onClick={() => setGiveUp(null)}>{t("Giữ nguyên")}</Button>
            <Button
              color="error"
              variant="contained"
              disabled={working === giveUp.model}
              onClick={() => settle(giveUp, abandonModel, t("Đã hủy bỏ lần áp dụng dở của {model}", { model: giveUp.model }))}
            >
              {t("Hủy bỏ lần áp dụng")}
            </Button>
          </DialogActions>
        </Dialog>
      )}
      {history && <HistoryDialog model={history} label={models.find((m) => m.model === history)?.label} hasVersion={(models.find((m) => m.model === history)?.version ?? 0) > 0} onClose={() => setHistory(null)} onChanged={onChanged} />}
    </Box>
  );
}

// What removing a model takes away, in the order an administrator weighs it.
function RemovalSummary({ plan }: { plan: RemovalPlan }) {
  const label = (entity: string) => plan.labels[entity] ?? entity;
  const open = Object.entries(plan.openRecords);
  // Open records have their own sentences; a held model is listed before them.
  const others = plan.retired ? plan.rejections : plan.rejections.slice(0, plan.rejections.length - open.length);
  const counts = [
    plan.files > 0 && t("{n} tệp đính kèm", { n: plan.files }),
    plan.clients.length > 0 && `${t("{n} ứng dụng ngoài", { n: plan.clients.length })} (${plan.clients.join(", ")})`,
    plan.holders > 0 && t("{n} người giữ vai", { n: plan.holders }),
    plan.drafts > 0 && t("{n} bản nháp mở", { n: plan.drafts }),
  ].filter(Boolean);
  return (
    <Box sx={{ display: "grid", gap: 1.5 }}>
      <Typography variant="body2">
        {t("Xóa toàn bộ dữ liệu, tệp, vai và ứng dụng ngoài của mô hình.")} <strong>{t("Không hoàn tác được.")}</strong>{" "}
        {t("Lịch sử thay đổi vẫn được giữ.")}
      </Typography>
      {others.map((reason) => (
        <Alert key={reason} severity="error" sx={{ py: 0 }}>
          {reason}
        </Alert>
      ))}
      {open.map(([entity, count]) => (
        <Alert key={entity} severity={plan.retired ? "warning" : "error"} sx={{ py: 0 }}>
          {plan.retired
            ? t("Còn {n} hồ sơ {entity} đang xử lý và sẽ mất theo mô hình.", { n: count, entity: label(entity) })
            : t("Còn {n} hồ sơ {entity} đang xử lý. Hoàn tất hoặc rút hồ sơ, hoặc ngừng dùng mô hình, rồi gỡ.", { n: count, entity: label(entity) })}
        </Alert>
      ))}
      <Table size="small">
        <TableBody>
          {Object.entries(plan.records).map(([entity, count]) => (
            <TableRow key={entity}>
              <TableCell>{label(entity)}</TableCell>
              <TableCell align="right">{t("{n} hồ sơ", { n: count })}</TableCell>
              <TableCell align="right">{plan.openRecords[entity] ? t("{n} đang xử lý", { n: plan.openRecords[entity] }) : ""}</TableCell>
            </TableRow>
          ))}
        </TableBody>
      </Table>
      {counts.length > 0 && (
        <Typography variant="caption" color="text.secondary">
          {counts.join(" · ")}
        </Typography>
      )}
    </Box>
  );
}

function HistoryDialog({
  model,
  label: modelLabel,
  hasVersion,
  onClose,
  onChanged,
}: {
  model: string;
  label?: string | null;
  hasVersion: boolean;
  onClose: () => void;
  onChanged: (message: string) => void;
}) {
  const [versions, setVersions] = useState<AppliedVersion[]>([]);
  const [runs, setRuns] = useState<Run[]>([]);
  const [plan, setPlan] = useState<Plan | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (hasVersion) listVersions(model).then(setVersions, (e: unknown) => setError(message(e)));
    listRuns(model).then(setRuns, (e: unknown) => setError(message(e)));
  }, [model, hasVersion]);

  const back = async () => {
    setBusy(true);
    try {
      setPlan(await planRollback(model));
    } catch (e) {
      setError(message(e));
    } finally {
      setBusy(false);
    }
  };

  const confirm = async (accept?: string) => {
    if (!plan) return;
    setBusy(true);
    try {
      const done = await rollbackModel(model, plan.fromVersion, accept);
      onChanged(t("Đã quay về nội dung phiên bản trước, thành phiên bản {version} của {model}", { version: done.version, model }));
      onClose();
    } catch (e) {
      setError(message(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Dialog open onClose={onClose} maxWidth="md" fullWidth>
      <DialogTitle>{t("Lịch sử của {model}", { model: modelTitle(model, modelLabel) })}</DialogTitle>
      <DialogContent>
        {error && <Alert severity="error">{error}</Alert>}
        <Typography variant="subtitle2" sx={{ mt: 1, mb: 0.5 }}>
          {t("Các phiên bản")}
        </Typography>
        <Table size="small">
          <TableBody>
            {versions.map((version, index) => (
              <TableRow key={version.version}>
                <TableCell>
                  {t("Phiên bản {version}", { version: version.version })}
                  {index === 0 && <Chip size="small" color="primary" label={t("Đang chạy")} sx={{ ml: 1 }} />}
                </TableCell>
                <TableCell>{formatDateTime(version.applied_at)}</TableCell>
                <TableCell>
                  <Tooltip title={version.applied_by}>
                    <span>{applier(version)}</span>
                  </Tooltip>
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
        <Typography variant="subtitle2" sx={{ mt: 2.5, mb: 0.5 }}>
          {t("Các lần áp dụng")}
        </Typography>
        <Table size="small">
          <TableHead>
            <TableRow>
              <TableCell>{t("Lần")}</TableCell>
              <TableCell>{t("Kết quả")}</TableCell>
              <TableCell>{t("Bắt đầu")}</TableCell>
              <TableCell>{t("Các bước")}</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {runs.map((run) => (
              <TableRow key={run.id}>
                <TableCell>{run.id}</TableCell>
                <TableCell>
                  <Chip
                    size="small"
                    variant="outlined"
                    color={run.status === "done" ? "success" : run.status === "failed" ? "error" : "default"}
                    label={label(RUN_STATUS, run.status)}
                  />
                </TableCell>
                <TableCell>{formatDateTime(run.started_at)}</TableCell>
                <TableCell>{steps(run.steps)}</TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
        {plan && <PlanPanel plan={plan} busy={busy} applyLabel={t("Quay về")} onApply={confirm} />}
      </DialogContent>
      <DialogActions>
        {versions.length > 1 && !plan && (
          <Button disabled={busy} onClick={back}>
            {t("Quay về phiên bản trước")}
          </Button>
        )}
        <Button onClick={onClose}>{t("Đóng")}</Button>
      </DialogActions>
    </Dialog>
  );
}

function steps(raw: string): string {
  try {
    const list = JSON.parse(raw) as { kind: string; target: string; status: string }[];
    const failed = list.filter((step) => step.status !== "done");
    return failed.length === 0
      ? t("{n} bước đều xong", { n: list.length })
      : failed.map((step) => `${label(STEP_KIND, step.kind)} (${label(RUN_STATUS, step.status)})`).join(", ");
  } catch {
    return "";
  }
}
