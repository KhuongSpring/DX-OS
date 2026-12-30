// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { ApiError } from '../errors.js';

const HOUR_MS = 3600000;

// One turn at a time for a person, and a number of turns in any hour. The returned function ends the turn.
export function turnLimit(perHour: number, now: () => number = Date.now) {
  const people = new Map<string, { times: number[]; busy: boolean }>();
  return (subject: string): (() => void) => {
    const person = people.get(subject) ?? { times: [], busy: false };
    person.times = person.times.filter(time => now() - time < HOUR_MS);
    if (person.busy) throw new ApiError(429, 'ERR_CHAT_BUSY', 'A turn of this person is still running');
    if (person.times.length >= perHour)
      throw new ApiError(429, 'ERR_CHAT_LIMIT', 'The turns of this hour are used up');
    person.times.push(now());
    person.busy = true;
    people.set(subject, person);
    return () => { person.busy = false; };
  };
}

const MINUTE_MS = 60000;

// Calls of a person in any minute. Answers 0 when the call goes on, otherwise the seconds until one is free again.
export function callLimit(perMinute: number, now: () => number = Date.now) {
  const people = new Map<string, number[]>();
  return (subject: string): number => {
    const since = now() - MINUTE_MS;
    if (people.size > 10000) for (const [key, times] of people) if (times.at(-1)! <= since) people.delete(key);
    const times = (people.get(subject) ?? []).filter(time => time > since);
    people.set(subject, times);
    if (times.length >= perMinute) return Math.max(1, Math.ceil((times[0]! - since) / 1000));
    times.push(now());
    return 0;
  };
}
