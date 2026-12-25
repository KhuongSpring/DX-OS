# Data API: list, filter, create and edit records

`/api/v1/data/{model}/{entity}` is the path of the records of a model: list, create, view, edit, delete and the actions of the workflow.

- The error codes are in [Error codes and rate limits](./ERRORS_EN.md) and how to get a token is in [Authentication](./AUTH_EN.md).
- The fields and actions of each model are in its own OpenAPI document (`GET /api/v1/meta/models/{model}/openapi`).
- The examples below run on the order approval application `order_approval`.

## List

`GET /api/v1/data/{model}/{entity}` returns in `data`:

```json
{
  "items": [ { "id": 1, "status": "approved" } ],
  "page": 0,
  "size": 2,
  "totalElements": 1,
  "totalPages": 1
}
```

| Parameter | What it does |
|---|---|
| `page`, `size` | Pages count from 0; `size` is at most 200, and a larger one becomes 200 |
| `sort`, `order` | The field to sort by, and `asc` or `desc` |
| `filter.<field>[.<operator>]` | Filter by one field, for example `filter.status=approved` |
| `q` | The words to look for |

Operators by type of field:

- A `boolean` field compares only for equality.
- A `date` field compares for equality and has `gte` and `lte`, for example `filter.date.gte=2026-01-01`.
- A multiple-choice field and a `reference` field to several records accept only `contains`, for example `filter.friends.contains=12` with the id of a record.

`q` is the words to look for:

- Every word must be present, ignoring case and accents, in at least one `text`, `code` or single-choice `choice` field of the entity.
- Up to 8 words and 200 characters; error `400` when the entity has no such field.
- It matches only text normalized to NFC; a query with `q` is cut after 10 seconds.

## Values and time

- A moment is UTC time in ISO 8601 with `Z`, for example `2026-12-14T07:50:27.392854Z`.
- A `date` field is `YYYY-MM-DD`; a `boolean` field is `true` or `false`; a multiple-choice field is an array of strings; a `reference` field to several records is an array of ids, at most 200.
- A `formula`, `rollup` or `copy` field is read-only: the record comes back with the value the server worked out, and a value that is sent is refused.
- A record comes back with `webUrl`, the page of the record on the web interface ([see](./EXTENSIONS_EN.md#links-to-the-dx-os-web-interface)); it is absent when you run `dxos start --core`.

## Create a record with lines and files

- The lines of a record (child records with no workflow) go along in `_lines`: at most 200 lines a request, all written in one transaction.
- Files that go along are sent as `multipart/form-data` to the same address, with `record` as the JSON string.
- The full shape is in [Writing a record with its lines and files](../02_build/MODEL_EN.md#writing-a-record-with-its-lines-and-files).

## Edit a record

- An edit takes the `version` and `modelVersion` that were read.
- A record that has changed gives `409` with `ERR_CONCURRENT_MODIFICATION`, even when the value does not change.
- A model that has changed gives `409` with `data.reason` of `MODEL_VERSION_CHANGED`.
- On either of these two errors, read the record again, then edit.
- A model can limit the states in which the submitter edits (`409` with `RECORD_LOCKED`) and the roles that fill a field (`403` with `FIELD_ROLE_ONLY`); reading the record again does not clear these two.

> [!WARNING]
> The status changes only through the actions of the workflow (`.../{id}/actions/<name>`); never edit the `status` field directly.

## The key against duplicates

Creating a record and actions take the header `Idempotency-Key`: 1 to 128 characters of `A-Za-z0-9._:-`.

- Sending again with the same key and the same content returns the first answer with the header `Idempotent-Replayed: true`, and does nothing again.
- The same key with a different request (different content or target) gives `409` with `data.reason` of `IDEMPOTENCY_KEY_REUSED`.
- A key of the wrong form gives `400`.
- A rejected request does not keep its key.
- The key belongs to the sender and is kept for 24 hours.

Use one key for each thing that must happen exactly once, for example the order number of your application, so that you can send again after a network failure without creating a second record.

## Read next

- [Error codes and rate limits](./ERRORS_EN.md)
- [API](./API_EN.md): the other paths of the core.
