// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { useEffect, useState } from "react";
import { Title } from "react-admin";
import { Alert, Button, Card, Stack, Typography } from "@mui/material";
import { useShown } from "../shell/back";
import PageHeader from "../shell/PageHeader";
import { assistantRequest, type AssistantAccount, type Proposal } from "./api";
import { t } from "../shell/t";

export default function AssistantPage() {
  const shown = useShown();
  const [me, setMe] = useState<AssistantAccount | null>(null);
  const [items, setItems] = useState<Proposal[]>([]); const [page, setPage] = useState(0);
  const [error, setError] = useState(""); const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState("");
  useEffect(() => {
    let active = true; setError("");
    void assistantRequest<AssistantAccount>("/me").then(async result => {
      if (!active) return; setMe(result);
      if (result?.linked) {
        const proposals = await assistantRequest<Proposal[]>(`/me/proposals?page=${page}&size=5`);
        if (active) setItems(proposals);
      }
    }).catch(e => { if (active) setError(e instanceof Error ? e.message : t("Không thể tải trạng thái trợ lý.")); });
    return () => { active = false; };
  }, [page]);
  const states: Record<string, string> = { pending: t("Chờ xác nhận"), executing: t("Đang thực hiện"),
    succeeded: t("Đã lưu"), failed: t("Bị từ chối"), uncertain: t("Chưa rõ kết quả"), cancelled: t("Đã hủy"), expired: t("Hết hạn") };
  return <Stack spacing={2}>
    <Title title={t("Trợ lý nghiệp vụ")} />
    <PageHeader title={t("Trợ lý nghiệp vụ")} subtitle={t("Đề xuất giá trị cho một trường của hồ sơ, ví dụ loại hồ sơ. Bạn xem căn cứ và xác nhận thì mới được ghi.")} />
    <Card sx={{ p: 2 }}><Stack direction={{ xs: "column", md: "row" }} spacing={2}>
      {[[t("1. Liên kết tài khoản"), t("Làm một lần, để trợ lý chỉ đọc được những gì bạn được xem.")],
        [t("2. Tạo đề xuất"), t("Mở một hồ sơ đã lưu, chọn nhiệm vụ của trợ lý rồi tạo đề xuất.")],
        [t("3. Xem lại và xác nhận"), t("Đọc căn cứ, sửa nếu cần. Chỉ khi bạn xác nhận, hồ sơ mới đổi.")]].map(([title, text]) => (
        <Stack key={title} spacing={0.5} sx={{ flex: 1 }}>
          <Typography sx={{ fontWeight: 700 }}>{title}</Typography>
          <Typography variant="body2" color="text.secondary">{text}</Typography>
        </Stack>
      ))}
    </Stack></Card>
    {error && <Alert severity="error">{error}</Alert>}
    {notice && <Alert severity="info">{notice}</Alert>}
    <Card sx={{ p: 2 }}><Stack spacing={2}>
      <Typography>{me?.linked ? t("Đã liên kết tài khoản DX-OS.") : t("Liên kết tài khoản DX-OS để trợ lý truy cập đúng quyền của bạn.")}</Typography>
      {me && <Typography>{me.model.configured ? t("Trợ lý đã sẵn sàng tạo đề xuất.") : t("Trợ lý chưa được cấu hình để tạo đề xuất.")}</Typography>}
      <Button disabled={busy} variant={me?.linked ? "outlined" : "contained"} sx={{ alignSelf: "flex-start" }} onClick={() => {
        setBusy(true); setError("");
        void assistantRequest<{ url: string }>("/me/core/link", "POST", {}).then(result => {
          if (!shown.current) return;
          window.location.assign(result.url);
          // The browser may ask about unsaved work, and the person may stay.
          setBusy(false);
        }).catch(e => { setError(e instanceof Error ? e.message : t("Không thể liên kết tài khoản.")); setBusy(false); });
      }}>{me?.linked ? t("Liên kết lại DX-OS") : t("Liên kết DX-OS")}</Button>
      {me?.linked && <Button disabled={busy} color="error" variant="outlined" sx={{ alignSelf: "flex-start" }} onClick={() => {
        setBusy(true); setError(""); setNotice("");
        void assistantRequest<{ revoked: boolean }>("/me/core/link", "DELETE").then(result => {
          setMe(current => current && { ...current, linked: false }); setItems([]); setPage(0);
          setNotice(result.revoked ? t("Đã hủy liên kết và thu hồi quyền của trợ lý.")
            : t("Đã hủy liên kết ở trợ lý, nhưng hệ thống đăng nhập chưa xác nhận đã thu hồi quyền; hãy báo quản trị viên để thu hồi."));
        }).catch(e => setError(e instanceof Error ? e.message : t("Không thể hủy liên kết."))).finally(() => setBusy(false));
      }}>{t("Hủy liên kết")}</Button>}
    </Stack></Card>
    <Card sx={{ p: 2 }}><Stack spacing={2}>
      <Typography variant="h6">{t("Lịch sử đề xuất")}</Typography>
      {items.map(item => <Stack key={item.id} spacing={0.5} sx={{ borderBottom: 1, borderColor: "divider", pb: 1 }}>
        <Typography>{item.snapshot.summary}</Typography>
        <Typography variant="body2">{item.state === "succeeded" && item.snapshot.operation === "field" && typeof item.receipt?.version === "number" && item.receipt.version === item.snapshot.version ? t("Không có thay đổi") : item.expires <= item.now && item.state === "pending" ? t("Hết hạn") : states[item.state] ?? item.state}</Typography>
        {item.state === "uncertain" && <Alert severity="warning">{t("Đối chiếu lịch sử hồ sơ trước khi thử một thao tác khác.")}</Alert>}
      </Stack>)}
      {!items.length && <Typography color="text.secondary">{t("Chưa có đề xuất để hiển thị.")}</Typography>}
      {(page > 0 || items.length === 5) && <Stack direction="row"><Button disabled={page === 0} onClick={() => setPage(p => p - 1)}>{t("Trang trước")}</Button>
        <Button disabled={items.length < 5} onClick={() => setPage(p => p + 1)}>{t("Trang sau")}</Button></Stack>}
    </Stack></Card>
  </Stack>;
}
