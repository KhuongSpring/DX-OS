// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { Alert, Box, Button, Card, LinearProgress, Paper, TextField, Typography } from "@mui/material";
import SendOutlinedIcon from "@mui/icons-material/SendOutlined";
import { t } from "../shell/t";
import { STEPS } from "./chatApi";
import { conversation, restartConversation, runTurn, sendMessage, stopTurn } from "./conversation";

const MESSAGE_LENGTH = 8000;

// Authoring by conversation: the person describes what they need, the AI asks for what is missing and saves a draft,
// and the draft is reviewed and applied on its own screen.
export default function ChatTab({ onReview }: { onReview: (id: number) => void }) {
  const { messages, draft, input, step, error, running } = conversation.use();
  const unanswered = !running && messages[messages.length - 1]?.role === "user";

  return (
    <Card sx={{ p: 2 }}>
      <Box sx={{ display: "flex", gap: 2, alignItems: "center", flexWrap: "wrap", mb: 1.5 }}>
        <Box sx={{ flexGrow: 1 }} />
        <Button size="small" onClick={restartConversation} disabled={messages.length === 0}>
          {t("Cuộc hội thoại mới")}
        </Button>
      </Box>
      <Alert severity="info" sx={{ mb: 2 }}>
        {t("Lời bạn nhập và các tệp mô hình liên quan được gửi tới dịch vụ AI do quản trị viên cấu hình. Đừng nhập mật khẩu hay dữ liệu cá nhân.")}
      </Alert>
      <Box sx={{ display: "flex", flexDirection: "column", gap: 1, mb: 2 }} aria-live="polite">
        {messages.length === 0 && (
          <Typography variant="body2" color="text.secondary">
            {t("Mô tả hệ thống bạn cần hoặc thay đổi cho một mô hình đang chạy. AI hỏi lại chỗ thiếu rồi lưu bản nháp; bạn xem lại và áp dụng.")}
          </Typography>
        )}
        {messages.map((message, index) => (
          <Paper
            key={index}
            variant="outlined"
            sx={{
              p: 1.25,
              maxWidth: "85%",
              alignSelf: message.role === "user" ? "flex-end" : "flex-start",
              bgcolor: message.role === "user" ? "action.hover" : "background.paper",
              whiteSpace: "pre-wrap",
              overflowWrap: "anywhere",
            }}
          >
            <Typography variant="caption" color="text.secondary" display="block">
              {message.role === "user" ? t("Bạn") : t("AI")}
            </Typography>
            <Typography variant="body2">{message.content}</Typography>
          </Paper>
        ))}
      </Box>
      {running && (
        <Box sx={{ mb: 2 }} role="status">
          <LinearProgress />
          <Typography variant="caption" color="text.secondary">
            {(step && STEPS[step]) || t("AI đang soạn")}
          </Typography>
        </Box>
      )}
      {error && (
        <Alert
          severity="error"
          sx={{ mb: 2 }}
          action={
            unanswered && (
              <Button color="inherit" size="small" onClick={() => void runTurn()}>
                {t("Gửi lại")}
              </Button>
            )
          }
        >
          {error}
        </Alert>
      )}
      {draft && (
        <Alert
          severity="success"
          sx={{ mb: 2 }}
          action={
            <Button color="inherit" size="small" onClick={() => onReview(draft.id)}>
              {t("Xem lại")}
            </Button>
          }
        >
          {t("Bản nháp #{id} của mô hình {model}. Chưa có gì được áp dụng.", { id: draft.id, model: draft.model })}
        </Alert>
      )}
      <Box sx={{ display: "flex", gap: 1, alignItems: "flex-end" }}>
        <TextField
          fullWidth
          multiline
          minRows={2}
          maxRows={8}
          label={t("Yêu cầu")}
          placeholder={t("Ví dụ: nhân viên gửi đề nghị mua sắm, trưởng bộ phận duyệt, kế toán xác nhận đã chi.")}
          value={input}
          onChange={(event) => conversation.set({ input: event.target.value })}
          onKeyDown={(event) => {
            if (event.key !== "Enter" || event.shiftKey || event.nativeEvent.isComposing) return;
            event.preventDefault();
            sendMessage();
          }}
          slotProps={{ htmlInput: { maxLength: MESSAGE_LENGTH } }}
        />
        {running ? (
          <Button variant="outlined" color="warning" onClick={stopTurn}>
            {t("Dừng")}
          </Button>
        ) : (
          <Button variant="contained" onClick={sendMessage} disabled={!input.trim()} startIcon={<SendOutlinedIcon />}>
            {t("Gửi")}
          </Button>
        )}
      </Box>
    </Card>
  );
}
