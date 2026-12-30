// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { beforeEach, describe, expect, it, vi } from "vitest";

const oidc = vi.hoisted(() => ({
  getUser: vi.fn(),
  signinRedirect: vi.fn(async () => undefined),
  signoutRedirect: vi.fn(async () => undefined),
  signinRedirectCallback: vi.fn(),
  removeUser: vi.fn(async () => undefined),
  signinSilent: vi.fn(),
  signinPopup: vi.fn(),
  querySessionStatus: vi.fn(),
  addUserSignedOut: vi.fn(),
  removeUserSignedOut: vi.fn(),
}));
const clearInboxReviews = vi.hoisted(() => vi.fn());

vi.mock("oidc-client-ts", () => ({
  ErrorResponse: class extends Error {
    error: string;
    constructor({ error }: { error: string }) {
      super(error);
      this.error = error;
    }
  },
  UserManager: class {
    getUser = oidc.getUser;
    signinRedirect = oidc.signinRedirect;
    signoutRedirect = oidc.signoutRedirect;
    signinRedirectCallback = oidc.signinRedirectCallback;
    removeUser = oidc.removeUser;
    signinSilent = oidc.signinSilent;
    signinPopup = oidc.signinPopup;
    querySessionStatus = oidc.querySessionStatus;
    events = { addUserSignedOut: oidc.addUserSignedOut, removeUserSignedOut: oidc.removeUserSignedOut };
  },
  WebStorageStateStore: class {},
}));
vi.mock("../assistant/inboxReview", () => ({ clearInboxReviews }));

// The module reads the browser address when it loads, so the browser is in place before it is imported.
const { session, location, replaceState } = vi.hoisted(() => {
  const session = new Map<string, string>();
  const location = { origin: "http://app", pathname: "/", search: "", reload: vi.fn() };
  const replaceState = vi.fn();
  vi.stubGlobal("window", {
    location,
    removeEventListener: () => undefined,
    sessionStorage: {
      getItem: (key: string) => session.get(key) ?? null,
      setItem: (key: string, value: string) => session.set(key, value),
      removeItem: (key: string) => session.delete(key),
    },
    history: { replaceState, state: { idx: 0 } },
  });
  vi.stubGlobal("document", { title: "DX-OS" });
  return { session, location, replaceState };
});

import { ErrorResponse } from "oidc-client-ts";
import * as auth from "./auth";

// A token carries its claims in the middle part, in the URL-safe base64 form.
function token(claims: object) {
  const part = btoa(JSON.stringify(claims)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
  return `header.${part}.signature`;
}

function oidcUser(overrides: Record<string, unknown> = {}) {
  return {
    expired: false,
    access_token: token({ realm_access: { roles: ["ADMIN", "STAFF"] } }),
    profile: { sub: "u-1", preferred_username: "an", name: "Nguyễn An" },
    ...overrides,
  };
}

// A user whose session can be renewed for the given seconds more. The clock of the server is an hour ahead.
function lasting(seconds: number) {
  const now = Math.floor(Date.now() / 1000);
  const server = now + 3600;
  return oidcUser({ expires_at: now - 60, access_token: token({ exp: server - 60 }), refresh_token: token({ exp: server + seconds }) });
}

beforeEach(() => {
  Object.values(oidc).forEach((fn) => {
    fn.mockReset();
  });
  oidc.signinRedirect.mockResolvedValue(undefined);
  oidc.signoutRedirect.mockResolvedValue(undefined);
  oidc.removeUser.mockResolvedValue(undefined);
  clearInboxReviews.mockReset();
  replaceState.mockReset();
  session.clear();
  location.pathname = "/";
  location.search = "";
});

describe("the signed-in user", () => {
  it("is read from the profile and the realm roles of the access token", async () => {
    oidc.getUser.mockResolvedValue(oidcUser());
    expect(await auth.getCurrentUser()).toEqual({ id: "u-1", username: "an", fullName: "Nguyễn An", roles: ["ADMIN", "STAFF"] });
    expect(auth.getCachedUser()?.username).toBe("an");
  });

  it("falls back to the username for the name and to no roles", async () => {
    oidc.getUser.mockResolvedValue(oidcUser({ access_token: token({}), profile: { sub: "u-2", preferred_username: "binh" } }));
    expect(await auth.getCurrentUser()).toEqual({ id: "u-2", username: "binh", fullName: "binh", roles: [] });
  });

  it("is nobody when the session ended or has expired", async () => {
    oidc.getUser.mockResolvedValue(oidcUser({ expired: true }));
    expect(await auth.getCurrentUser()).toBeNull();
    expect(auth.getCachedUser()).toBeNull();
    oidc.getUser.mockResolvedValue(null);
    expect(await auth.getCurrentUser()).toBeNull();
  });
});

describe("the token", () => {
  it("is the access token while it is valid", async () => {
    const user = oidcUser();
    oidc.getUser.mockResolvedValue(user);
    expect(await auth.getToken()).toBe(user.access_token);
  });

  it("is renewed once it has expired, by one request for all that wait", async () => {
    oidc.getUser.mockResolvedValue(oidcUser({ expired: true }));
    oidc.signinSilent.mockResolvedValue(oidcUser({ access_token: "new" }));
    expect(await Promise.all([auth.getToken(), auth.getToken()])).toEqual(["new", "new"]);
    expect(oidc.signinSilent).toHaveBeenCalledTimes(1);
  });

  it.each([new TypeError("Failed to fetch"), new ErrorResponse({ error: "unknown_error" })])("does not take a server that fails for the end of the session: %s", async (fault) => {
    oidc.getUser.mockResolvedValue(oidcUser({ expired: true }));
    oidc.signinSilent.mockRejectedValue(fault);
    await expect(auth.getToken()).rejects.toThrow("Không kết nối được máy chủ.");
  });

  it("is renewed when the server refuses it, and the request is sent once more", async () => {
    oidc.getUser.mockResolvedValue(oidcUser({ access_token: "old" }));
    oidc.signinSilent.mockResolvedValue(oidcUser({ access_token: "new" }));
    const send = vi.fn(async () => new Response(null, { status: 401 }));
    expect((await auth.withToken(send)).status).toBe(401);
    expect(send.mock.calls).toEqual([["old"], ["new"]]);
  });
});

describe("a session that is over", () => {
  const settled = async (promise: Promise<unknown>) => {
    let done = false;
    void promise.then(() => (done = true));
    await new Promise((resolve) => setTimeout(resolve));
    return done;
  };

  // The person of the page is u-1 and one request waits.
  async function over() {
    oidc.getUser.mockResolvedValue(oidcUser());
    await auth.getCurrentUser();
    oidc.getUser.mockResolvedValue(oidcUser({ expired: true }));
    oidc.signinSilent.mockRejectedValue(new ErrorResponse({ error: "invalid_grant" }));
    const token = auth.getToken();
    expect(await settled(token)).toBe(false);
    return { token };
  }

  it("lets what waited go on once the same person has signed in, not before", async () => {
    const { token } = await over();
    oidc.signinPopup.mockRejectedValueOnce(new Error("Popup closed by user"));
    expect(await auth.signInAgain()).toBe(false);
    expect(await settled(token)).toBe(false);
    const user = oidcUser();
    oidc.signinPopup.mockResolvedValueOnce(user);
    expect(await auth.signInAgain()).toBe(true);
    expect(await token).toBe(user.access_token);
    expect(location.reload).not.toHaveBeenCalled();
  });

  it("starts the page anew for another person and drops what waited", async () => {
    const { token } = await over();
    oidc.signinPopup.mockResolvedValueOnce(oidcUser({ profile: { sub: "u-2", preferred_username: "binh" } }));
    await auth.signInAgain();
    expect(location.reload).toHaveBeenCalled();
    expect(await settled(token)).toBe(false);
    oidc.signinPopup.mockResolvedValueOnce(oidcUser());
    await auth.signInAgain();
  });
});

describe("signing in and out", () => {
  it("remembers the page that asked for the sign-in and gives it back once", async () => {
    location.pathname = "/console/models";
    location.search = "?tab=1";
    await auth.signIn();
    expect(oidc.signinRedirect).toHaveBeenCalled();
    expect(auth.takeReturnPath()).toBe("/console/models?tab=1");
    expect(auth.takeReturnPath()).toBeNull();
  });

  it("remembers nothing when the sign-in starts at the front page", async () => {
    await auth.signIn();
    expect(auth.takeReturnPath()).toBeNull();
  });

  it("forgets the user and the reviews kept for the inbox on sign-out", async () => {
    oidc.getUser.mockResolvedValue(oidcUser());
    await auth.getCurrentUser();
    await auth.signOut();
    expect(auth.getCachedUser()).toBeNull();
    expect(clearInboxReviews).toHaveBeenCalled();
    expect(oidc.signoutRedirect).toHaveBeenCalled();
    expect(oidc.removeUser).not.toHaveBeenCalled();
  });

  it("clears the session without leaving the page", async () => {
    oidc.getUser.mockResolvedValue(oidcUser());
    await auth.getCurrentUser();
    auth.clearSession();
    expect(auth.getCachedUser()).toBeNull();
    expect(oidc.removeUser).toHaveBeenCalled();
    expect(clearInboxReviews).toHaveBeenCalled();
  });

  // Listens as the application does and gives the handler of the library's event.
  function listen() {
    const callback = vi.fn();
    const off = auth.onSessionEnded(callback);
    return { callback, off, handler: oidc.addUserSignedOut.mock.calls[0][0] as () => Promise<void> };
  }
  const nobody = () => new ErrorResponse({ error: "login_required" });

  it("calls back when the person signs out elsewhere, and stops when asked", async () => {
    const { callback, off, handler } = listen();
    oidc.getUser.mockResolvedValue(lasting(900));
    oidc.querySessionStatus.mockRejectedValue(nobody());
    await handler();
    expect(callback).toHaveBeenCalledTimes(1);
    expect(oidc.removeUser).toHaveBeenCalled();
    off();
    expect(oidc.removeUserSignedOut).toHaveBeenCalledWith(handler);
  });

  it("keeps the page when the server does not say who is signed in, or says the same person", async () => {
    oidc.getUser.mockResolvedValue(oidcUser());
    await auth.getCurrentUser();
    const { callback, handler } = listen();
    oidc.querySessionStatus.mockRejectedValueOnce(new Error("timeout"));
    await handler();
    oidc.querySessionStatus.mockResolvedValueOnce({ sub: "u-1" });
    await handler();
    expect(callback).not.toHaveBeenCalled();
    expect(oidc.removeUser).not.toHaveBeenCalled();
  });

  it("keeps the page when the session reached its limit, unless another person has signed in", async () => {
    const { callback, handler } = listen();
    oidc.getUser.mockResolvedValue(lasting(-1));
    oidc.querySessionStatus.mockRejectedValueOnce(nobody());
    await handler();
    expect(callback).not.toHaveBeenCalled();
    // The question is still open here, and the page follows the sign-out all the same.
    oidc.querySessionStatus.mockResolvedValueOnce({ sub: "u-2" });
    await handler();
    expect(callback).toHaveBeenCalledTimes(1);
  });
});

describe("the return from the sign-in page", () => {
  it("knows a redirect by its code and state", () => {
    location.search = "?code=abc&state=xyz";
    expect(auth.isCallbackRedirect()).toBe(true);
    location.search = "?code=abc";
    expect(auth.isCallbackRedirect()).toBe(false);
    location.search = "";
    expect(auth.isCallbackRedirect()).toBe(false);
  });

  it("reports why the sign-in failed, preferring the description", () => {
    location.search = "?error=access_denied&error_description=Account%20locked";
    expect(auth.callbackError()).toBe("Account locked");
    location.search = "?error=access_denied";
    expect(auth.callbackError()).toBe("access_denied");
    location.search = "";
    expect(auth.callbackError()).toBeNull();
  });

  it("takes the code and state off the address", () => {
    location.pathname = "/inbox";
    auth.clearCallbackParams();
    expect(replaceState).toHaveBeenCalledWith({ idx: 0 }, "DX-OS", "/inbox");
  });

  it("finishes the sign-in, cleans the address and returns the user", async () => {
    oidc.signinRedirectCallback.mockResolvedValue(oidcUser());
    const user = await auth.handleCallback();
    expect(user?.username).toBe("an");
    expect(replaceState).toHaveBeenCalled();
  });
});
