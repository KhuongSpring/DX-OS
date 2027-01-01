// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { useNavigate, useParams, useSearchParams } from "react-router-dom";
import { Alert, alpha, Box, Card, Chip, LinearProgress, Typography, useMediaQuery, useTheme } from "@mui/material";
import dayGridPlugin from "@fullcalendar/daygrid";
import interactionPlugin from "@fullcalendar/interaction";
import FullCalendar from "@fullcalendar/react";
import timeGridPlugin from "@fullcalendar/timegrid";
import viLocale from "@fullcalendar/core/locales/vi";
import type { DayHeaderContentArg, EventDropArg, EventInput } from "@fullcalendar/core";
import type { EventResizeDoneArg } from "@fullcalendar/interaction";
import { AutocompleteInput, Form, ReferenceInput, Title, useDataProvider, useGetIdentity, useNotify } from "react-admin";
import PageHeader from "../shell/PageHeader";
import { json, queryString, request } from "../shell/api";
import { onLiveChange } from "../shell/liveChanges";
import { modelsChanged } from "./api";
import { displayField, searchOf } from "./resources";
import { TONES } from "./StatusChip";
import { allStates, isClosed, isEditLocked, openStates, own, resourceName, splitResource, type EntityMeta, type Page, type ProcessInfo } from "./types";
import { getLocale } from "../shell/locale";
import { t } from "../shell/t";

// The calendar reads the bookings of a range page by page, up to this many bookings.
const PAGE_SIZE = 200;
const MAX_PAGES = 25;

// How many bookings of the same hour stand side by side before the rest fold into a "+n" that lists them.
const WIDE = { timeGridWeek: { eventMaxStack: 2 }, timeGridDay: { eventMaxStack: 8 } };
const MIDDLE = { timeGridWeek: { eventMaxStack: 1 }, timeGridDay: { eventMaxStack: 5 } };
const PHONE = {
  dayGridMonth: { displayEventTime: false },
  timeGridWeek: { eventMaxStack: 1, displayEventTime: false },
  timeGridDay: { eventMaxStack: 3 },
};

type Row = Record<string, unknown>;

export default function CalendarPage({ byResource }: { byResource: Record<string, EntityMeta> }) {
  const { resource = "" } = useParams();
  // Who is looking decides which bookings they may move, so the calendar waits for it.
  const { data: identity, isPending } = useGetIdentity();
  // An address opened in a tab left open for long would hide the states the model gained since.
  useEffect(() => {
    modelsChanged();
  }, []);
  const entity = byResource[resource];
  const booking = entity?.process?.booking;
  if (!entity || !booking) return <Typography sx={{ p: 2 }}>{t("Loại hồ sơ này không có lịch.")}</Typography>;
  if (isPending) return null;
  return <BookingCalendar key={resource} resource={resource} entity={entity} booking={booking} byResource={byResource} me={identity?.id as string | undefined} />;
}

// The bookings of an entity of the reservation family on a calendar.
function BookingCalendar({
  resource,
  entity,
  booking,
  byResource,
  me,
}: {
  resource: string;
  entity: EntityMeta;
  booking: NonNullable<ProcessInfo["booking"]>;
  byResource: Record<string, EntityMeta>;
  me?: string;
}) {
  const navigate = useNavigate();
  const notify = useNotify();
  const theme = useTheme();
  const phone = useMediaQuery(theme.breakpoints.down("sm"));
  const middle = useMediaQuery(theme.breakpoints.down("lg"));
  const dataProvider = useDataProvider();
  const [params, setParams] = useSearchParams();
  const [cut, setCut] = useState<{ shown: number; total: number } | null>(null);
  const [busy, setBusy] = useState(false);
  // Why the range on screen could not be read; it stays up, since an empty calendar would read as free.
  const [failed, setFailed] = useState<string | null>(null);
  // The states the person turned on or off; any other state follows the rules of the model.
  const [turned, setTurned] = useState<Record<string, boolean>>({});
  const loads = useRef(0);
  // Another person's booking can take a place on screen, so the calendar is read again when a record changes.
  // Bookings that arrive under one being dragged would double it, so they wait until it is dropped and saved.
  const calendar = useRef<FullCalendar>(null);
  const held = useRef(0);
  const missed = useRef(false);
  const readAgain = () => {
    missed.current = held.current > 0;
    if (!missed.current) calendar.current?.getApi().refetchEvents();
  };
  const hold = () => {
    held.current++;
  };
  const release = () => {
    held.current--;
    if (missed.current) readAgain();
  };
  // biome-ignore lint/correctness/useExhaustiveDependencies: readAgain only uses refs
  useEffect(() => onLiveChange(readAgain), []);
  const { model, entity: name } = splitResource(resource);
  const states = allStates(entity);
  // A booking in a final state no longer holds its resource, so the calendar opens without them.
  const open = openStates(entity);
  const shown = states.map((state) => state.name).filter((state) => own(turned, state) ?? open.includes(state));
  const rules = useMemo(() => JSON.stringify([entity.process, entity.processVersions]), [entity]);
  const title = displayField(entity);
  const what = entity.label.charAt(0).toLowerCase() + entity.label.slice(1);
  const booked = entity.fields.find((field) => field.name === booking.resource);
  const targetResource = resourceName(model, booked?.reference ?? "");
  const target = byResource[targetResource];
  const targetName = displayField(target);
  // The booked thing to show alone, kept in the address so a booking opened from here leads back to it.
  const wanted = params.get("resource") ?? "";
  const chosen = target?.canRead && /^\d+$/.test(wanted) ? Number(wanted) : undefined;

  // The colour of a booking is the tone of its state, the same as the label in the lists.
  const color = (status: string) => {
    const tone = TONES[status];
    return tone && tone !== "default" ? theme.palette[tone].main : theme.palette.grey[500];
  };

  // Solid, as the "+n" lies over the booking next to it.
  const fold = theme.palette.grey[theme.palette.mode === "dark" ? 700 : 300];

  // The names of the booked things; one that cannot be read shows its number.
  const namesOf = async (rows: Row[]) => {
    const ids = [...new Set(rows.map((row) => row[booking.resource]).filter((id) => typeof id === "number"))];
    if (!target?.canRead || targetName === "id" || ids.length === 0) return new Map<unknown, string>();
    const found = await dataProvider.getMany(targetResource, { ids }).catch(() => ({ data: [] as Row[] }));
    return new Map(found.data.map((row: Row) => [row.id as unknown, String(row[targetName] ?? "")]));
  };

  const load = async (range: { start: Date; end: Date }): Promise<EventInput[]> => {
    const current = ++loads.current;
    const rows: Row[] = [];
    let total = 0;
    for (let index = 0; index < MAX_PAGES && shown.length > 0; index++) {
      const page = await request<Page<Row>>(
        `/data/${model}/${name}${queryString({
          [`filter.${booking.starts}.lt`]: range.end.toISOString(),
          [`filter.${booking.ends}.gt`]: range.start.toISOString(),
          [`filter.${booking.resource}`]: chosen,
          "filter.status.in": shown.join(","),
          sort: "id",
          order: "asc",
          page: index,
          size: PAGE_SIZE,
        })}`,
      );
      rows.push(...page.items);
      total = page.totalElements;
      // A newer load has taken over, so the rest of this one is not needed.
      if (index + 1 >= page.totalPages || current !== loads.current) break;
    }
    const names = await namesOf(rows);
    if (current === loads.current) setCut(rows.length < total ? { shown: rows.length, total } : null);
    // One state can be open in the rules of a booking and final in those of another.
    const kept = rows.filter((row) => own(turned, String(row.status)) || !isClosed(entity, row));
    return kept.map((row) => {
      const status = String(row.status);
      const thing = row[booking.resource];
      const parts = [
        thing == null ? "" : names.get(thing) || `#${thing}`,
        title === "id" ? "" : String(row[title] ?? ""),
        t(states.find((state) => state.name === status)?.label ?? status),
      ];
      return {
        id: String(row.id),
        title: parts.filter(Boolean).join(" · "),
        editable: entity.canWrite && !isClosed(entity, row) && !isEditLocked(entity, row, entity, me) && (!entity.writesOwnOnly || row.created_by === me),
        extendedProps: { version: row.version },
        start: String(row[booking.starts]),
        end: String(row[booking.ends]),
        color: color(status),
        textColor: theme.palette.getContrastText(color(status)),
      };
    });
  };
  // The calendar reads again whenever it is given another function, so it gets one that stays the same
  // until what it shows changes.
  const latest = useRef(load);
  latest.current = load;
  // biome-ignore lint/correctness/useExhaustiveDependencies: a new function is what makes the calendar read again
  const events = useCallback(
    (info: { start: Date; end: Date }, success: (events: EventInput[]) => void, failure: (error: Error) => void) => {
      const reading = latest.current(info);
      const mine = loads.current;
      const settle = (problem: string | null) => mine === loads.current && setFailed(problem);
      reading.then(
        (found) => {
          settle(null);
          if (held.current > 0) missed.current = true;
          else success(found);
        },
        (error: Error) => {
          settle(error.message);
          failure(error);
        },
      );
    },
    [chosen, turned, rules, theme],
  );

  const toggle = (state: string) => setTurned((now) => ({ ...now, [state]: !shown.includes(state) }));

  // On a phone a column is too narrow for a full date: the short weekday stands above the day.
  const shortDay = ({ date, view }: DayHeaderContentArg) => (
    <Box component="span" sx={{ display: "block", fontSize: 13, lineHeight: 1.3 }}>
      {getLocale() === "vi" ? date.toLocaleDateString("vi-VN", { weekday: "narrow" }) : date.toLocaleDateString("en-GB", { weekday: "short" })}
      {view.type !== "dayGridMonth" && <Box component="span" sx={{ display: "block" }}>{date.getDate()}</Box>}
    </Box>
  );

  // The drop comes right after this, and move holds again until it is saved.
  const letGo = () => void setTimeout(release);

  // A moved or resized booking is saved with its new times; a refusal, such as a clash with another
  // booking, puts it back where it was.
  const move = async (info: EventDropArg | EventResizeDoneArg) => {
    const { start, end } = info.event;
    if (!start || !end) return info.revert();
    hold();
    try {
      const saved = await request<{ version: number }>(
        `/data/${model}/${name}/${info.event.id}`,
        json("PATCH", {
          [booking.starts]: start.toISOString(),
          [booking.ends]: end.toISOString(),
          version: info.event.extendedProps.version,
        }),
      );
      info.event.setExtendedProp("version", saved.version);
    } catch (error) {
      info.revert();
      notify(error instanceof Error ? error.message : t("Không đổi được giờ"), { type: "error" });
    } finally {
      release();
    }
  };

  return (
    <Box>
      <Title title={t("Lịch {what}", { what })} />
      <PageHeader
        title={t("Lịch {what}", { what })}
        subtitle={entity.canWrite ? t("Kéo chọn một khoảng giờ để tạo lượt đặt mới, kéo một lượt để đổi giờ, bấm vào một lượt để xem chi tiết.") : t("Bấm vào một lượt để xem chi tiết.")}
      />
      <Box sx={{ display: "flex", gap: 2, flexWrap: "wrap", alignItems: "center", mb: 2 }}>
        {target?.canRead && (
          <Box sx={{ width: { xs: "100%", sm: 260 } }}>
            <Form record={{ thing: chosen ?? "" }}>
              <ReferenceInput source="thing" reference={targetResource} sort={{ field: targetName, order: "ASC" }}>
                <AutocompleteInput
                  label={booked?.label}
                  optionText={targetName === "id" ? (row: Row) => (row.id ? `#${row.id}` : String(row.name ?? "")) : targetName}
                  filterToQuery={searchOf(targetName)}
                  noOptionsText={t("Không có kết quả khớp")}
                  emptyText={t("Tất cả")}
                  helperText={false}
                  onChange={(id: unknown) => setParams(id ? { resource: String(id) } : {}, { replace: true })}
                />
              </ReferenceInput>
            </Form>
          </Box>
        )}
        <Box role="group" aria-label={t("Trạng thái hiện trên lịch")} sx={{ display: "flex", gap: 1, flexWrap: "wrap", alignItems: "center" }}>
          <Typography variant="body2" color="text.secondary">{t("Trạng thái hiện trên lịch")}</Typography>
          {states.map((state) => {
            const on = shown.includes(state.name);
            const tone = color(state.name);
            return (
              <Chip
                key={state.name}
                size="small"
                variant={on ? "filled" : "outlined"}
                label={t(state.label)}
                aria-pressed={on}
                onClick={() => toggle(state.name)}
                sx={on ? { bgcolor: tone, color: theme.palette.getContrastText(tone), "&:hover, &.Mui-focusVisible": { bgcolor: tone, opacity: 0.85 } } : { color: "text.secondary" }}
              />
            );
          })}
        </Box>
      </Box>
      {failed && (
        <Alert severity="error" sx={{ mb: 2 }}>
          {t("Không tải được lịch: {message}", { message: failed })}
        </Alert>
      )}
      {cut && !failed && (
        <Alert severity="warning" sx={{ mb: 2 }}>
          {t("Lịch chỉ hiện {shown} trong {total} lượt của khoảng này; chuyển sang khoảng ngắn hơn (ngày hoặc tuần) để xem phần còn lại.", { shown: cut.shown, total: cut.total })}
        </Alert>
      )}
      <Card
        sx={{
          p: { xs: 1, sm: 2 },
          position: "relative",
          // The list behind a "+n" may reach past the edge of the card.
          overflow: "visible",
          "& .fc": {
            fontFamily: "inherit",
            "--fc-border-color": theme.palette.divider,
            "--fc-page-bg-color": theme.palette.background.paper,
            "--fc-neutral-bg-color": theme.palette.action.hover,
            "--fc-more-link-bg-color": fold,
            "--fc-more-link-text-color": theme.palette.getContrastText(fold),
            "--fc-today-bg-color": alpha(theme.palette.primary.main, 0.06),
            "--fc-button-bg-color": theme.palette.primary.main,
            "--fc-button-border-color": theme.palette.primary.main,
            "--fc-button-hover-bg-color": theme.palette.primary.dark,
            "--fc-button-hover-border-color": theme.palette.primary.dark,
            "--fc-button-active-bg-color": theme.palette.primary.dark,
            "--fc-button-active-border-color": theme.palette.primary.dark,
          },
          "& .fc .fc-toolbar-title": { fontSize: 18, fontWeight: 700 },
          "& .fc .fc-button": { textTransform: "none", fontWeight: 600, borderRadius: "8px", ...(phone && { padding: "4px 8px" }) },
          "& .fc .fc-event": { borderRadius: "4px", border: "none", padding: phone ? "1px 0" : "1px 4px" },
          "& .fc .fc-timegrid-event .fc-event-title": { fontSize: phone ? 11 : 12.5, lineHeight: 1.3, overflowWrap: "anywhere" },
          // The "+n" sits in the corner, so the booking beside it can still be read.
          "& .fc .fc-timegrid-more-link": { top: "auto !important", borderRadius: "4px", fontSize: phone ? 10 : 12, lineHeight: 1.2 },
          "& .fc .fc-timegrid-more-link-inner": { p: "0 2px" },
          "& .fc .fc-more-popover .fc-popover-body": { maxHeight: 300, overflowY: "auto" },
          ...(phone && {
            "& .fc .fc-timegrid-col-events": { margin: "0 1px" },
            "& .fc .fc-header-toolbar": { flexWrap: "wrap", rowGap: "8px" },
            "& .fc .fc-header-toolbar .fc-toolbar-chunk:nth-of-type(2)": { order: -1, width: "100%" },
          }),
        }}
      >
        {busy && <LinearProgress aria-label={t("Đang tải...")} sx={{ position: "absolute", top: 0, left: 8, right: 8 }} />}
        <FullCalendar
          ref={calendar}
          plugins={[dayGridPlugin, timeGridPlugin, interactionPlugin]}
          initialView="timeGridWeek"
          locale={getLocale() === "vi" ? viLocale : "en"}
          firstDay={1}
          headerToolbar={{ left: "prev,next today", center: "title", right: "dayGridMonth,timeGridWeek,timeGridDay" }}
          buttonText={{ today: t("Hôm nay"), month: t("Tháng"), week: t("Tuần"), day: t("Ngày") }}
          allDaySlot={false}
          scrollTime="07:00:00"
          nowIndicator
          height="max(520px, calc(100vh - 290px))"
          views={phone ? PHONE : middle ? MIDDLE : WIDE}
          dayMaxEvents
          slotEventOverlap={false}
          moreLinkContent={({ num }) => `+${num}`}
          moreLinkHint={(n) => t("Xem thêm {n} lượt", { n })}
          closeHint={t("Đóng")}
          loading={setBusy}
          {...(phone && { dayHeaderContent: shortDay, slotLabelContent: ({ date }: { date: Date }) => `${date.getHours()}h` })}
          events={events}
          eventDidMount={({ el, event }) => el.setAttribute("title", event.title)}
          eventClick={(info) => navigate(`/${resource}/${info.event.id}/show`)}
          eventDragStart={hold}
          eventDragStop={letGo}
          eventDrop={move}
          eventResizeStart={hold}
          eventResizeStop={letGo}
          eventResize={move}
          selectable={entity.canWrite}
          select={(info) =>
            navigate(`/${resource}/create`, { state: { record: { [booking.starts]: info.startStr, [booking.ends]: info.endStr, ...(chosen && { [booking.resource]: chosen }) } } })
          }
        />
      </Card>
    </Box>
  );
}
