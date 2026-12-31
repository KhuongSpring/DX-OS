// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { useEffect, useMemo, useState } from "react";
import {
  Alert,
  Box,
  Button,
  Card,
  Checkbox,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogContentText,
  DialogTitle,
  FormControlLabel,
  IconButton,
  Skeleton,
  Tab,
  Tabs,
  Tooltip,
  Typography,
} from "@mui/material";
import ArrowBackIcon from "@mui/icons-material/ArrowBack";
import CloseIcon from "@mui/icons-material/Close";
import OpenInFullIcon from "@mui/icons-material/OpenInFull";
import { formatDateTime } from "../shell/format";
import { t } from "../shell/t";
import { applyDraft, getVersion, discardDraft, reviewDraft, runDraftScenario, type Draft, type DraftReview as Review, type Plan, type ScenarioReport } from "./api";
import AiReviewPanel from "./AiReviewPanel";
import ChangeSummary from "./ChangeSummary";
import { DRAFT_SOURCE, DraftChips } from "./DraftsTab";
import { CHANGE_KIND, label } from "./labels";
import PlanPanel, { ChangeTable } from "./PlanPanel";
import RetiredNotice, { useRetired } from "./RetiredNotice";
import ScenarioPanel from "./ScenarioPanel";
import TrialPanel from "./TrialPanel";
import { appendFlow } from "./scenarioModel";
import { failedSteps } from "./trialModel";
import { removalText } from "./removalText";
import { summarize } from "./reviewSummary";
import YamlDiff from "./YamlDiff";

interface Props {
  id: number;
  onBack: () => void;
  onEdit: (draft: Draft) => void;
  onApplied: (id: number, message: string) => void;
  onDiscarded: (id: number, message: string) => void;
}

const message = (error: unknown) => (error instanceof Error ? error.message : t("Không xử lý được"));

// The changes of a plan that the sentences of the summary do not spell out.
const UNSPOKEN = ["CHANGE_UI", "CHANGE_DOCUMENTS", "CHANGE_AI_TASKS"];

function unspoken(plan: Plan | null): Record<string, string[]> {
  const notes: Record<string, string[]> = Object.create(null);
  for (const change of plan?.changes ?? []) {
    if (UNSPOKEN.includes(change.kind)) notes[change.entity] = [...(notes[change.entity] ?? []), label(CHANGE_KIND, change.kind)];
  }
  return notes;
}

function ModelFile({ before, after, version }: { before: string | null; after: string; version: number | null }) {
  const [zoomed, setZoomed] = useState(false);
  const title = version === null ? t("Tệp mô hình") : t("Tệp mô hình so với phiên bản {version}", { version });
  return (
    <Card component="section" aria-label={title} sx={{ p: 2.5, minWidth: 0 }}>
      <Box sx={{ display: "flex", alignItems: "center", gap: 1, mb: 1.5 }}>
        <Typography variant="h6" sx={{ flexGrow: 1 }}>
          {title}
        </Typography>
        <Tooltip title={t("Mở to")}>
          <IconButton size="small" onClick={() => setZoomed(true)} aria-label={t("Mở to tệp mô hình")}>
            <OpenInFullIcon fontSize="small" />
          </IconButton>
        </Tooltip>
      </Box>
      <YamlDiff before={before} after={after} folded height={520} />
      <Dialog open={zoomed} onClose={() => setZoomed(false)} maxWidth="xl" fullWidth>
        <DialogTitle sx={{ display: "flex", alignItems: "center", gap: 1 }}>
          <Box sx={{ flexGrow: 1 }}>{title}</Box>
          <IconButton onClick={() => setZoomed(false)} aria-label={t("Đóng")}>
            <CloseIcon />
          </IconButton>
        </DialogTitle>
        <DialogContent>
          <YamlDiff before={before} after={after} height="74vh" />
        </DialogContent>
      </Dialog>
    </Card>
  );
}

type TabName = "changes" | "trial" | "scenario" | "ai";

function CheckLine({ name, value, color }: { name: string; value: string; color?: "success" | "error" | "warning" }) {
  return (
    <Box sx={{ display: "flex", justifyContent: "space-between", gap: 1 }}>
      <Typography variant="body2" color="text.secondary">
        {name}
      </Typography>
      <Typography variant="body2" color={color ? `${color}.main` : "text.primary"}>
        {value}
      </Typography>
    </Box>
  );
}

// Everything to check before a draft is applied, in tabs: what changes, a trial, the scenario and
// the review of a model. The plan and the apply button stay beside them.
export default function DraftReview({ id, onBack, onEdit, onApplied, onDiscarded }: Props) {
  const [review, setReview] = useState<Review | null>(null);
  const [failure, setFailure] = useState<string | null>(null);
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [asking, setAsking] = useState(false);
  // Run the scenario of the draft first and apply only when it passes.
  const [testFirst, setTestFirst] = useState(true);
  // Counts the reads, so that a review read again asks for its confirmation again.
  const [reading, setReading] = useState(0);
  const [tab, setTab] = useState<TabName>("changes");
  const [report, setReport] = useState<ScenarioReport | null>(null);
  // The scenario while it is edited; null until it is touched.
  const [edited, setEdited] = useState<string | null>(null);

  // biome-ignore lint/correctness/useExhaustiveDependencies: another draft starts from nothing
  useEffect(() => {
    setReview(null);
    setReport(null);
    setEdited(null);
    setTab("changes");
  }, [id]);

  useEffect(() => {
    let current = true;
    setFailure(null);
    reviewDraft(id).then(
      (result) => current && setReview(result),
      (e: unknown) => current && setFailure(message(e)),
    );
    return () => {
      current = false;
    };
  }, [id, reading]);

  const { retired, reopen, problem: reopenProblem } = useRetired(review?.draft.status === "open" ? review.draft.model : null);

  const summary = useMemo(() => {
    if (!review?.facts) return null;
    const { previous } = review;
    return summarize(previous, { facts: review.facts, processes: review.processes });
  }, [review]);

  // The scenario of the running version, read when the file of the draft changes nothing else.
  const [running, setRunning] = useState<string | null>(null);
  useEffect(() => {
    let current = true;
    setRunning(null);
    if (review?.plan?.action === "unchanged" && review.draft.status === "open") {
      getVersion(review.draft.model, review.draft.currentVersion).then(
        (version) => current && setRunning(version.scenario ?? ""),
        () => undefined,
      );
    }
    return () => {
      current = false;
    };
  }, [review]);

  const back = (
    <Button startIcon={<ArrowBackIcon />} onClick={onBack} sx={{ justifySelf: "start" }}>
      {t("Quay lại")}
    </Button>
  );
  if (failure) {
    return (
      <Box sx={{ display: "grid", gap: 2 }}>
        {back}
        <Alert severity="error">{failure}</Alert>
      </Box>
    );
  }
  if (!review) {
    return (
      <Box sx={{ display: "grid", gap: 2 }}>
        {back}
        <Skeleton height={48} />
        <Skeleton height={48} />
      </Box>
    );
  }

  const { draft, plan, facts, previous, removed } = review;
  const open = draft.status === "open";
  const context = { entities: facts?.entities ?? [], processes: review.processes };
  const scenario = edited ?? draft.scenario ?? "";
  const failed = report ? failedSteps(report, context).length : 0;
  const findings = review.aiReview?.findings.length ?? 0;
  const count = (name: string, n: number) => (n > 0 ? `${name} (${n})` : name);
  const scenarioState = !draft.scenario ? t("Chưa có") : !report ? t("Chưa chạy") : report.ok ? t("Đạt") : t("Không đạt");
  const aiState = !review.aiReview
    ? t("Chưa rà")
    : !review.aiReview.current
      ? t("Đã cũ")
      : findings > 0
        ? t("{n} cảnh báo", { n: findings })
        : t("Không có cảnh báo");

  const apply = async (accept?: string) => {
    setBusy(true);
    setProblem(null);
    try {
      if (draft.scenario && testFirst) {
        const result = await runDraftScenario(draft.id, draft.revision);
        setReport(result);
        if (!result.ok) {
          setTab("scenario");
          setProblem(t("Kịch bản kiểm không đạt, chưa áp dụng gì: {steps}", { steps: failedSteps(result, context).join(" ") }));
          return;
        }
      }
      const done = await applyDraft(draft.id, draft.revision, accept);
      const applied = { model: done.model, version: done.version };
      const said = {
        scenario: t("Đã lưu kịch bản vào {model} phiên bản {version}", applied),
        unchanged: t("{model} phiên bản {version} đã giống bản nháp, không có gì thay đổi", applied),
      }[done.status];
      onApplied(draft.id, said ?? t("Đã áp dụng {model} phiên bản {version}", applied));
    } catch (error) {
      // The draft or the model may have moved on, so the review is read again.
      setProblem(message(error));
      setReading((value) => value + 1);
    } finally {
      setBusy(false);
    }
  };
  const discard = async () => {
    setAsking(false);
    setBusy(true);
    setProblem(null);
    try {
      await discardDraft(draft.id);
      onDiscarded(draft.id, t("Đã bỏ bản nháp #{id}", { id: draft.id }));
    } catch (error) {
      setProblem(message(error));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Box sx={{ display: "grid", gridTemplateColumns: "minmax(0, 1fr)", gap: 2 }}>
      {back}
      <Card sx={{ p: 2.5 }}>
        <Box sx={{ display: "flex", gap: 1.5, alignItems: "center", flexWrap: "wrap" }}>
          <Typography variant="h6">{t("Bản nháp #{id}: {model}", { id: draft.id, model: draft.model })}</Typography>
          <DraftChips draft={draft} />
          <Chip size="small" variant="outlined" label={DRAFT_SOURCE[draft.source] ?? draft.source} />
          <Box sx={{ flexGrow: 1 }} />
          {open && (
            <>
              <Button variant="outlined" disabled={busy} onClick={() => onEdit(draft)}>
                {t("Mở trong trình soạn")}
              </Button>
              <Button color="warning" disabled={busy} onClick={() => setAsking(true)} sx={{ whiteSpace: "nowrap" }}>
                {t("Bỏ bản nháp")}
              </Button>
            </>
          )}
        </Box>
        <Typography variant="body2" color="text.secondary" sx={{ mt: 1 }}>
          {draft.baseVersion === 0 ? t("Mô hình mới") : t("Viết trên phiên bản {version}", { version: draft.baseVersion })}
          {" · "}
          {t("Sửa lần cuối {time} bởi {name}", { time: formatDateTime(draft.updatedAt), name: draft.updatedByName ?? "—" })}
          {draft.appliedVersion !== null && ` · ${t("Đã thành phiên bản {version}", { version: draft.appliedVersion })}`}
        </Typography>
        {draft.request && (
          <Typography variant="body2" sx={{ mt: 1, whiteSpace: "pre-line", overflowWrap: "anywhere" }}>
            <strong>{t("Yêu cầu")}: </strong>
            {draft.request}
          </Typography>
        )}
      </Card>
      {retired && (
        <RetiredNotice
          problem={reopenProblem}
          onReopen={() =>
            void reopen().then((done) => {
              if (done) setReading((value) => value + 1);
            })
          }
        />
      )}
      {problem && <Alert severity="error">{problem}</Alert>}
      {review.problems.length > 0 && (
        <Alert severity="error">
          {facts ? t("Chưa lập được kế hoạch cho bản nháp này:") : t("Tệp của bản nháp không còn được chấp nhận:")}
          {review.problems.map((text) => (
            <div key={text}>{text}</div>
          ))}
        </Alert>
      )}
      {draft.stale && (
        <Alert severity="warning">
          {t("Bản nháp viết trên phiên bản {base} nhưng mô hình đang chạy phiên bản {current}, nên chưa áp dụng được. Mở trong trình soạn, đối chiếu với bản đang chạy rồi lưu lại.", {
            base: draft.baseVersion,
            current: draft.currentVersion,
          })}
        </Alert>
      )}
      <Box sx={{ display: "grid", gap: 2, alignItems: "start", gridTemplateColumns: { xs: "minmax(0, 1fr)", lg: "minmax(0, 1fr) 340px" } }}>
        {/* On a narrow window the plan and its apply button come before the tabs. */}
        <Box sx={{ display: "grid", gap: 2, gridTemplateColumns: "minmax(0, 1fr)", minWidth: 0 }}>
          <Tabs value={tab} onChange={(_, next: TabName) => setTab(next)} variant="scrollable">
            <Tab value="changes" label={count(t("Thay đổi"), plan?.changes.length ?? 0)} />
            {open && facts && <Tab value="trial" label={t("Chạy thử")} />}
            {facts && <Tab value="scenario" label={count(t("Kịch bản"), failed)} />}
            <Tab value="ai" label={count(t("Rà soát AI"), findings)} />
          </Tabs>
          {/* Every tab stays in place while hidden, so a trial and an edit survive a look elsewhere. */}
          <Box hidden={tab !== "changes"} sx={{ display: tab === "changes" ? "grid" : "none", gap: 2, gridTemplateColumns: "minmax(0, 1fr)" }}>
        {removed.length > 0 && (
          <Alert severity={removed.some((item) => item.losesData) ? "error" : "warning"} data-testid="draft-removed">
            <strong>{t("Bản nháp bỏ {n} mục so với bản đang chạy:", { n: removed.length })}</strong>
            <Box component="ul" sx={{ m: 0, pl: 2.5, columns: { md: removed.length > 3 ? 2 : 1 } }}>
              {removed.map((item) => (
                <li key={`${item.kind}-${item.entity}-${item.name}`}>
                  {removalText(item)}
                  {item.losesData && ` — ${t("dữ liệu đã lưu bị xóa")}`}
                </li>
              ))}
            </Box>
          </Alert>
        )}
            <ModelFile before={previous?.content ?? null} after={review.content} version={previous?.version ?? null} />
            {facts && summary && <ChangeSummary summary={summary} previous={previous?.version ?? null} notes={unspoken(plan)} />}
            {plan && plan.changes.length + plan.statements.length > 0 && (
              <Card sx={{ p: 2.5, overflowX: "auto" }}>
                <ChangeTable plan={plan} />
              </Card>
            )}
          </Box>
          {open && facts && (
            <Box hidden={tab !== "trial"}>
              <TrialPanel
                key={`${draft.id}-${draft.content}`}
                draft={draft}
                context={context}
                roles={facts.roles}
                units={facts.units}
                onRecord={(flow) => {
                  setEdited(appendFlow(scenario, flow, context));
                  setReport(null);
                  setTab("scenario");
                }}
              />
            </Box>
          )}
          {facts && (
            <Box hidden={tab !== "scenario"}>
              <ScenarioPanel key={draft.id} draft={draft} context={context} roles={facts.roles} units={facts.units} scenario={scenario} onScenario={setEdited} report={report} onReport={setReport} onSaved={() => setReading((value) => value + 1)} />
            </Box>
          )}
          <Box hidden={tab !== "ai"}>
            <AiReviewPanel
              key={`${draft.id}-${reading}`}
              id={draft.id}
              open={open}
              saved={review.aiReview}
              onReviewed={(aiReview) => setReview((current) => current && { ...current, aiReview })}
            />
          </Box>
        </Box>
        <Card component="aside" aria-label={t("Trước khi áp dụng")} sx={{ p: 2.5, display: "grid", gap: 1, order: { xs: -1, lg: 0 }, position: { lg: "sticky" }, top: { lg: 64 }, maxHeight: { lg: "calc(100vh - 80px)" }, overflowY: "auto" }}>
          <Typography variant="subtitle1">{t("Trước khi áp dụng")}</Typography>
          {facts && <CheckLine name={t("Kịch bản")} value={scenarioState} color={report ? (report.ok ? "success" : "error") : undefined} />}
          <CheckLine name={t("Rà soát AI")} value={aiState} color={findings > 0 ? "warning" : undefined} />
          {open && draft.scenario && (
            <FormControlLabel
              control={<Checkbox checked={testFirst} onChange={(e) => setTestFirst(e.target.checked)} />}
              label={t("Chạy kịch bản kiểm trước khi áp dụng")}
            />
          )}
          {open && running !== null && draft.scenario !== null && draft.scenario !== running && !draft.stale && !retired && (
            <Button variant="contained" disabled={busy || scenario !== (draft.scenario ?? "")} onClick={() => void apply()}>
              {t("Lưu kịch bản vào mô hình")}
            </Button>
          )}
          {plan ? (
            <PlanPanel key={reading} brief actionFirst plan={plan} busy={busy} applyLabel={t("Áp dụng bản nháp")} onApply={!open || draft.stale || retired ? undefined : apply} />
          ) : (
            <Typography variant="body2">{t("Chưa lập được kế hoạch.")}</Typography>
          )}
        </Card>
      </Box>
      <Dialog open={asking} onClose={() => setAsking(false)} maxWidth="xs" fullWidth>
        <DialogTitle>{t("Bỏ bản nháp?")}</DialogTitle>
        <DialogContent>
          <DialogContentText>{t("Bản nháp #{id} được giữ lại ở trạng thái đã bỏ và không áp dụng được nữa.", { id: draft.id })}</DialogContentText>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setAsking(false)}>{t("Hủy")}</Button>
          <Button color="warning" variant="contained" onClick={discard}>
            {t("Bỏ bản nháp")}
          </Button>
        </DialogActions>
      </Dialog>
    </Box>
  );
}
