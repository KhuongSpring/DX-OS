# Use your own agent

An agent is an AI assistant that runs on your machine, such as Claude Code or Codex.
Connect it to DX-OS and you can ask in words instead of opening records one by one: what is waiting, what a request is missing, why it was returned.

> [!IMPORTANT]
> The agent reads records and may prepare work for you, but it cannot write to a record.
> You still approve, reject, edit and submit on the web yourself.

## Before you connect {#trước-khi-nối}

- An administrator has to open that type of record to agents.
  The **My agent** page says on which types your agent can read and prepare.
- What the agent reads is sent to the AI service the agent uses.
  Connect only an agent your organization allows.
- The agent must already be installed on your machine.
  If DX-OS runs on another machine, its address must start with `https`.

## Connect the agent {#nối-agent}

1. Open **My agent** in the menu.
2. Copy the command for the agent you use and paste it into a terminal on your machine.
3. The browser opens the sign-in page: sign in with your DX-OS account.
4. DX-OS asks whether `DX-OS agent` may read the records you can see and prepare work for you: agree.

> [!WARNING]
> Agree only when you have just run the command yourself.

## Ask the agent {#hỏi-agent}

- "What is waiting for me, and what is overdue?"
- "What does request 12 still need before it can be approved?"
- "Why was this request returned?"
- "Is the amount of this request higher than others of its kind?"

The agent can give the link to a record; open it, check, then decide yourself.

- Within the types that are open, the agent sees exactly the records you can see.
- Of an attachment, the agent sees the name, size, file type, who uploaded it and when; never what is in the file.
- The agent can misread or miss something, so check the record itself when it matters.
- The system notes under your name what the agent reads and prepares: when, and which record or list; never the content.

## Have the agent prepare work {#nhờ-agent-soạn-sẵn}

On a record type marked **reads and prepares**, the agent can prepare three things: a new record, a change of a record, or a step such as approving or rejecting with its note.

- "Prepare a return request for me: scratched table, amount 300 thousand."
- "Request 12 has no photo, prepare a note asking for it."

1. Open the link the agent gives you, or **Prepared by your agent** at the top of the Inbox.
2. Read **Based on** and **Your agent is not sure about**, then check them against the record.
3. Correct what is wrong and add files if needed.
4. Press **Save**, or **Review and submit** for a step; press **Discard** if you do not want it.

- Only you see what your agent prepared; it reaches the record only when you submit it.
- The history names you as the person who acted, with the mark **Prepared by an agent**, and says so when you edited it first.
- **Out of date** means the record or the process changed after the agent prepared it: check it carefully, or discard it and ask again.
- Work nobody submits is deleted by itself, after 30 days by default.

> [!WARNING]
> The grounds are written by the agent and can be wrong.
> You answer for what you submit.

## Disconnect the agent {#ngắt-agent}

**Your agent sessions** on the same page lists the open connections.

- **Revoke** ends one connection.
- **Disconnect every agent** ends them all; DX-OS asks for your agreement again next time.

An agent that was cut off reads and prepares nothing more from its next question on; what it already prepared still waits in your Inbox.
If you lose the machine or suspect someone else is using your agent, disconnect it here at once.

## When it does not connect {#khi-không-nối-được}

| What you see | What to do |
|---|---|
| My agent says no record type is open | Ask an administrator to open the type you need |
| The consent page comes back after you agree | Agree once more; this happens when you open DX-OS in another tab while connecting |
| The agent reports `invalid_scope` | Sign in again; with Claude Code the command is `claude mcp login dxos` |
| The agent reports a certificate error | Ask whoever runs the system how to give the agent the internal certificate |
| The agent reports too many calls | Wait a minute and ask again; the web keeps working for you |
| The agent says it cannot prepare something | That type is open for reading only, or you are not allowed to do it; if the agent was connected earlier, sign in again |
| The agent says it cannot read a type of record | That type is not open to agents, or your role cannot see it |
