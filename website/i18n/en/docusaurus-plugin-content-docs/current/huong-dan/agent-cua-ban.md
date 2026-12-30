# Use your own agent

An agent is an AI assistant that runs on your machine, such as Claude Code or Codex.
Connect it to DX-OS and you can ask in words instead of opening records one by one: what is waiting, what a request is missing, why it was returned.

> [!IMPORTANT]
> The agent only reads records; it cannot write them.
> You still approve, reject, edit and submit on the web yourself.

## Before you connect {#trước-khi-nối}

- An administrator has to open that type of record to agents.
  The **My agent** page says which types your agent can read.
- What the agent reads is sent to the AI service the agent uses.
  Connect only an agent your organization allows.
- The agent must already be installed on your machine.
  If DX-OS runs on another machine, its address must start with `https`.

## Connect the agent {#nối-agent}

1. Open **My agent** in the menu.
2. Copy the command for the agent you use and paste it into a terminal on your machine.
3. The browser opens the sign-in page: sign in with your DX-OS account.
4. DX-OS asks whether `DX-OS agent` may read the records you can see: agree.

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
- The system notes under your name what the agent reads: when, and which record or list; never the content.

## Disconnect the agent {#ngắt-agent}

**Your agent sessions** on the same page lists the open connections.

- **Revoke** ends one connection.
- **Disconnect every agent** ends them all; DX-OS asks for your agreement again next time.

An agent that was cut off reads nothing more from its next question on.
If you lose the machine or suspect someone else is using your agent, disconnect it here at once.

## When it does not connect {#khi-không-nối-được}

| What you see | What to do |
|---|---|
| My agent says no record type is open | Ask an administrator to open the type you need |
| The consent page comes back after you agree | Agree once more; this happens when you open DX-OS in another tab while connecting |
| The agent reports `invalid_scope` | Sign in again; with Claude Code the command is `claude mcp login dxos` |
| The agent reports a certificate error | Ask whoever runs the system how to give the agent the internal certificate |
| The agent reports too many calls | Wait a minute and ask again; the web keeps working for you |
| The agent says it cannot read a type of record | That type is not open to agents, or your role cannot see it |
