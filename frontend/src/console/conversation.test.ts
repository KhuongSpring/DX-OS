// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { describe, expect, it, vi } from "vitest";

const sendChat = vi.hoisted(() => vi.fn());
vi.mock("./chatApi", () => ({ sendChat, ChatError: class extends Error {} }));
vi.mock("./api", () => ({ DRAFTS_CHANGED: "drafts" }));

vi.stubGlobal("window", new EventTarget());

import { conversation, conversationHeld, restartConversation, sendMessage } from "./conversation";

describe("a conversation that authors a model", () => {
  it("is work to lose until its result is in a draft", async () => {
    const say = async (input: string, answer: object) => {
      sendChat.mockResolvedValueOnce(answer);
      conversation.set({ input });
      sendMessage();
      await vi.waitFor(() => expect(conversation.get().running).toBe(false));
    };
    await say("leave requests", { reply: "Which roles?", draft: null });
    expect(conversationHeld()).toBe(true);
    await say("staff and managers", { reply: "Saved", draft: { id: 7, revision: 1, model: "leave" } });
    expect(conversationHeld()).toBe(false);
    conversation.set({ input: "one more thing" });
    expect(conversationHeld()).toBe(true);
    conversation.set({ input: "" });
    restartConversation();
  });

  it("drops the answer of a turn that a new conversation has ended", async () => {
    const answers: ((value: { reply: string; draft: null }) => void)[] = [];
    sendChat.mockImplementation(() => new Promise((resolve) => answers.push(resolve)));
    const say = (input: string) => {
      conversation.set({ input });
      sendMessage();
    };

    say("first");
    restartConversation();
    expect(conversationHeld()).toBe(false);
    say("second");
    answers[0]({ reply: "late", draft: null });
    await new Promise((resolve) => setTimeout(resolve));
    expect(conversation.get()).toMatchObject({ running: true, messages: [{ role: "user", content: "second" }] });

    answers[1]({ reply: "answer", draft: null });
    await vi.waitFor(() => expect(conversation.get().running).toBe(false));
    expect(conversation.get().messages.map((message) => message.content)).toEqual(["second", "answer"]);
  });
});
