// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { useState } from "react";
import { Box, Button, TextField, Typography } from "@mui/material";
import type { AgentConnection } from "../console/api";
import { t } from "../shell/t";

// The commands and the values an agent is connected with, filled in for this installation.
export default function Connection({ connection }: { connection: AgentConnection }) {
  const [copied, setCopied] = useState("");
  const claude = `claude mcp add --transport http --client-id ${connection.clientId} --callback-port ${connection.callbackPort} dxos ${connection.url}\nclaude mcp login dxos`;
  const codex = `codex mcp add -c mcp_oauth_callback_port=${connection.callbackPort} dxos --url ${connection.url} --oauth-client-id ${connection.clientId}`;
  const antigravityConfig = JSON.stringify(
    { mcpServers: { dxos: { serverUrl: connection.url, oauth: { clientId: connection.clientId } } } },
    null,
    2,
  );
  const values = [
    { label: t("Địa chỉ MCP"), value: connection.url },
    { label: t("Mã ứng dụng"), value: connection.clientId },
    { label: t("Địa chỉ callback"), value: `http://localhost:${connection.callbackPort}/callback` },
  ];
  const copy = async (value: string) => {
    try {
      await navigator.clipboard.writeText(value);
      setCopied(value);
    } catch {
      setCopied("");
    }
  };
  const snippet = (title: string, text: string, label: string) => (
    <>
      <Typography variant="body2">{title}</Typography>
      <Box
        component="pre"
        sx={{ m: 0, p: 1.5, bgcolor: "action.hover", borderRadius: 1, fontSize: 13, whiteSpace: "pre", overflowX: "auto" }}
      >
        {text}
      </Box>
      <Box>
        <Button variant="outlined" size="small" onClick={() => void copy(text)}>
          {copied === text ? t("Đã sao chép") : label}
        </Button>
      </Box>
    </>
  );
  return (
    <>
      {snippet(t("Claude Code: chạy hai lệnh này trên máy của bạn:"), claude, t("Sao chép lệnh"))}
      {snippet(t("Codex: chạy lệnh này trên máy của bạn (không dùng lệnh của Claude Code):"), codex, t("Sao chép lệnh"))}
      <Typography variant="body2" color="text.secondary">
        {t("Codex tự mở trình duyệt đăng nhập ngay sau khi thêm; lần sau cần đăng nhập lại thì chạy: codex mcp login -c mcp_oauth_callback_port={port} dxos --scopes openid,offline_access", { port: connection.callbackPort })}
      </Typography>
      {snippet(t("Antigravity: thêm vào mcp_config.json rồi bấm Authenticate:"), antigravityConfig, t("Sao chép cấu hình"))}
      <Typography variant="body2" color="text.secondary">
        {t("Trước khi đăng nhập Antigravity, người cài đặt khai https://antigravity.google/oauth-callback ở AUTHORING_AGENT_REDIRECT_URIS trong deploy/.env và chạy lại dxos start (hoặc docker compose up -d).")}
      </Typography>
      <Typography variant="body2">{t("Hoặc thêm một máy chủ MCP vào Agent khác, kiểu streamable HTTP, đăng nhập OAuth, với ba giá trị sau:")}</Typography>
      {values.map((item) => (
        <Box key={item.label} sx={{ display: "flex", gap: 1, alignItems: "center" }}>
          <TextField size="small" margin="none" label={item.label} value={item.value} slotProps={{ htmlInput: { readOnly: true } }} sx={{ maxWidth: 640 }} fullWidth />
          <Button variant="outlined" size="small" aria-label={t("Sao chép {what}", { what: item.label })} onClick={() => void copy(item.value)} sx={{ flexShrink: 0, whiteSpace: "nowrap" }}>
            {copied === item.value ? t("Đã sao chép") : t("Sao chép")}
          </Button>
        </Box>
      ))}
      <Typography variant="body2" color="text.secondary">
        {t("Agent đã nối từ trước mà báo invalid_scope thì đăng nhập lại, vì quyền xin đã đổi. Máy chủ dùng chứng chỉ nội bộ thì khai chứng chỉ gốc cho Agent, với Claude Code là biến NODE_EXTRA_CA_CERTS.")}
      </Typography>
      <Typography variant="body2" color="text.secondary">
        {t("Khi kết nối, Agent mở trang đăng nhập trên trình duyệt. Chỉ đồng ý cấp quyền cho DX-OS agent khi chính bạn vừa kết nối.")}
      </Typography>
    </>
  );
}
