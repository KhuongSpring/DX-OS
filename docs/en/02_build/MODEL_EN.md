# The model file

A YAML file declares one business:

- Each record type, also called an entity, sits under the key `entities`.
- Each record type has fields, roles, permissions and a workflow.
- The core builds the data tables, the Keycloak roles, the API and the interface from this file, so changing the business means changing the file, not the code.

Related documents:

- To let an AI write the file as a draft: [`authoring/README.md`](https://github.com/KhuongSpring/DX-OS/blob/main/authoring/README.md) (Vietnamese) and the section "Connecting an authoring agent" of [Install and operations](../../04_operate/OPERATIONS.md#kết-nối-agent-soạn-mô-hình) (Vietnamese).
- The specification for editors: [`model-v1.schema.json`](https://github.com/KhuongSpring/DX-OS/blob/main/backend/dx-model/src/main/resources/schema/model-v1.schema.json).
- The wrongly formed files used by the automatic checks: [`e2e/fixtures/invalid-models/`](https://github.com/KhuongSpring/DX-OS/tree/main/e2e/fixtures/invalid-models).

## Example

Shortened from [`equipment.yaml`](https://github.com/KhuongSpring/DX-OS/blob/main/backend/dx-engine/src/main/resources/templates/equipment.yaml):

```yaml
format: 1
name: equipment
label: Mượn thiết bị
roles:
  - {name: BORROWER}
  - {name: KEEPER, staff: true}
entities:
  device:
    fields:
      code: {type: text, required: true, unique: true}
      name: {type: text, required: true}
    access: {BORROWER: read, KEEPER: all}
  loan:
    fields:
      device: {type: reference, to: device, required: true}
      reason: {type: text, required: true}
      from_at: {type: datetime, required: true}
    access: {BORROWER: own, KEEPER: all}
    process: {family: approval, handler: KEEPER}
```

`label` at the top of the file is the name people read in the menu, the inbox, the statistics, the model list and the role screen; without it those places show `name`, with spaces for underscores and a capital first letter.
Two models whose titles read the same show their `name` too.
`label` must be text: an unquoted number, `true` or `null` is refused.

The templates you can use are in [`templates/`](https://github.com/KhuongSpring/DX-OS/tree/main/backend/dx-engine/src/main/resources/templates) and show on the Templates page of the control panel.

## Upgrading the format

The current format is `1`.

- The core still reads format `0`: it runs the migration `0 → 1` in memory before checking the file.
- A format newer than the core is refused.

**Upgrade one file**

1. `dxos model upgrade <file>` prints a unified diff and writes no file.
2. Read the diff, then `dxos model upgrade --write <file>` replaces the file with the complete result in one atomic rename.
3. Running it again on the current format changes nothing.

**Good to know**

- The system recognizes a changed file by its text, so the first apply of an upgraded file creates one more version that changes no table or permission, and `dxos plan --check` returns 2 until then.
- The temporary file sits in the same folder as the original and keeps its permissions, owner and group.
- An error in the migration or in writing the temporary file: the original file stays as it was.
- The process stopped before the rename: delete the leftover `.dxos-model-upgrade.*` file and run it again.
- To go back after the rename: use the Git history or a backup.

## Extending a template

The key `extends` at the top level starts a file from a template of the library; the file writes only what differs from the template:

```yaml
extends: asset_register
name: school_assets
roles:
  - name: AUDITOR
    description: Kiểm kê
entities:
  asset:
    fields:
      price: null
      serial: {type: text, label: Số seri, unique: true}
    access: {CUSTODIAN: all, AUDITOR: read}
    ui:
      list: {columns: [code, kind, serial, in_use]}
      form:
        groups:
          - {label: Nhận dạng, fields: [code, kind, serial]}
          - {label: Chi tiết, fields: [bought_on, in_use, tags]}
```

The template uses `price` in the list and in the form, so a file that removes `price` writes those two places again.

**Merge rules**

- `name` is always written in the file; `format` may be left out, and if written it must equal the format of the template.
- The `label` of the template carries over to the extending file; write `label` in the file for another name.
- A mapping merges key by key; a key set to `null` removes the key of the template.
- A state or an action set to `null` is turned off, also when it comes with the process family (`family`) and the template does not mention it.
  A name that neither the template nor the process family has gets the file refused.
- `roles` and `units` merge by `name`:
  - An entry with the same name merges key by key.
  - A new entry is appended after the entries of the template.
  - A role or unit of the template cannot be removed.
- Every other list (`options`, `columns`, `groups`, states, actions) is replaced whole by the list of the file.
- The merged result is checked like a complete file.
  Removing a field that is still mentioned elsewhere gives an error, with the line number in the merged file.

**Commands**

- `dxos plan`, `dxos apply` and `dxos model test` merge at run time.
- `dxos model merge <file>` prints the complete file to compare.
- `dxos lint` checks only the part in the short file (YAML, `extends` is text, there is a `name`) and reports `ok (extends <template>)`; the merge is checked by `dxos plan`.
- A template name that is not in the library is refused.
- The merged file is stored with the name and the hash of the template.

**In the Console**

- The plan, the process diagram, the drafts, the trial run and the test scenario all read the merged file.
- The form mode also shows what comes from the template, and writes only the differences into the file.
  The name and the delete button of a role or unit of the template are locked.

## Checking a file before applying

`dxos lint <file>...` reads the file with the same reader as the backend; it needs no running system, opens no network and changes no file.

| Exit code | Meaning |
|---|---|
| `0` | Every file is valid |
| `1` | There are errors |
| `2` | A file could not be read |

- Each error prints one line `file:line:column: message`, or `file: message` when the error has no single position.
- A valid file that is easy to misread gets extra `file: warning: message` lines and still exits `0`; for example an entity with several `handler` roles where some actions have a `role` and others do not, so every `handler` role can take those actions (except those with `approvals` or `by_field`).
- On an install, the command runs in the installed backend image.
- On a machine without DX-OS: download `dxos-lint.jar` from the Release page and run `java -jar dxos-lint.jar <file>...` with Java 21; set `DXOS_LINT_JAR` and `dxos lint` uses that file instead of the image.
- An example CI workflow for a model repository is in [`examples/model-repo`](https://github.com/KhuongSpring/DX-OS/tree/main/examples/model-repo).

**A key written twice**

- A key written twice in the same block is refused, with the line and column of the second one (`key BORROWER is written twice`), so that a permission line or a field does not disappear silently.
- A model saved earlier with a duplicate key still runs, the later key is used and a warning shows on the Models page; fix the file and apply again to clear the warning.

**Lint and plan**

- Lint checks only the file; `dxos plan` also compares the file with the running model, the webhook target and the data that exists.
- A valid lint does not mean `apply` will succeed.
- A lint with errors means `plan` refuses the same errors.

`dxos conformance <model>` runs on a running system and checks the guard rails of the core for the applied model; how to run it and its conditions are in [Install and operations](../../04_operate/OPERATIONS.md#kiểm-tệp-mô-hình-và-rào-chắn-của-lõi) (Vietnamese).

## Fields and units

| Type | Holds |
|---|---|
| `text` | A string, at most 10,000 characters |
| `number` | A number |
| `date` | A day in the form `YYYY-MM-DD` |
| `datetime` | A moment with a time zone |
| `boolean` | `true` or `false` |
| `choice` | One or several values from `options` |
| `reference` | A record of another entity of the same model |
| `user` | The id of an account |
| `unit` | The unit a record belongs to |
| `code` | A readable record code ([the next section](#readable-record-codes)) |

**`boolean`**

- Do not set `required` or `unique`.
- Set `default` if you want an initial value.

**`choice` with `multiple: true`** (several choices)

- The API accepts and returns an array: each choice once, in the order of `options`.
- Filter with `filter.<name>.contains=<choice>`.
- `default` is a list of choices from `options`, with no duplicates and not empty, for example `default: [Mới, Đã sửa]`; a record created without sending this field gets that list.
- It does not go with `unique`.

**`reference`**

- Points to an entity of the same model.
- With `multiple: true` a record names several target records (for example the people who take part):
  - The API accepts and returns an array of ids, each once, in the order sent; at most 200 ids.
  - Every id must be a real record, or it is refused with `refers to a record that does not exist`.
  - A target record that is still listed cannot be deleted (`STILL_REFERENCED`).
  - Filter with `filter.<name>.contains=<id>`.
  - It does not go with `unique` or `default`, and is not used as `owner_via`, `copy` or a field of the booking block.
  - On a table that already has data it cannot change between one and several records; add a new field instead.
- The record picker in the interface searches with `filter.<field>.like` on the `text` field that names the target record:
  - The order for choosing the field: `name`, `title`, `code`; or else the first `text` field.
  - It ignores case but needs the right accents.
  - A target entity without a `text` field makes the picker search by the number `id`.

**The `default` that fills itself**

| Type | Value | Fills |
|---|---|---|
| `date` | `today` | The day the record is created |
| `datetime` | `now` | The moment the record is created |
| `user` | `me` | The person signed in when the record is created |

- It only fills new records whose sender does not send the field; an empty value (`null`) leaves the field empty.
- Existing records are not filled; adding a required field whose `default` is `today`, `now` or `me` while some records are not closed is refused in the plan with the number of rows.
- To add a required `date` field to a table that already has rows, declare a fixed date as its `default`; the existing records take that date.
- Fields of other types still take a fixed value such as `default: 0` or `default: Mới`.
- The form of a new record, and a new line, show this value for the sender to change or clear; a required field that is cleared cannot be saved.
- A field with `default: now` shows an empty box with a note: left empty, it takes the time the record is created.
  A `number` field whose default has more digits than a browser holds shows an empty box too, with the number it takes.

**`user`**

- The interface lets you choose by name.
- The API refuses an id that does not exist.

**`unit` and `units`**

- Units are declared in `units`; each unit is a Keycloak group.
- A field of type `unit` tells which unit a record belongs to.
- A unit is shared by the whole system: two models that declare the same unit name share one group and keep the label of the model that declared it first.
  The plan says "Share a unit another model already has" and "Keep the label the unit already has" instead of "Add a unit".
- A unit only limits the rows a role sees and gives no access to a model: the user still needs a role of that model.
- The key `from_my_units: true` on a `unit` field takes only the units the caller belongs to:

```yaml
fields:
  dept: {type: unit, label: Department, required: true, from_my_units: true}
```

- A unit outside the groups of the caller is refused `403` (`UNIT_OUT_OF_REACH`), on create and when the stored value changes.
- A caller who belongs to one unit of the model and sends no value gets that unit filled in when the record is created.
- A caller who belongs to exactly one unit of the model gets that unit filled in even with the write scope `all`; `all` only lifts the limit on the chosen value.
- The form lists only the units of the caller and picks the unit when there is one; the list filter still lists every unit.
- The key does not go with `default`, because the default unit may not be one of the caller's.
- A caller who may write all rows of the record type is not limited.
- Adding the key applies at once; dropping it needs the `MIGRATION` confirmation.
- A complete example is in [`onestop.yaml`](https://github.com/KhuongSpring/DX-OS/blob/main/backend/dx-engine/src/main/resources/templates/onestop.yaml).

## Readable record codes

A field with `type: code` gives each record a short code to read, print and look up, for example `HS-2026-00007`.

```yaml
fields:
  ma_ho_so: {type: code, format: "HS-{year}-{seq:5}"}
```

**The `format` pattern** has:

- Fixed text: letters, digits and `.` `_` `/` `-`.
- `{year}`: the year the record is created, 4 digits, Vietnam time.
- Exactly one `{seq:N}`: the running number written with `N` digits (from 1 to 9), padded with zeros at the start.

**Rules**

- Each entity has at most one `code` field.
- The field is always unique; it does not go with `required`, `unique`, `default`, `renamed_from` or the value constraints.
- The system gives the code once, when the record is created; writing or editing the code through the API is refused (400), and editing the record does not change the code.
- Numbers run out (for example `{seq:3}` has reached 999): a new record is refused with 422 `ERR_CODE_EXHAUSTED`; raise `N` in the pattern.
- Look up by code: `filter.<field>=<code>` or `filter.<field>.like=<part of the code>`.
- Metadata records `type: code` with `format`; the OpenAPI of the model marks the field read-only.

**The running number**

- Counted separately for each model, entity and field.
- A pattern with `{year}` restarts from 1 each year; one without keeps counting forever.
- Two records created at the same moment never get the same code, and a record that fails to be created does not lose a number.

**Changing a model that has a `code` field**

| Change | Level | Result |
|---|---|---|
| Adding a `code` field to an entity that already has records | `MIGRATION` | Old records get codes in the order of `id`, counted by the year each record was created; new records continue |
| Changing `format` | `SAFE` | Only new records follow the new pattern; numbers continue and old codes stay |
| Removing the `code` field and adding it again (or adding another field with the same name) | | Numbers continue from the last one used, because the counter is tied to the model, entity and field name |

## Value constraints

| Key | Used for | Meaning |
|---|---|---|
| `min`, `max` | `number`, `date` | Limits the value; both ends are accepted: `qty: {type: number, min: 1, max: 100}` |
| `pattern` | `text` | A regular expression that must match the whole value: `code: {type: text, pattern: "[A-Z]{3}-[0-9]+"}` |

**The expression of `pattern`**

- It has only characters, the dot, character classes `[...]`, groups `(...)`, `|` and the quantifiers `*`, `+`, `?`, `{n}`, `{n,m}` with a repeat count of at most 255.
- It has no `^`, `$`, `\d`, `(?` or lazy quantifiers.
- A group that has a quantifier inside cannot be repeated with `*`, `+` or `{n,m}`, like `([a-z]+)*`, because that form can make the match run for a very long time.
- A value checked with `pattern` is at most 1000 characters long; the match may read only a limited number of characters, and beyond that the value is refused with `is too complex to check against the pattern`.

**Other limits**

- A `text` field accepts at most 10,000 characters, even without a `pattern`; a longer value is refused with `must be at most 10000 characters`, and the input form stops it before sending.
- A violating value is refused by the API with the field name.
- The table has a `CHECK` constraint, so writing straight into the database is blocked too.

**Unique across several fields**

`unique` at the level of the entity declares keys, each a list of two to five fields:

```yaml
signup:
  fields:
    person: {type: user}
    round: {type: reference, to: round}
  unique: [[person, round]]
```

- Two records cannot hold the same values in all the fields of a key; a record with no value (`null`) in a field of the key is not compared, while an empty string is still a value.
- A breach is refused with the error on the first field of the key: `already exists with the same <the other fields>`.
- A key holds only fields with one value that the sender gives: no multiple-value field, calculated field (`formula`, `rollup`, `copy`), `file` or `boolean`.
- Each entity has at most 10 keys.
- `unique: true` on a field is still for a key of one field.

**Changing a constraint on a table that has data**

- Adding or tightening a rule (`required`, the list of choices, `min`, `max`, `pattern`, `required_when`, `valid_when`) while a record that is not closed violates it: the plan is refused and names the number of violating rows.
  Only `required` on a file field is not judged on the records that exist.
- A closed record does not stop a new rule, as nobody can correct it any more: it keeps its values, and the plan names the number of rows in `closedRows`.
  A record is closed when it is in a final status under the workflow rules it runs itself; the lines of a closed record are closed too.
- A dropped choice or unit that closed records still hold keeps its label on the web and in print templates, and the filter of the list adds "(removed)" to it.
- For an entity that has no workflow and belongs to no record with one, every row is judged.
- Changing or dropping `owner_via` judges every row of the entity again, as the lines of a closed record may be open to edits after it.
- When closed records are kept this way, the constraint in the database skips the rows whose `id` is up to that of the last violating row; the API still checks every write.
- Adding or changing a `required_when` or `valid_when` that reads a formula or total the same change works out, while some records are not closed: the plan is refused; apply the calculation first, then the rule.
- Loosening or removing a constraint: the plan is at level `SAFE`.
- Adding `unique` or a key of several fields when two rows already hold the same values, rows of closed records included: the plan is refused (`UNIQUE`, `UNIQUE_KEY`) with the number of rows.

## Conditional required

`required_when` makes a field required only when another field of the entity has a given value:

```yaml
note: {type: text, required_when: "kind == Phần mềm"}
```

**The condition**

- Written like the `when` of an action: one comparison, or several joined with `and`, `or`, `not` and parentheses.
- `==` and `!=` work for every type; `<`, `<=`, `>`, `>=` only for numbers and dates.
- The field compared is a `number`, `date`, `text`, single-choice `choice` or `boolean` (`foreign == true`) of the same entity.
- A `date` value is written like `YYYY-MM-DD`, for example `due >= 2026-01-31`; a day that does not exist is refused when the model is read.
- The right side can be another `number` or `date` field of the same type in the entity: `ends >= starts`, `paid <= total`.

**Checking and limits**

- The API checks on create and on edit, on the record after the new values are merged; an empty field reports `is required when kind == Phần mềm`.
- It is checked only in the API; the database has no such constraint.
- It does not go with `required`.
- It cannot be set on a `boolean` field.
- A field cannot be compared with itself, even inside a condition that joins several comparisons.

**On a `file` field**

While the condition holds, the field keeps at least one file:

- A new record sends the file with it ([below](#writing-a-record-with-its-lines-and-files)).
- An edit that makes the condition hold needs the file attached before, or sent in the same edit.
  A line that exists and is edited through its record (`_lines.update`) cannot take a file with it: attach it first, or edit the line itself.
- The last file cannot be removed.
- On the web, the edit form shows a file input while the record lacks one; a line that exists takes its file on its own page.
- For a condition that reads a copied field, or uses `not` on an empty input, the form shows no `*` and the API checks on save.

## Cross-field checks

`valid_when` accepts the value of a field only when the record meets a condition, usually a comparison with another field:

```yaml
starts: {type: date}
ends: {type: date, valid_when: "ends >= starts"}
```

- The condition is written like `required_when`, including another field on the right side.
- The API checks on create and on edit, on the record after the new values are merged; a violation reports `must satisfy ends >= starts`.
- A record in which a field the condition reads is empty is not judged; to make that field mandatory, declare `required` on it.
- It is checked only in the API; the database has no such constraint.
- It cannot be set on a `boolean`, `file` or `code` field.
- Adding or changing `valid_when` while records that are not closed break it makes the plan refused, with the number of rows.

## Fields that only some roles fill

`filled_by` names one role or a list of roles that may write a field; other roles only read it.

```yaml
fields:
  paid_on: {type: date, label: Paid on, filled_by: CASHIER}
```

- Each role must be declared in `roles` and may write the record type.
- Another role that sends a value on create, or changes the stored value on update, is refused `403` (`FIELD_ROLE_ONLY`); sending the stored value back is fine.
- It covers the lines of a record and the files of a `file` field; every role that fills the field may remove its files, not only the one that added them.
- The create and edit forms of other roles have no input for it; the record page still shows the value.
- The meta of the record type carries `filledBy` and `writable` for each field.
- It does not go with `required`, `required_when`, `formula`, `rollup`, `copy` or a `code` field; to ask for the value at the step that handles the record, use `require` of the action.
- Values the system sets (a default, a formula, an effect of the process) are not held back.
- The `owner_via` key of a line is set by its parent record, so that field has no `filled_by`.
- It applies at once, even to open records; adding a role or dropping the key needs the `MIGRATION` confirmation, narrowing it does not.

## Fields the system fills

Three keys make a field filled by the server; it is read-only through the API, the submitter sends no value (sending one is refused with `is calculated by the system`) and the form only shows it.
A field has one of the three keys, and does not go with `required`, `unique`, `default`, `min`, `max`, `pattern`, `required_when`, `valid_when` or `multiple`.

| Key | For | Meaning |
|---|---|---|
| `formula` | `number` | Worked out from other fields of the same record: `total: {type: number, formula: "round(qty * price, 0)"}` |
| `rollup` | `number` | Adds up or counts the records of another entity that belong to this one: `sum(claim_line.amount)` or `count(claim_line)` |
| `copy` | `text`, `number`, `date`, `datetime`, `boolean` | Copied once from the record a `reference` field points to: `price: {type: number, copy: "item.unit_price"}` |

The form says how a box is calculated in the labels of the fields and entities.

**The `formula`**

- The operators `+`, `-`, `*`, `/`, parentheses, numbers and the names of `number` or `date` fields, at most 200 characters.
- `round(x, n)` rounds to `n` decimals, `n` from 0 to 9.
- `ends - starts` between two `date` fields gives the number of days; a `date` field is used nowhere else.
- A formula can read another `formula` field declared before it; it cannot read itself.
- A record that lacks a value the formula reads, or that divides by 0, has an empty result.
- The result keeps at most 6 decimals.
- The server works it out again on every create and edit, then stores it in the column; the stored value works in `when`, `required_when`, reports and CSV export like any field.

**The `rollup`**

- The child entity declares `owner_via` pointing back to this entity; `sum` adds up a `number` field of the children, `count` counts them.
- The parent record updates itself when a child line is added, changed, removed or moved; a record with no lines has 0 for both `sum` and `count`.
- A formula of the parent can read the total.
- A parent in a final state, or one that belongs to a record with a process in a final state, keeps the numbers it has.

**The `copy`**

- The value is copied when the record is created and whenever the `reference` field changes to another record; after that it stays even if the source record changes.
- The source field has the same type as the copying field and is not multi-choice.
- The person writing must be able to read the source record, otherwise the write is refused with an error on the `reference` field.
- Records that exist before `copy` is added receive no value.

**Changing a table that has data**

- Adding or changing a `formula` or `rollup`: records that are not closed, and records with no number yet, are worked out again on apply; closed records keep their number.
- Removing the key leaves the stored number as plain data.
- Renaming a field that a formula or a `copy` reads changes them too; the model editor does it on rename.

## The `ui` block

The `ui` block of an entity chooses how it shows on the screen; without it the interface is built in the order of the fields:

```yaml
ui:
  icon: inventory
  menu: {group: Kho, order: 1}
  list: {columns: [code, kind, price], sort: -created_at}
  form:
    groups:
      - {label: Nhận dạng, fields: [code, kind]}
      - {label: Chi tiết, fields: [price, bought_on]}
  hints: {code: "Ba chữ in hoa, dấu gạch ngang, bốn chữ số"}
```

| Key | What it does |
|---|---|
| `icon` | The icon, one of: `description`, `folder`, `inbox`, `person`, `group`, `school`, `assignment`, `event`, `room`, `computer`, `build`, `inventory`, `payments`, `support`, `shield`, `settings`, `list`, `calendar`, `chat`, `local_shipping` |
| `menu.group`, `menu.order` | Groups entities into a menu group and sets the order |
| `list.columns` | The columns of the list, shown in the order given: fields of the entity, or `created_by` (the creator, shown by name), `created_at`, `updated_at`; plus `status`, `assignee` when there is a workflow |
| `list.sort` | A column name; add `-` at the start to sort descending |
| `form.groups` | Splits the form into labelled groups; a field in no group goes into the last group |
| `hints` | A hint line under the input of a field |

**Defaults**

- No `list.sort`: the list opens by `-id`.
- An entity with a workflow: opens by `-updated_at` and shows the column `updated_at`; the `work_item` family also shows the column `assignee`.
- Columns that the user chooses with the Columns button stay in the browser and override the default columns of `ui`; a user who has not chosen sees the columns of the running model version.

**Limits**

- `ui` only chooses among what the interface already has and changes no permission.
- A wrong field, column or icon name: the file is refused with the line and column.
- Changing `ui` is a `SAFE` change, touches no data and can be applied even when the entity still has records in progress.

A complete example is in [`asset_register.yaml`](https://github.com/KhuongSpring/DX-OS/blob/main/backend/dx-engine/src/main/resources/templates/asset_register.yaml).

## Permissions by role

`access` gives each role a level:

| Level | Meaning |
|---|---|
| `all` | Every row, read and write |
| `own` | The rows of the person themselves |
| `read` | Every row, read-only |
| `unit` | The rows of the person's own unit |
| `assigned` | The rows assigned to the person |

`owner_via` lets a child entity follow the owner of its parent entity, across several levels.

A child record without a workflow is also locked with its parent:

- Once the parent is in a final state, no child record or attachment of it can be added, changed or deleted, and no child record can be moved into or out of it (`409`, `RECORD_CLOSED`).
- Across several levels, the nearest record above that has a workflow decides.
- `after_close: add` still lets new records be added, for example a note after a decision; changing, deleting, moving and attaching files stay locked.
- A child record with its own workflow follows its own state.

```yaml
request_note:
  owner_via: request
  after_close: add
```

**Changing `access`**

- It touches no data.
- The plan records each role whose level changes as a line `role: old → new`.
- Each line belongs to one of five kinds:

| Kind | Meaning | Level |
|---|---|---|
| `GRANT_ACCESS` | Granting to a role that had none | `MIGRATION` |
| `WIDEN_ACCESS` | Widening | `MIGRATION` |
| `REVOKE_ACCESS` | Revoking | `SAFE` |
| `NARROW_ACCESS` | Narrowing | `SAFE` |
| `CHANGE_ACCESS` | Changing | `SAFE` |

- The two kinds at `MIGRATION` come with a question naming the role and the entity, because the person who holds the role has the new permission as soon as it is applied; you need `--accept MIGRATION` or a confirmation in the Plan panel.
- Widening or narrowing is judged on two things:
  - The number of rows the role touches: `own` and `assigned`, then `unit`, then `all` and `read`.
  - The write permission: `read` cannot write.
- A change that raises one and lowers the other (like `own` to `read`), or that neither raises nor lowers (like `own` to `assigned`), is recorded as a change.

## Workflow

The `process` block of an entity declares how a record is handled.

| Key | What it does |
|---|---|
| `handler` | The handling role, or a list of roles such as `[MANAGER, SELLER]`; whoever holds one of those roles can handle |
| `editable_in` | The states (one or a list) in which the submitter may edit the record and its lines; details in the `editable_in` section below |
| `family` | A workflow family to start from: `approval`, `work_item` or `reservation`; left empty, you declare the full `states` and `actions` yourself |
| `deadline` | An optional handling deadline: a number with `m` (minutes), `h` (hours) or `d` (days), for example `72h`; add `calendar` to count by a [working calendar](#working-calendars); it may [differ between records](#deadline-by-value-and-by-time) |
| `due_at` | The `datetime` field that is the deadline in a waiting state, for example `{in_use: ends_at}` |
| `escalate` | A list of at most 5 escalation levels counted from the moment a record passes its `deadline` (so the workflow must declare a `deadline` or `due_at`) |
| `states`, `actions` | States and actions written out or overriding the family; the submitter withdraws a record with the action `withdraw: {from: [...]}` |
| `allow_self_decision` | `true` lets the creator of a record decide on it, and edit it outside `editable_in` with `all`, `unit` or `assigned` access |

**General rules**

- The families require a reason when rejecting and returning; a workflow you declare yourself sets `needs_note: true` on each action that needs a reason.
- A record with a workflow cannot be deleted.
- A record that has been decided cannot be edited.
- A record that has been assigned can be handled only by the assignee.
- The `start` action of the `work_item` family assigns a record nobody holds to the person who takes it, when that person can be given the record and can take every handling step still to come; a step with `by_field` leaves the record unassigned.
- The creator of a record cannot decide on it, unless `allow_self_decision: true` is declared.

**`editable_in`**

- Name one state or a list of states; none may be final.
- Outside those states a write by the submitter to the record or its lines is refused `409` (`RECORD_LOCKED`).
- It holds a person whose write access to the record type is just `own`, and the person who created the record unless the process declares `allow_self_decision: true`, even with `all`, `unit` or `assigned` access.
- Anyone else with `all`, `unit` or `assigned` access can still edit; the creator of a line is the creator of the record that holds it.
- Without this key the submitter can edit until the record closes.
- Lines created together with the record are not locked; lines added later follow the lock, including lines with `after_close: add` while the record is not closed.
- The submitter can still withdraw the record.
- An action of the submitter that requires a field through `require` in a state outside `editable_in` needs that field filled beforehand or filled by someone else; `dxos lint` warns about this case.
- Changing this key applies at once, even to open records.

```yaml
process: {family: approval, handler: ACCOUNTANT, editable_in: [returned]}
```

**`escalate`**

- Each level declares `after` (the time after the deadline) and `to` (a role or a list of roles, each of which must be able to read the record).
- For a repeated reminder add `repeat: {every: 12h, times: 3}`; without `repeat` each level sends once.
- For example: `escalate: [{after: 24h, to: MANAGER}, {after: 72h, to: [DIRECTOR], repeat: {every: 12h, times: 3}}]`.
- Escalation writes an `escalated` history row, sends a notification through the webhook of the model and puts the record in the inbox of the receiving role until the record gets a new deadline or is decided; it changes no status, no holder of the record and no one's permission.
- When the service is switched off and on again, only the latest notification that has fallen due is sent.
- A record that enters a new deadline is counted from the start again.

### Declaring or extending a workflow yourself

**States**

- `states` is a map from a state name to `{label, terminal}`.
- `initial` is the state a new record enters; the default is the first declared state.

**Actions**

`actions` is a map from an action name to `{label, from, to, by, role, needs_note, require, when, check, by_field, approvals}`:

| Key | What it does |
|---|---|
| `label` | The button label; left empty, the interface shows the action code |
| `from`, `to` | The state it leaves and the state it reaches; `from` is one state or a list |
| `by` | `handler` (the default) or `owner` |
| `role` | Limits an action of the handler to one role instead of the whole `handler`; this role does not have to be in `handler`. An action without `role` and without `approvals`, including the actions of a process family such as reject and return, can be taken by every role in `handler` (with `by_field` only the person named in the field can) |
| `needs_note` | `true` requires a reason |
| `require` | A list of fields that must have a value before the action can be performed; the web greys the button out and names the missing fields |
| `when` | A condition on the fields of the record (below) |
| `check` | Lets a separate service decide the action (below) |
| `by_field` | The name of a `user` field of the record; only the person in the field takes the action (below) |
| `approvals` | At least two parties that all agree before the record moves: roles or `field:name` (below) |

**Extending a family**

- When there is a `family`, the declared entries override the keys of the workflow template one by one.
- Write `null` to remove a status or an action of the template.

**Reserved names**

- `withdraw` and the status `withdrawn`: declaring `withdraw: {from: [...]}` makes the platform add the status `withdrawn` by itself, and this action is always performed by the submitter.
- The action names `created`, `updated`, `deleted`, `assigned`, `file_added`, `file_removed`, `lines_changed`, `completion_skipped`, `auto_closed`, `overdue`, `due_soon`, `escalated`, `approval`, `check_denied`, `check_unavailable` and `check_skipped`, because the record history uses them for the rows the platform writes; a stored file that already has an action named `approval` keeps running, a new file is refused.

**A valid graph of states**

- Each state that is not final has an action going out, and at least one action going out with no `when`, so a record always has a way forward.
- Every state is reachable from `initial`.
- A final state has no action going out.
- There is at least one final state.

**`auto_close`**

- The time to wait for the submitter before the system performs an action in their place.
- The `work_item` family accepts the short form `auto_close: 7d` (the action `confirm`).
- In other cases write `auto_close: {after: 7d, action: <an action of the submitter>}`.
- The action of `auto_close` must not set `needs_note: true`, because the system does not write a note.
  A file that violates this is refused on checking; a saved version that violates it runs with `auto_close` dropped and a warning (see [Install and operations](../../04_operate/OPERATIONS.md#mô-hình-đã-lưu-không-còn-qua-bộ-kiểm), Vietnamese).

**Examples**

```yaml
process:
  handler: [MANAGER, SELLER]
  states:
    todo: {label: Mới}
    review: {label: Đang xem}
    done: {label: Xong, terminal: true}
  actions:
    take: {from: todo, to: review, role: SELLER}
    finish: {from: review, to: done, role: MANAGER, require: [amount]}
    withdraw: {from: todo}
```

### The `when` condition

- One comparison of a field with a value, written as the string `field operator value`, for example `when: "amount > 5000000"`.
- Or several comparisons joined with `and`, `or`, `not` and parentheses: `when: "amount > 5000000 and (kind == book or kind == pen)"`.
- Operators: `==`, `!=`, `<`, `<=`, `>`, `>=`; the four `<`, `<=`, `>` and `>=` are only for `number` and `date` fields.
- The field is a `number`, `date`, `choice`, `text` or `boolean` field of the entity.
- The value of a `number` is a number, of a `date` is a day `YYYY-MM-DD`, of a `choice` is one of its `options`.
- The action can be performed only when the condition holds for the record at the moment of performing.
- A field without a value meets no comparison, so the `not` of that comparison is true.
- Order of evaluation: `not` before `and`, `and` before `or`; parentheses change the order.
- When joining several comparisons, a value with spaces, parentheses or equal to `and`, `or`, `not` goes in quotes, for example `kind == "Phần mềm"`; a single comparison needs no quotes.
- At most 8 comparisons and parentheses nested at most 3 levels; wrong syntax is refused with the line, column and place of the error.
- `when` is only for actions of the handler, so it cannot be used with `withdraw` and the action of `auto_close`.
- `when: null` removes the condition of an action in a family.
- An action that does not meet the condition returns 409 `ERR_INVALID_STATE` with `data.reason` `CONDITION_NOT_MET`.
- The inbox does not list a record on which the condition blocks every action of the person looking, unless the condition reads a field that their role is named for in `filled_by` or the record has been escalated to their role.

Two actions with mutually exclusive `when` split records by the value of a field; an action without `when` is always the way out:

```yaml
states:
  lead_approved: {label: Chờ giám đốc}
actions:
  lead_approve: {from: submitted, to: approved, role: LEAD, when: "amount <= 5000000"}
  lead_forward: {from: submitted, to: lead_approved, role: LEAD, when: "amount > 5000000"}
  lead_reject: {from: submitted, to: rejected, role: LEAD, needs_note: true}
  approve: {from: lead_approved, to: approved, role: DIRECTOR}
```

### Checking with an outside service, `check`

- `check: <target name>` lets a separate service decide the action before the record changes status.
- The target name is declared in `deploy/webhooks/targets.yml` like the target of `webhook`; a name that is not in the file makes the model refused.
- The service is asked after every rule of the workflow has been met and before the status changes.
- A refused action returns 403 `ERR_ACTION_NOT_ALLOWED` with `data.reason` `CHECK_DENIED` and `data.code` the code that the service returned.
- When the service does not answer or answers wrongly, what happens is decided by the `on_error` of the target; how to declare it and the protocol are in [DX-OS reports to outside systems](../03_integrate/INTEGRATIONS_EN.md#checking-before-a-status-change).
- The automatic closing action of `auto_close` does not ask the service.

### The handler by field: `by_field`

- Only for an action of the handler, which still needs the role of the action; the field only picks one person among the holders of the role.
- The person in the field can take the action; another holder of the role is refused `403` (`NOT_DESIGNATED`); the record shows in their Inbox only when the state has another action they can take.
- With the field empty, or the person disabled or no longer holding the role, every holder of the role can take it, so the record is never stuck; make the field `required: true` to insist on a person.

### Several parties agree: `approvals`

```yaml
approve: {approvals: [ACCOUNTANT, "field:manager"]}
reject: {by_field: manager, needs_note: true}
```

- Each item is a role or `field:` with the name of a `user` field; at least two different items, and not together with `by_field`.
- Each party agrees through this same action; the record moves to `to` when every party has, and each agreement writes an `approval` history row.
- A person agrees once (`409`, `ALREADY_APPROVED`); a person who is no party still awaited is refused `403` (`NOT_A_PARTY`).
- A `field:` party is the person in the field; with the field empty or the person no longer holding the role, a holder of the role of the action stands in.
- Changing the person in the field of a `field:` party clears the agreement of that party; the new person agrees again.
- A change of the record (a field, a file, a line or a `rollup` number) clears the agreements of the other people, who agree again; the person who makes the change keeps their own.
  Saving without a change, and assigning the record, clear none.
- A person who fits several parties agrees for the party named by the field first, so the others can still be met by other people.
- Another action of the same state, such as reject, takes effect at once and clears the agreements given; the agreements are also cleared when the record leaves the state.
- The record page has a **Parties that must agree** section (`GET .../{id}/approvals`), and the button of the action shows only to the people still awaited, except while Keycloak cannot be asked whether the person named in the field still holds the role.
- A person who has agreed does not have the record in the Inbox because of this action.
- The deadline and escalation work by role.

### Changing a workflow that has records

- A workflow that differs from the base template runs on its own BPMN, generated from the declared states and actions when the model is applied.

| Change | Result |
|---|---|
| States, actions (`from`, `to`, `by`, `when`), `deadline`, `calendar`, `allow_self_decision`, completion action | Safe; open records keep the old rules |
| Removing a field, role or unit that the old rules of open records still use | Refused, with the number of records |
| Labels, `role`, `by_field`, `approvals`, `require`, `needs_note`, `check`, `handler`, `editable_in`, `escalate`, `auto_close` | Safe; applies at once, even to open records |
| `booking`, or removing the whole workflow of an entity | Refused while records are open |
| Adding `require` to an action | Safe, but a record waiting in the source state of the action that still lacks that field (empty or only spaces counts as lacking) is refused by the action until it is filled in; the plan names the action, the field and the number of such records in `impacts` |

**Open records finish under the old rules**

- Each record has a `process_version` field: the model version in which the workflow rules last changed before the record was submitted.
- An open record finishes under the rules of that version.
- A record submitted after the change follows the new rules.
- Labels, roles, `require` and the other items that apply at once come from the newest version, so every record sees them.
- A state that only the old rules have still shows with its name, and records in it can still be handled.
- The entity metadata (`GET /api/v1/meta/models/{model}/entities/{entity}`) returns `processVersion` for new records, with the current rules in `process`, and `processVersions` for the rules of older versions that records still refer to.

### Deadline by value and by time

`deadline` also takes a form that follows a choice field:

```yaml
process:
  family: work_item
  handler: TECH
  deadline: {by: priority, values: {high: 4h, low: 3d}, otherwise: 1d}
```

| Key | Meaning |
|---|---|
| `by` | A `choice` field of the record type that takes one value |
| `values` | The time for each option of that field |
| `otherwise` | Required; used when the field is empty or its value is not in `values` |

`due_at` names, for a waiting state, the `datetime` field that is the deadline there instead of `deadline`:

```yaml
process:
  family: reservation
  handler: MANAGER
  deadline: 1d
  due_at: {in_use: ends_at}
  booking: {resource: room, starts: starts_at, ends: ends_at}
```

- With the `due_at` field empty the state counts `deadline`; without `deadline` there is no due time.
- The time read from a field is kept as written; a working calendar only counts lengths of time.
- Changing a field the deadline comes from while the record waits computes the deadline again, counted from the moment the record entered the state.
- Turning a retired model back on does not move a deadline read from a field.
- While open records still run older rules, a field that decides the deadline of those rules cannot be dropped or renamed.
- Overdue, due soon and escalation use this deadline; `escalate` needs either `deadline` or `due_at`.

### Working calendars

`calendars` at the top of the file declares working calendars; a workflow with a `deadline` chooses one with `calendar: <name>`.
A workflow that does not declare `calendar` counts the deadline continuously, day and night.

```yaml
calendars:
  office:
    days: [mon, tue, wed, thu, fri]
    hours: ['08:00-12:00', '13:30-17:30']
    holidays: [2026-12-25]
entities:
  leave_request:
    process: {family: approval, handler: MANAGER, deadline: 2d, calendar: office}
```

| Key | Meaning |
|---|---|
| `days` | The working days of the week (`mon` to `sun`); at least one day is required |
| `hours` | A list of time ranges `HH:MM-HH:MM` in time order, neither touching nor overlapping; `24:00` is only for an end time; without `hours` the whole day is working time |
| `holidays` | A list of days off (`2026-12-25`), at most 1000 days |

**How the deadline is counted**

- Time is in the time zone `Asia/Ho_Chi_Minh`.
- A `deadline` in `m` or `h` counts only through working hours.
- A `deadline` in `d` is that many working days, ending at the same time of day as the start.
- A record that starts waiting outside working hours is counted from the next opening: Friday 16:00 with a deadline of `1d` ends at 16:00 on Monday.
- The deadline of a record (`handle_by`) is computed when the record enters the waiting state, and again only when a field the deadline comes from changes, so changing the calendar does not move the deadline of an existing record.
- `due_soon` and `escalate` still count in ordinary hours from that deadline, so a notification can fall on a day off.

**Changing a calendar**

- Changing the calendar of a workflow, or the hours, working days or days off of a calendar, is a `SAFE` change (`CHANGE_CALENDAR`) and is applied while records are open, like changing `deadline`: open records keep the calendar of their old rules.
- A calendar that no workflow uses is still stored.
- `extends` merges `calendars` by calendar name.

### Booking

`family: reservation` (which can be extended as above) with `booking: {resource, starts, ends, capacity}`.

- A booking that makes the number of concurrent bookings pass the capacity is refused.
- A booking in a final state (completed, rejected, no-show, withdrawn) no longer holds its place.
- An action that takes a booking to the state `no_show` works only from the start of the booking.
  Before then its button is not shown, the API answers `409` with `data.reason` `NOT_STARTED`, and the booking keeps its place.
  Someone who can take only this action sees the booking in the Inbox only from its start, unless it has escalated to a role of theirs.

The app has a calendar view:

- Each entry shows the name of the `resource` record, the name of the booking and the state.
  The name comes from the `text` field called `name`, `title` or `code`, or else from the first `text` field; a resource with no `text` field, or one the viewer cannot read, shows `#` and its record number.
- The calendar opens with only the bookings that still hold a place; click a state label above the calendar to show or hide that state.
  When a state is final in the new rules but still open in earlier ones, only the bookings that hold a place are shown; turn the label off and on again to see the closed ones too.
- A booking someone else has just made appears on a calendar that is already open.
- Drag a booking to change its time; one the viewer may not edit (closed, outside `editable_in`, or someone else's when the role only writes its own records) cannot be dragged.
- The resource picker shows the calendar of a single room or device; dragging over a time range then opens a new form with that resource filled in.
- Viewers only see the bookings their roles can read: an `own` role sees only its own bookings, so to let people see which rooms are taken, give them another role with `read` on the booking entity.
- The calendar loads the bookings of the range being viewed 200 per page, at most 5000.
- A range with more: the calendar says how many are shown out of the total and asks you to switch to a shorter range.

An example is in [`room_booking.yaml`](https://github.com/KhuongSpring/DX-OS/blob/main/backend/dx-engine/src/main/resources/templates/room_booking.yaml).

### Completion actions

`after` gives a list of operations to a final state, for example `after: {approved: [{do: add_to_group, user: created_by, group_from: nhom}]}`.

- The operations run after the transaction is done and are retried on error.
- Available operations: `add_to_group` and `remove_from_group`.
- The Keycloak group must already exist; if it does not, the message can be seen on the Event queue page.
- An empty user or group field: the operation is skipped and the record gets a history row `completion_skipped` with the reason.

An example is in [`itaccess.yaml`](https://github.com/KhuongSpring/DX-OS/blob/main/backend/dx-engine/src/main/resources/templates/itaccess.yaml).

## Print documents

The `documents` key of an entity declares print templates; each template turns a record into a PDF file.

```yaml
documents:
  confirmation:
    label: Giấy xác nhận
    file: giay-xac-nhan-{{id}}
    when: approved
    title: GIẤY XÁC NHẬN
    body:
      - heading: Thông tin chung
      - text: "Xác nhận {{full_name}} đã nộp hồ sơ số {{id}}."
      - fields: [full_name, created_at]
      - signatures: [Người nộp, Cán bộ phụ trách]
```

**Keys of a template**

| Key | Meaning |
|---|---|
| template name | `[a-z][a-z0-9_]*` |
| `label` | The template name on the record screen; no placeholders |
| `file` | The download file name without `.pdf`; accented letters become plain letters, and characters other than letters, digits, `.`, `-`, `_` become `_` |
| `when` | A state or list of states of the workflow that the record must be in to be printed; left out, it prints in every state; an entity without a workflow does not use `when` |
| `title` | Printed in the centre at the top of the first page |
| `body` | A list of blocks, each with exactly one key (the table below) |

**Blocks of `body`**

| Block | Prints |
|---|---|
| `heading` | A bold heading line |
| `text` | Text; each line break is a line of the page and a blank line is a gap |
| `fields` | A table of labels and values for each named field; an empty value prints `—` |
| `lines` | A table of the lines of the record: `{entity: <child entity>, fields: [...], total: [...]}`, 1 to 8 columns |
| `signatures` | One to four signing titles, side by side over a blank space to sign |

**Placeholders `{{name}}`**

- Allowed in `file`, `title`, `heading`, `text` and `signatures`, and replaced by the value of the record.
- A `number` field written `{{name|words}}` is read in Vietnamese words with a capital first letter; the template writes the unit, as in `Bằng chữ: {{total|words}} đồng.`
- The name is a field of the entity, or a column every record has: `id`, `created_by`, `created_at`, `updated_at`; for an entity with a workflow also `status` and `decided_at`.
- `{{created_by}}` prints the name of the record's creator; an account that no longer exists is printed as its id.
- A template has no conditions or expressions, and reads only the record being printed and its lines.

**The `lines` block**

- `entity` is a child entity without a process whose `owner_via` leads to the printed one.
- Lines print in the order they were written; the person printing must be able to read the child entity.
- `total` names `number` columns after the first one; a last row `Cộng` adds up the printed lines.
- Columns share the width equally, and a column with a long word such as an amount is widened.
- When the long words do not fit on the page, only the columns holding them are squeezed and their words split.
- A table prints at most 2000 lines; beyond that the later lines are left out and there is no `Cộng` row.

```yaml
- lines: {entity: request_line, fields: [item, quantity, price], total: [price]}
```

**How values print**

- A number: a dot between groups and a decimal comma, with every decimal, as in `2.100.000,5`; the download file name keeps the number as stored.
- A date: `dd/MM/yyyy`.
- A moment: `dd/MM/yyyy HH:mm` in the time zone of the server.
- `boolean`: `Có` or `Không`.
- A status: by its label; a unit: by the unit label.
- A multiple-choice field: separated by commas.
- A reference field: the name of the record, as the screens show it; a user field: the full name.
  A record the person printing cannot read prints as its id.
- The labels of the columns `id`, `status`, `created_by`, `created_at`, `updated_at` and `decided_at` in a table are `Mã`, `Trạng thái`, `Người tạo`, `Ngày tạo`, `Cập nhật lần cuối` and `Ngày quyết định`.

**Limits**

- At most 10 templates per entity; at most 60 blocks per template; at most 2000 characters per text; at most 50 pages per document.
- `plan` and `apply` refuse a template with a placeholder that is not a field, a state that is not in the workflow, an unknown block or one over the limits, with the line and column.
- Changing a template is a `SAFE` change (`CHANGE_DOCUMENTS`).

**API**

- `GET /api/v1/data/{model}/{entity}/{id}/documents` lists the templates of a record, the file names and whether the record can be printed in its current state.
- `GET /api/v1/data/{model}/{entity}/{id}/documents/{name}` returns the PDF file as an attachment.
- Both are allowed only for someone who can read the record, like the record screen.
- A template outside the allowed states returns 409 with the reason `DOCUMENT_NOT_AVAILABLE`.
- Each print is recorded in `audit_log` (`DOCUMENT_PRINTED`).

## Attachments

A field with `type: file`.

- `required: true` means a file is sent when the record is created ([below](#writing-a-record-with-its-lines-and-files)), and the last file of the field cannot be removed.
- `required_when` asks for a file by condition ([Conditional required](#conditional-required)).
- The `require` of an action can name a file field: a file must be attached first.
- `dxos import` and the MQTT bridge send no files, so they cannot create a record a file is asked of, by `required` or by `required_when`.
- Upload with `POST /api/v1/data/{model}/{entity}/{id}/files`; the permission follows the permission of the record.
- The accepted file types are set with `engine.files.allowed-extensions`; files always download as attachments.
- A RAR file is always refused, even if the extension is changed or the list of file types is empty, because the ClamAV of the project cannot open RAR.
- Each record keeps at most 20 files, set with `engine.files.max-per-record`.

## Writing a record with its lines and files

The **lines** of a record are the records of the child entities without a process whose `owner_via` leads to it.
The create and edit forms on the web have a table for them, and the record page lists them.
A line entity has no menu item of its own; someone who cannot read the parent entity still sees it.

Create and change requests take lines in `_lines`:

```json
{
  "title": "Office supplies",
  "_lines": {
    "request_line": {
      "create": [{"item": "Pen", "quantity": 10}],
      "update": [{"id": 7, "quantity": 2}],
      "delete": [8]
    }
  }
}
```

- Everything is written in one transaction: one bad line and nothing is written, and the problem names its place, such as `_lines.request_line.create.1.item`.
- The parent record adds up its `rollup` totals once, after the last line.
- `required_when` and `valid_when` that read a total, directly or through a `formula`, are judged on it, and the problem names the field of the parent.
- The create and edit forms preview the totals as lines are typed; a total over a `copy` field changes only after the save.
- The process starts after the lines and files are written.
- Each line follows the access, rules and locking of its entity.
- `update` and `delete` apply to a change only; a line not named stays as it is.
- One level of lines, at most 200 in one request.

**The version of a record when its lines change**

- Each save that changes lines raises the `version` of the parent record once: a line added, edited, removed or moved, a file added to or removed from a line, also when it is done from the page of the line.
- An approver or an edit form that opened the record before that gets `409` and has to read the record again.
- Lines of lines raise the `version` of every record above them, up to the nearest one with a process.
- A child record with its own process raises the `version` of the parent only when it changes one of its `rollup` numbers.
- A record created with its lines starts at `version` 0.
- A closed record keeps its `version` when a line is added to it (`after_close: add`).

**History and export**

- Each save that changes lines writes one `lines_changed` entry to the history of the parent record: the lines added, changed (old and new values) and removed, also when a line is edited from its own page.
- Someone who cannot read the line entity gets the entry without its content.
- Creating a record writes no extra entry for the lines that come with it.
- **Export CSV** of the parent list can include one kind of line: one row per line, with the record columns repeated.

**With files**, send `multipart/form-data` to the same address:

- `record` is the JSON above as a string.
- A file of the record is a part named after its field; a file of a new line is `<child entity>.<index in create>.<field>`.
- At most 10 MB per file and 50 MB per request.

## Webhook

`webhook: <target name>` at the top of the file chooses where the record history of the model goes.

- The address and secret of the target are in `deploy/webhooks/targets.yml`, outside git; the template is `deploy/webhooks/targets.example.yml`.
- A model that declares none uses `DXOS_WEBHOOK_URL`.
- A target name that is not in the file means the model cannot be applied.
- Each target has `format: json` (the default) or `format: chat`.
- The message of an `escalated` row also has `level` (the level, from 1) and `round` (the reminder round, from 0); the chat message names the receiving role.

## Changing a model that already has data

| Task | How |
|---|---|
| Rename a field and keep its data | Declare `renamed_from` with the old name |
| Add a required field to a table that already has rows | Set `default` to fill in a value; a multiple-choice field takes a list; when every record is closed no `default` is needed, and the field stays empty in those records |
| Add or tighten a rule, remove a choice | Correct the records that are not closed, then apply; closed records keep their values ([Value constraints](#value-constraints)) |
| Change the type of an existing field (even from one to several choices or records) | Refused; add a new field instead of changing the type |
| Add a key that is unique across several fields | The plan is at level `MIGRATION`; refused when rows already repeat, with the number of rows |
| Rename a field that has `min`, `max` or `pattern` | The data stays and its constraints are renamed too |

The plan also names the actions, roles, screens and printed documents that a change reaches, to read before applying ([`API`](../03_integrate/API_EN.md), `affected`).

Preview, apply, rollback and the related commands are in [Install and operations](../../04_operate/OPERATIONS.md#cài-đặt-và-lệnh-dxos) (Vietnamese) and [API](../03_integrate/API_EN.md).

## Retiring and removing a model

Two steps, both done by an administrator in the Models tab of the Console, through the API or with `dxos`.

| Action | Result |
|---|---|
| Retire (`retire`) | Stays readable; writes and new versions are refused with `409` (`MODEL_RETIRED`); background jobs skip the model; its records are not among the waiting ones in the inbox; the Console opens its file read only |
| Reopen (`reopen`) | Takes writes again; the time of the pause does not count against the deadline, the escalations and `auto_close` of the records still open; a record whose deadline moves gets a new `version`, so a form opened earlier answers `409`; a record already overdue before the pause may still get an overdue notice once the new deadline passes |
| Remove (`remove`) | Deletes the data, workflow, attachments, client, roles, external applications and open drafts |

Removing:

- Works from a running or a retired model; the model name must be typed.
- In the Console, the remove button is only on the card of a retired model.
- Is refused on a running model while records are still open; the answer counts them per entity.
- A retired model is removed even with records still open; the dialog says how many go with it.
- Keeps the record history, the audit log and the stored versions.
- A failing step stops the removal; `resume` finishes it, `abandon` is refused.
- Applying the same name again goes on counting versions, record codes and ids.
- The `MODEL_REMOVED` message goes to the default webhook target.

> [!WARNING]
> Removing cannot be undone; export what you need with `dxos archive` first.

```bash
dxos model retire <model>
dxos model reopen <model>
dxos model remove <model>
```

## Trial runs and test scenarios

A trial run builds a draft as a temporary copy so that you can call its operations as a role before applying.

| Action | Result |
|---|---|
| Trial run | Builds the copy with no account, Keycloak role or webhook; removed after 30 idle minutes, when ended, or when the backend restarts |
| Try as a role | Pick the role, create records with a form and press actions; suggested steps come from the scenario, else from the process; JSON calls sit under the advanced section |
| Run a scenario | Runs the steps of the scenario, then removes the copy; reports each passed step, or the failed one with what was expected and what came |

- A role plays as the person who holds it in every unit.
  A role whose rows follow their creator or assignee (`own`, `assigned`), or that both creates and handles records and may not decide on its own, also has a second person, `ROLE#2`.
  A role whose rows follow the unit (`unit`) also has one person per unit, `ROLE@UNIT`, when the model has two units or more.
  Each person has a distinct simulated identity in the copy, not a login account, so you can check that one person does not see the records of another and that work passes between two people.
- Only an administrator runs a trial; at most three copies are open at once.
- Opening one more closes the oldest of the same person.
- The real records, history, event queue, webhooks and audit are not touched; only an action with `check` still asks the real service, with the name of the copy as the model.
- The file fields of the records and lines created in the copy count as filled.
- A refused call in the copy answers with the status of the real API: `400` for invalid data, `403` for no permission, `404` for a record out of reach, `409` for a wrong status or an old `version`, `503` when the service of `check` does not answer.
- Creating a record in the copy answers `201`.
- A model name that starts with `dxtrial_` is refused.

### Test scenarios

A scenario is an [Arazzo](https://spec.openapis.org/arazzo/v1.0.1.html) 1.0 file (Apache-2.0) named `<model>.arazzo.yaml`.
Save it with a draft in the Console or the API, or run it from a file with `dxos model test`.
The scenario is kept with each version of the model:

| Action | Scenario |
|---|---|
| Apply a draft | Goes into the new version; a draft whose scenario was emptied gives a version with none |
| Apply a file with the CLI or API | The one of the running version is kept; `--scenario` replaces it |
| Change only the scenario | Written to the running version, no new version |
| Start a draft of a running model | Takes the one of the running version |
| Roll back | Takes back the scenario of that version |
| Use a template | Comes along into the draft |

The Console has three ways to write one without Arazzo:

| Way | Result |
|---|---|
| **Make from the process** | The way to the end, flows through every other action (withdraw and resubmit included) a refused role, and the second person of the creating role and an officer of another unit refused when rows belong to a person or a unit; what it cannot fill is named |
| Step list | Pick the role, the action, the expected result and the status afterwards |
| **Save this trial as a scenario** | The calls made in the trial run, with those refused for permission, a record out of reach or a wrong status |

For a draft with a scenario the Console runs it before applying and stops when it fails (can be unticked).
The templates that have a process come with one in the `scenarios` folder of the template library.

```yaml
arazzo: 1.0.1
info: {title: Ticket flow, version: 1.0.0}
sourceDescriptions:
  - {name: api, url: ./openapi.json, type: openapi}
workflows:
  - workflowId: handled
    steps:
      - stepId: open
        operationId: createTicket
        x-dxos-role: REQUESTER
        requestBody: {payload: {title: Printer jammed}}
        successCriteria:
          - condition: $statusCode == 201
        outputs: {id: $response.body#/data/id}
      - stepId: start
        operationId: actionTicketStart
        x-dxos-role: AGENT
        parameters:
          - {name: id, in: path, value: $steps.open.outputs.id}
        successCriteria:
          - condition: $response.body#/data/status == 'in_progress'
```

| Supported | Note |
|---|---|
| `operationId` | An operation id of the API the model generates (see `/api/v1/meta/models/{model}/openapi`) |
| `x-dxos-role` | The role or person (`REQUESTER`, `REQUESTER#2`, `OFFICER@SCIENCE`) played at a step or for the whole workflow; required |
| `parameters` | `in: path` for `id`, `in: query` for the filters of a list |
| `requestBody.payload` | JSON; a value may be an expression |
| `successCriteria` | `type: simple`: compare with `==`, `!=`, `<`, `<=`, `>`, `>=`, joined by `&&` and `\|\|`; a step with none needs a `2xx` status |
| `outputs` | Values taken from the answer for later steps |
| Expressions | `$inputs.<name>`, `$steps.<step>.outputs.<name>`, `$statusCode`, `$response.body#/<JSON pointer>` |

> [!NOTE]
> Anything outside the table (`operationPath`, `onSuccess`, `onFailure`, `workflowId` in a step, `jsonpath`, `regex`, an `asyncapi` source) is refused with its line and column, never skipped.

> [!WARNING]
> When the service of `check` does not answer, the step proves nothing, so it fails even though a broad condition such as `$statusCode != 200` holds.
> To test the outage itself, name it: `$statusCode == 503`.

```bash
dxos model test <model file> <scenario file>
dxos apply <model file> --scenario <scenario file>
dxos model export <model> --out <directory>
```

`dxos model export` writes `<model>.yaml` and `<model>.arazzo.yaml` of the running version.


## Letting agents read records

The key `ai.agents` lets the agent of each person read the records of a type; without it agents do not see that type, except lines of a type that is open.

```yaml
entities:
  return_request:
    ai:
      agents: read
```

- An agent reads exactly the records that its owner can see, no more.
- What an agent reads is sent to the AI service each person uses; DX-OS has no control over what happens after that.
  Do not declare this key on a record type with sensitive fields.
- Lines (`owner_via`) follow the record they belong to, at every level; declaring the key on a line is refused.
- A field that points to a type that is not open shows agents only the id.
- `rollup` and `copy` fields belong to the open record itself, so agents read them even when the value comes from a type that is not open.
- `ai` needs at least one of the keys `agents` and `tasks`.
  To switch off the only key, remove the whole `ai`; a file that uses `extends` writes `ai: null`.

**Letting agents prepare**

The value `prepare` includes `read`, and lets an agent prepare work for its owner to submit.

```yaml
entities:
  return_request:
    ai:
      agents: prepare
```

- An agent can prepare three things: a new record with its lines, a change of fields, and a step of the process with its note.
- What was prepared reaches the record only when that person looks and submits.
- An agent prepares only what that person could do, by the same roles, units and rules of the model.
- Each one carries its grounds: the fields or records the proposal rests on.

**In the plan**

| Kind | Meaning | Level |
|---|---|---|
| `OPEN_AGENTS` | Opened to agents, or raised from `read` to `prepare` | `MIGRATION`; `SAFE` for a newly added entity |
| `CLOSE_AGENTS` | No longer open, or lowered from `prepare` to `read` | `SAFE` |

- Each entity has its own line, including lines that change with the record they belong to.
- When more is opened the plan asks a question naming the entities and where the content goes, and says which referenced types are not open.
  Opening `prepare` adds a question about what agents prepare.
- The `MIGRATION` level needs `--accept MIGRATION` or a confirmation in the Plan panel, because it takes effect as soon as it is applied.

## Business assistant tasks

Each entity declares one to eight tasks under `ai.tasks`; the key is the task name.

```yaml
ai:
  tasks:
    classify_kind:
      label: Gợi ý loại hồ sơ
      classifier: onestop
      input_fields: [reason]
      output_field: kind
```

| Key | Meaning |
|---|---|
| `classifier` | Required; matches `^[a-z][a-z0-9_]{0,39}$`; the name of a weights file that the assistant has loaded |
| `input_fields` | Required; only `text` fields, in the order used in training |
| `output_field` | Required; a single-choice `choice` field whose set of choices equals the business label set of the classifier |
| `label` | The default is the task name |

- The assistant has `onestop`, `support` and `clinic` ready; for other businesses, follow the [guide to adding a classifier](https://github.com/KhuongSpring/DX-OS/blob/main/tools/classifier/README.md#thêm-bộ-phân-loại-cho-nghiệp-vụ-mới) (Vietnamese).
- The output field of a task must not be used to grant group membership.
- Declaring a task grants no extra permission; the person confirming still needs permission to edit the record.
- Adding, editing or removing a task shows in the plan with the kind `CHANGE_AI_TASKS`.

**Reviewing record types in the Inbox**

- When the assistant has loaded the weights for the task, the **Review record classifications** button reviews up to 25 eligible records on the page per round, through `POST /assistant-api/v1/me/reviews`.
- A record whose value differs from the suggestion is marked **Needs review**, with the suggested value and the phrase it relied on.
- Clicking the **Needs review** mark opens the assistant block on the detail page and creates a suggestion for the matching task so that the user can check and confirm it.
- The assistant service runs in full mode, see [`assistant/README.md`](https://github.com/KhuongSpring/DX-OS/blob/main/assistant/README.md) (Vietnamese).
