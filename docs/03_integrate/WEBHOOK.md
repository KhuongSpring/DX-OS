# Webhook: nhận báo khi hồ sơ đổi

Mỗi thay đổi của hồ sơ được DX-OS gửi tới địa chỉ web của bạn bằng một `POST` JSON có chữ ký.

> [!NOTE]
> Trang này là hướng dẫn nhận webhook từng bước.
> Đặc tả đầy đủ (đích, định dạng chat, kiểm tra trước khi chuyển trạng thái, hồ dữ liệu) ở [DX-OS báo ra hệ thống ngoài](./INTEGRATIONS.md).

## Bật webhook

Đặt địa chỉ nhận và bí mật trong `deploy/.env`, rồi tạo lại backend:

```bash
DXOS_WEBHOOK_URL=http://host.docker.internal:18765/hook
DXOS_WEBHOOK_SECRET=<một chuỗi dài, ngẫu nhiên>
```

```bash
cd deploy && docker compose up -d backend && docker compose restart apisix
```

> [!TIP]
> Địa chỉ cho ứng dụng cùng máy hoặc ở ngoài Docker, nhiều đích và đích chat (Mattermost, Slack) ở [DX-OS báo ra hệ thống ngoài](./INTEGRATIONS.md#webhook-sự-kiện).

## Thông điệp

Mỗi yêu cầu có `Content-Type: application/json`, header `X-Dxos-Event-Id` và (khi có bí mật) `X-Dxos-Signature`.
Đây là thông điệp thật khi một đơn mới được tạo:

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

Thông điệp không có nội dung hồ sơ, ghi chú hay tên tệp; cần thì gọi API bằng token của vai của bạn.
Các trường `eventId`, `hash`, `action` và `schemaVersion` nói ở [DX-OS báo ra hệ thống ngoài](./INTEGRATIONS.md#webhook-sự-kiện).

## Kiểm tra chữ ký

`X-Dxos-Signature` là `sha256=` và chuỗi hex của HMAC-SHA256 trên nguyên văn nội dung nhận được, khóa là `DXOS_WEBHOOK_SECRET`.
Bên nhận tính lại trên đúng các byte nhận được (không đọc rồi ghi lại JSON), so bằng hàm so sánh thời gian không đổi, và trả `401` khi khác nhau.

## Nhận và khử trùng

Bên nhận trả `2xx` trong 5 giây là xong.
Một dòng có thể đến hai lần, nên bên nhận khử trùng theo `eventId` (header `X-Dxos-Event-Id`) và vẫn trả `2xx` cho lần lặp.
Mỗi ví dụ dưới đây kiểm chữ ký, bỏ qua lần lặp và in thông điệp mới; chạy với `DXOS_WEBHOOK_SECRET` đặt trong môi trường.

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

Mỗi ví dụ đã được thử:

| Trường hợp | Kết quả |
|---|---|
| Chữ ký đúng | `204` |
| Gửi lại cùng `eventId` | `204`, nhưng không in lần hai |
| Chữ ký sai hoặc thiếu | `401` |

Ví dụ Python còn được thử với backend thật: tạo một đơn thì thông điệp ở trên đến trong vài giây.

## Khi gửi lỗi

- Bên nhận trả kết quả khác `2xx` hoặc quá 5 giây thì thông điệp được gửi lại.
- Cách thử lại, hàng đợi, thứ tự giao và việc lấy lại thông điệp đã lỡ ở [DX-OS báo ra hệ thống ngoài](./INTEGRATIONS.md#webhook-sự-kiện).

## Đọc tiếp

- [DX-OS báo ra hệ thống ngoài](./INTEGRATIONS.md): đích, chat, kiểm tra trước khi chuyển trạng thái, lịch sử chống sửa.
- [Xác thực](./AUTH.md): lấy token để gọi API khi cần nội dung hồ sơ.
