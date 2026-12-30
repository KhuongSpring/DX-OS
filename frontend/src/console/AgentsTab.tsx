// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { Box, Button, Card, Typography } from "@mui/material";
import AgentSessions from "../agents/AgentSessions";
import { t } from "../shell/t";

// The agent sessions of other people, which an administrator can end. Everyone connects their own agent on its own page.
export default function AgentsTab() {
  return (
    <Box sx={{ display: "grid", gap: 2 }}>
      <Card component="section" aria-label={t("Kết nối Agent")} sx={{ p: 2.5, display: "grid", gap: 1.5, justifyItems: "start" }}>
        <Typography variant="h6">{t("Kết nối Agent")}</Typography>
        <Typography variant="body2">
          {t("Mỗi người tự nối và tự ngắt Agent của mình ở trang “Agent của tôi”. Agent của quản trị viên soạn được mô hình thành bản nháp; áp dụng vẫn do người làm.")}
        </Typography>
        {/* A tab of its own: leaving the console would drop the file in the editor. */}
        <Button href="/agent" target="_blank" rel="noopener" variant="outlined" size="small">
          {t("Mở “Agent của tôi”")}
        </Button>
      </Card>
      <AgentSessions others />
    </Box>
  );
}
