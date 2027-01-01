# Error codes and rate limits

Every response of the API is wrapped in the same frame, and an error has a stable `errorCode` so an application handles it by code, not by the wording of `message`.

- Paging, filtering and the key against duplicates are in the [Data API](./DATA_EN.md).
- The examples below are real responses of the order approval application `order_approval` running on a local machine.

## The response frame

```json
{
  "success": false,
  "message": "title: is required",
  "data": { "title": "is required" },
  "timestamp": "2026-12-14T07:50:43.615754026Z",
  "errorCode": "ERR_VALIDATION"
}
```

- `success` is `true` when the call works, and then `data` is the result.
- `errorCode` exists only on an error; handle the error by this field.
- `data` of an error may hold detail: an error for each field, or a `reason` that says why.
- `timestamp` is UTC time in ISO 8601.

## Status codes and `errorCode`

| HTTP | `errorCode` | When | What the application should do |
|---|---|---|---|
| 400 | `ERR_VALIDATION` | A required field is missing or a value breaks a rule; `data` is `{ "<field>": "<reason>" }` | Fix the data and send again |
| 400 | `ERR_BAD_REQUEST` | The body is missing or unreadable, or a parameter has the wrong type | Fix the request |
| 400 | `ERR_MODEL_INVALID` | The model file has errors when applied; `data` lists each error | Fix the model file |
| 401 | `ERR_UNAUTHENTICATED` | No token, or a wrong or expired one; the API gateway adds `WWW-Authenticate: Bearer realm="dxos"` | Get a new token and call again |
| 403 | `ERR_FORBIDDEN` | The role of the client may not do this | Use the client of the right role; do not retry the same call |
| 403 | `ERR_ACTION_NOT_ALLOWED` | The role may not do this action of the workflow; `data.reason` says why, for example `HANDLER_ONLY`; writing a field that the model reserves for other roles is `FIELD_ROLE_ONLY`; choosing a unit outside the units of the caller is `UNIT_OUT_OF_REACH`; or `CHECK_DENIED` when the service that checks before a state change refuses ([see](./INTEGRATIONS_EN.md#checking-before-a-status-change)) | Use the client of the handling role; for `FIELD_ROLE_ONLY`, use a client with a role listed in the field's `filled_by`; for `UNIT_OUT_OF_REACH`, choose a unit of the caller, or ask an administrator to add the caller to that unit |
| 404 | `ERR_NOT_FOUND` | No such record, model or path | Check the id and path |
| 405 | `ERR_METHOD_NOT_ALLOWED` | The path does not take this method | Change the method |
| 409 | `ERR_INVALID_STATE` | The record is not in a state for this action (`data.reason` is `WRONG_STATE`), or the record, or the record it belongs to, is closed and cannot be written (`RECORD_CLOSED`), or the submitter, or the creator of the record, writes outside the `editable_in` states of the workflow (`RECORD_LOCKED`), or the last file of a field that is required, by `required_when` too, is removed (`FILE_REQUIRED`), or the `Idempotency-Key` was used for another request (`IDEMPOTENCY_KEY_REUSED`), or what an agent prepared was already used (`PREPARATION_USED`) or is for something else (`PREPARATION_FOR_ANOTHER`), or 50 of them wait already (`TOO_MANY_PREPARATIONS`), or the model changed (`MODEL_VERSION_CHANGED`), or the model is retired and cannot be written (`MODEL_RETIRED`), or a record that other records still list in a field of several records is deleted (`STILL_REFERENCED`), or a booking has not reached the start its action waits for (`NOT_STARTED`) | Read the record again; use a new key for a new request; for `NOT_STARTED`, call again from the start of the booking |
| 409 | `ERR_CONCURRENT_MODIFICATION` | Someone edited the record or one of its lines before you or at the same moment | Read the record again, then edit |
| 413 | `ERR_PAYLOAD_TOO_LARGE` | The attachment is too large | Send a smaller file |
| 415 | `ERR_UNSUPPORTED_MEDIA_TYPE` | The `Content-Type` is not supported | Send `application/json`, or `multipart/form-data` when files go along |
| 429 | `ERR_TOO_MANY_REQUESTS` | Calls passed the limit; the header `Retry-After` (seconds) is set | Wait that many seconds and call again |
| 500 | `ERR_INTERNAL` | An unexpected error in the backend | Try again later; tell the administrator if it repeats |
| 503 | `ERR_SCAN_UNAVAILABLE`, `ERR_CHECK_UNAVAILABLE` | The malware scanner or a checking side does not answer | Try again later |

An example of the `403` error when the submitter tries to approve:

```json
{
  "success": false,
  "message": "Only APPROVER can do this",
  "data": { "reason": "HANDLER_ONLY" },
  "errorCode": "ERR_ACTION_NOT_ALLOWED"
}
```

Each model has its own table of errors for each path in its OpenAPI document (`GET /api/v1/meta/models/{model}/openapi`).

## Rate limit

Passing the limit gives `429`:

- From the backend: `ERR_TOO_MANY_REQUESTS` and the header `Retry-After`.
- From the gateway: `X-RateLimit-Limit`, `X-RateLimit-Remaining` and `X-RateLimit-Reset`.

> [!TIP]
> Wait for `Retry-After` instead of calling again at once.
> The thresholds, how calls are counted and how to turn it off for load tests are in [Monitoring and logs](../04_operate/MONITORING_EN.md).

## Read next

- [Authentication](./AUTH_EN.md): get a token and handle `401`.
- [Data API](./DATA_EN.md): paging, filters, the key against duplicates.
- [Frequently asked questions](../01_start/FAQ_EN.md).
