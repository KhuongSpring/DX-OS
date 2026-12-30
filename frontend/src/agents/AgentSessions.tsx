// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { useCallback, useEffect, useRef, useState } from "react";
import {
  Alert,
  Box,
  Button,
  Card,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogContentText,
  DialogTitle,
  Skeleton,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  Typography,
} from "@mui/material";
import { disconnectAgents, endAgentSession, listAgentSessions, type AgentSession } from "../console/api";
import { clearSession, getCachedUser, signIn } from "../shell/auth";
import { formatDateTime } from "../shell/format";
import { t } from "../shell/t";

const message = (error: unknown) => (error instanceof Error ? error.message : t("Không xử lý được"));

type Pending = { session: AgentSession } | { everyAgentOf: AgentSession };

// The agent sessions that can be ended: those of the person, or with others those of everyone else, which an
// administrator reads.
export default function AgentSessions({ others = false }: { others?: boolean }) {
  const [sessions, setSessions] = useState<AgentSession[] | null>(null);
  const [more, setMore] = useState(false);
  const [loadError, setLoadError] = useState<string | null>(null);
  // Kept apart, so that a list read in the meantime does not hide that ending a session failed.
  const [endError, setEndError] = useState<string | null>(null);
  const [pending, setPending] = useState<Pending | null>(null);
  const [busy, setBusy] = useState(false);
  const me = getCachedUser()?.id;

  // Only the answer of the last request counts, so a slow one never brings an ended session back.
  const latest = useRef(0);
  const load = useCallback(() => {
    const mine = ++latest.current;
    listAgentSessions(others).then(
      (found) => {
        if (mine !== latest.current) return;
        setLoadError(null);
        setSessions(found.items);
        setMore(found.more);
      },
      (e: unknown) => mine === latest.current && setLoadError(message(e)),
    );
  }, [others]);

  // An agent signs in through another tab, so the list is read again when the person comes back to this one.
  useEffect(() => {
    load();
    window.addEventListener("focus", load);
    return () => window.removeEventListener("focus", load);
  }, [load]);

  const confirm = async () => {
    if (!pending) return;
    setBusy(true);
    setEndError(null);
    try {
      if ("session" in pending) {
        await endAgentSession(pending.session);
        // The sign-in of this browser ended with the session.
        if (pending.session.current) {
          clearSession();
          await signIn();
          return;
        }
      } else {
        await disconnectAgents(pending.everyAgentOf.userId);
      }
      load();
    } catch (e) {
      setEndError(message(e));
    } finally {
      setBusy(false);
      setPending(null);
    }
  };

  const shown = (sessions ?? []).filter((session) => (session.userId === me) !== others);
  const people = [...new Set(shown.map((session) => session.userId))];

  const table = (rows: AgentSession[], title: string) => (
    <Card component="section" aria-label={title} key={title} sx={{ p: 2.5, display: "grid", gap: 1.5 }}>
      <Box sx={{ display: "flex", gap: 1.5, alignItems: "center", flexWrap: "wrap" }}>
        <Typography variant="h6" sx={{ flexGrow: 1 }}>
          {title}
        </Typography>
        {rows.length > 0 && (
          <Button color="error" variant="outlined" disabled={busy} onClick={() => setPending({ everyAgentOf: rows[0] })}>
            {t("Ngắt mọi Agent")}
          </Button>
        )}
      </Box>
      {rows.length === 0 ? (
        <Typography variant="body2" color="text.secondary">
          {t("Chưa có Agent nào đang kết nối.")}
        </Typography>
      ) : (
        <Box sx={{ overflowX: "auto" }}>
          <Table size="small">
            <TableHead>
              <TableRow>
                <TableCell>{t("Kết nối lúc")}</TableCell>
                <TableCell>{t("Dùng gần nhất")}</TableCell>
                <TableCell>{t("Trình duyệt đã kết nối")}</TableCell>
                <TableCell align="right" />
              </TableRow>
            </TableHead>
            <TableBody>
              {rows.map((session) => (
                <TableRow key={session.id}>
                  <TableCell>{formatDateTime(session.connectedAt)}</TableCell>
                  <TableCell>{formatDateTime(session.lastUsedAt)}</TableCell>
                  <TableCell>
                    {session.current ? (
                      <Chip size="small" color="warning" variant="outlined" label={t("Trình duyệt này, đang đăng nhập")} />
                    ) : session.sharesBrowser ? (
                      <Chip size="small" variant="outlined" label={t("Đang đăng nhập")} />
                    ) : (
                      "—"
                    )}
                  </TableCell>
                  <TableCell align="right">
                    <Button size="small" color="error" disabled={busy} onClick={() => setPending({ session })}>
                      {t("Thu hồi")}
                    </Button>
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </Box>
      )}
    </Card>
  );

  return (
    <Box sx={{ display: "grid", gap: 2 }}>
      {endError && <Alert severity="error">{endError}</Alert>}
      {loadError && <Alert severity="error">{loadError}</Alert>}
      {more && <Alert severity="info">{t("Chỉ hiện một phần các phiên.")}</Alert>}
      {!sessions && !loadError && <Skeleton height={48} />}
      {sessions && !others && table(shown, t("Phiên Agent của bạn"))}
      {sessions && others && people.length === 0 && (
        <Typography variant="body2" color="text.secondary">
          {t("Chưa có Agent của người nào khác đang kết nối.")}
        </Typography>
      )}
      {others &&
        people.map((id) => {
          const rows = shown.filter((session) => session.userId === id);
          return table(rows, t("Phiên Agent của {name}", { name: rows[0].username }));
        })}
      <Dialog open={pending !== null} onClose={() => !busy && setPending(null)} maxWidth="xs" fullWidth>
        <DialogTitle>
          {pending && "session" in pending
            ? t("Thu hồi phiên Agent?")
            : t("Ngắt mọi Agent của {name}?", { name: pending?.everyAgentOf.username ?? "" })}
        </DialogTitle>
        <DialogContent>
          {pending && "session" in pending ? (
            <>
              <DialogContentText>{t("Agent dùng phiên này bị từ chối ngay và phải đăng nhập lại.")}</DialogContentText>
              {pending.session.sharesBrowser && (
                <Alert severity="warning" sx={{ mt: 1.5 }}>
                  {pending.session.current
                    ? t("Phiên này chung với đăng nhập của trình duyệt này, nên bạn cũng bị đăng xuất. Dùng “Ngắt mọi Agent” nếu không muốn đăng xuất.")
                    : t("Phiên này chung với đăng nhập của trình duyệt đã kết nối Agent, nên trình duyệt đó cũng bị đăng xuất. Dùng “Ngắt mọi Agent” nếu không muốn đăng xuất ai.")}
                </Alert>
              )}
            </>
          ) : (
            <DialogContentText>{t("Mọi Agent của người này bị từ chối ngay và phải kết nối lại. Không trình duyệt nào bị đăng xuất.")}</DialogContentText>
          )}
        </DialogContent>
        <DialogActions>
          <Button disabled={busy} onClick={() => setPending(null)}>
            {t("Hủy")}
          </Button>
          <Button color="error" variant="contained" disabled={busy} onClick={() => void confirm()}>
            {pending && "session" in pending ? t("Thu hồi") : t("Ngắt mọi Agent")}
          </Button>
        </DialogActions>
      </Dialog>
    </Box>
  );
}
