// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { Alert, Button } from "@mui/material";
import { HttpError, useEditContext, useNotify, useRecordContext } from "react-admin";
import { useLeave } from "../shell/back";
import { t } from "../shell/t";

// What the API answers for a record that is not there or not for the reader. Any other failure can pass.
const isGone = (error: unknown) => error instanceof HttpError && [400, 403, 404].includes(error.status);

// How the page of a record reads it: only a record that is gone leads back to the list, so a read that fails
// for a while closes nothing and loses nothing typed.
export function useRecordRead(list: string) {
  const notify = useNotify();
  const leave = useLeave();
  return {
    onError: (error: Error) => {
      if (!isGone(error)) return;
      notify("ra.notification.item_doesnt_exist", { type: "error" });
      leave(list);
    },
  };
}

// Says that the last read failed, above the record read before it or in its place when there is none.
export function ReadFailed({ error, retry }: { error: unknown; retry: () => void }) {
  const record = useRecordContext();
  if (!error || isGone(error)) return null;
  const reason = error instanceof HttpError ? error.message : t("Không kết nối được máy chủ.");
  return (
    <Alert
      severity="warning"
      sx={{ mb: record ? 2 : 0 }}
      action={
        <Button color="inherit" size="small" onClick={retry}>
          {t("Thử lại")}
        </Button>
      }
    >
      {record ? t("Chưa đọc lại được hồ sơ, trang đang hiện bản đọc trước đó. {reason}", { reason }) : t("Chưa đọc được hồ sơ. {reason}", { reason })}
    </Alert>
  );
}

// The same in the place of an edit form.
export function EditReadFailed() {
  const { error, refetch } = useEditContext();
  return <ReadFailed error={error} retry={refetch} />;
}
