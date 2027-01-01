# Webhook: get told when a record changes

DX-OS sends every change of a record to your web address as a signed JSON `POST`.

> [!NOTE]
> This page is the step-by-step guide to receiving webhooks.
> The full specification (targets, the chat format, checking before a state change, the data lake) is in [DX-OS reports to outside systems](./INTEGRATIONS_EN.md).

## Turn webhooks on

Set the receiving address and the secret in `deploy/.env`, then recreate the backend:

```bash
DXOS_WEBHOOK_URL=http://host.docker.internal:18765/hook
DXOS_WEBHOOK_SECRET=<a long random string>
```

```bash
cd deploy && docker compose up -d backend && docker compose restart apisix
```

> [!TIP]
> The address for an application on the same machine or outside Docker, several targets and chat targets (Mattermost, Slack) are in [DX-OS reports to outside systems](./INTEGRATIONS_EN.md#event-webhooks).

## The message

Each request has `Content-Type: application/json`, the header `X-Dxos-Event-Id` and (when there is a secret) `X-Dxos-Signature`.
This is a real message when a new order is created:

```json
{
  "eventId": 202,
  "model": "order_approval",
  "entity": "order_request",
  "recordId": 8,
  "action": "created",
  "fromStatus": null,
  "toStatus": "submitted",
  "actor": "673a753f-b8d7-4811-be58-4e67124d2c65",
  "actorName": "service-account-dxos-app-order_approval-requester",
  "prepared": null,
  "at": "2026-12-14T07:52:09.430771Z",
  "webUrl": "http://localhost:9080/order_approval-order_request/8/show",
  "schemaVersion": 1,
  "hash": "5d161d142644d7e3c87cd7b9d0a6364a1ff0913e31627d44e53bc88aa2513a52"
}
```

The message holds no record content, notes or file names; when you need them, call the API with the token of your role.
The fields `eventId`, `hash`, `action` and `schemaVersion` are described in [DX-OS reports to outside systems](./INTEGRATIONS_EN.md#event-webhooks).

## Check the signature

`X-Dxos-Signature` is `sha256=` and the hex string of the HMAC-SHA256 of the exact body received, with `DXOS_WEBHOOK_SECRET` as the key.
The receiver computes it again on exactly the bytes it received (do not parse and write the JSON again), compares with a constant-time function, and returns `401` when they differ.

## Receive and drop repeats

A receiver that returns `2xx` within 5 seconds is done.
A line can arrive twice, so the receiver drops repeats by `eventId` (the header `X-Dxos-Event-Id`) and still returns `2xx` for a repeat.
Each example below checks the signature, skips a repeat and prints a new message; run it with `DXOS_WEBHOOK_SECRET` set in the environment.

```python tab="Python"
import hashlib
import hmac
import json
import os
from http.server import BaseHTTPRequestHandler, HTTPServer

SECRET = os.environ["DXOS_WEBHOOK_SECRET"].encode()
seen = set()


class Hook(BaseHTTPRequestHandler):
    def do_POST(self):
        body = self.rfile.read(int(self.headers.get("Content-Length", 0)))
        expected = "sha256=" + hmac.new(SECRET, body, hashlib.sha256).hexdigest()
        if not hmac.compare_digest(expected, self.headers.get("X-Dxos-Signature", "")):
            self.send_response(401)
            self.end_headers()
            return
        event_id = self.headers["X-Dxos-Event-Id"]
        if event_id not in seen:  # a message can arrive twice
            seen.add(event_id)
            print(json.dumps(json.loads(body)), flush=True)
        self.send_response(204)
        self.end_headers()


HTTPServer(("0.0.0.0", 18765), Hook).serve_forever()
```

```javascript tab="Node.js"
import { createHmac, timingSafeEqual } from "node:crypto";
import { createServer } from "node:http";

const secret = process.env.DXOS_WEBHOOK_SECRET;
const seen = new Set();

createServer((request, response) => {
  const chunks = [];
  request.on("data", (chunk) => chunks.push(chunk));
  request.on("end", () => {
    const body = Buffer.concat(chunks);
    const expected = "sha256=" + createHmac("sha256", secret).update(body).digest("hex");
    const given = String(request.headers["x-dxos-signature"] ?? "");
    if (given.length !== expected.length || !timingSafeEqual(Buffer.from(given), Buffer.from(expected))) {
      response.writeHead(401).end();
      return;
    }
    const eventId = request.headers["x-dxos-event-id"];
    if (!seen.has(eventId)) { // a message can arrive twice
      seen.add(eventId);
      console.log(JSON.parse(body));
    }
    response.writeHead(204).end();
  });
}).listen(18766);
```

```java tab="Java"
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public class Receiver {
    public static void main(String[] args) throws Exception {
        var secret = System.getenv("DXOS_WEBHOOK_SECRET").getBytes(StandardCharsets.UTF_8);
        Set<String> seen = ConcurrentHashMap.newKeySet();
        var server = HttpServer.create(new InetSocketAddress(18767), 0);
        server.createContext("/hook", exchange -> {
            try {
                var body = exchange.getRequestBody().readAllBytes();
                var mac = Mac.getInstance("HmacSHA256");
                mac.init(new SecretKeySpec(secret, "HmacSHA256"));
                var expected = "sha256=" + HexFormat.of().formatHex(mac.doFinal(body));
                var given = exchange.getRequestHeaders().getFirst("X-Dxos-Signature");
                if (given == null || !MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), given.getBytes(StandardCharsets.UTF_8))) {
                    exchange.sendResponseHeaders(401, -1);
                    return;
                }
                if (seen.add(exchange.getRequestHeaders().getFirst("X-Dxos-Event-Id"))) { // a message can arrive twice
                    System.out.println(new String(body, StandardCharsets.UTF_8));
                }
                exchange.sendResponseHeaders(204, -1);
            } catch (Exception e) {
                exchange.sendResponseHeaders(500, -1);
            } finally {
                exchange.close();
            }
        });
        server.start();
    }
}
```

```php tab="PHP"
<?php
$secret = getenv("DXOS_WEBHOOK_SECRET");
$body = file_get_contents("php://input");
$expected = "sha256=" . hash_hmac("sha256", $body, $secret);
$given = $_SERVER["HTTP_X_DXOS_SIGNATURE"] ?? "";
if (!hash_equals($expected, $given)) {
    http_response_code(401);
    exit;
}
$eventId = $_SERVER["HTTP_X_DXOS_EVENT_ID"];
$file = sys_get_temp_dir() . "/dxos-event-" . preg_replace("/\D/", "", $eventId);
if (!file_exists($file)) { // a message can arrive twice
    touch($file);
    error_log($body);
}
http_response_code(204);
```

Each example was tried:

| Case | Result |
|---|---|
| A correct signature | `204` |
| The same `eventId` sent again | `204`, but nothing is printed the second time |
| A wrong or missing signature | `401` |

The Python example was also tried with a real backend: creating an order made the message above arrive within a few seconds.

## When delivery fails

- When the receiver returns anything other than `2xx`, or takes more than 5 seconds, the message is sent again.
- How retries work, the queue, the order of delivery and getting back messages you missed are in [DX-OS reports to outside systems](./INTEGRATIONS_EN.md#event-webhooks).

## Read next

- [DX-OS reports to outside systems](./INTEGRATIONS_EN.md): targets, chat, checking before a state change, tamper-evident history.
- [Authentication](./AUTH_EN.md): get a token to call the API when you need the record content.
