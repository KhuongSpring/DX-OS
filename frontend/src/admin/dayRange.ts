// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
// A year still being typed, such as 0202, is not a day yet.
export const isDay = (text: string) => /^[1-9]\d{3}-\d{2}-\d{2}$/.test(text);

// The filter for a range of whole days: a date column takes the days as they are, a moment the hours they span here.
export function dayRange(field: string, moment: boolean, from: string, to: string): Record<string, string> {
  const midnight = (day: string, later = 0) => {
    const [year, month, date] = day.split("-").map(Number);
    return new Date(year, month - 1, date + later).toISOString();
  };
  return {
    ...(isDay(from) && { [`filter.${field}.gte`]: moment ? midnight(from) : from }),
    ...(isDay(to) && (moment ? { [`filter.${field}.lt`]: midnight(to, 1) } : { [`filter.${field}.lte`]: to })),
  };
}
