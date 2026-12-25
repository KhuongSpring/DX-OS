# Generate a client library from OpenAPI

Each running model has its own OpenAPI document, written from the model file itself.

- Feeding that document to a code generator gives a client library for the language of your application.
- The library has types and ready calls for each entity and action.
- DX-OS does not ship this tool; you run it yourself when you need it.

## Get the OpenAPI document

```bash
curl -s "$DXOS_BASE_URL/api/v1/meta/models/order_approval/openapi" \
  -H "Authorization: Bearer $TOKEN" -o openapi.json
```

- Get `$TOKEN` as in [Authentication](./AUTH_EN.md); every registered role of the model can read it.
- The document is OpenAPI 3.0.1, declares `bearerAuth` (JWT), and holds the data and action paths of that model.
- The options, `min`, `max` and `pattern` of a field are in the schemas of a write; the read schema of an entity whose records close leaves them out, as a closed record also keeps values the current rules no longer accept.
- The document follows the running model: apply a new model, then get it again and generate the library again.
- The common specification of the core is at `GET /v3/api-docs`; a snapshot of it is on this site as [`openapi.json`](pathname:///openapi.json).

## Generate the code

OpenAPI Generator (Apache-2.0) reads the document and writes a library for many languages.

> [!NOTE]
> It needs Java 11 or later; the first time, `npx` downloads the jar of the tool from Maven Central.

```bash tab="Python"
npx @openapitools/openapi-generator-cli generate \
  -i openapi.json -g python -o client-python
```

```bash tab="TypeScript"
npx @openapitools/openapi-generator-cli generate \
  -i openapi.json -g typescript-fetch -o client-ts
```

```bash tab="Java"
npx @openapitools/openapi-generator-cli generate \
  -i openapi.json -g java -o client-java
```

The full list of languages: `npx @openapitools/openapi-generator-cli list`.

## Use the library

The library takes care only of the types and the calls; getting a token stays with your application:

- Get a token as in [Authentication](./AUTH_EN.md) and give it to the `bearerAuth` setting of the library.
- A token lives for 300 seconds, so keep it where it can be fetched again when it expires.
- Send an `Idempotency-Key` for calls that create a record and for actions ([see](./DATA_EN.md#the-key-against-duplicates)).

An example with the Python library just generated (run against a local install; the model `order_approval`):

```bash
pip install ./client-python
```

```python
import os
import openapi_client

config = openapi_client.Configuration(host=os.environ["DXOS_BASE_URL"], access_token=token)
with openapi_client.ApiClient(config) as client:
    api = openapi_client.DataApi(client)
    page = api.list_order_request(size=2)
    print(page.data.items[0].title)
```

The functions are named `<work>_<entity>`, such as `list_order_request`, `create_order_request` and `action_order_request_approve`.

> [!NOTE]
> The generated library belongs to your application, not to DX-OS.
> Keep it out of the DX-OS repository and generate it again when the model changes.

## Read next

- [API](./API_EN.md): the paths of the core.
- [Error codes and rate limits](./ERRORS_EN.md): how to handle errors in the library.
