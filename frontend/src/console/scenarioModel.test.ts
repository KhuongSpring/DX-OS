// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { describe, expect, it } from "vitest";
import { appendFlow, fromArazzo, generateFlows, recordedFlow, rewrite, toArazzo, type Call } from "./scenarioModel";
import type { TrialContext } from "./trialModel";

const field = (name: string, type: string, more: object = {}) => ({ name, label: name, type, required: true, defaultValue: null, ...more });
const context = {
  entities: [
    { name: "room", label: "Phòng", fields: [field("title", "text", { unique: true })], access: { AGENT: "all" } },
    { name: "ask", label: "Đề nghị", fields: [field("room", "reference", { to: "room" })], access: { REQUESTER: "own", AGENT: "all" } },
  ],
  processes: [
    {
      entity: "ask",
      initial: "submitted",
      handlers: ["AGENT"],
      states: [
        { name: "approved", terminal: true },
        { name: "rejected", terminal: true },
      ],
      actions: [
        { name: "approve", from: ["submitted"], to: "approved", by: "HANDLER", roles: [] },
        { name: "reject", from: ["submitted"], to: "rejected", by: "HANDLER", roles: [], needsNote: true },
        { name: "return", from: ["submitted"], to: "returned", by: "HANDLER", roles: [], needsNote: true },
        { name: "resubmit", from: ["returned"], to: "submitted", by: "OWNER", roles: [] },
      ],
    },
  ],
} as unknown as TrialContext;

describe("scenarios made from the process", () => {
  const { flows } = generateFlows(context, []);

  it("takes the way to the end, every other action, and a role that may not act, making what is pointed at first", () => {
    expect(flows.map((flow) => flow.steps.map((step) => `${step.role} ${step.operationId} ${step.code}`))).toEqual([
      ["AGENT createRoom 201", "REQUESTER createAsk 201", "AGENT actionAskApprove 200"],
      ["AGENT createRoom 201", "REQUESTER createAsk 201", "AGENT actionAskReturn 200", "REQUESTER actionAskResubmit 200"],
      ["AGENT createRoom 201", "REQUESTER createAsk 201", "AGENT actionAskReject 200"],
      ["AGENT createRoom 201", "REQUESTER createAsk 201", "REQUESTER actionAskApprove 403"],
    ]);
    expect(flows[0]?.steps[1]?.values).toEqual({ room: "$steps.s1.outputs.id" });
    expect(flows[0]?.steps[2]?.on).toBe("s2");
    // All flows run on the same records, so a unique value is never written twice.
    expect(new Set(flows.map((flow) => flow.steps[0]?.values.title)).size).toBe(flows.length);
  });

  it("changes only the edited part of a written file", () => {
    const text = `# kept\n${toArazzo(flows, context).replace("workflowId: ask-main", "workflowId: ask-main\n    summary: the usual way")}`;
    const next = fromArazzo(text) ?? [];
    (next[0]?.steps[2] as { code: number; state: string | null }).state = null;
    const written = rewrite(text, next, context);
    expect(written).toContain("# kept");
    expect(written).toContain("summary: the usual way");
    expect(fromArazzo(written)).toEqual(next);
  });

  it("reads back what it wrote, and leaves a file with more in it to the text editor", () => {
    const text = toArazzo(flows, context);
    expect(fromArazzo(text)).toEqual(flows);
    expect(fromArazzo(text.replace("$statusCode == 201", "$statusCode != 500"))).toBeNull();
  });
});

describe("scenarios of a booking", () => {
  it("book a time gone by, as marking a no-show is refused before the start", () => {
    const booking = structuredClone(context);
    booking.entities[1]?.fields.push(field("starts", "datetime") as never, field("ends", "datetime") as never);
    const made = generateFlows(booking, []).flows[0]?.steps.find((step) => step.operationId === "createAsk");
    expect(made?.values).toMatchObject({ starts: "2026-01-15T09:00:00+07:00", ends: "2026-01-15T10:00:00+07:00" });
  });

  it("write the times that have a default too, so they go with the others, and keep a day inside its bounds", () => {
    const booking = structuredClone(context);
    booking.entities[1]?.fields.push(
      field("starts", "datetime", { defaultValue: "now" }) as never,
      field("ends", "datetime") as never,
      field("asked", "date", { required: false, defaultValue: "today" }) as never,
      field("due", "date", { min: "2026-06-01" }) as never,
    );
    const made = generateFlows(booking, []).flows[0]?.steps.find((step) => step.operationId === "createAsk");
    expect(made?.values).toMatchObject({ starts: "2026-01-15T09:00:00+07:00", ends: "2026-01-15T10:00:00+07:00", asked: "2026-01-15", due: "2026-06-01" });
  });
});

describe("a scenario recorded from a trial", () => {
  const call = (more: Partial<Call>): Call => ({ role: "AGENT", operationId: "createRoom", values: {}, recordId: null, status: 201, createdId: null, state: null, ...more });

  it("turns record numbers into the steps that made them and keeps a refusal as expected", () => {
    const flow = recordedFlow(
      [
        call({ createdId: 4 }),
        call({ role: "REQUESTER", operationId: "createAsk", values: { room: 4 }, createdId: 7, state: "submitted" }),
        call({ role: "REQUESTER", operationId: "actionAskApprove", recordId: 7, status: 403 }),
        call({ operationId: "createAsk", status: 400 }),
      ],
      context,
    );
    expect(flow.steps.map((step) => [step.operationId, step.on, step.code])).toEqual([
      ["createRoom", null, 201],
      ["createAsk", null, 201],
      ["actionAskApprove", "s2", 403],
    ]);
    expect(flow.steps[1]?.values).toEqual({ room: "$steps.s1.outputs.id" });
    const twice = appendFlow(appendFlow("", flow, context), flow, context);
    expect(fromArazzo(twice)?.map((item) => item.id)).toEqual(["recorded", "recorded-2"]);
  });
});

describe("a field only some roles fill", () => {
  const claim = {
    entities: [
      {
        name: "claim",
        label: "Đề nghị chi",
        fields: [field("title", "text"), field("paid_on", "date", { required: false, filledBy: ["CASHIER"] })],
        access: { CLERK: "own", CASHIER: "all" },
      },
    ],
    processes: [
      {
        entity: "claim",
        initial: "submitted",
        handlers: ["CASHIER"],
        states: [{ name: "paid", terminal: true }],
        actions: [{ name: "pay", from: ["submitted"], to: "paid", by: "HANDLER", roles: [], require: ["paid_on"] }],
      },
    ],
  } as unknown as TrialContext;

  it("is written by a role that fills it after the record is made, and the file keeps that step", () => {
    const { flows } = generateFlows(claim, []);
    const main = flows[0]?.steps ?? [];
    expect(main.map((step) => `${step.role} ${step.operationId} ${step.code}`)).toEqual(["CLERK createClaim 201", "CASHIER updateClaim 200", "CASHIER actionClaimPay 200"]);
    expect(main[0]?.values).not.toHaveProperty("paid_on");
    expect(main[1]?.values).toHaveProperty("paid_on");
    expect(fromArazzo(toArazzo(flows, claim))).toEqual(flows);
  });
});
