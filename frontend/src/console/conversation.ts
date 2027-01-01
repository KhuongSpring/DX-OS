// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
// The conversation that authors a model. It is kept while the person visits other pages, and a turn that is
// running goes on and leaves its answer here.
import { t } from "../shell/t";
import { DRAFTS_CHANGED } from "./api";
import { ChatError, sendChat, type ChatDraft, type ChatMessage } from "./chatApi";
import { heldState } from "../shell/heldState";

const REPLY_LENGTH = 20000;

interface Conversation {
  messages: ChatMessage[];
  // The last answer saved its result as a draft.
  saved: boolean;
  // The draft the conversation has saved.
  draft: ChatDraft | null;
  // What is typed and not sent.
  input: string;
  step: string | null;
  error: string | null;
  running: boolean;
}

const EMPTY: Conversation = { messages: [], saved: false, draft: null, input: "", step: null, error: null, running: false };

export const conversation = heldState<Conversation>(EMPTY);

// Whether there is something to come back to.
export const conversationOpen = () => conversation.get().messages.length > 0 || conversation.get().input.trim() !== "";

// Whether closing the page would lose something: words, or a conversation whose result is not in a draft.
export const conversationHeld = () => {
  const { messages, saved, input } = conversation.get();
  return input.trim() !== "" || (messages.length > 0 && !saved);
};

let turn: AbortController | null = null;

export async function runTurn() {
  const history = conversation.get().messages;
  const controller = new AbortController();
  turn = controller;
  conversation.set({ running: true, step: null, error: null });
  const keep = (draft: ChatDraft | null) => {
    if (!draft) return;
    conversation.set({ draft });
    window.dispatchEvent(new Event(DRAFTS_CHANGED));
  };
  try {
    const result = await sendChat(history, conversation.get().draft?.id, (step) => !controller.signal.aborted && conversation.set({ step }), controller.signal);
    if (controller.signal.aborted) return;
    const reply = result.reply || t("Đã lưu bản nháp #{id}", { id: result.draft?.id ?? "" });
    conversation.set({ messages: [...history, { role: "assistant", content: reply.slice(0, REPLY_LENGTH) }], saved: result.draft !== null });
    keep(result.draft);
  } catch (e) {
    if (controller.signal.aborted) return;
    if (e instanceof ChatError) keep(e.draft);
    conversation.set({ error: e instanceof ChatError ? e.message : t("Không soạn được, hãy thử lại sau.") });
  } finally {
    if (turn === controller) conversation.set({ running: false });
  }
}

export function sendMessage() {
  const { input, running, messages } = conversation.get();
  const text = input.trim();
  if (!text || running) return;
  // A message after a failed turn joins the one that got no answer, so the conversation keeps taking turns.
  const last = messages[messages.length - 1];
  conversation.set({
    input: "",
    saved: false,
    messages: last?.role === "user" ? [...messages.slice(0, -1), { role: "user", content: `${last.content}\n${text}` }] : [...messages, { role: "user", content: text }],
  });
  void runTurn();
}

export function stopTurn() {
  turn?.abort();
  conversation.set({ running: false });
}

export function restartConversation() {
  stopTurn();
  conversation.set({ messages: [], saved: false, draft: null, error: null });
}
