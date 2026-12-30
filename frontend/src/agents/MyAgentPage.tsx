// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { useEffect, useState } from "react";
import { Title, usePermissions } from "react-admin";
import { Alert, Box, Card, Chip, Link, Skeleton, Typography } from "@mui/material";
import type { ModelMeta } from "../admin/types";
import { getAgentConnection, type AgentConnection } from "../console/api";
import { DEFAULT_DOCS_URL, docsPage, loadDocsUrl } from "../shell/docsUrl";
import PageHeader from "../shell/PageHeader";
import { t } from "../shell/t";
import AgentSessions from "./AgentSessions";
import Connection from "./Connection";
import { needsHttps, readableByAgent } from "./readable";

// Where a person connects an AI agent of their own, sees what it can read and disconnects it.
export default function MyAgentPage({ models }: { models: ModelMeta[] }) {
  const [connection, setConnection] = useState<AgentConnection | null | undefined>(undefined);
  const [docs, setDocs] = useState(DEFAULT_DOCS_URL);
  const { permissions } = usePermissions();
  const admin = Array.isArray(permissions) && permissions.includes("ADMIN");
  const readable = readableByAgent(models);

  useEffect(() => {
    void getAgentConnection().then(setConnection);
    void loadDocsUrl().then(setDocs);
  }, []);

  return (
    <Box sx={{ display: "grid", gap: 2 }}>
      <Title title={t("Agent của tôi")} />
      <PageHeader
        title={t("Agent của tôi")}
        subtitle={t("Nối Agent AI trên máy bạn để hỏi việc đang chờ, đọc hồ sơ và xem còn thiếu gì. Ở loại hồ sơ cho phép, Agent còn soạn sẵn hồ sơ mới, việc sửa hoặc một bước; duyệt, sửa và gửi vẫn do chính bạn bấm.")}
      />
      <Card component="section" aria-label={t("Agent làm được gì")} sx={{ p: 2.5, display: "grid", gap: 1.5 }}>
        <Typography variant="h6">{t("Agent làm được gì")}</Typography>
        {readable.length === 0 ? (
          <Alert severity="info">
            {t("Chưa có loại hồ sơ nào bạn xem được mà mở cho Agent. Quản trị viên mở từng loại trong mô hình.")}
          </Alert>
        ) : (
          <>
            <Typography variant="body2">{t("Trong các loại dưới đây, Agent chỉ đọc được đúng những hồ sơ mà bạn xem được.")}</Typography>
            {readable.map(({ model, title, types }) => (
              <Box key={model} sx={{ display: "flex", gap: 1, alignItems: "center", flexWrap: "wrap" }}>
                <Typography variant="body2" sx={{ fontWeight: 600 }}>
                  {title}
                </Typography>
                {types.map(({ label, prepares }) => (
                  <Chip key={label} size="small" variant="outlined" label={prepares ? t("{name}: đọc và soạn sẵn", { name: label }) : label} />
                ))}
              </Box>
            ))}
            {readable.some(({ types }) => types.some(({ prepares }) => prepares)) && (
              <Typography variant="body2">{t("Việc Agent soạn sẵn nằm ở Hộp việc và trên trang của hồ sơ. Chỉ bạn thấy, và nội dung chỉ vào hồ sơ khi chính bạn bấm.")}</Typography>
            )}
          </>
        )}
        {admin && (
          <Typography variant="body2" color="text.secondary">
            {t("Bạn là quản trị viên nên Agent của bạn còn đọc mô hình, soạn tệp và lưu bản nháp. Nó không áp dụng được bản nháp.")}
          </Typography>
        )}
        <Alert severity="warning">
          {t("Những gì Agent đọc được gửi tới dịch vụ AI mà Agent của bạn dùng. Chỉ nối Agent mà tổ chức của bạn cho phép.")}
        </Alert>
      </Card>
      <Card component="section" aria-label={t("Kết nối Agent")} sx={{ p: 2.5, display: "grid", gap: 1.5 }}>
        <Typography variant="h6">{t("Kết nối Agent")}</Typography>
        <Link href={docsPage(docs, "docs/huong-dan/agent-cua-ban")} target="_blank" rel="noreferrer" variant="body2" sx={{ justifySelf: "start" }}>
          {t("Hướng dẫn dùng Agent của bạn")}
        </Link>
        {connection === undefined && <Skeleton height={48} />}
        {connection === null && <Alert severity="info">{t("Dịch vụ dành cho Agent chưa sẵn sàng nên chưa kết nối được Agent mới. Hãy báo quản trị viên.")}</Alert>}
        {connection && needsHttps(connection.url) && (
          <Alert severity="warning">
            {t("Bản cài này chạy bằng http nên Agent không đăng nhập được từ máy khác. Hãy nhờ người cài đặt bật HTTPS.")}{" "}
            <Link href={docsPage(docs, "developers/docs/trien-khai")} target="_blank" rel="noreferrer">
              {t("Xem cách bật")}
            </Link>
          </Alert>
        )}
        {connection && !needsHttps(connection.url) && <Connection connection={connection} />}
      </Card>
      <AgentSessions />
    </Box>
  );
}
