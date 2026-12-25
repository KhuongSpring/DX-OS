// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
// Tells the screens that a record changed somewhere, so they read their data again. The backend keeps
// one event stream open per browser tab in sight and sends a bare "changed" notice with no record content;
// the stream is read with fetch because the token goes in a header, which EventSource cannot set.
import { API_V1 } from "./api";
import { getToken } from "./auth";

const RETRY_MS = 3000;
const RETRY_MAX_MS = 30000;
// Notices that arrive within this time reach the screens as one.
const COALESCE_MS = 1000;
// The server closes the oldest stream of a person who opens more than it serves. A stream that ends sooner than
// this was likely closed for another screen, so the wait before the next one keeps growing: screens that take
// turns read again a few times a minute, not every few seconds.
const TURN_MS = 60000;

const listeners = new Set<() => void>();
let stop: AbortController | null = null;
let timer: ReturnType<typeof setTimeout> | null = null;

function notify() {
  if (timer) return;
  timer = setTimeout(() => {
    timer = null;
    listeners.forEach((listener) => {
      listener();
    });
  }, COALESCE_MS);
}

function sleep(ms: number, signal: AbortSignal) {
  return new Promise<void>((resolve) => {
    const id = setTimeout(resolve, ms);
    signal.addEventListener("abort", () => {
      clearTimeout(id);
      resolve();
    });
  });
}

async function read(body: ReadableStream<Uint8Array>) {
  const reader = body.getReader();
  const decoder = new TextDecoder();
  let buffer = "";
  for (;;) {
    const { done, value } = await reader.read();
    if (done) return;
    buffer += decoder.decode(value, { stream: true });
    let end = buffer.indexOf("\n\n");
    while (end >= 0) {
      const frame = buffer.slice(0, end);
      buffer = buffer.slice(end + 2);
      // The space after the colon is optional in an event stream.
      if (frame.split("\n").some((line) => /^event: ?changed\r?$/.test(line))) notify();
      end = buffer.indexOf("\n\n");
    }
  }
}

// Keeps a stream open until aborted; the server ends it now and then and the next one carries a fresh token.
async function run(signal: AbortSignal, back: boolean) {
  let delay = RETRY_MS;
  // Nobody is told about what changed while no stream was open, so the screens read again once there is one.
  let missed = back;
  while (!signal.aborted) {
    try {
      const token = await getToken();
      if (token) {
        const response = await fetch(`${API_V1}/inbox/stream`, {
          headers: { Authorization: `Bearer ${token}`, Accept: "text/event-stream" },
          signal,
        });
        if (response.ok && response.body) {
          const grown = delay;
          delay = RETRY_MS;
          if (missed) notify();
          const opened = Date.now();
          await read(response.body);
          if (Date.now() - opened < TURN_MS) delay = grown;
        }
      }
    } catch {
      // A dropped connection is retried below.
    }
    missed = true;
    await sleep(delay, signal);
    delay = Math.min(delay * 2, RETRY_MAX_MS);
  }
}

// A tab out of sight holds no stream: a browser has few connections for a site and the server few streams for
// a person. A tab in sight gets a new one, as the old one can be dead for minutes before anything says so.
function open(back: boolean) {
  stop?.abort();
  if (document.hidden) {
    // The screens read again when the tab is back in sight, so a notice on its way to them is dropped.
    if (timer) clearTimeout(timer);
    timer = null;
    return;
  }
  stop = new AbortController();
  void run(stop.signal, back);
}

const reopen = () => open(true);

// Calls the listener, at most about once a second, whenever a record changes. The stream is open while
// at least one listener exists. Returns the function that removes the listener.
export function onLiveChange(listener: () => void): () => void {
  listeners.add(listener);
  if (listeners.size === 1) {
    window.addEventListener("online", reopen);
    document.addEventListener("visibilitychange", reopen);
    open(false);
  }
  return () => {
    listeners.delete(listener);
    if (listeners.size === 0) {
      window.removeEventListener("online", reopen);
      document.removeEventListener("visibilitychange", reopen);
      stop?.abort();
      stop = null;
    }
  };
}
