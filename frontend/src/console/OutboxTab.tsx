// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { useCallback, useEffect, useState } from "react";
import {
  Alert,
  Box,
  Button,
  Card,
  Chip,
  Pagination,
  Tab,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  Tabs,
  Typography,
} from "@mui/material";
import { listOutbox, retryOutbox, type OutboxPage, type OutboxStatus } from "./api";
import { t } from "../shell/t";
import { intlLocale } from "../shell/format";

const SIZE = 20;
const STATUS_LABEL: Record<OutboxStatus, string> = {
  failed: t("Lỗi"),
  stopped: t("Đã dừng"),
  pending: t("Chờ gửi"),
  delivered: t("Đã gửi"),
};
const STATUSES: OutboxStatus[] = ["failed", "stopped", "pending", "delivered"];

const TOPIC_LABEL: Record<string, string> = {
  completion: t("Hành động hoàn tất"),
  "record.event": t("Thay đổi hồ sơ gửi sang hệ thống khác"),
  "file.delete": t("Xóa tệp trong kho"),
  "admin.event": t("Thay đổi quản trị gửi sang hệ thống khác"),
};

const message = (error: unknown) => (error instanceof Error ? error.message : t("Không xử lý được"));
const when = (value: string | null) => (value ? new Date(value).toLocaleString(intlLocale()) : "");

// The messages that leave the system after a change, with the error of those that failed.
export default function OutboxTab() {
  const [status, setStatus] = useState<OutboxStatus>("failed");
  const [page, setPage] = useState(0);
  const [data, setData] = useState<(OutboxPage & { of: OutboxStatus }) | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [note, setNote] = useState<string | null>(null);

  // An action asks for the list again by counting up, so the load always uses what is picked now; the
  // answer of an earlier load is dropped.
  const [reload, setReload] = useState(0);
  const load = useCallback(() => setReload((count) => count + 1), []);
  // biome-ignore lint/correctness/useExhaustiveDependencies: counting reload up loads the list again
  useEffect(() => {
    let current = true;
    listOutbox(status, page, SIZE).then(
      (loaded) => {
        if (!current) return;
        setData({ ...loaded, of: status });
        setError(null);
      },
      (e: unknown) => {
        if (current) setError(message(e));
      },
    );
    return () => {
      current = false;
    };
  }, [status, page, reload]);

  const retry = async (id: number) => {
    try {
      await retryOutbox(id);
      setNote(t("Đã xếp thông điệp {id} để thử lại; mở lại tab này sau vài giây để xem kết quả.", { id }));
      load();
    } catch (e) {
      setError(message(e));
    }
  };

  // Rows of another filter are not shown under this one, while it loads or when it cannot be read.
  const list = data?.of === status ? data.page : null;

  return (
    <Box>
      {error && <Alert severity="error">{error}</Alert>}
      {note && <Alert severity="info">{note}</Alert>}
      <Tabs
        value={status}
        onChange={(_, next: OutboxStatus) => {
          setStatus(next);
          setPage(0);
          setNote(null);
        }}
        sx={{ mb: 1 }}
      >
        {STATUSES.map((name) => (
          <Tab key={name} value={name} label={`${STATUS_LABEL[name]} (${data?.counts[name] ?? 0})`} />
        ))}
      </Tabs>
      <Typography variant="body2" color="text.secondary" sx={{ mb: 1.5 }}>
        {t("Các thông điệp gửi đi sau khi một thay đổi đã lưu, như thêm người dùng vào nhóm. Thông điệp lỗi được thử lại dần; lỗi quá số lần cho phép thì dừng hẳn. Bấm 'Thử lại ngay' khi đã sửa nguyên nhân.")}
      </Typography>
      {list && list.items.length === 0 && (
        <Card sx={{ py: 6, textAlign: "center", color: "text.secondary" }}>{t("Không có thông điệp nào.")}</Card>
      )}
      {list && list.items.length > 0 && (
        <Card>
        <Table>
          <TableHead>
            <TableRow>
              <TableCell>{t("Mã")}</TableCell>
              <TableCell>{t("Loại")}</TableCell>
              <TableCell>{t("Hồ sơ")}</TableCell>
              <TableCell>{t("Số lần thử")}</TableCell>
              <TableCell>{status === "delivered" ? t("Đã gửi lúc") : t("Thử lại lúc")}</TableCell>
              <TableCell>{t("Lỗi gần nhất")}</TableCell>
              <TableCell />
            </TableRow>
          </TableHead>
          <TableBody>
            {list.items.map((item) => (
              <TableRow key={item.id}>
                <TableCell>{item.id}</TableCell>
                <TableCell>{TOPIC_LABEL[item.topic] ?? item.topic}</TableCell>
                <TableCell>
                  {item.model && item.entity
                    ? `${item.model}.${item.entity}${item.record_id === null ? "" : ` #${item.record_id}`}`
                    : (item.model ?? "")}
                </TableCell>
                <TableCell>{item.attempts}</TableCell>
                <TableCell>
                  {item.stopped ? (
                    <Chip size="small" color="error" variant="outlined" label={t("Đã dừng")} />
                  ) : (
                    when(item.delivered_at ?? item.next_attempt_at)
                  )}
                </TableCell>
                <TableCell sx={{ maxWidth: 360, wordBreak: "break-word" }}>{item.last_error}</TableCell>
                <TableCell align="right">
                  {item.delivered_at === null && (
                    <Button size="small" onClick={() => retry(item.id)}>
                      {t("Thử lại ngay")}
                    </Button>
                  )}
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
        </Card>
      )}
      {list && list.totalPages > 1 && (
        <Pagination
          sx={{ mt: 2 }}
          count={list.totalPages}
          page={page + 1}
          onChange={(_, next) => setPage(next - 1)}
        />
      )}
    </Box>
  );
}
