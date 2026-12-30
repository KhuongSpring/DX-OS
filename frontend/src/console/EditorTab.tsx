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
  DialogContent,
  DialogTitle,
  FormControlLabel,
  IconButton,
  MenuItem,
  Skeleton,
  Step,
  StepLabel,
  Stepper,
  TextField,
  ToggleButton,
  ToggleButtonGroup,
  Tooltip,
  Typography,
} from "@mui/material";
import CloseIcon from "@mui/icons-material/Close";
import OpenInFullIcon from "@mui/icons-material/OpenInFull";
import ViewSidebarOutlinedIcon from "@mui/icons-material/ViewSidebarOutlined";
import YAML, { isMap, isSeq, type Document } from "yaml";
import { ApiError } from "../shell/api";
import { applyModel, createDraft, planModel, saveDraft, saveModelScenario, type Plan, type Template } from "./api";
import { DiagramStatus, useDiagrams } from "./diagramState";
import ModelForm from "./ModelForm";
import { holds } from "./formParts";
import { completeModel, templateOf, writeBack } from "./modelExtends";
import { placeProblems, type NavTarget } from "./navModel";
import PlanPanel from "./PlanPanel";
import { FAMILY_LABEL } from "./labels";
import ProcessDiagram from "./ProcessDiagram";
import RetiredNotice, { useRetired } from "./RetiredNotice";
import SyntaxGuide, { focusOf } from "./SyntaxGuide";
import { loadFamilies, useFamilies } from "./useFamilies";
import YamlEditor from "./YamlEditor";
import { t } from "../shell/t";

// The draft whose file the editor holds.
export interface EditedDraft {
  id: number;
  revision: number;
  baseVersion: number;
  currentVersion: number;
  stale: boolean;
}

interface Props {
  // Set while the text is a draft: it is saved back and applied from its review.
  draft: EditedDraft | null;
  // The text that was sent goes with the answer: the person may have written on, or left, in the meantime.
  onDraftSaved: (id: number, text: string) => void;
  // The running version the file was opened from, none for a new file or a template.
  base: { model: string; version: number } | null;
  // The scenario of the template the file started from.
  scenario: string | null;
  text: string;
  // The text differs from the one opened or last applied.
  changed: boolean;
  schema: Record<string, unknown>;
  // The templates a file can extend.
  templates: Template[];
  onText: (text: string) => void;
  onApplied: (message: string, text: string) => void;
}

// The form leaves empty strings, lists and objects behind for fields nobody filled in.
export function prune(value: unknown): unknown {
  if (Array.isArray(value)) return value.map(prune);
  if (value === null || typeof value !== "object") return value;
  const kept: Record<string, unknown> = {};
  Object.entries(value).forEach(([key, item]) => {
    const cleaned = prune(item);
    const empty =
      cleaned === undefined ||
      cleaned === "" ||
      (Array.isArray(cleaned) && cleaned.length === 0) ||
      (typeof cleaned === "object" && cleaned !== null && !Array.isArray(cleaned) && Object.keys(cleaned).length === 0);
    if (!empty) kept[key] = cleaned;
  });
  return kept;
}

type Path = (string | number)[];
const isMapping = (value: unknown): value is Record<string, unknown> => value !== null && typeof value === "object" && !Array.isArray(value);

// Writes only what differs into the document, so the comments around what did not change stay in the file.
export function patch(doc: Document, path: Path, before: unknown, after: unknown) {
  if (JSON.stringify(before) === JSON.stringify(after)) return;
  // The comment above the first item hangs on the list or the mapping, not on the item.
  const lead = (item: unknown) => item as { commentBefore?: string | null } | undefined;
  if (isMapping(before) && isMapping(after)) {
    const [first] = Object.keys(before);
    const node = path.length === 0 ? doc.contents : doc.getIn(path, true);
    Object.keys(before).forEach((key) => {
      if (!holds(after, key)) doc.deleteIn([...path, key]);
    });
    // It goes with the first key, unless that key is only renamed.
    if (isMap(node) && !holds(after, first) && Object.keys(after).length < Object.keys(before).length) {
      const next = lead(node.items[0]?.key);
      node.commentBefore = next?.commentBefore ?? undefined;
      if (next) next.commentBefore = undefined;
    }
    Object.entries(after).forEach(([key, value]) => {
      patch(doc, [...path, key], holds(before, key) ? before[key] : undefined, value);
    });
    // A key renamed in the middle keeps its place instead of moving to the end.
    if (isMap(node)) {
      const order = Object.keys(after);
      const rank = (item: { key: unknown }) => order.indexOf(String((item.key as { value?: unknown })?.value ?? item.key));
      node.items.sort((a, b) => rank(a) - rank(b));
    }
    return;
  }
  if (Array.isArray(before) && Array.isArray(after)) {
    const seq = doc.getIn(path, true);
    if (isSeq(seq)) {
      // Items that did not change keep their place and comments; only the stretch that differs is rewritten.
      const same = (a: unknown, b: unknown) => JSON.stringify(a) === JSON.stringify(b);
      let head = 0;
      while (head < before.length && head < after.length && same(before[head], after[head])) head++;
      let tail = 0;
      while (
        tail < before.length - head &&
        tail < after.length - head &&
        same(before[before.length - 1 - tail], after[after.length - 1 - tail])
      )
        tail++;
      const oldCount = before.length - head - tail;
      const newCount = after.length - head - tail;
      const common = Math.min(oldCount, newCount);
      for (let offset = 0; offset < common; offset++) {
        patch(doc, [...path, head + offset], before[head + offset], after[head + offset]);
      }
      if (newCount > common) {
        const added = after.slice(head + common, head + newCount).map((value) => doc.createNode(value));
        seq.items.splice(head + common, 0, ...added);
        const moved = lead(seq.items[head + common + added.length]);
        if (head + common === 0 && moved && seq.commentBefore) {
          moved.commentBefore = seq.commentBefore;
          seq.commentBefore = undefined;
        }
      } else if (oldCount > common) {
        seq.items.splice(head + common, oldCount - common);
        if (head + common === 0) {
          const first = lead(seq.items[0]);
          seq.commentBefore = first?.commentBefore ?? undefined;
          if (first) first.commentBefore = undefined;
        }
      }
      return;
    }
  }
  // A null without a node is written as "? key" when the key has a comment above it.
  doc.setIn(path, doc.createNode(after));
}

const message = (error: unknown) => (error instanceof Error ? error.message : t("Không xử lý được"));

// The version a new draft of this file was written on: none once it names another model than the one opened.
export function writtenOn(text: string, base: { model: string; version: number } | null) {
  try {
    return base && (YAML.parse(text) as { name?: unknown } | null)?.name === base.model ? base.version : undefined;
  } catch {
    return undefined;
  }
}

// Writes a model with the form or in YAML, shows what applying it would do, and applies it.
export default function EditorTab({ draft, base, onDraftSaved, text, changed, schema, templates, onText, onApplied, scenario }: Props) {
  const [mode, setMode] = useState<"form" | "yaml">("yaml");
  const [plan, setPlan] = useState<Plan | null>(null);
  const [problems, setProblems] = useState<string[]>([]);
  const [busy, setBusy] = useState(false);
  const [entity, setEntity] = useState("");
  const [zoomed, setZoomed] = useState(false);
  // The place of the form being edited and whether the side panel shows; both survive a switch to YAML and back.
  const [nav, setNav] = useState<NavTarget>({ kind: "general" });
  const [side, setSide] = useState(true);
  // The writer says the file was checked against the version that runs now.
  const [rebased, setRebased] = useState(false);

  useEffect(() => {
    setPlan(null);
    setProblems([]);
  }, [text]);

  const parsed = useMemo(() => {
    try {
      const value = YAML.parse(text);
      return { value: (value ?? {}) as Record<string, unknown>, error: null as string | null };
    } catch (error) {
      return { value: {} as Record<string, unknown>, error: message(error) };
    }
  }, [text]);

  // The form shows the whole model: a file that extends a template is laid over it first.
  const { families, failed: familiesFailed } = useFamilies();
  const template = useMemo(() => templateOf(parsed.value.extends, templates), [parsed, templates]);
  const model = useMemo(() => (template && families ? completeModel(template, parsed.value, families) : parsed.value), [template, parsed, families]);

  // The file of a retired model is read, not written.
  const name = typeof parsed.value.name === "string" ? parsed.value.name : null;
  const { retired, reopen, problem: reopenProblem } = useRetired(base?.model ?? (draft ? name : null));

  const diagrams = useDiagrams(text);
  const { processes, problems: diagramProblems, merged, state: diagramState } = diagrams;
  const form = mode === "form" && !retired;
  // In the form the diagram follows the entity being edited; elsewhere the entity picked in the list.
  const editing = form && nav.kind === "entity" ? nav.entity : "";
  const selected = processes.find((item) => item.entity === (editing || entity)) ?? processes.find((item) => item.entity === entity) ?? processes[0];
  const placed = useMemo(() => placeProblems(merged ?? text, diagramProblems), [text, merged, diagramProblems]);

  // The form changes only the values it edits; every comment of the file is kept.
  const fromForm = (value: Record<string, unknown>) => {
    if (!families) return;
    const edited = prune(value) as Record<string, unknown>;
    const next = template ? (prune(writeBack(parsed.value, template, prune(model) as Record<string, unknown>, edited, families)) as Record<string, unknown>) : edited;
    if (JSON.stringify(next) === JSON.stringify(parsed.value)) return;
    const doc = YAML.parseDocument(text);
    patch(doc, [], parsed.value, next);
    onText(doc.toString({ lineWidth: 0 }));
  };

  const run = async (work: () => Promise<void>) => {
    setBusy(true);
    setProblems([]);
    try {
      await work();
    } catch (error) {
      setPlan(null);
      setProblems(error instanceof ApiError && Array.isArray(error.data) ? (error.data as string[]) : [message(error)]);
    } finally {
      setBusy(false);
    }
  };

  const showPlan = () => {
    setSide(true);
    return run(async () => setPlan(await planModel(text)));
  };
  const apply = (accept?: string) =>
    run(async () => {
      if (!plan) return;
      const done = await applyModel(text, plan.fromVersion > 0 ? plan.fromVersion : undefined, accept);
      // A scenario the edited file no longer fits is kept too; running it says what to change.
      if (scenario) await saveModelScenario(done.model, scenario);
      setPlan(null);
      onApplied(t("Đã áp dụng {model} phiên bản {version}", { model: done.model, version: done.version }), text);
    });

  const save = () =>
    run(async () => {
      if (draft) {
        await saveDraft(draft.id, text, draft.revision, draft.stale && rebased ? draft.currentVersion : undefined);
        onDraftSaved(draft.id, text);
        return;
      }
      const created = await createDraft(text, writtenOn(text, base), scenario ?? undefined);
      onDraftSaved(created.id, text);
    });

  const step = plan ? 2 : 1;
  // The form takes most of the width; the plan, the diagram and the syntax guide make room for it.
  const columns = !form ? "minmax(0, 3fr) minmax(0, 2fr)" : side ? "minmax(0, 1fr) minmax(320px, 400px)" : "minmax(0, 1fr)";
  return (
    <Box sx={{ display: "grid", gap: 2, alignItems: "start", gridTemplateColumns: { xs: "1fr", lg: columns } }}>
      <Box sx={{ display: "grid", gap: 2, alignItems: "start", minWidth: 0 }}>
      <Card sx={{ p: 2, minWidth: 0 }}>
        <Box sx={{ display: "flex", alignItems: "center", gap: 1.5, mb: 1.5, flexWrap: "wrap" }}>
          <ToggleButtonGroup size="small" exclusive value={form ? "form" : "yaml"} onChange={(_, next) => next && setMode(next)}>
            <ToggleButton value="yaml">{t("Soạn YAML")}</ToggleButton>
            <ToggleButton value="form" disabled={retired}>{t("Điền form")}</ToggleButton>
          </ToggleButtonGroup>
          {changed ? (
            <Tooltip title={t("Thay đổi chỉ có hiệu lực sau khi xem kế hoạch và áp dụng")}>
              <Chip size="small" color="warning" label={t("Có thay đổi chưa áp dụng")} />
            </Tooltip>
          ) : (
            <Chip size="small" variant="outlined" color="success" label={t("Chưa sửa gì")} />
          )}
          <Box sx={{ flexGrow: 1 }} />
          {form && (
            <Tooltip title={side ? t("Ẩn bảng bên để form rộng hơn") : t("Hiện bảng kế hoạch")}>
              <ToggleButton size="small" value="side" selected={side} onChange={() => setSide(!side)} aria-label={t("Bảng bên")} sx={{ display: { xs: "none", lg: "inline-flex" } }}>
                <ViewSidebarOutlinedIcon fontSize="small" />
              </ToggleButton>
            </Tooltip>
          )}
          <Box sx={{ display: retired ? "none" : "flex", gap: 1, ml: "auto" }}>
            <Button variant={draft ? "outlined" : "contained"} disabled={busy || parsed.error !== null} onClick={showPlan}>
              {t("Xem kế hoạch")}
            </Button>
            <Button variant={draft ? "contained" : "outlined"} disabled={busy || parsed.error !== null} onClick={save}>
              {draft ? t("Lưu vào bản nháp") : t("Lưu bản nháp")}
            </Button>
          </Box>
        </Box>
        {retired && (
          <Box sx={{ mb: 1.5 }}>
            <RetiredNotice problem={reopenProblem} onReopen={() => void reopen()} />
          </Box>
        )}
        {draft && !retired && (
          <Alert severity={draft.stale ? "warning" : "info"} sx={{ mb: 1.5 }}>
            {t("Đang sửa bản nháp #{id}. Lưu vào bản nháp rồi áp dụng ở màn xem lại.", { id: draft.id })}
            {draft.stale && (
              <FormControlLabel
                sx={{ display: "flex", mt: 0.5 }}
                control={<Checkbox size="small" checked={rebased} onChange={(event) => setRebased(event.target.checked)} />}
                label={t("Tôi đã đối chiếu với phiên bản {current} đang chạy; lưu bản nháp trên phiên bản đó (bản nháp viết trên phiên bản {base})", {
                  current: draft.currentVersion,
                  base: draft.baseVersion,
                })}
              />
            )}
          </Alert>
        )}
        {problems.length > 0 && (
          <Alert severity="error" sx={{ mb: 1.5 }}>
            {problems.map((problem) => (
              <div key={problem}>{problem}</div>
            ))}
          </Alert>
        )}
        {!form && parsed.error && (
          <Alert severity="error" sx={{ mb: 1.5, whiteSpace: "pre-line" }}>
            {t("Cú pháp YAML chưa đúng: {error}", { error: parsed.error })}
          </Alert>
        )}
        {!form && <YamlEditor value={text} onChange={onText} height="min(62vh, 640px)" readOnly={retired} />}
        {form &&
          (parsed.error ? (
            <Alert severity="warning">{t("Sửa lỗi cú pháp ở chế độ YAML trước: {error}", { error: parsed.error })}</Alert>
          ) : familiesFailed ? (
            <Alert
              severity="error"
              action={
                <Button color="inherit" size="small" onClick={loadFamilies}>
                  {t("Thử lại")}
                </Button>
              }
            >
              {t("Không tải được các mẫu quy trình.")} {t("Điền form cần chúng để ghi đúng quy trình; chế độ Soạn YAML vẫn dùng được.")}
            </Alert>
          ) : !families ? (
            <Skeleton height={48} />
          ) : (
            <>
              <Typography variant="caption" color="text.secondary" sx={{ display: "block", mb: 1.5 }}>
                {t("Điền form chỉ sửa những chỗ bạn đổi, các dòng chú thích trong tệp được giữ.")}
                {template && ` ${t("Tệp mở rộng mẫu {id}: form hiện cả phần lấy từ mẫu, và chỉ ghi vào tệp phần khác mẫu.", { id: String(parsed.value.extends) })}`}
              </Typography>
              <ModelForm schema={schema} value={model} template={template} onChange={fromForm} nav={nav} onNav={setNav} diagrams={diagrams} problems={placed} onZoom={() => setZoomed(true)} />
            </>
          ))}
      </Card>
      {form && <SyntaxGuide focus={focusOf(nav)} />}
      </Box>
      <Box sx={{ display: { xs: "grid", lg: form && !side ? "none" : "grid" }, gap: 2, minWidth: 0 }}>
        <Card sx={{ p: 2.5, display: retired ? "none" : "block" }}>
          <Stepper activeStep={step} alternativeLabel sx={{ mb: plan ? 2.5 : 0 }}>
            <Step>
              <StepLabel>{t("Soạn mô hình")}</StepLabel>
            </Step>
            <Step>
              <StepLabel>{t("Xem kế hoạch")}</StepLabel>
            </Step>
            <Step>
              <StepLabel>{t("Áp dụng")}</StepLabel>
            </Step>
          </Stepper>
          {!plan && (
            <Typography variant="body2" color="text.secondary" sx={{ mt: 2 }}>
              {t("Soạn xong thì bấm 'Xem kế hoạch': hệ thống so tệp với mô hình đang chạy, cho biết sẽ đổi gì, mức rủi ro và những dòng dữ liệu vi phạm quy tắc mới, mà chưa thay đổi gì.")}
            </Typography>
          )}
          {plan && <PlanPanel plan={plan} busy={busy} onApply={draft ? undefined : apply} />}
        </Card>
        {!form && (processes.length > 0 || diagramProblems.length > 0) && (
          <Card sx={{ p: 2.5 }}>
            <Box sx={{ display: "flex", alignItems: "center", mb: 1 }}>
              <Typography variant="h6" sx={{ flexGrow: 1 }}>
                {t("Sơ đồ quy trình")}
              </Typography>
              <Tooltip title={t("Mở to")}>
                <IconButton size="small" onClick={() => setZoomed(true)} aria-label={t("Mở to sơ đồ")}>
                  <OpenInFullIcon fontSize="small" />
                </IconButton>
              </Tooltip>
            </Box>
            <DiagramStatus state={diagramState} problems={diagramProblems} drawn={processes.length > 0} />
            {processes.length > 0 && (
              <TextField select fullWidth size="small" sx={{ mb: 1.5 }} value={selected?.entity ?? ""} onChange={(event) => setEntity(event.target.value)}>
                {processes.map((item) => (
                  <MenuItem key={item.entity} value={item.entity}>
                    {item.entity} ({FAMILY_LABEL[item.family] ?? item.family})
                  </MenuItem>
                ))}
              </TextField>
            )}
            {selected && <ProcessDiagram family={selected} />}
          </Card>
        )}
        {!form && <SyntaxGuide />}
        {selected && (
          <Dialog open={zoomed} onClose={() => setZoomed(false)} maxWidth="xl" fullWidth>
            <DialogTitle sx={{ display: "flex", alignItems: "center", gap: 1 }}>
              <Box sx={{ flexGrow: 1 }}>
                {t("Sơ đồ quy trình: {entity} ({family})", { entity: selected.entity, family: FAMILY_LABEL[selected.family] ?? selected.family })}
              </Box>
              <IconButton onClick={() => setZoomed(false)} aria-label={t("Đóng")}>
                <CloseIcon />
              </IconButton>
            </DialogTitle>
            <DialogContent>
              <ProcessDiagram family={selected} height="68vh" spacing={360} />
            </DialogContent>
          </Dialog>
        )}
      </Box>
    </Box>
  );
}
