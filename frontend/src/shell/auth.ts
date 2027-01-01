// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { ErrorResponse, UserManager, WebStorageStateStore, type User as OidcUser } from "oidc-client-ts";
import { clearInboxReviews } from "../assistant/inboxReview";
import { heldState } from "./heldState";
import { getLocale } from "./locale";
import { t } from "./t";
import { leaveWithoutAsking } from "./unsavedWork";

// Empty in the packaged build: Keycloak is served by the gateway on the same origin as the app.
const KEYCLOAK_URL =
  import.meta.env.VITE_KEYCLOAK_URL || `${window.location.origin}/realms/dxos`;
const CLIENT_ID = import.meta.env.VITE_KEYCLOAK_CLIENT_ID ?? "dxos-web";

// Where a signed-in user changes their own password, sets up OTP and sees their sessions.
export const ACCOUNT_URL = `${KEYCLOAK_URL}/account`;

// The realm roles of the signed-in account; the shell picks the one that counts from the app manifest.
export interface CurrentUser {
  // Subject of the account: the id the backend stores on records the user owns.
  id: string;
  username: string;
  fullName: string;
  roles: string[];
}

// Where Keycloak answers a sign-in window or the hidden frame that asks about the session; it shows no app.
const RETURN_PATH = "/session/return";
export const isSessionReturn = () => window.location.pathname === RETURN_PATH;
const RETURN_URL = window.location.origin + RETURN_PATH;

const userManager = new UserManager({
  authority: KEYCLOAK_URL,
  client_id: CLIENT_ID,
  redirect_uri: window.location.origin,
  post_logout_redirect_uri: window.location.origin,
  popup_redirect_uri: RETURN_URL,
  silent_redirect_uri: RETURN_URL,
  response_type: "code",
  scope: "openid profile",
  // The sign-in pages follow the language of the interface.
  ui_locales: getLocale(),
  userStore: new WebStorageStateStore({ store: window.sessionStorage }),
  // Tự phát hiện khi phiên Keycloak kết thúc ở nơi khác (app khác, Keycloak Account Console) để
  // đăng xuất theo - single logout, xem sso/README.md.
  monitorSession: !isSessionReturn(),
  automaticSilentRenew: !isSessionReturn(),
});

// The account of this page, for code that cannot wait for a promise.
let cachedUser: CurrentUser | null = null;

// Claim "realm_access" chỉ có trong access token, không có trong ID token (oidcUser.profile).
function decodeJwtPayload(jwt: string): Record<string, unknown> {
  const base64 = jwt.split(".")[1].replace(/-/g, "+").replace(/_/g, "/");
  return JSON.parse(atob(base64));
}

function toCurrentUser(oidcUser: OidcUser): CurrentUser {
  const claims = oidcUser.profile as Record<string, unknown>;
  const accessTokenClaims = decodeJwtPayload(oidcUser.access_token);
  const realmAccess = accessTokenClaims.realm_access as { roles?: string[] } | undefined;
  const preferredUsername = (claims.preferred_username as string) ?? "";
  return {
    id: (claims.sub as string) ?? "",
    username: preferredUsername,
    fullName: (claims.name as string) ?? preferredUsername,
    roles: realmAccess?.roles ?? [],
  };
}

function refreshCachedUser(oidcUser: OidcUser | null): CurrentUser | null {
  cachedUser = oidcUser && !oidcUser.expired ? toCurrentUser(oidcUser) : null;
  return cachedUser;
}

export function getCachedUser(): CurrentUser | null {
  return cachedUser;
}

export async function getCurrentUser(): Promise<CurrentUser | null> {
  return refreshCachedUser(await userManager.getUser());
}

// What waits for the person to sign in again; nothing while the session goes on.
interface Wait {
  signedIn: Promise<OidcUser>;
  goOn: (user: OidcUser) => void;
  // The person has opened the sign-in window.
  tried: boolean;
}
const session = heldState<{ wait: Wait | null }>({ wait: null });
export const useSessionOver = () => session.use().wait !== null;

function askToSignIn(): Promise<OidcUser> {
  const { wait } = session.get();
  if (wait) return wait.signedIn;
  let goOn: Wait["goOn"] = () => undefined;
  const signedIn = new Promise<OidcUser>((resolve) => (goOn = resolve));
  session.set({ wait: { signedIn, goOn, tried: false } });
  return signedIn;
}

// The answers of Keycloak that ask for a sign-in. Any other one is a fault of the server, like no answer at all.
const SIGN_IN_NEEDED = ["invalid_grant", "login_required", "interaction_required", "consent_required", "account_selection_required"];
const needsSignIn = (error: unknown) => error instanceof ErrorResponse && SIGN_IN_NEEDED.includes(error.error ?? "");

let renewing: Promise<OidcUser | null> | null = null;

// Renews the session, and asks the person when it is over. A server that fails says nothing about the session. usable: a token that still works, for when it cannot be renewed.
async function renew(usable: OidcUser | null): Promise<OidcUser> {
  renewing ??= userManager.signinSilent().finally(() => {
    renewing = null;
  });
  try {
    const renewed = await renewing;
    if (renewed) return renewed;
  } catch (error) {
    if (usable) return usable;
    if (!needsSignIn(error)) throw new Error(t("Không kết nối được máy chủ."));
  }
  return askToSignIn();
}

async function signedInUser(seconds = 0): Promise<OidcUser> {
  const oidcUser = await userManager.getUser();
  const usable = oidcUser && !oidcUser.expired ? oidcUser : null;
  return usable && (seconds === 0 || (usable.expires_in ?? 0) >= seconds) ? usable : renew(usable);
}

// The account of this page, once its session is good: waits for the person when they have to sign in again.
export const requireUser = async (): Promise<CurrentUser> => toCurrentUser(await signedInUser());

export const getToken = async (): Promise<string> => (await signedInUser()).access_token;

// Sends a request with the token. One the server refuses has done nothing, so it is sent once more with a new token.
// seconds: how long the token has to last, renewed first when it does not, because a long call is bounded by it.
export async function withToken(send: (token: string) => Promise<Response>, seconds = 0): Promise<Response> {
  const response = await send((await signedInUser(seconds)).access_token);
  return response.status === 401 ? send((await renew(null)).access_token) : response;
}

let attempt: AbortController | null = null;

// Signs in again in a window of its own, from a click of the person. False when that did not happen. Another account
// starts the page anew: it sees nothing of the one before, and what waited is dropped.
export async function signInAgain(): Promise<boolean> {
  const { wait } = session.get();
  if (!wait) return true;
  attempt?.abort();
  const mine = new AbortController();
  attempt = mine;
  session.set({ wait: { ...wait, tried: true } });
  const before = cachedUser;
  try {
    const oidcUser = await userManager.signinPopup({ popupAbortOnClose: true, popupSignal: mine.signal, login_hint: before?.username });
    if (oidcUser.profile.sub !== before?.id) {
      clearInboxReviews();
      void leaveWithoutAsking(() => window.location.reload());
      return true;
    }
    refreshCachedUser(oidcUser);
    session.set({ wait: null });
    wait.goOn(oidcUser);
    return true;
  } catch {
    // A newer attempt speaks for itself.
    return mine.signal.aborted;
  }
}

// Hands the answer of Keycloak to the page that opened this window or frame, which then closes it.
export async function answerOpener(): Promise<void> {
  try {
    await userManager.signinCallback();
  } catch {
    if (window.parent === window) window.location.replace("/");
  }
}

const RETURN_PATH_KEY = "dxos.returnPath";

// Remembers the page that asked for a login, so the callback can return to it.
export async function signIn(): Promise<void> {
  const path = window.location.pathname + window.location.search;
  if (path !== "/") window.sessionStorage.setItem(RETURN_PATH_KEY, path);
  return leaveWithoutAsking(() => userManager.signinRedirect());
}

export function takeReturnPath(): string | null {
  const path = window.sessionStorage.getItem(RETURN_PATH_KEY);
  window.sessionStorage.removeItem(RETURN_PATH_KEY);
  return path;
}

// signoutRedirect tự lấy id_token_hint rồi mới xoá user, nên không gọi removeUser trước đó.
export function signOut(): Promise<void> {
  const before = cachedUser;
  cachedUser = null;
  clearInboxReviews();
  return leaveWithoutAsking(() => userManager.signoutRedirect()).catch((error: unknown) => {
    cachedUser = before;
    throw error;
  });
}

export function clearSession() {
  cachedUser = null;
  clearInboxReviews();
  void userManager.removeUser();
}

// Who is signed in at Keycloak in this browser: null for nobody, undefined when it gives no answer.
const signedInHere = (): Promise<string | null | undefined> =>
  userManager.querySessionStatus().then(
    (status) => status?.sub ?? null,
    (error: unknown) => (needsSignIn(error) ? null : undefined),
  );

// Whether the session reached its time limit, unlike one that was signed out.
async function hasRunOut(): Promise<boolean> {
  const limit = refreshLimit(await userManager.getUser());
  return limit !== null && limit - LIMIT_MARGIN_SECONDS <= Date.now() / 1000;
}

const LIMIT_MARGIN_SECONDS = 5;

// When the session can no longer be renewed, by the clock of this browser: expires_at is on that clock, while the
// times inside the tokens are on the clock of the server.
function refreshLimit(oidcUser: OidcUser | null): number | null {
  if (!oidcUser?.expires_at || !oidcUser.refresh_token) return null;
  const refresh = decodeJwtPayload(oidcUser.refresh_token).exp;
  const access = decodeJwtPayload(oidcUser.access_token).exp;
  return typeof refresh === "number" && typeof access === "number" ? oidcUser.expires_at + refresh - access : null;
}

// Gọi callback khi session monitoring phát hiện phiên Keycloak đã kết thúc ở nơi khác.
export function onSessionEnded(callback: () => void): () => void {
  const handler = async () => {
    // The sign-in window clears what is left of the old session in this browser, which looks like a sign-out.
    if (session.get().wait?.tried) return;
    const here = await signedInHere();
    // The library reports an unanswered question as a sign-out too; the next request finds out.
    if (here === undefined || here === cachedUser?.id) return;
    if (here === null && (await hasRunOut())) {
      void askToSignIn();
      return;
    }
    session.set({ wait: null });
    clearSession();
    callback();
  };
  userManager.events.addUserSignedOut(handler);
  return () => userManager.events.removeUserSignedOut(handler);
}

export function isCallbackRedirect(): boolean {
  const params = new URLSearchParams(window.location.search);
  return params.has("code") && params.has("state");
}

// Keycloak redirect về kèm ?error=... khi đăng nhập thất bại (huỷ, tài khoản bị khoá...) - tách
// riêng để không auto-redirect lại vào vòng lặp.
export function callbackError(): string | null {
  const params = new URLSearchParams(window.location.search);
  return params.get("error_description") ?? params.get("error");
}

export function clearCallbackParams() {
  window.history.replaceState(window.history.state, document.title, window.location.pathname);
}

export async function handleCallback(): Promise<CurrentUser | null> {
  const oidcUser = await userManager.signinRedirectCallback();
  window.history.replaceState(window.history.state, document.title, window.location.pathname);
  return refreshCachedUser(oidcUser);
}
