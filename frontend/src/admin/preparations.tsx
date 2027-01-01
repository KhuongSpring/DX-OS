// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
// What the AI agent of the signed-in person prepared for them. What the agent wrote is shown as plain text, always in
// full, and nothing is sent until the person submits it on the form or the step it belongs to.
import { useCallback, useEffect, useRef, useState, type ReactNode } from "react";
import { Alert, Box, Button, Card, Chip, Typography } from "@mui/material";
import SmartToyOutlinedIcon from "@mui/icons-material/SmartToyOutlined";
import { Link, useNotify } from "react-admin";
import { useSearchParams } from "react-router-dom";
import { ApiError } from "../shell/api";
import { timeAgo } from "../shell/format";
import { useShown } from "../shell/back";
import { onLiveChange } from "../shell/liveChanges";
import { t, ta } from "../shell/t";
import { discardPreparation, getPreparation, listPreparations, PREPARATION_SETTLED, preparationSettled, type PreparationTarget } from "./api";
import { lineSource } from "./lines";
import { resourceName, type EntityMeta, type ModelMeta, type Preparation, own } from "./types";

type Row = Record<string, unknown>;

const problem = (error: unknown) => (error instanceof Error ? error.message : t("Không xử lý được"));

export const preparesFor = (models: ModelMeta[]) => models.some((model) => model.entities.some((entity) => entity.agents === "prepare"));

// The preparations that wait, for one record or for all of them. An agent saves one without changing a record, which no
// notice tells, so the list is also read when the person comes back to the window.
export function usePreparations(enabled: boolean, target?: PreparationTarget) {
  const [found, setFound] = useState<{ of: string; items: Preparation[] } | null>(null);
  const [failed, setFailed] = useState(false);
  const asked = useRef(0);
  const of = target ? `${target.model}/${target.entity}/${target.recordId}` : "";
  // biome-ignore lint/correctness/useExhaustiveDependencies: the target is rebuilt on every render; its text says when it changes
  const read = useCallback(() => {
    if (!enabled) return;
    const turn = ++asked.current;
    listPreparations(target).then(
      (items) => {
        if (turn !== asked.current) return;
        setFound({ of, items });
        setFailed(false);
      },
      () => turn === asked.current && setFailed(true),
    );
  }, [enabled, of]);
  useEffect(() => {
    read();
    const off = onLiveChange(read);
    window.addEventListener("focus", read);
    window.addEventListener(PREPARATION_SETTLED, read);
    return () => {
      asked.current++;
      off();
      window.removeEventListener("focus", read);
      window.removeEventListener(PREPARATION_SETTLED, read);
    };
  }, [read]);
  return { items: enabled && found?.of === of ? found.items : null, failed: enabled && failed, retry: read };
}

// The preparation the address of a form names, when it is one for that form: a link can be old, or typed for another record.
// ended says that it stopped waiting while the form was open; what the person typed stays on the form.
export type Asked = { state: "none" | "loading" | "gone" } | { state: "failed"; message: string } | { state: "ready"; preparation: Preparation; ended?: "used" | "gone" };

export function useAskedPreparation(kind: Preparation["kind"], model: string, entity: string, recordId?: string): Asked {
  const [params] = useSearchParams();
  const id = params.get("preparation");
  const [asked, setAsked] = useState<{ id: string; result: Asked } | null>(null);
  useEffect(() => {
    if (id === null) return;
    let current = true;
    getPreparation(id).then(
      (found) => {
        const fits = found.status === "open" && found.kind === kind && found.model === model && found.entity === entity
          && (recordId === undefined || String(found.recordId) === recordId);
        if (current) setAsked({ id, result: fits ? { state: "ready", preparation: found } : { state: "gone" } });
      },
      (error) => {
        if (!current) return;
        const gone = error instanceof ApiError && (error.status === 404 || error.status === 400);
        setAsked({ id, result: gone ? { state: "gone" } : { state: "failed", message: problem(error) } });
      },
    );
    const again = () => {
      const end = (ended: "used" | "gone") =>
        current && setAsked((held) => (held?.id === id && held.result.state === "ready" ? { id, result: { ...held.result, ended } } : held));
      getPreparation(id).then(
        (found) => found.status !== "open" && end("used"),
        (error) => error instanceof ApiError && error.status === 404 && end("gone"),
      );
    };
    window.addEventListener(PREPARATION_SETTLED, again);
    return () => {
      current = false;
      window.removeEventListener(PREPARATION_SETTLED, again);
    };
  }, [id, kind, model, entity, recordId]);
  if (id === null) return { state: "none" };
  return asked?.id === id ? asked.result : { state: "loading" };
}

// The rows of the lines on a form once those an agent prepared are put in: added, changed and removed as it proposes.
export function preparedLines(fields: Row | null | undefined, held: Record<string, Row[]>, fresh: (entity: string) => Row): Record<string, Row[]> {
  const lines = (fields?._lines ?? {}) as Record<string, { create?: Row[]; update?: Row[]; delete?: unknown[] }>;
  const entries = Object.entries(lines).map(([entity, change]) => {
    const updates = new Map((change.update ?? []).map((row) => [String(row.id), row]));
    const removed = new Set((change.delete ?? []).map(String));
    const kept = (own(held, entity) ?? []).filter((row) => !removed.has(String(row.id)))
      .map((row) => ({ ...row, ...updates.get(String(row.id)), version: row.version }));
    const rows: Row[] = [...kept, ...(change.create ?? []).map((row) => ({ ...fresh(entity), ...row }))];
    return [lineSource(entity), rows] as const;
  });
  return Object.fromEntries(entries);
}

// The entity with a word under each input the agent filled.
export function filledByAgent(entity: EntityMeta, fields: Row | null | undefined): EntityMeta {
  const names = Object.keys(fields ?? {}).filter((name) => name !== "_lines");
  if (names.length === 0) return entity;
  const hints = Object.fromEntries(names.map((name) => [name, [t("Agent điền"), entity.ui?.hints?.[name]].filter(Boolean).join(" · ")]));
  return { ...entity, ui: { ...entity.ui, hints: { ...entity.ui?.hints, ...hints } } };
}

// What it would do, as a person says it.
export function preparationTitle(preparation: Preparation, entity: EntityMeta | undefined): string {
  const name = entity?.label ?? preparation.entity;
  if (preparation.kind === "create") return t("Tạo {name}", { name });
  if (preparation.kind === "change") return t("Sửa {name} #{id}", { name, id: preparation.recordId ?? "" });
  const steps = [entity?.process, ...Object.values(entity?.processVersions ?? {})].flatMap((rules) => rules?.actions ?? []);
  const step = steps.find((action) => action.name === preparation.action)?.label ?? preparation.action ?? "";
  return t("{action}: {name} #{id}", { action: ta(step), name, id: preparation.recordId ?? "" });
}

const TEXT = { whiteSpace: "pre-line", overflowWrap: "anywhere" } as const;

function Part({ label, children }: { label: string; children: ReactNode }) {
  return (
    <Box sx={{ minWidth: 0 }}>
      <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>
        {label}
      </Typography>
      <Typography component="div" variant="body2" sx={TEXT}>
        {children}
      </Typography>
    </Box>
  );
}

// One preparation in full: what it does, what it rests on and what the agent is not sure of come before its buttons.
export function PreparationCard({ preparation, entity, missing, next, children, open, onDiscarded }: {
  preparation: Preparation;
  entity: EntityMeta;
  // The labels of what still needs a value.
  missing: string[];
  // What the person does to submit it.
  next: string;
  // The proposed values.
  children?: ReactNode;
  open?: ReactNode;
  onDiscarded?: () => void;
}) {
  const notify = useNotify();
  const [busy, setBusy] = useState(false);
  const shown = useShown();
  const discard = async () => {
    setBusy(true);
    try {
      // One that is not there any more is discarded already: the answer of an earlier try can have been lost.
      await discardPreparation(preparation.id).catch((error) => {
        if (!(error instanceof ApiError && error.status === 404)) throw error;
      });
      notify(t("Đã bỏ việc Agent soạn sẵn"), { type: "info" });
      preparationSettled();
      // Only a person still on this page is moved on.
      if (shown.current) onDiscarded?.();
    } catch (error) {
      notify(problem(error), { type: "error" });
      preparationSettled();
    } finally {
      setBusy(false);
    }
  };
  return (
    <Card component="section" aria-label={t("Agent của bạn soạn sẵn")}
      sx={{ p: 2.5, mb: 2, display: "grid", gap: 1.5, borderLeft: 4, borderLeftColor: "info.main" }}>
      <Box sx={{ display: "flex", gap: 1.5, alignItems: "flex-start" }}>
        <SmartToyOutlinedIcon color="info" />
        <Box sx={{ minWidth: 0 }}>
          <Typography variant="caption" color="text.secondary">
            {t("Agent của bạn soạn sẵn")} · {timeAgo(preparation.updatedAt)}
          </Typography>
          <Typography variant="subtitle1" sx={{ fontWeight: 700, overflowWrap: "anywhere" }}>
            {preparationTitle(preparation, entity)}
          </Typography>
          <Typography variant="body2" color="text.secondary">{next}</Typography>
        </Box>
      </Box>
      {preparation.outdated && (
        <Alert severity="warning">
          {preparation.kind === "create"
            ? t("Mô hình đã đổi sau khi Agent soạn. Hãy xem lại từng giá trị trước khi gửi.")
            : t("Hồ sơ hoặc mô hình đã đổi sau khi Agent soạn. Hãy đối chiếu với hồ sơ hiện tại trước khi gửi, hoặc bỏ rồi nhờ Agent soạn lại.")}
        </Alert>
      )}
      {children}
      <Part label={t("Căn cứ")}>{preparation.grounds}</Part>
      {preparation.unsure && <Part label={t("Agent chưa chắc")}>{preparation.unsure}</Part>}
      {missing.length > 0 && <Alert severity="info">{t("Còn thiếu: {fields}", { fields: [...new Set(missing)].join(", ") })}</Alert>}
      <Box sx={{ display: "flex", gap: 1, flexWrap: "wrap" }}>
        {open}
        <Button color="inherit" disabled={busy} onClick={() => void discard()}>
          {t("Bỏ việc này")}
        </Button>
      </Box>
    </Card>
  );
}

// Said where a link leads to a preparation that cannot be opened any more.
export function PreparationMissing({ asked }: { asked: Asked }) {
  if (asked.state === "failed") return <Alert severity="error" sx={{ mb: 2 }}>{asked.message}</Alert>;
  if (asked.state === "ready" && asked.ended === "used") {
    return <Alert severity="warning" sx={{ mb: 2 }}>{t("Việc Agent soạn sẵn này đã được gửi. Hãy xem hồ sơ đã lưu trước khi gửi thêm.")}</Alert>;
  }
  if (asked.state === "ready" && asked.ended === "gone") {
    return <Alert severity="info" sx={{ mb: 2 }}>{t("Việc Agent soạn sẵn này không còn chờ. Nội dung trên form vẫn còn; bấm Lưu thì gửi như bạn tự nhập.")}</Alert>;
  }
  if (asked.state !== "gone") return null;
  return (
    <Alert severity="info" sx={{ mb: 2 }}>
      {t("Việc Agent soạn sẵn ở đường dẫn này không còn chờ: nó đã được gửi, đã bỏ hoặc đã quá hạn giữ.")}
    </Alert>
  );
}

// Said also above a list read before, which may be out of date.
export function PreparationsFailed({ retry }: { retry: () => void }) {
  return (
    <Alert severity="warning" sx={{ mb: 2 }} action={<Button color="inherit" size="small" onClick={retry}>{t("Thử lại")}</Button>}>
      {t("Không tải được việc Agent soạn sẵn.")}
    </Alert>
  );
}

const FEW = 5;

// Everything the agent prepared that waits for the person, on the page of their work.
export function PreparationList({ models, items, failed, retry }: { models: ModelMeta[]; items: Preparation[] | null; failed: boolean; retry: () => void }) {
  const [all, setAll] = useState(false);
  const unread = failed && <PreparationsFailed retry={retry} />;
  if (!items || items.length === 0) return unread || null;
  const entityOf = (item: Preparation) => models.find((model) => model.name === item.model)?.entities.find((entity) => entity.name === item.entity);
  return (
    <>
    {unread}
    <Card component="section" aria-label={t("Agent của bạn soạn sẵn")} sx={{ mb: 2.5, borderLeft: 4, borderLeftColor: "info.main" }}>
      <Box sx={{ p: 2, pb: 1 }}>
        <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
          {t("Agent của bạn soạn sẵn ({n})", { n: items.length })}
        </Typography>
        <Typography variant="body2" color="text.secondary">
          {t("Chưa có gì được gửi. Mở từng việc để xem, sửa rồi tự bấm.")}
        </Typography>
      </Box>
      {(all ? items : items.slice(0, FEW)).map((item) => (
        <Box key={item.id} sx={{ px: 2, py: 1.25, borderTop: 1, borderColor: "divider", minWidth: 0 }}>
          <Box sx={{ display: "flex", gap: 1, alignItems: "center", flexWrap: "wrap" }}>
            <Link to={preparationPath(item)} sx={{ fontWeight: 600, overflowWrap: "anywhere" }}>
              {preparationTitle(item, entityOf(item))}
            </Link>
            {item.outdated && <Chip size="small" color="warning" variant="outlined" label={t("Đã cũ")} />}
            {item.missing.length > 0 && <Chip size="small" variant="outlined" label={t("Còn thiếu thông tin")} />}
            <Typography variant="caption" color="text.secondary">{timeAgo(item.updatedAt)}</Typography>
          </Box>
          <Typography variant="body2" color="text.secondary"
            sx={{ display: "-webkit-box", WebkitLineClamp: 2, WebkitBoxOrient: "vertical", overflow: "hidden", overflowWrap: "anywhere" }}>
            {item.grounds}
          </Typography>
        </Box>
      ))}
      {items.length > FEW && (
        <Button size="small" sx={{ m: 1 }} onClick={() => setAll(!all)}>
          {all ? t("Thu gọn") : t("Xem tất cả {n} việc", { n: items.length })}
        </Button>
      )}
    </Card>
    </>
  );
}

// The page where the person looks at it: the form of a new record, or the record it is for. WebLinks.java builds the same one.
export const preparationPath = (item: Preparation) =>
  `/${resourceName(item.model, item.entity)}/${item.kind === "create" ? "create" : `${item.recordId}/show`}?preparation=${item.id}`;
