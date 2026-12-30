// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { useState } from "react";
import { Alert, Button, Dialog, DialogActions, DialogContent, DialogContentText, DialogTitle } from "@mui/material";
import { signIn, signInAgain, useSessionOver } from "./auth";
import { t } from "./t";

// Shown over the page when the session is over. The page stays as it is and what waits for a sign-in goes on after it.
export default function SignInAgain() {
  const over = useSessionOver();
  const [problem, setProblem] = useState<string | null>(null);
  const again = async () => {
    setProblem(null);
    if (!(await signInAgain()))
      setProblem(t("Chưa đăng nhập được. Nếu không thấy cửa sổ đăng nhập, hãy cho phép trang này mở cửa sổ bật lên rồi thử lại. Đăng nhập ngay ở trang này thì phần chưa lưu sẽ mất."));
  };
  const here = () => signIn().catch(() => setProblem(t("Không hoàn tất được đăng nhập. Thử lại; nếu vẫn lỗi, hãy báo quản trị viên.")));
  return (
    <Dialog open={over} aria-labelledby="sign-in-again">
      <DialogTitle id="sign-in-again">{t("Phiên đăng nhập đã hết hạn")}</DialogTitle>
      <DialogContent sx={{ display: "grid", gap: 2 }}>
        <DialogContentText>
          {t("Đăng nhập lại để làm tiếp. Những gì đang nhập vẫn còn trên trang, và thao tác vừa bấm sẽ chạy tiếp ngay sau khi đăng nhập.")}
        </DialogContentText>
        {problem && <Alert severity="warning">{problem}</Alert>}
      </DialogContent>
      <DialogActions>
        {problem && (
          <Button color="warning" onClick={() => void here()}>
            {t("Đăng nhập ở trang này")}
          </Button>
        )}
        <Button variant="contained" autoFocus onClick={() => void again()}>
          {t("Đăng nhập lại")}
        </Button>
      </DialogActions>
    </Dialog>
  );
}
