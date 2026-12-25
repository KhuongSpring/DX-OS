// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
// A year still being typed, such as 0202, is not a day yet.
export const isDay = (text: string) => /^[1-9]\d{3}-\d{2}-\d{2}$/.test(text);

const DAY_MS = 24 * 60 * 60 * 1000;

// The server counts its days and months in Vietnam, whatever the time zone of the browser.
const SERVER_OFFSET_MS = 7 * 60 * 60 * 1000;

// The day a moment falls on for the server, as YYYY-MM-DD.
export const serverDay = (moment: number) => new Date(moment + SERVER_OFFSET_MS).toISOString().slice(0, 10);

// The filter for a range of whole days: a date column takes the days as they are, a moment the hours they span on
// the server.
export function dayRange(field: string, moment: boolean, from: string, to: string): Record<string, string> {
  const midnight = (day: string, later = 0) => new Date(Date.parse(`${day}T00:00:00+07:00`) + later * DAY_MS).toISOString();
  return {
    ...(isDay(from) && { [`filter.${field}.gte`]: moment ? midnight(from) : from }),
    ...(isDay(to) && (moment ? { [`filter.${field}.lt`]: midnight(to, 1) } : { [`filter.${field}.lte`]: to })),
  };
}
