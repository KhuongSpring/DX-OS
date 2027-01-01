// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { useState } from "react";
import { Button, Dialog, DialogActions, DialogContent, DialogContentText, DialogTitle, ListItemIcon, ListItemText, MenuItem } from "@mui/material";
import ManageAccountsOutlinedIcon from "@mui/icons-material/ManageAccountsOutlined";
import { Logout, UserMenu, useLogout, useUserMenu } from "react-admin";
import { ACCOUNT_URL } from "../shell/auth";
import { t } from "../shell/t";
import { hasUnsavedWork } from "../shell/unsavedWork";

// Password, OTP and sessions are Keycloak's own page, which opens in a new tab.
const AccountItem = () => (
  <MenuItem component="a" href={ACCOUNT_URL} target="_blank" rel="noopener noreferrer">
    <ListItemIcon>
      <ManageAccountsOutlinedIcon fontSize="small" />
    </ListItemIcon>
    <ListItemText>{t("Tài khoản của tôi")}</ListItemText>
  </MenuItem>
);

function SignOutItem({ signOut }: { signOut: () => void }) {
  const menu = useUserMenu();
  return (
    <Logout
      onClick={() => {
        menu?.onClose();
        signOut();
      }}
    />
  );
}

// The menu of the signed-in person; signing out asks first when a screen holds work that is not saved.
export default function UserItems() {
  const logout = useLogout();
  const [asking, setAsking] = useState(false);
  const signOut = () => void logout(undefined, undefined, false);
  return (
    <>
      <UserMenu>
        <AccountItem />
        <SignOutItem signOut={() => (hasUnsavedWork() ? setAsking(true) : signOut())} />
      </UserMenu>
      <Dialog open={asking} onClose={() => setAsking(false)}>
        <DialogTitle>{t("Đăng xuất?")}</DialogTitle>
        <DialogContent>
          <DialogContentText>{t("Phần đang soạn chưa lưu ở bảng điều khiển sẽ mất.")}</DialogContentText>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setAsking(false)}>{t("Ở lại")}</Button>
          <Button color="warning" onClick={signOut}>
            {t("Đăng xuất")}
          </Button>
        </DialogActions>
      </Dialog>
    </>
  );
}
