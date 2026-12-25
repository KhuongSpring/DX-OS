// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { useEffect, useState } from "react";
import { serverNow } from "../shell/api";

// The longest wait a browser timer takes; a later moment is waited for in several turns.
const MAX_WAIT_MS = 2 ** 31 - 1;

// The time on the server, read again when the next of the moments comes, so an open page follows it without a reload.
export function useServerClock(moments: number[]): number {
  const [now, setNow] = useState(serverNow);
  const next = Math.min(...moments.filter((moment) => moment > now));
  // biome-ignore lint/correctness/useExhaustiveDependencies: a turn that ends before the moment starts the next one
  useEffect(() => {
    if (!Number.isFinite(next)) return;
    const timer = setTimeout(() => setNow(serverNow()), Math.min(Math.max(next - serverNow(), 0), MAX_WAIT_MS));
    return () => clearTimeout(timer);
  }, [next, now]);
  return now;
}
