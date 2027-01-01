// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import type { AuthProvider } from "react-admin";
import { requireUser, signOut } from "../shell/auth";

// Sign-in is handled before the admin starts; this lets react-admin read the user and sign out.
const authProvider: AuthProvider = {
  login: async () => undefined,
  logout: async () => {
    await signOut();
  },
  checkAuth: async () => {
    // A failure here would sign the person out; a server that cannot be reached shows on the page instead.
    await requireUser().catch(() => undefined);
  },
  // The request has asked for a new sign-in itself.
  checkError: async () => undefined,
  getIdentity: async () => {
    const user = await requireUser();
    return { id: user.id, fullName: user.fullName };
  },
  getPermissions: async () => (await requireUser()).roles,
};

export default authProvider;
