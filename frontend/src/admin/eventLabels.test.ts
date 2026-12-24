// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { expect, it, vi } from "vitest";

// The screens read the browser address through the sign-in module when they load.
vi.mock("../shell/auth", () => ({ getToken: async () => null, clearSession: () => undefined }));

import syntax from "../../../backend/dx-model/src/main/java/HaUI/ImplSolution/dxos/model/ProcessSyntax.java?raw";
import { EVENT_LABELS } from "./caseParts";

it("has a label for every line the platform writes to the history of a record", () => {
  const names = /HISTORY_NAMES\s*=\s*Set\.of\(([^)]*)\)/.exec(syntax)?.[1].match(/\w+/g) ?? [];
  expect(names).toContain("created");
  expect(names.filter((name) => !EVENT_LABELS[name])).toEqual([]);
});
