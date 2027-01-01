// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { useEffect, useRef, useState, useSyncExternalStore, type MouseEvent } from "react";
import {
  Alert,
  Box,
  Button,
  Card,
  Chip,
  Pagination,
  Skeleton,
  Tab,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  Tabs,
  Typography,
  alpha,
  useMediaQuery,
  type Theme,
} from "@mui/material";
import AssignmentTurnedInOutlinedIcon from "@mui/icons-material/AssignmentTurnedInOutlined";
import HourglassTopIcon from "@mui/icons-material/HourglassTop";
import ReportProblemOutlinedIcon from "@mui/icons-material/ReportProblemOutlined";
import SmartToyOutlinedIcon from "@mui/icons-material/SmartToyOutlined";
import TaskAltIcon from "@mui/icons-material/TaskAlt";
import { Link, Title, usePermissions } from "react-admin";
import { useAddress } from "../shell/back";
import PageHeader from "../shell/PageHeader";
import { formatDateTime, timeAgo } from "../shell/format";
import { onLiveChange } from "../shell/liveChanges";
import { reviewRecords, useAssistantModel, type ClassifierReview, type RecordTarget } from "../assistant/api";
import { getInboxReviews, inboxReviewSignal, saveInboxReview, selectInboxReview, subscribeInboxReviews } from "../assistant/inboxReview";
import { countAppliedModels, listInbox, listMine } from "./api";
import { PersonName } from "./people";
import { PreparationList, preparesFor, usePreparations } from "./preparations";
import { StatusChip } from "./StatusChip";
import { modelTitles, resourceName, type InboxItem, type ModelMeta, type Page } from "./types";
import { t } from "../shell/t";

const PAGE_SIZE = 50;
// A long title stays within two lines, even one written without spaces.
const TWO_LINES = { display: "-webkit-box", WebkitLineClamp: 2, WebkitBoxOrient: "vertical", overflow: "hidden", overflowWrap: "anywhere" } as const;
const REVIEW_SIZE = 25;
const targetKey = (item: RecordTarget) => `${item.model}/${item.entity}/${item.id}`;
const reviewKey = (item: InboxItem) => `${targetKey(item)}/${item.updatedAt}`;
const reviewBackground = (theme: Theme) => alpha(theme.palette.warning.main, theme.palette.mode === "dark" ? 0.18 : 0.10);
const reviewBorder = { borderLeft: 4, borderLeftColor: (theme: Theme) =>
  theme.palette.mode === "dark" ? theme.palette.warning.main : theme.palette.warning.dark };

function ReviewFlags({ item, flags }: { item: InboxItem; flags: ClassifierReview[] }) {
  return flags.map((review) => (
    <Box key={review.task} sx={{ mt: 0.5, overflowWrap: "anywhere" }}>
      <Link
        to={`/${resourceName(item.model, item.entity)}/${item.id}/show`}
        state={{ fromInboxReview: true }}
        onClick={(event: MouseEvent<HTMLAnchorElement>) => {
          if (event.button === 0 && !event.metaKey && !event.altKey && !event.ctrlKey && !event.shiftKey) selectInboxReview(review);
        }}
        sx={{ display: "inline-flex", maxWidth: "100%" }}
      >
        <Chip size="small" color="warning"
          label={`${t("Cần rà")} · ${review.suggested}${review.confidence === undefined ? "" : ` · ${Math.round(review.confidence * 100)}%`}`}
          sx={{ color: "common.black", height: "auto", minHeight: 24, "& .MuiChip-label": { whiteSpace: "normal" } }} />
      </Link>
      <Typography variant="caption" component="div" color="text.secondary">
        {review.evidence.join(" · ")}
      </Typography>
    </Box>
  ));
}

function Stat({ icon, label, value, tone }: { icon: JSX.Element; label: string; value: number; tone: string }) {
  return (
    <Card sx={{ flex: "1 1 200px", p: 2, display: "flex", alignItems: "center", gap: 2 }}>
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
    </Card>
  );
}

// The records waiting for the signed-in user, on every model.
export default function InboxPage({ models }: { models: ModelMeta[] }) {
  const [data, setData] = useState<{ page: number; result: Page<InboxItem> & { overdue: number } } | null>(null);
  const [page, setPage] = useState(0);
  const [mine, setMine] = useState<{ page: number; result: Page<InboxItem> } | null>(null);
  const [minePage, setMinePage] = useState(0);
  const [params, change] = useAddress();
  const [error, setError] = useState<string | null>(null);
  const [reload, setReload] = useState(0);
  const batches = useSyncExternalStore(subscribeInboxReviews, getInboxReviews);
  const prepared = usePreparations(preparesFor(models));
  const preparedFor = new Set(prepared.items?.map((item) => `${item.model}/${item.entity}/${item.recordId}`));
  const agentMark = (item: InboxItem) => preparedFor.has(targetKey(item)) && (
    <Chip size="small" color="info" variant="outlined" icon={<SmartToyOutlinedIcon />} label={t("Agent đã soạn sẵn")} />
  );
  const [reviewing, setReviewing] = useState(false);
  const [reviewError, setReviewError] = useState<string | null>(null);
  const reviewRequest = useRef<AbortController | null>(null);
  const waiting = data?.page === page ? data.result.items : null;
  // The table needs room for its fixed columns: narrow windows list cards, medium ones leave out the creation time.
  const cards = useMediaQuery((theme: Theme) => theme.breakpoints.down("md"));
  const compact = useMediaQuery((theme: Theme) => theme.breakpoints.down("lg"));
  const { permissions } = usePermissions();
  // An administrator without a role of any running model sees none of its screens; the models listed
  // here are only those a role reaches.
  const unreached = Array.isArray(permissions) && permissions.includes("ADMIN") && models.length === 0;
  const [roleless, setRoleless] = useState(false);
  useEffect(() => {
    if (unreached) void countAppliedModels().then((count) => setRoleless(count > 0), () => setRoleless(false));
  }, [unreached]);

  // Another person's action can add or remove a record here, so the list is read again when one changes.
  useEffect(() => onLiveChange(() => setReload((value) => value + 1)), []);

  useEffect(() => {
    let active = true;
    void listInbox(page, PAGE_SIZE).then((result) => {
      if (!active) return;
      setData({ page, result });
      setError(null);
    }, (e: unknown) => {
      if (active) setError(e instanceof Error ? e.message : t("Không đọc được hộp việc"));
    });
    return () => { active = false; };
  }, [page, reload]);
  useEffect(() => {
    let active = true;
    void listMine(minePage, PAGE_SIZE).then((result) => {
      if (active) setMine({ page: minePage, result });
    }, (e: unknown) => {
      if (active) setError(e instanceof Error ? e.message : t("Không đọc được hộp việc"));
    });
    return () => { active = false; };
  }, [minePage, reload]);
  useEffect(() => () => reviewRequest.current?.abort(), []);
  // What waits for the person, or what they sent; someone with nothing waiting opens on what they sent.
  const asked = params.get("tab");
  const sentByMe = mine?.result.totalElements ?? 0;
  const tab = sentByMe === 0 ? "waiting" : asked === "mine" || (asked === null && data?.result.totalElements === 0) ? "mine" : "waiting";
  const items = tab === "waiting" ? waiting : mine?.page === minePage ? mine.result.items : null;
  const listed = tab === "waiting" ? data?.result : mine?.result;

  // Who sent it; the records under "sent by me" are all the reader's own.
  const showsCreator = tab === "waiting";
  const assigneeOf = (item: InboxItem) => (item.assignee ? <PersonName id={item.assignee} /> : t("Chưa có người nhận"));
  // Which record it is: its kind, its number and, with several models, the model.
  const aboutOf = (item: InboxItem) => [`${item.entityLabel} #${item.id}`, ...(models.length > 1 ? [modelTitles(models)(item.model)] : [])].join(" · ");
  const entityOf = (item: InboxItem) =>
    models.find((model) => model.name === item.model)?.entities.find((entity) => entity.name === item.entity);
  const declared = models.filter((model) => !model.held).flatMap((model) => model.entities.filter((entity) => entity.canWrite)
    .flatMap((entity) => Object.values(entity.aiTasks ?? {}).map((task) => task.classifier)));
  const assistantModel = useAssistantModel(declared.length > 0);
  const classifiers = new Set(assistantModel?.classifiers);
  const canReview = declared.some((name) => classifiers.has(name));
  const checked = new Set(batches.flatMap((batch) => batch.checked));
  const sent = new Set(batches.flatMap((batch) => batch.sent));
  const flagsByItem = new Map(canReview ? batches.flatMap((batch) => [...batch.flagged]) : []);
  const orderedItems = (items ?? []).map((item) => ({ item, flags: tab === "waiting" ? flagsByItem.get(reviewKey(item)) : undefined }))
    .sort((a, b) => Number(!!b.flags) - Number(!!a.flags));
  const pageBatches = batches.filter((batch) => batch.page === page);
  const latestBatch = pageBatches[pageBatches.length - 1];
  const nextBatch = canReview ? (waiting ?? []).filter((item) => {
    const entity = entityOf(item);
    return entity?.canWrite && !checked.has(reviewKey(item)) &&
      !entity.process?.states.some((state) => state.name === item.status && state.terminal) &&
      Object.values(entity.aiTasks ?? {}).some((task) => classifiers.has(task.classifier));
  }).sort((a, b) => Number(sent.has(reviewKey(a))) - Number(sent.has(reviewKey(b)))).slice(0, REVIEW_SIZE) : [];

  const reviewNextBatch = async () => {
    if (!nextBatch.length || reviewRequest.current) return;
    const controller = new AbortController();
    const signal = AbortSignal.any([controller.signal, inboxReviewSignal()]);
    reviewRequest.current = controller;
    setReviewing(true);
    setReviewError(null);
    const targets = nextBatch.map(({ model, entity, id }) => ({ model, entity, id }));
    const keys = new Map(nextBatch.map((item) => [targetKey(item), reviewKey(item)]));
    try {
      const result = await reviewRecords(targets, signal);
      if (signal.aborted) return;
      const flagged = new Map<string, ClassifierReview[]>();
      const reviewed = new Set<string>();
      for (const review of result.items) {
        const key = keys.get(targetKey(review));
        if (!key) continue;
        reviewed.add(key);
        if (review.mismatch) flagged.set(key, [...(flagged.get(key) ?? []), review]);
      }
      // With skipped records, only the answered ones count as checked; the rest queue behind records not sent yet.
      const sent = [...keys.values()];
      saveInboxReview({ page, sent, checked: result.skipped > 0 ? [...reviewed] : sent, reviewed: reviewed.size, skipped: result.skipped, flagged });
    } catch (e) {
      if (!signal.aborted) setReviewError(e instanceof Error ? e.message : t("Không thể rà loại hồ sơ."));
    } finally {
      if (reviewRequest.current === controller) {
        reviewRequest.current = null;
        setReviewing(false);
      }
    }
  };
  const overdue = data?.result.overdue ?? 0;
  // The entities the user may create, offered when nothing waits for them: those with a process, if any.
  const writable = models
    .filter((model) => !model.held)
    .flatMap((model) => model.entities.filter((entity) => entity.canWrite).map((entity) => ({ model: model.name, entity })));
  const creatable = writable.some(({ entity }) => entity.hasProcess) ? writable.filter(({ entity }) => entity.hasProcess) : writable;

  return (
    <Box>
      <Title title={t("Hộp việc")} />
      <PageHeader title={t("Hộp việc")} subtitle={tab === "mine" ? t("Những hồ sơ bạn đã tạo, mới thay đổi lên đầu.") : canReview ? t("Những hồ sơ đang chờ bạn xử lý.") :
        t("Những hồ sơ đang chờ bạn xử lý, việc quá hạn lên đầu.")}
        actions={canReview && tab === "waiting" && (waiting?.length ?? 0) > 0 && (
          <Box sx={{ textAlign: { xs: "left", sm: "right" } }}>
            <Button variant="outlined" disabled={reviewing || !nextBatch.length} onClick={() => void reviewNextBatch()}>
              {reviewing ? t("Đang rà loại hồ sơ…") : t("Rà loại hồ sơ")}
            </Button>
            <Typography component="div" variant="body2" color="text.secondary" role="status">
              {latestBatch && t(latestBatch.skipped > 0
                ? "Đã rà {n} hồ sơ, {m} hồ sơ cần rà, {s} hồ sơ không đọc được"
                : "Đã rà {n} hồ sơ, {m} hồ sơ cần rà", { n: latestBatch.reviewed, m: latestBatch.flagged.size, s: latestBatch.skipped })}
            </Typography>
          </Box>
        )} />
      {models.some((model) => model.held) && (
        <Alert severity="warning" sx={{ mb: 2.5 }}>
          {t("Mô hình {names} đang được áp dụng hoặc cần quản trị viên xử lý nên tạm thời chưa dùng được. Tải lại trang sau ít phút.", {
            names: models
              .filter((model) => model.held)
              .map((model) => model.name)
              .join(", "),
          })}
        </Alert>
      )}
      {roleless && (
        <Alert severity="info" sx={{ mb: 2.5 }} action={<Button color="inherit" size="small" component={Link} to="/console/users">{t("Gán vai")}</Button>}>
          {t("Tài khoản này chưa có vai nào của các mô hình đang chạy nên chưa thấy màn hình nghiệp vụ. Gán vai cho tài khoản ở trang Người dùng.")}
        </Alert>
      )}
      <PreparationList models={models} {...prepared} />
      {sentByMe > 0 && (
        <Tabs value={tab} onChange={(_, next: "waiting" | "mine") => change({ tab: next })} sx={{ mb: 2, borderBottom: 1, borderColor: "divider" }}>
          <Tab value="waiting" label={t("Đang chờ tôi ({n})", { n: data?.result.totalElements ?? 0 })} />
          <Tab value="mine" label={t("Tôi đã gửi ({n})", { n: sentByMe })} />
        </Tabs>
      )}
      {tab === "waiting" && (data?.result.totalElements ?? 0) > 0 && (
        <Box sx={{ display: "flex", gap: 2, flexWrap: "wrap", mb: 2.5 }}>
          <Stat icon={<AssignmentTurnedInOutlinedIcon />} label={t("Việc đang chờ")} value={data?.result.totalElements ?? 0} tone="primary" />
          <Stat icon={<ReportProblemOutlinedIcon />} label={t("Quá hạn")} value={overdue} tone="error" />
          <Stat icon={<HourglassTopIcon />} label={t("Trong hạn")} value={(data?.result.totalElements ?? 0) - overdue} tone="success" />
        </Box>
      )}
      <Card>
        {reviewError && <Alert severity="error">{reviewError}</Alert>}
        {error && (
          <Typography color="error" sx={{ p: 2 }}>
            {error}
          </Typography>
        )}
        {!items && !error && (
          <Box sx={{ p: 2 }}>
            <Skeleton height={36} />
            <Skeleton height={36} />
            <Skeleton height={36} />
          </Box>
        )}
        {items?.length === 0 && (
          <Box sx={{ py: 8, textAlign: "center", color: "text.secondary" }}>
            <TaskAltIcon sx={{ fontSize: 48, color: "success.main", mb: 1 }} />
            <Typography variant="h6" color="text.primary">
              {t("Không có việc nào đang chờ bạn")}
            </Typography>
            <Typography variant="body2">{t("Hồ sơ mới giao cho bạn sẽ hiện ở đây.")}</Typography>
            {creatable.length > 0 && (
              <Box sx={{ mt: 3, display: "flex", gap: 1, flexWrap: "wrap", justifyContent: "center", px: 2 }}>
                {creatable.map(({ model, entity }) => (
                  <Button key={`${model}-${entity.name}`} variant="outlined" component={Link} to={`/${resourceName(model, entity.name)}/create`}>
                    {t("Tạo {name}", { name: entity.label })}
                  </Button>
                ))}
              </Box>
            )}
          </Box>
        )}
        {items && items.length > 0 && cards && (
          <Box>
            {orderedItems.map(({ item, flags }) => {
              const entity = entityOf(item);
              return (
                <Box
                  key={`${item.model}-${item.entity}-${item.id}`}
                  sx={{ p: 2, display: "grid", gap: 0.75, borderBottom: 1, borderColor: "divider", "&:last-of-type": { borderBottom: 0 },
                    ...(flags && { bgcolor: reviewBackground, ...reviewBorder }) }}
                >
                  <Link
                    to={`/${resourceName(item.model, item.entity)}/${item.id}/show`}
                    sx={{ fontWeight: 600, color: "primary.main", textDecoration: "none", ...TWO_LINES }}
                  >
                    {item.title ?? `#${item.id}`}
                  </Link>
                  <Box sx={{ display: "flex", flexWrap: "wrap", alignItems: "center", gap: 0.75 }}>
                    {entity ? <StatusChip entity={entity} status={item.status} overdue={item.overdue} /> : item.status}
                    {agentMark(item)}
                  </Box>
                  {showsCreator && (
                    <Typography variant="body2" sx={{ overflowWrap: "anywhere" }}>
                      {t("Người tạo")}: <PersonName id={item.createdBy} />
                    </Typography>
                  )}
                  <Typography variant="caption" color="text.secondary" sx={{ overflowWrap: "anywhere" }}>
                    {aboutOf(item)} · {assigneeOf(item)}
                  </Typography>
                  <Typography variant="caption" color="text.secondary">
                    {t("Tạo lúc")} {formatDateTime(item.createdAt)} · {t("Cập nhật")} {timeAgo(item.updatedAt)}
                  </Typography>
                  {flags && <ReviewFlags item={item} flags={flags} />}
                </Box>
              );
            })}
          </Box>
        )}
        {items && items.length > 0 && !cards && (
          <Table size="small" sx={{ tableLayout: "fixed", "& td": { py: 1, verticalAlign: "middle" } }}>
            <TableHead>
              <TableRow>
                <TableCell>{t("Hồ sơ")}</TableCell>
                <TableCell sx={{ width: 210 }}>{t("Trạng thái")}</TableCell>
                <TableCell sx={{ width: 180 }}>{t("Người xử lý")}</TableCell>
                {!compact && <TableCell sx={{ width: 150 }}>{t("Tạo lúc")}</TableCell>}
                <TableCell sx={{ width: 150 }}>{t("Cập nhật lúc")}</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {orderedItems.map(({ item, flags }) => {
                const entity = entityOf(item);
                return (
                  <TableRow key={`${item.model}-${item.entity}-${item.id}`} hover sx={flags && {
                    bgcolor: reviewBackground, "&.MuiTableRow-hover:hover": { bgcolor: reviewBackground },
                    "& > :first-of-type": reviewBorder,
                  }}>
                    <TableCell>
                      <Link
                        to={`/${resourceName(item.model, item.entity)}/${item.id}/show`}
                        title={item.title ?? undefined}
                        sx={{ fontWeight: 600, color: "primary.main", textDecoration: "none", "&:hover": { textDecoration: "underline" }, ...TWO_LINES }}
                      >
                        {item.title ?? `#${item.id}`}
                      </Link>
                      <Typography variant="caption" component="div" color="text.secondary" noWrap>
                        {aboutOf(item)}
                      </Typography>
                      {showsCreator && (
                        <Typography variant="caption" component="div" noWrap>
                          {t("Người tạo")}: <PersonName id={item.createdBy} />
                        </Typography>
                      )}
                      {agentMark(item)}
                      {flags && <ReviewFlags item={item} flags={flags} />}
                    </TableCell>
                    <TableCell>
                      {entity ? <StatusChip entity={entity} status={item.status} overdue={item.overdue} /> : item.status}
                    </TableCell>
                    <TableCell>
                      <Typography variant="body2" noWrap color={item.assignee ? "text.primary" : "text.secondary"}>
                        {assigneeOf(item)}
                      </Typography>
                    </TableCell>
                    {(compact ? [item.updatedAt] : [item.createdAt, item.updatedAt]).map((time, column) => (
                      <TableCell key={column === 0 ? "first" : "second"}>
                        <Typography variant="body2">{timeAgo(time)}</Typography>
                        <Typography variant="caption" component="div" color="text.secondary">
                          {formatDateTime(time)}
                        </Typography>
                      </TableCell>
                    ))}
                  </TableRow>
                );
              })}
            </TableBody>
          </Table>
        )}
      </Card>
      {listed && listed.totalPages > 1 && (
        <Pagination sx={{ mt: 2 }} count={listed.totalPages} page={(tab === "waiting" ? page : minePage) + 1} onChange={(_, next) => {
          setError(null);
          if (tab === "mine") {
            setMinePage(next - 1);
            return;
          }
          reviewRequest.current?.abort();
          reviewRequest.current = null;
          setReviewing(false);
          setReviewError(null);
          setPage(next - 1);
        }} />
      )}
    </Box>
  );
}
