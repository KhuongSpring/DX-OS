# API

This page lists the main paths under `/api/v1` and `/assistant-api/v1`, grouped by what they do.

- The full specification is in the OpenAPI (`/v3/api-docs`) of the running backend.
- See the parameters and send requests on the [Try the API](https://khuongspring.github.io/DX-OS/en/developers/api) page, or load the specification into your own tool (Postman, Insomnia or a code generator).
- Every response is wrapped in `ApiResponse`, and errors carry a stable `errorCode` ([Error codes and rate limits](./ERRORS_EN.md)).

> [!NOTE]
> The script `e2e/api/check_docs.py` checks that the Core paths on this page are in the OpenAPI.

## Try calls from the documentation site

The [Try the API](https://khuongspring.github.io/DX-OS/en/developers/api) page reads the specification of the core and sends requests from your browser straight to the installation you enter.

1. Add `https://khuongspring.github.io` to `CORS_ALLOWED_ORIGINS` in `deploy/.env`, keep the origins already there, then run `dxos start`.
2. Open the page and enter the address of your installation (`http://localhost:9080` by default).
3. Get a token as in [Authentication](./AUTH_EN.md), paste it under Authentication and send a request.

> [!WARNING]
> The requests are real: creating, changing and deleting take effect.
> Use a trial installation, and remove the origin from `CORS_ALLOWED_ORIGINS` when you no longer need it.

## The token of the model authoring service

A token issued to the client of the model authoring service (`dxos-authoring`) may call only the paths below; every other path of the core and every path of the assistant that takes a token answers 403.

- `GET /api/v1/models`, `/models/schema`, `/families`, `/templates`, `/{model}/versions`, `/{model}/versions/{version}`.
- `POST /api/v1/models/plan`, `/merge`, `/diagram`.
- The draft APIs `/api/v1/model-drafts`, except applying and discarding, running the scenario of a draft included; still according to the roles of the user.

## The token of an agent that reads records

When the agent of a person reads records, the token that reaches the core belongs to the client `dxos-agent-records` and may call only the paths below; every other path answers 403.

Reading, with `GET` only:

- `/api/v1/inbox`, `/inbox/mine`, `/people`.
- `/api/v1/meta/models`, `/meta/models/{model}/entities/{entity}`.
- `/api/v1/data/{model}/{entity}`, with `/stats`, `/report`, `/{id}`, `/{id}/actions`, `/{id}/approvals`, `/{id}/events`, `/{id}/files`.

Preparing: the five paths of [preparations](#preparations-of-an-agent), which write to no record.

These paths answer by the roles and units of that person, and only for the entities the model opens with [`ai.agents`](../02_build/MODEL_EN.md#letting-agents-read-records).
The token never carries the `ADMIN` role, even when the person is an administrator.

## Models

| Path | What it does | Who |
|---|---|---|
| `POST /api/v1/models/plan`, `/apply` | Preview and apply a model file | ADMIN |
| `POST /api/v1/models/merge` | Merge a file that has `extends` with a template of the library and return the complete file for preview, without saving; `plan`, `apply`, `diagram`, drafts, trial runs and scenarios merge the same way, while `upgrade` refuses a file with `extends` | ADMIN |
| `POST /api/v1/models/upgrade` | Run the migrations in sequence up to the current format and return the content for preview, without saving the file | ADMIN |
| `POST /api/v1/models/{model}/rollback/plan`, `/rollback` | Preview and go back to the previous version | ADMIN |
| `PUT /api/v1/models/{model}/scenario` | Keep the test scenario of the running version, the body being the Arazzo file; an empty body removes it; no new version. A version and the template library answer with `scenario` | ADMIN |
| `POST /api/v1/models/{model}/resume`, `/abandon` | Finish or abandon an apply that stopped halfway | ADMIN |
| `POST /api/v1/models/{model}/retire`, `/reopen` | Retire a model (readable, not writable, no new versions) or reopen it; repeating answers `unchanged` | ADMIN |
| `POST /api/v1/models/{model}/remove/plan`, `/remove?confirm={model}` | Preview and remove a model for good; `confirm` must be the model name, for a running model with open records `/remove/plan` still answers with the plan and its `rejections` while `/remove` answers `409`; a retired one is removed | ADMIN |
| `GET /api/v1/models`, `/models/{model}/runs` | The models that were applied and the history of each step | ADMIN |
| `GET /api/v1/models/schema`, `/families`, `/templates`, `/{model}/versions` | The specification of the model file, the workflow families with their statuses and actions, the template library and the applied versions, for the control panel | ADMIN |
| `POST /api/v1/models/diagram` | The workflow diagram of a model file; for a file with `extends` a problem found after the merge has the line of the merged file, which its message says, while a problem that stops the merge has the line of the file sent; `?merged=true` returns the merged file in `merged`, a key left out when there was no merge | ADMIN |
| `GET /api/v1/models/{model}/data-lineage` | The lineage of each field | ADMIN |
| `GET /api/v1/models/{model}/data-catalog` | The data catalog of a running model | ADMIN |

**The plan (`plan`)**

- `violations` are the rows that break a rule of the model and make the plan refused; `closedRows`, in the same form, are closed records that do not meet one, keep their values and stop nothing.
- A refused plan has no `statements`.
- It has `impacts`: for each new action that requires an added field with `require`, the number of records in the source status that still lack that field.
- `CHANGE_ACTIONS` names the action that changed.
- `affected` names what the change reaches, by the [rule table](../../dynamic-core/mang-tri-thuc/BANG_LUAT_LAN.md) (Vietnamese); `level` is `REVIEW` (it still runs but a decision or a right is different), `NOTICE` (good to know) or `UNRATED` (a kind of change without a rule yet).
  `target` is the kind of place (`field`, `action`, `role`, `unit`, `screen`, `document`, `assistant`, `deadline`, `booking`, `completion`, `process`, `submitter`, `lines`, `unique`, `owner`, `change`), with `entity` and `name`; `change`, `source` and `via` say why.
- `unseen` names what the core cannot see: `webhook`, a `check` service, an outside application `app`, a shared unit `unit` and work done outside DX-OS `outside`.
  `apps` means the list of outside applications could not be read; `affected` is still complete.
  `failed` means the effects could not be worked out; the plan can still be used.
- `affected` and `unseen` are advice: they change no level, question or condition to apply, and for a new model and for a plan whose `action` is `unchanged`, `affected` is empty while `unseen` is still given.
  Records that must be corrected are not repeated here: they are in `violations` and `impacts`.

**The list of models (`GET /api/v1/models`)**

- `?summary=true` adds a `summary` to each model, what the version in `version` declares: `entities` (the `name`, `label` and workflow `family` of each record type, in the order of the file), the number of `roles` and the number of `units`.
  - `family` is `custom` when the file declares the workflow itself, `null` when the record type has none.
  - `summary` is `null` when the model is `leftOut` or has no version yet.
- `leftOut`: true when the saved version does not pass the checks of this release so the model does not run.
- `problems`: the reasons.
- `warnings`: the part of the model that runs after being dropped because of a rule that was tightened.

**The diagram (`diagram`)**

- It returns the statuses, the actions (with their own role and required fields), the handling role, the deadline, the escalation levels, the automatic closing action and the `after` actions.
- A wrong file gives `valid: false` with the line and column.

**The lineage (`data-lineage`)**

- Built at call time from the model itself, with the running version.
- `origins`: the roles that may write, the default, the referenced entity, the unit, the file, the code generated when the record is created, the old name.
- `uses`: every place of the model that names the field, and the unit scope the field decides.

| Group | `kind` |
|---|---|
| Other fields | `required_when`, `valid_when`, `formula`, `rollup`, `copy` |
| Record type | `owner`, `unique`, `unit_scope` |
| Process | `require`, `when`, `by_field`, `approvals`, `booking`, `deadline`, `due_at`, `after` |
| Assistant, interface, print templates | `ai_task`, `list_column`, `list_sort`, `form_group`, `hint`, `document` |

- `name` says where the field is named: the field, action, state, form group, assistant task or print template that names it, the fields of a unique key, the booking part, or else the record type itself; one of another record type is written `record_type.name`.
  `owner` carries the record type the field points to instead, and `unit_scope` the role.
- `destinations`: history, event stream, webhook, archive.
- There is no transformation step because the core keeps the value as it is.

**The data catalog (`data-catalog`)**

- Where data comes in: roles and registered outside applications.
- Where it goes out: webhooks, completion actions, the event stream, the archive.
- The reference and owner links between entities.
- For each entity: the record count, the permissions by role and the list of fields.

## Model drafts

| Path | What it does | Who |
|---|---|---|
| `GET /api/v1/model-drafts`, `POST /api/v1/model-drafts` | List and save drafts | ADMIN |
| `GET /api/v1/model-drafts/{id}`, `PUT /api/v1/model-drafts/{id}`, `DELETE /api/v1/model-drafts/{id}` | Read, change and discard one draft | ADMIN |
| `POST /api/v1/model-drafts/{id}/trials`, `GET`, `DELETE /api/v1/model-trials/{trialId}` | Build, read and end the trial run of a draft; a fourth closes the caller's oldest, `409` (`TRIAL_LIMIT`) when all three belong to others; with `?revision=` as read, a draft that has moved on answers `409` (`DRAFT_CHANGED`) | ADMIN |
| `POST /api/v1/model-trials/{trialId}/calls` | Call an operation of the draft as a role or a person of one (`role`: `REQUESTER`, `REQUESTER#2` or `OFFICER@SCIENCE`; the list is `people` of the trial), with `operationId`, `parameters`, `body`; the status of the call, a refused one included, is in `data.status` | ADMIN |
| `POST /api/v1/models/scenario/check`, `/scenario/run`, `POST /api/v1/model-drafts/{id}/scenario/run` | Check or run an Arazzo scenario on a model file or a draft; the temporary copy is removed afterwards; running on a draft takes `?revision=` as opening a trial run does | ADMIN |
| `GET /api/v1/model-drafts/{id}/review` | What to look at before applying | ADMIN |
| `PUT /api/v1/model-drafts/{id}/ai-review` | Keep the warnings an AI model gave on an open draft | ADMIN |
| `POST /api/v1/model-drafts/{id}/apply` | Apply a draft as `/models/apply` does | ADMIN |
| `GET /api/v1/agent-sessions` | The sessions of the agents of the caller | A signed-in person; `all=true` needs ADMIN |
| `DELETE /api/v1/agent-sessions/{id}`, `DELETE /api/v1/agent-sessions` | End one agent session, or every agent session of a user | A signed-in person; another user's needs ADMIN |

**Listing and saving**

- The list: newest first, filtered by `status` (`open`, `applied`, `discarded`), `model` and `search` (a draft number or a part of a model name), paged by `page` and `size`, without their content.
- Saving takes `content`, `source` (`console` by default or `agent`), `request` (what was asked for, at most 4000 characters) and `base` (the version the file was written on, left out for the running one).
- A file with problems answers 400 by line and column and is not saved.
- `stale` marks an open draft written on another version than the running one.

**Reading, changing and discarding**

- Changing an open draft takes `content`, the `revision` that was read, `request`, `base`.
- Discarding keeps the record as `discarded`.
- 409 with `data.reason` `DRAFT_CLOSED`, `DRAFT_CHANGED` or `DRAFT_BUSY`.

**Before applying (`review`)**

- The content with its template merged in, `facts` (roles, units, entities, fields, access) and `processes` (steps, who takes them, deadlines).
- `previous` is the version compared with, in the same form: the running one for an open draft, the one the draft was written on for a closed one.
- `removed` is what that version declares and the draft drops.
- An open draft also has `plan`, and `problems` when no plan can be made.
- `aiReview` holds the warnings of an AI model that are kept, `null` when there are none; `current` is false once the file, the request or the version compared with is another one.
- Nothing of the model changes.

**AI warnings (`ai-review`)**

- It takes the `revision` that was read, `comparedWith` (the model version compared with, 0 when it does not run) and `reviewer` (the name of the AI model).
- `findings` has at most 30 entries, each with `kind` (`removed`, `access`, `process`, `request`, `other`), `message` and an optional `entity`.
- The core calls no model, the draft is not changed and applying does not depend on the warnings.
- 409 as on changing a draft.

**Applying a draft (`apply`)**

- It takes the `revision` that was read, the version the draft was written on as `base` and the level of the plan as `accept`.
- A stale draft answers 409 `data.reason=DRAFT_STALE`.
- A refused apply leaves the draft open.

**Agent sessions**

- `GET`: newest use first; `all=true` gives those of everyone; `more` is true when there are over 500 sessions and some users may be missing.
- Each has `id`, `userId`, `username`, `connectedAt`, `lastUsedAt`, `sharesBrowser` (the browser that connected is still signed in on the same session) and `current` (that browser is the caller's).
- `DELETE`: `user` names the owner, the caller when left out.
- Ending one `sharesBrowser` session signs that browser out too; ending every session does not, and the next connection asks for the grant again.
- 404 when the user has no such agent session.

## Preparations of an agent

The agent of a person prepares work for that person to submit, on the record types the model opens with [`ai.agents: prepare`](../02_build/MODEL_EN.md#letting-agents-read-records).

| Path | What it does | Who |
|---|---|---|
| `GET /api/v1/preparations` | What waits for the caller, newest first; narrowed by `model`, `entity`, `recordId` | A signed-in person, their own only |
| `GET /api/v1/preparations/{id}` | One preparation | Its owner |
| `POST /api/v1/preparations` | Save one | Agents only |
| `PUT /api/v1/preparations/{id}` | Replace the content of a waiting one | Agents only |
| `DELETE /api/v1/preparations/{id}` | Discard a waiting one | Its owner, or their agent |

**Saving one**

| `kind` | Goes with |
|---|---|
| `create` | `fields`, optionally with `_lines.<line entity>.create` |
| `change` | `recordId`, `fields` |
| `action` | `recordId`, `action`, and `note` when the step needs one |

- Each needs `model`, `entity` and `grounds`; `unsure` (what the agent could not settle) is optional; each text is at most 2000 characters.
- The core judges it like the real write, by the roles and units of that person: 400 names the problem of each field, 403 and 409 carry `data.reason`.
- A required field that is still empty is not refused but listed in `missing`.
- Judged only when the person submits: totals of the lines, unique values, the outside service a step asks, and a condition on a field copied from a record type agents do not read.
- `version`, when given, must be the version of the record; otherwise 409 `ERR_CONCURRENT_MODIFICATION`.

**Life cycle**

- `webUrl` is the page where that person looks at it and submits it; absent with `dxos start --core`.
- `outdated` is true once the record or the model changed after it was prepared.
- One is hidden when that person no longer reaches the record, or the model no longer opens `prepare`; reading it directly answers 404.
- Anyone else, an `ADMIN` included, gets 404.
- A person has at most 50 waiting; beyond that 409 `TOO_MANY_PREPARATIONS`.
- One that nobody changes for 30 days is deleted; `AGENT_PREPARATION_DAYS` sets the number of days.

## Model metadata and OpenAPI

| Path | What it does | Who |
|---|---|---|
| `GET /api/v1/meta/models` | The metadata the caller may see | A signed-in person |
| `GET /api/v1/meta/models/{model}/entities/{entity}` | The metadata of one entity | Someone who can read the entity, or `ADMIN` |
| `GET /api/v1/meta/models/{model}/openapi` | The OpenAPI document of a running model | A signed-in person |

**Metadata**

- With `modelVersion` and the `aiTasks` of an entity when declared.
- Each entity has `agents`: `read` when the agents of its readers can read it, `prepare` when they can also prepare work for it, `none` when it is not open.
- A held model shows with `held`, `modelVersion=null` and no entities.
- Each field also has `multiple`, `min`, `max`, `pattern`, `requiredWhen` and `validWhen` (`{field, op, value}`, with `value` as `{field}` when it compares with another field; a condition joined by `and` or `or` is `{op, conditions}`), `formula`, `rollup` and `copy` (the declared text) when the model file declares them; a field with `formula`, `rollup` or `copy` is read-only.
- Each field has `defaultValue`: the value of its `default` in the type of the field, or `today`, `now` or `me`; `null` when none is declared.
  A number comes as text, like `min` and `max`, so that a client does not round one of many digits.
- `required=true` means the field must be sent when a record is created; `mandatory=true` means no write may leave it empty, also when a `default` fills it on creation.
  A record closed before the field became mandatory may still have no value (`null`).
- Each field has `formerOptions` (`{name, label}`): the choices or units the model has dropped but closed records still hold, to show their labels and to filter by; no write takes one.
  The list counts only the records the caller can read.
- Each entity has `ui` (`icon`, `menu`, `list`, `form`, `hints`) when declared.
- Each entity has `uniques`: the keys of several fields whose values together occur once, each key an array of field names; empty when none is declared.
- Each entity with a workflow returns `processVersion`, the current version of the rules for new records, with its rules in `process`.
- `processVersions` holds only the rules of older versions that records still refer to, closed records included.
- A record whose `process_version` equals `processVersion` follows the rules in `process`; any other record looks its rules up in `processVersions`.
- `process.afterStart` names the actions that work only from the start of a booking; empty in other workflows.
- `process.escalations[].toLabels` are the descriptions of the roles in `to`, in the same order; a role without a description gives its name.
- `process.effects.asynchronous=true` means the effect was only put into the outbox and its completion is not yet confirmed outside.

**The OpenAPI of a model**

- Generated at call time from the model itself, so it changes with every apply and rollback.
- It has the paths of the data API for each entity the caller may reach (an ADMIN sees all), the fields with type, required and choices, the actions of the workflow, the error codes.
- It returns the document itself, without the `ApiResponse` wrapper, so a client generator or an API tool can read it from this address.
- 404 when the model does not exist or the caller reaches no entity.

## Data and workflow

| Path | What it does | Who |
|---|---|---|
| `/api/v1/data/{model}/{entity}` | List, create, view, edit and delete records, and the actions of the workflow | By role |
| `GET /api/v1/data/{model}/{entity}/stats` | Counts over the rows the caller may see | By role |
| `GET /api/v1/data/{model}/{entity}/report` | Group the rows by a field and compute figures | By role |
| `GET /api/v1/data/{model}/{entity}/quality` | Quality figures of the rows | By role |
| `POST /api/v1/data/{model}/{entity}/{id}/actions/{action}` | An action of the workflow | By role |
| `POST .../{id}/assign`, `GET .../{id}/handlers` | Assign work; the list of people it can be assigned to | By role |
| `GET .../{id}/approvals` | The parties an action of the current state still waits for, and which have agreed (an agreement given before someone else changed the record no longer counts); `awaitsCaller` is `false` when the action would refuse an agreement of the caller, and `true` leaves the condition and the required fields of the action unchecked and is also the answer when Keycloak has to be asked and cannot be | By role |
| `GET .../{id}/actions` | For each action of the current state, whether the caller (for an agent, its owner) could take it, why not, and which fields are still missing | By role |
| `GET .../{id}/designation` | For each action of the current state with `by_field`, whether the caller fits the `by_field` condition (the role and other conditions of the action still apply) | By role |
| `GET .../{id}/events` | The history stream of the record | By role |
| `.../{id}/files` | Upload, list, get a download link with an expiry (`/{fileId}/link`) and remove attachments | By role |
| `GET .../{id}/documents`, `GET .../{id}/documents/{name}` | The print templates of the record; the PDF of one template | People who can read the record |

Filtering, searching, sorting, paging, edits that check the version and the key against duplicates are in [The data API](./DATA_EN.md).
The error codes are in [Error codes and rate limits](./ERRORS_EN.md).

**Statistics (`stats`)**

- It takes the same `filter.*` filters and `q` as the list, and returns `total`.
- For an entity with a workflow also `byStatus` (the number of records in each status) and `overdue` (records whose deadline is before `computedAt`).
- `avgDecisionSeconds` is the average seconds from creation to the final status.
- `avgOpenAgeSeconds` and `oldestOpenAgeSeconds` are the average and the largest age of records not yet in a final status, up to `computedAt`; these three are `null` when no record can be counted.
- `timeInStatus` is an array of `status`, `visits`, `avgSeconds`, `maxSeconds`, sorted by average descending and then by status code ascending, empty when there are no visits.
  - Each re-entry counts on its own.
  - An open visit counts up to `computedAt`, and the last visit of a closed record is left out.
- For an entity that declares a deadline also `closedOnTime` and `closedLate`: the number of closed records (not counting withdrawn ones) that were never overdue and that were overdue at some time, counted from the `overdue` history rows.
  A record that was overdue and then finished in time at a new deadline still counts as having been overdue.
- For an entity with a `unit` field also `byUnit`.
- The query is cut after 10 seconds.

**What can be done and what is missing (`actions`)**

- Each action has `name`, `label`, `to` (the state it leads to) and `by` (the party that takes it).
- `allowed` is what the caller would meet on taking it now; `reason` and `message` say why it would be refused.
- `missing` holds the fields the action needs that have no value yet.
- `needsNote` is true when the action takes a note.
- `checkedOutside` is true when an outside service is asked as the action is taken; it is not asked here, so it may still refuse.
- Empty for an entity without a process and for a record in a final state.

**Report (`report`)**

- It takes the same `filter.*` filters and `q` as the list.
- `groupBy` is one of:
  - a choice, unit, boolean, user or `reference` field (not a multiple-value field);
  - `created_by`, who created the record;
  - `status`, `assignee` and `decided_by`, for an entity with a workflow;
  - a date field or `created_at` by month, in the form `field:month` (the month of a moment is the one in Vietnam time).
- `metrics` is a comma-separated list, up to 6: `count` (the default), `sum(field)`, `avg(field)`, `min(field)`, `max(field)` over a numeric field.
- `limit` is the number of groups, 50 by default and 200 at most.
- Each group has `key` (null for rows with no value) and one value for each computation, ordered by `key`.
- When the groups are people, `key` is the account id, `name` is the display name and the groups with the most rows come first.
  `name` is null when no account has that id, Keycloak does not answer, or the name lookups of one report took over 5 seconds.
- When grouping by a `reference` field, `key` is the id of the target record, `name` is its name and the groups with the most rows come first.
  `name` is null when the caller cannot read the target record or its entity has no `text` field.
- `assignee` has a value only when the record was assigned or someone took it.
  `decided_by` is who brought the record to a final state, a submitter who withdrew it included, and `system` when the system closed it.
- `totals` is the same computations over every row; `truncated` is true when groups remain that were not returned.
- `sum`, `avg`, `min` and `max` skip empty values and are null when a group has no value at all; `count` counts rows; `avg` is rounded to four decimal places.
- With no `groupBy` there is only `totals`.
- A field or a computation that the model does not allow is 400, and no part of the request becomes SQL.
- The query is cut after 10 seconds.

**Quality (`quality`)**

- ADMIN: every row of the entity, and only counts are accepted.
- It takes the same `filter.*` filters and `q` as the list, and `staleDays` (1 to 3650, 90 by default).
- It returns `measuredAt`, `sampleSize` and `metrics`:
  - `completeness`: for each field the number of records that have a value (`filled`), `missing` and `rate`; an empty string and an empty list count as missing, and `rate` is `null` when `sampleSize` is 0.
  - `requiredWhen`: for each field that declares `required_when`, the number of records that satisfy the condition (`applicable`) and the number of those where it is still empty (`missing`).
  - `constraints`: for each field with choices, `min`, `max` or `pattern`, the number of stored values that violate it (`violating`), including records closed before the rule existed.
  - `freshness`: the oldest and the newest change time, and the number of records unchanged for more than `staleDays` days, not counting records in a final status.
- A role that does not touch the entity and is not ADMIN gets 403.
- The query is cut after 10 seconds.

**Actions (`actions/{action}`)**

- It takes optional `version` and `modelVersion`; omitting them keeps the behavior of an old client.
- A wrong version returns 409, and a changed model has `data.reason=MODEL_VERSION_CHANGED`.
- The `version` of a record also rises when its lines change ([Writing a record with its lines and files](../02_build/MODEL_EN.md#writing-a-record-with-its-lines-and-files)), so a decision on the old content of a line returns 409 too.
- The metadata lists:
  - the handling roles (`handlers`);
  - the actions with `roles`, `require` and `when` (`{field, op, value}`, where `op` is `==`, `!=`, `<`, `<=`, `>` or `>=`, `value` is a number for a `number` field, and `null` when there is no condition);
  - the first status and who may act.
- The metadata of an entity has `handlerActions`: the names of the actions that the role of the caller may perform, so a client shows only the valid buttons.

**Assigning, history, files and print templates**

- `assign` takes the `version` and `modelVersion` condition and returns version errors like an action.
- `events`: the `detail` of an `updated` row is JSON `{"field": ["old", "new"]}` with string or `null` values, cut at 200 characters.
- `events`: the `detail` of a `lines_changed` row is JSON `{"line entity": {"added": [...], "changed": [...], "removed": [...]}}`.
  Each item has an `id`, a `name` when the line can be named, and for a changed line `changes` in the same form as above.
  A line entity the caller cannot read is left out of `detail`.
- `files`: a file larger than the limit (10 MB by default) gets 413 `ERR_PAYLOAD_TOO_LARGE`.
- `documents`: says which can be printed in the current status; 409 `DOCUMENT_NOT_AVAILABLE` when the status does not allow printing.

## The inbox

| Path | What it does | Who |
|---|---|---|
| `GET /api/v1/inbox` | The records waiting for the caller, across every model | A signed-in person |
| `GET /api/v1/inbox/mine` | Records the caller created and can still read | A signed-in person |
| `GET /api/v1/inbox/stream` | An event channel `text/event-stream` so the client knows when to read the inbox again | A signed-in person |

**The inbox (`inbox`)**

- Overdue records first, then the most recently changed (`updatedAt`) first, so a record just created, submitted again or reopened sits at the top.
- A record waiting for a handler is listed only while the `when` condition of an action the caller can take holds, or the condition reads a field their role fills (`filled_by`); an escalated record follows the next line.
- A record escalated to a role of the caller stays in their inbox until it gets a new deadline or is decided.
- Records of a retired model are left out.
- Each row carries `createdBy` and `assignee` as account ids; `GET /api/v1/people?ids=` turns them into names.
- Paged by `page` and `size`.
- `overdue` counts every waiting record past its deadline, not only those of the page.

**My records (`inbox/mine`)**

- In any state, of every entity with a process on every model, the most recently changed first.
- Each row has the same fields as a row of the inbox.
- Paged by `page` and `size`.

**The event channel (`inbox/stream`)**

- After a history row of a record has been written in any model, the channel sends the frame `event: changed` with the data `{}`, carrying no content and the same for everyone.
- A comment line `: ping` every 20 seconds.
- The server closes the channel after 10 minutes, so the client reconnects with a new token.
- Changes made while there is no channel are not sent again, so the client reads its data once more after it reconnects.
- One person holds at most 8 channels; opening another closes the oldest, so a client waits longer each time a channel closes soon after it opened.
- A web page should close its channel while its tab is hidden: without HTTP/2 a browser opens only six connections to one address.
- 503 when the server has used up the number of channels it can serve.
- The channel is under the limit of 300 opens per minute per person.

## Events and outgoing messages

| Path | What it does | Who |
|---|---|---|
| `GET /api/v1/events` | The history stream in exactly the form of the webhook, from after an `eventId` (`after`, `size`, `model`) | ADMIN |
| `GET /api/v1/events/admin` | Applying, going back, resuming and abandoning a model, and account changes, in exactly the form of the message `admin.event`, from after an `eventId` (`after`, `size`, `model`) | ADMIN |
| `GET /api/v1/outbox`, `POST /api/v1/outbox/{id}/retry` | The outgoing messages by status (failed, waiting, sent) and retrying a message that has not been sent | ADMIN |

- The `eventId` of `/events/admin` counts on its own, not in the same sequence as `/events`.
- A row of `/events/admin` is written whether or not there is a webhook target.

## Users, outside applications and projects

| Path | What it does | Who |
|---|---|---|
| `GET /api/v1/people` | Find people for a `user` field (`q`) or turn account ids into names (`ids`, at most 50); returns only the id and the display name | A signed-in person; `q` with `model` needs a role of the model or ADMIN; `q` without `model` needs ADMIN or a project administrator |
| `GET /api/v1/users`, `/users/options`, `/users/{id}` | Find and view users, their roles by model and their units; the roles and units that can be assigned | ADMIN |
| `PUT`, `DELETE /api/v1/users/{id}/roles/{model}/{role}`, `/units/{unit}` | Assign and remove the role of a model, and a unit | ADMIN |
| `POST /api/v1/users`, `PUT /{id}/enabled`, `POST /{id}/password` | Create a user with a temporary password, lock and unlock, reset a password | ADMIN |
| `GET /api/v1/clients`, `POST /api/v1/clients`, `PUT /api/v1/clients/{name}`, `POST /api/v1/clients/{name}/secret`, `DELETE /api/v1/clients/{name}` | Outside applications: list, register, switch role, issue a new secret and delete | ADMIN |
| `GET /api/v1/projects`, `POST /api/v1/projects`, `PUT /api/v1/projects/{name}`, `DELETE /api/v1/projects/{name}` | A project groups models and outside applications | ADMIN |
| `PUT /api/v1/models/{model}/project`, `PUT /api/v1/clients/{name}/project` | Put a model or an outside application into a project | ADMIN |
| `GET /api/v1/projects/mine` | The projects the signed-in account is a member of | A signed-in person |
| `GET`, `PUT`, `DELETE /api/v1/projects/{name}/members/{userId}` | The members of a project | ADMIN, or an administrator of that project |
| `GET /api/v1/audit-logs` | The log of refused accesses, errors, account changes and model applies | ADMIN |

**Finding people (`people`)**

- `q` finds up to 20 accounts by name, username or email; fewer than 2 characters returns an empty list.
- `model` narrows `q` to the enabled accounts that hold a role of that model; the caller must hold a role of the model (or be ADMIN), otherwise 403.
- `q` without `model` is for ADMIN and project administrators only.
- `ids` is up to 50 comma-separated ids and returns the accounts that really exist.

**Users**

- `/users/options` tells for each role whether it is `unitScoped` (sees only the records of the person's own units) and for each model the units it declares (`units`).
- The administrator of a project sees only the members of their own projects, the roles of the models in that project and no units; 403 when there is no scope at all.
- A project administrator assigns and removes the roles of the models in their own project for the members of that project.
- Units and unclassified models are for the ADMIN only; outside the scope it returns 403.
- Creating a user, locking, unlocking and resetting a password are for the ADMIN only; an input in the wrong form (username, email, full name, temporary password) gets 400 naming the field and the reason.

**Outside applications (`clients`)**

- Registering takes `name`, `model`, `role` and creates a client `dxos-app-{name}` that holds exactly one role of one model.
- `PUT` switches to another role of the same model (`role`), keeping the secret.
- The secret appears only in the answer of the registration and of the secret change, with `Cache-Control: no-store`.
- `POST /clients` takes an optional `project`; `GET /clients` returns `project`, `null` when it is not classified.

**Projects (`projects`)**

- A project groups models and outside applications to filter and see the reach of a change; it grants no permission and isolates nothing.
- The list has the `models` and `clients` of each project; create takes `name`, `label`, `description`; the label and the description can be changed.
- Deleting a project that still holds a model or an application returns 409.
- Put something into a project with the body `{"project": "name"}`; `null` takes it out of the project; 404 when the project, the model or the application does not exist.
- `GET /models` returns `project`, `null` when it is not classified.
- `projects/mine` has the level `MEMBER` or `ADMIN`, and `global` is true when the account is a system-wide ADMIN.
- Members: add or change the level with the body `{"level": "MEMBER"|"ADMIN"}`, or remove.
  - A project administrator adds and removes only the level `MEMBER`; raising or lowering an administrator is for the ADMIN, otherwise 403.
  - Removing a member does not remove the roles already assigned.

**The log (`audit-logs`)**

- Filter by `actor`, `action`, `targetType`, `targetId`, `outcome`, `from`, `to`.
- `exceptAction` leaves one action out of the result, such as `AGENT_READ`.

## The assistant

The paths under `/assistant-api/v1`; a sign-in is needed, except for `features`.

| Path | What it does |
|---|---|
| `GET /assistant-api/v1/features` | Whether the service is switched on, with no sign-in needed |
| `GET /assistant-api/v1/openapi.json` | The OpenAPI of the assistant |
| `GET /assistant-api/v1/me` | Whether the caller has linked the Core (`linked`), whether they are an ADMIN (`admin`) and the classifiers that were loaded (`model.classifiers`) |
| `POST /assistant-api/v1/me/core/link`, `GET /assistant-api/v1/oauth/callback` | Link with the Core through SSO |
| `DELETE /assistant-api/v1/me/core/link` | Unlink |
| `POST /assistant-api/v1/me/reviews` | Review from 1 to 25 records, read-only |
| `POST /assistant-api/v1/me/proposals` | Create a suggestion for one record |
| `GET /assistant-api/v1/me/proposals`, `/me/proposals/{id}` | The history and the detail of suggestions |
| `POST /assistant-api/v1/me/proposals/{id}/revise` | Change the value of a suggestion |
| `POST /assistant-api/v1/me/proposals/{id}/confirm`, `/cancel` | Confirm or cancel |

**Linking with the Core**

- `POST .../me/core/link` returns `data.url` to send the browser to.
- `callback` takes `code` and `state` and then redirects to the page `/assistant`.
- `DELETE` revokes the refresh token in Keycloak, deletes the stored token and cancels the pending suggestions; `revoked` says whether Keycloak confirmed it.

**Review (`reviews`)**

- The body is `{"items": [{"model", "entity", "id"}]}`; read-only, creating no suggestion.
- `data.items` has one result for each eligible task: `model`, `entity`, `id`, `task`, `field`, `current`, `suggested`, `evidence` (up to 3 phrases), `mismatch`, and `confidence` when there is a suggestion.
- When the classifier refuses, `suggested` is `null` and `mismatch` is `false`.
- `data.skipped` counts records with an error of their own: no permission, missing, rate-limited, timed out.
- A session error (not linked, link expired) makes the whole round return an error.

**Suggestions (`proposals`)**

- Create: the body is `{"model", "entity", "id", "task"}`.
  - `data.proposal.snapshot` has `field`, `previousValue`, `value`, `evidence` and `confidence`.
  - When the classifier refuses, `data.insufficient` is `true` and `proposal` is `null`.
  - 409 `ERR_CLASSIFIER_UNAVAILABLE` when the weights of the task are missing; 409 `ERR_CLASSIFIER_LABELS` when the choices of the output field differ from the label set.
- History: paged with `page` and `size` of at most 5; the detail of the caller's own suggestions, while the caller can still read the record.
- `revise`: the body is `{"value": "..."}`; it creates a new suggestion and invalidates the old one.
- `confirm` and `cancel`: the body is `{}`; a suggestion expires after 120 seconds.
  - Confirming reads the record again and sends a one-field `PATCH` with `version` and `modelVersion` to the Core.
  - If the record, the model, the task or the weights have changed, it is 409 `ERR_PROPOSAL_STALE`; a value equal to the record's is 409 `ERR_PROPOSAL_NO_CHANGE`.
  - On success it returns `coreCommitted`, `changed` and `record`.
