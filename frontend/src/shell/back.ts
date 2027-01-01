// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { useCallback, useEffect, useRef, useState } from "react";
import { useLocation, useNavigate, useSearchParams } from "react-router-dom";

// The page shown at each step of the browser history of this app, as far as it was seen since the load.
const seen: string[] = [];
const index = () => (window.history.state as { idx?: number } | null)?.idx;
const step = (): number => (Number.isFinite(index()) ? (index() as number) : 0);

// Mounted once inside the router.
export function Trail() {
  const { pathname, search } = useLocation();
  useEffect(() => {
    // An entry without a number would leave every page opened after it without one, even across reloads.
    if (!Number.isFinite(index())) window.history.replaceState({ ...window.history.state, idx: 0 }, "");
    seen[step()] = pathname + search;
  }, [pathname, search]);
  return null;
}

// Goes to the page the person came from; fallback is for a page opened directly.
export function useBack(fallback: string) {
  const navigate = useNavigate();
  return useCallback(() => (step() > 0 ? navigate(-1) : navigate(fallback)), [navigate, fallback]);
}

// Whether the screen still shows, for the code after a request: a person who has left is not taken elsewhere.
export function useShown() {
  const shown = useRef(false);
  useEffect(() => {
    shown.current = true;
    return () => {
      shown.current = false;
    };
  }, []);
  return shown;
}

// Leaves a page whose work is done for target, without keeping that page in the history. A page the person
// has already left leads nowhere.
export function useLeave() {
  const navigate = useNavigate();
  const shown = useShown();
  return useCallback(
    (target: string) => {
      if (!shown.current) return;
      const last = step() > 0 ? seen[step() - 1] : undefined;
      // A target without a query also matches that page with the search and filters it was left with.
      const same = last !== undefined && (target.includes("?") ? last === target : last.split("?")[0] === target);
      if (same) navigate(-1);
      else navigate(target, { replace: true });
    },
    [navigate, shown],
  );
}

// The choices of a list kept in its address, so the way back finds the list as it was left. A change
// of null or "" drops the key.
export function useAddress() {
  const [params, setParams] = useSearchParams();
  const change = useCallback(
    (changes: Record<string, string | null>) => {
      const next = new URLSearchParams(window.location.search);
      for (const [key, value] of Object.entries(changes)) {
        if (value) next.set(key, value);
        else next.delete(key);
      }
      setParams(next, { replace: true });
    },
    [setParams],
  );
  return [params, change] as const;
}

// A search box kept in the address once the typing pauses: what is typed, its setter and what the address holds.
export function useAddressSearch(key: string, alsoDrop?: string) {
  const [params, change] = useAddress();
  const held = params.get(key) ?? "";
  const [typed, setTyped] = useState(held);
  useEffect(() => {
    setTyped((current) => (current.trim() === held ? current : held));
  }, [held]);
  // biome-ignore lint/correctness/useExhaustiveDependencies: only typing starts the wait
  useEffect(() => {
    if (typed.trim() === held) return;
    const wait = setTimeout(() => change({ [key]: typed.trim(), ...(alsoDrop ? { [alsoDrop]: null } : {}) }), 300);
    return () => clearTimeout(wait);
  }, [typed]);
  return [typed, setTyped, held] as const;
}
