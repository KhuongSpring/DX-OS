// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { useEffect, useRef, useState, type ReactNode } from "react";
import { useNavigate } from "react-router-dom";
import {
  callbackError,
  clearCallbackParams,
  getCurrentUser,
  handleCallback,
  isCallbackRedirect,
  onSessionEnded,
  signIn,
  takeReturnPath,
  type CurrentUser,
} from "./shell/auth";
import AdminApp from "./admin/AdminApp";
import { t } from "./shell/t";

function Notice({
  title,
  message,
  actions,
}: {
  title: string;
  message: string;
  actions: ReactNode;
}) {
  return (
    <div className="login-screen">
      <section className="section login-card">
        <header className="section-header">
          <div>
            <h2>{title}</h2>
            <p className="section-subtitle">{message}</p>
          </div>
        </header>
        <div className="form-actions">{actions}</div>
      </section>
    </div>
  );
}

const signInFailure = (error: unknown) =>
  `${t("Không hoàn tất được đăng nhập. Thử lại; nếu vẫn lỗi, hãy báo quản trị viên.")} (${error instanceof Error ? error.message : String(error)})`;

export default function App() {
  const navigate = useNavigate();
  const [user, setUser] = useState<CurrentUser | null>(null);
  const [authReady, setAuthReady] = useState(false);
  const [authError, setAuthError] = useState<string | null>(null);

  const sessionRead = useRef(false);

  useEffect(() => {
    // A code can be exchanged only once, and StrictMode runs effects twice in development.
    if (sessionRead.current) return;
    sessionRead.current = true;
    // A Keycloak callback exchanges its code for a token; otherwise the existing OIDC session is read.
    // A failed callback stops here instead of redirecting again, which would loop.
    (async () => {
      const failure = callbackError();
      if (failure) {
        clearCallbackParams();
        setAuthError(failure);
        setAuthReady(true);
        return;
      }
      try {
        const loggedInUser = isCallbackRedirect() ? await handleCallback() : await getCurrentUser();
        setUser(loggedInUser);
        const returnPath = loggedInUser ? takeReturnPath() : null;
        if (returnPath) navigate(returnPath, { replace: true });
      } catch (error) {
        console.error(error);
        clearCallbackParams();
        setAuthError(signInFailure(error));
      } finally {
        setAuthReady(true);
      }
    })();
  }, []);

  useEffect(() => {
    // Not signed in and no failure to show: go straight to Keycloak.
    if (authReady && !user && !authError) void signIn().catch((error: unknown) => setAuthError(signInFailure(error)));
  }, [authReady, user, authError]);

  useEffect(() => {
    // Signing out in another app of the realm ends this session too (single logout).
    return onSessionEnded(() => setUser(null));
  }, []);

  if (!authReady || (!user && !authError)) {
    return <div className="login-screen" />;
  }

  if (authError) {
    return (
      <Notice
        title={t("Đăng nhập thất bại")}
        message={authError}
        actions={
          <button
            type="button"
            className="btn btn-primary"
            onClick={() => setAuthError(null)}
          >
            {t("Thử lại")}
          </button>
        }
      />
    );
  }

  return <AdminApp />;
}
