# DX-OS báo ra hệ thống ngoài

Tài liệu cho người nối hệ thống ngoài với DX-OS: webhook sự kiện, API kéo sự kiện, lịch sử chống sửa và hồ dữ liệu.
Cài đặt và các lệnh `dxos` ở [`OPERATIONS.md`](../04_operate/OPERATIONS.md); log và audit ở [`MONITORING.md`](../04_operate/MONITORING.md).
Kết nối công cụ báo cáo trực tiếp tới dữ liệu nghiệp vụ bằng vai chỉ đọc ở [`REPORTING.md`](./REPORTING.md).

## Webhook sự kiện

Mỗi mô hình gửi các dòng lịch sử của hồ sơ tới một đích.

### Khai báo đích

- Tệp mô hình chọn đích bằng `webhook: <tên đích>` ở đầu tệp, tên theo dạng `[a-z][a-z0-9_]*`.
- Địa chỉ và bí mật của từng đích nằm trong `deploy/webhooks/targets.yml`; mẫu ở `deploy/webhooks/targets.example.yml`.
- `format` là `json` (thông điệp nguyên văn, mặc định) hoặc `chat` (xem "Câu cho Mattermost và Slack" dưới đây); đích mặc định đặt dạng bằng `DXOS_WEBHOOK_FORMAT`.

```yaml
targets:
  ops:
    url: https://chat.example.org/hooks/abc
    secret: change-me
    format: chat
```

> [!WARNING]
> Tệp `targets.yml` ở ngoài git vì địa chỉ có thể chứa khóa.

> [!TIP]
> Ứng dụng chạy cùng máy với DX-OS nhận webhook ở `http://host.docker.internal:<cổng>/<đường dẫn>`; backend đã có `extra_hosts: host.docker.internal:host-gateway`, nên không cần đặt địa chỉ IP của máy.
> Ứng dụng không chạy trong Docker thì phải nghe trên địa chỉ mà cổng mạng của Docker tới được, không chỉ trên `127.0.0.1`.

Khi nào không có đích:

| Tình huống | Kết quả |
|---|---|
| Mô hình không ghi `webhook` | Dùng `DXOS_WEBHOOK_URL` trong `.env`; để trống và không ghi đích thì mô hình không gửi gì |
| Mô hình có đích sau khi đã chạy | Chỉ dòng sinh ra sau đó mới được gửi |
| Mô hình ghi tên đích chưa có trong tệp | Xem kế hoạch báo bị từ chối, áp dụng trả 409 |
| Mô hình không còn đích nào (không ghi `webhook` và `DXOS_WEBHOOK_URL` để trống) | Thông điệp đang chờ bị bỏ và không được gửi khi bật lại; phần đã lỡ lấy bằng API kéo sự kiện ở dưới |
| Đích bị gỡ khỏi tệp sau khi mô hình đã chạy | Thông điệp vẫn vào hàng đợi, báo lỗi cấu hình ở **Tích hợp** → **Hàng đợi sự kiện**, và được giao khi đích có lại và bấm Thử lại |

- Tệp `targets.yml` được nạp lại khi đổi, không cần tạo lại backend; một đích sai tên hoặc địa chỉ bị bỏ qua và ghi vào log.
- Mỗi dòng (tạo, sửa, xóa, hành động của quy trình, giao việc, thêm hoặc bỏ tệp, quá hạn) được ghi vào outbox trong giao dịch của thay đổi, nên thay đổi bị hủy thì không có gì được gửi.

### Thông điệp

Backend gửi `POST` JSON với các trường:

| Trường | Ý nghĩa |
|---|---|
| `eventId` | Số của dòng lịch sử, tăng dần; cũng nằm ở header `X-Dxos-Event-Id` |
| `model`, `entity`, `recordId` | Hồ sơ nào |
| `webUrl` | Trang của hồ sơ trên giao diện web, xem [Liên kết sang giao diện web](./EXTENSIONS.md#liên-kết-sang-giao-diện-web-của-dx-os); không có khi chạy `dxos start --core` |
| `action` | Hành động, ví dụ `created`, `updated`, `deleted`, `assigned`, `due_soon`, `overdue`, `file_added`, `lines_changed`, `completion_skipped`, `auto_closed`, hoặc tên hành động của quy trình |
| `fromStatus`, `toStatus` | Trạng thái trước và sau |
| `actor`, `actorName` | Mã người dùng và tên người làm, gửi ra ngoài hệ thống; với dòng hệ thống tự ghi thì `actor` là `system`, `actorName` là `System`: `due_soon`, `overdue`, `escalated`, `auto_closed`, và `completion_skipped` của hồ sơ tự đóng |
| `prepared` | `agent` khi Agent của người làm soạn sẵn và người đó bấm nguyên như vậy, `edited` khi người đó sửa trước khi bấm, `null` khi không có Agent soạn sẵn ([xem](./DATA.md#bấm-từ-bản-agent-soạn-sẵn)) |
| `at` | Thời điểm, giờ UTC |
| `schemaVersion` | Phiên bản của dạng thông điệp, hiện là 1 |
| `hash` | Hash của dòng trong chuỗi lịch sử (xem "Lịch sử chống sửa"); bên nhận giữ lại thì có điểm neo ngoài cơ sở dữ liệu |

- Thông điệp không có nội dung hồ sơ, ghi chú hay tên tệp; bên nhận cần thì gọi API với quyền của mình.
- Có `DXOS_WEBHOOK_SECRET` thì mỗi yêu cầu kèm `X-Dxos-Signature: sha256=<hex>`, là HMAC-SHA256 của nguyên văn nội dung; bên nhận tính lại rồi so.

### Gửi lại và thứ tự

- Bên nhận trả 2xx trong 5 giây là xong.
- Kết quả khác thì thông điệp được gửi lại với thời gian chờ gấp đôi mỗi lần, tối đa 5 phút.
- Thông điệp lỗi quá `DXOS_OUTBOX_MAX_ATTEMPTS` lần (mặc định 20) thì dừng, không tự gửi nữa; nút Thử lại cho nó thêm một lần.
- Các dòng của một hồ sơ được giao theo thứ tự: dòng sau chờ khi dòng cũ hơn của cùng hồ sơ chưa giao, kể cả khi dòng cũ đã dừng và chờ Thử lại.
- Dòng của các hồ sơ khác nhau không chờ nhau.
- Thông điệp chưa gửi, đã dừng, lỗi gần nhất và nút thử lại nằm ở **Tích hợp** → **Hàng đợi sự kiện**; thông điệp đã gửi bị xóa sau 30 ngày.

> [!IMPORTANT]
> Một dòng có thể đến hai lần, nên bên nhận khử trùng theo `eventId`.

> [!NOTE]
> Đổi `DXOS_WEBHOOK_URL`, `DXOS_WEBHOOK_SECRET` hay `DXOS_WEBHOOK_FORMAT` thì tạo lại backend bằng `docker compose up -d backend`.

### Lấy lại thông điệp đã lỡ

Bên nhận lỡ thông điệp (ngừng chạy, hoặc thông điệp đã dừng) lấy lại bằng token ADMIN:

- `GET /api/v1/events?after=<eventId đã giữ>&size=<tối đa 500>&model=<tùy chọn>` cho các dòng lịch sử của hồ sơ.
- `GET /api/v1/events/admin?after=<eventId đã giữ>&size=<tối đa 500>&model=<tùy chọn>` cho thay đổi của quản trị; mỗi phần tử có đúng dạng thông điệp `admin.event`.

Cả hai:

- Đọc thẳng từ lịch sử, cùng dạng với thông điệp webhook, từ cũ tới mới.
- `next` là `eventId` để hỏi tiếp và `more` cho biết còn dòng.
- Dùng được cả khi chưa đặt đích nào.

### Hạn xử lý và leo thang

- Hồ sơ có hạn xử lý dài hơn `DXOS_DUE_SOON_BEFORE` (mặc định `24h`, `0` để tắt) nhận một dòng `due_soon` khi còn chừng đó thời gian trước hạn, đúng một lần cho mỗi hạn.
- Hạn không dài hơn khoảng này thì không có dòng `due_soon`.
- Khoảng này so với `deadline` đã khai, kể cả khi quy trình có lịch làm việc (`1d` tính là 24 giờ), và đếm bằng giờ thường từ hạn của hồ sơ.
- Hạn theo trường lựa chọn thì so với thời gian khai cho giá trị của hồ sơ.
- Hạn theo `due_at` thì so với thời gian từ lúc hồ sơ vào trạng thái đến hạn.
- Quy trình khai `escalate` thì hồ sơ quá hạn nhận thêm các dòng `escalated`, mỗi dòng cho một mức đến hạn hoặc một lần nhắc lại, kèm `level` (mức, từ 1) và `round` (lần nhắc, từ 0) trong thông điệp.
- Dòng `escalated` không đổi trạng thái hồ sơ, và các trường còn lại của thông điệp có dạng như mọi dòng lịch sử khác.

### Câu cho Mattermost và Slack

- Đích có `format: chat` nhận `{"text": "<một câu>"}` thay cho thông điệp nguyên văn; Mattermost và Slack đều nhận dạng này ở địa chỉ webhook đến của họ.
- Câu có tên mô hình, loại hồ sơ, số hồ sơ và trạng thái, không có nội dung hồ sơ.

Tin chat đọc như sau:

| Dòng lịch sử | Tin hiện |
|---|---|
| Hồ sơ có quy trình vừa được tạo hoặc nộp lại | "Việc mới" |
| `due_soon` | "Sắp đến hạn xử lý" |
| `overdue` | "Quá hạn xử lý" |
| `escalated` | "Leo thang mức" kèm các vai nhận |
| Giao việc | "Được giao" |
| Các dòng khác | Hành động và trạng thái trước, sau |

Để nối Mattermost:

1. Tạo Incoming Webhook cho kênh nhận.
2. Đặt URL vào đích `ops` ở ví dụ trên.
3. Khai `webhook: ops` trong mô hình.

> [!WARNING]
> Giữ URL webhook ngoài Git và bảo đảm backend truy cập được; `localhost` trong container là chính container đó.

Luồng này đã kiểm ngày 13/11/2026 với Mattermost Team Edition 11.7.15, dùng binary/client Linux amd64 nguyên bản theo `MIT-COMPILED-LICENSE`, không kèm plugin.
Mattermost là dịch vụ dựng riêng, không thuộc bản cài mặc định của DX-OS.

- Với hạn xử lý `1m` và `DXOS_DUE_SOON_BEFORE=20s`, các dòng `created`, `due_soon`, `overdue` tới đúng kênh và outbox ghi nhận đã giao.
- Tên người làm bằng tiếng Việt hiển thị đúng; payload kiểm riêng qua `WebhookSender` giữ đúng xuống dòng, dấu nháy, `&`, `< >` và emoji trên giao diện Mattermost.
- Khi Mattermost không phản hồi trong 5 giây hoặc hook sai trả HTTP 404, hồ sơ vẫn lưu, outbox ghi lỗi và tự gửi lại thành công sau khi khôi phục đích trước giới hạn số lần thử.

> [!NOTE]
> Mattermost không khử trùng theo `X-Dxos-Event-Id`, nên thông báo có thể trùng khi hết thời gian chờ rồi gửi lại.
> Slack chưa được kiểm thực tế.

### Kiểm tra trước khi chuyển trạng thái

Hành động khai `check: <tên đích>` thì dịch vụ ở đích đó được hỏi trước khi hồ sơ chuyển trạng thái.
Đích khai trong `deploy/webhooks/targets.yml` như đích của `webhook`, thêm hai khóa tùy chọn:

```yaml
targets:
  audit_service:
    url: https://audit.example.org/dxos/check
    secret: change-me
    on_error: deny
    bypass: false
```

- `on_error` là `deny` (mặc định) hoặc `allow`, cho lúc dịch vụ không trả lời trong 3 giây, trả lỗi hoặc trả lời không đúng dạng.
- `bypass: true` cho mọi hành động đi qua mà không hỏi, dùng khi bảo trì dịch vụ; sửa tệp là có hiệu lực, không cần tạo lại backend.
- Tên đích chưa có trong tệp thì xem kế hoạch báo bị từ chối và áp dụng trả 409, như đích của `webhook`.

Cách dịch vụ được hỏi:

- Sau khi người gọi đã đạt mọi quy tắc của quy trình, trong cùng giao dịch giữ khóa hồ sơ, nên hai hành động trên một hồ sơ không hỏi chồng nhau.
- Backend gửi `POST` JSON với `model`, `entity`, `record_id`, `action`, `from`, `to`, `actor`, `note` và `record` (các trường của hồ sơ).
- `X-Dxos-Event-Id` giống nhau ở mọi lần hỏi cùng một hành động trên cùng một phiên bản hồ sơ, để dịch vụ nhận ra lần lặp.
- `X-Dxos-Signature` có khi đích có `secret`, tính như ở webhook sự kiện.

Dịch vụ trả `2xx` với:

```json
{ "allow": true }
```

hoặc:

```json
{ "allow": false, "code": "...", "message": "..." }
```

`code` và `message` là của dịch vụ, tối đa 300 ký tự.

| Kết quả | Hồ sơ | Người gọi nhận | Dòng lịch sử |
|---|---|---|---|
| `allow: true` | Chuyển trạng thái | Kết quả của hành động | Dòng của hành động |
| `allow: false` | Giữ nguyên | 403 `ERR_ACTION_NOT_ALLOWED`, `data.reason` là `CHECK_DENIED`, `data.code` là mã của dịch vụ khi có, `message` là câu của dịch vụ | `check_denied` |
| Không trả lời hoặc trả lời sai, `on_error: deny` | Giữ nguyên, thử lại được | 503 `ERR_CHECK_UNAVAILABLE`, `data.reason` là `CHECK_UNAVAILABLE` | `check_unavailable` |
| Không trả lời hoặc trả lời sai, `on_error: allow` | Chuyển trạng thái | Kết quả của hành động | `check_skipped`, rồi dòng của hành động |
| `bypass: true` | Chuyển trạng thái | Kết quả của hành động | `check_skipped`, rồi dòng của hành động |

Hành động tự đóng của `auto_close` do hệ thống thực hiện nên không hỏi dịch vụ.

### Việc áp dụng mô hình và thay đổi tài khoản

Các thay đổi này gửi thông điệp chủ đề `admin.event` với `eventId`, `kind`, `model`, `actor`, `actorName`, `at`, `facts` và `schemaVersion`.

- `eventId` là số của dòng trong nhật ký thay đổi của quản trị, tăng dần, và cũng nằm ở header `X-Dxos-Event-Id`.
- Số này đếm riêng, không cùng dãy với `eventId` của dòng lịch sử hồ sơ, nên bên nhận khử trùng theo cặp loại thông điệp và `eventId`.
- `kind` là `MODEL_APPLIED`, `MODEL_ROLLED_BACK`, `MODEL_RESUMED`, `MODEL_ABANDONED`, `MODEL_RETIRED`, `MODEL_REOPENED`, `MODEL_REMOVED`, hoặc tên hành động của audit như `USER_ROLE_GRANTED`.
- Thông điệp của một mô hình vào đích của mô hình đó; thay đổi tài khoản và mô hình đã gỡ vào đích mặc định.
- Mỗi thay đổi được ghi thành một dòng dù có đích hay không; có đích thì dòng đó mới vào hàng đợi gửi.

## Lịch sử chống sửa

### Cách hoạt động

- Mỗi dòng `engine.record_event` có `hash = sha256(prev_hash || nội dung chuẩn hóa của dòng)`; các dòng được nối thành một chuỗi duy nhất, ghi dưới một khóa advisory.
- Phiên bản hash 1 và 2 vẫn xác minh các dòng đã phát hành mà không tính lại hash hay làm mất hiệu lực điểm neo cũ.
- Sự kiện mới dùng phiên bản 3: hash tính từ hành động, đối tượng, trạng thái, thời điểm, mã người thực hiện (`actor`) và dấu Agent soạn sẵn (`prepared`); `actor_name`, `note` và `detail` vẫn phục vụ hiển thị nhưng không nằm trong hash.
- Mỗi giờ backend ghi một điểm neo (id, hash, thời điểm) vào đối tượng `history/anchors.jsonl` của kho đối tượng, nằm ngoài Postgres và có trong bản sao lưu của kho; `dxos history anchor` ghi một điểm neo ngay.
- Webhook sự kiện mang `hash` của từng dòng, nên bên nhận có thêm một điểm neo ngoài máy chủ.

### Công thức hash

Ứng dụng tự kiểm được chuỗi từ các trường của [luồng sự kiện](#lấy-lại-thông-điệp-đã-lỡ):

```text
hash = sha256_hex(prev_hash + json)
json = [3, eventId, model, entity, recordId, action, actor, at, fromStatus, toStatus, prepared]
```

- `prev_hash` là `hash` của dòng ngay trước trong cả hệ thống, chuỗi rỗng với dòng đầu tiên.
- `json` là văn bản UTF-8 với một dấu cách sau mỗi dấu phẩy; trường trống là `null`, chữ có dấu giữ nguyên.
- `at` giữ nguyên như luồng sự kiện trả về: giờ UTC, đủ sáu chữ số phần lẻ.
- Dòng phiên bản 2 bắt đầu bằng `2` và không có `prepared`; luồng không ghi phiên bản, nên thử 3 rồi 2.

### Kiểm tra

`dxos history verify` (hay `GET /api/v1/history/verify`, ADMIN) tính lại cả chuỗi và so với các điểm neo.
Kết quả có:

| Trường | Ý nghĩa |
|---|---|
| `intact` | `false` khi chuỗi bị phá; lệnh thoát với mã 1 |
| `head` | Dòng cuối của chuỗi |
| `firstBreak` | Dòng đầu tiên bị sửa, bị chèn hoặc đứng sau một dòng bị xóa |
| `mismatchedAnchors` | Điểm neo mà dòng hay hash tương ứng không còn |

`head.at` và `at` của điểm neo là thời điểm ISO 8601 theo UTC; điểm neo do bản `2.1.0` trở về trước ghi giữ thời gian không có múi giờ.

### Phạm vi

| Phát hiện được | Không phát hiện được |
|---|---|
| Sửa phần bất biến của một dòng | Sửa tên người thực hiện và nội dung tự do của sự kiện phiên bản 2 trở đi: chúng nằm ngoài cam kết toàn vẹn (mã người thực hiện vẫn nằm trong hash) |
| Xóa hay chèn một dòng bằng SQL | Người sửa lại cả chuỗi và cả đối tượng điểm neo trên máy chủ |
| Cắt bớt đuôi lịch sử sau một điểm neo | |

> [!TIP]
> Để phát hiện được cả trường hợp người sửa lại cả chuỗi, so với hash mà bên nhận webhook đã giữ.
> [`examples/history-witness/witness.py`](../../examples/history-witness/witness.py) làm việc đó: `save` ghi cặp `eventId` và `hash` vào một tệp ở nơi người sửa máy chủ không với tới, `compare` báo dòng nào đã đổi hash hoặc không còn.

## Hồ dữ liệu

```bash
dxos archive <mô hình> [--before YYYY-MM-DD] [--out THƯ_MỤC | --store]
```

- Ghi ra Parquet các hồ sơ đã tới trạng thái cuối (`decided_at` có giá trị, và cũ hơn `--before` nếu có) cùng lịch sử của chúng.
- Mỗi lần chạy vào một thư mục `<mô hình>/<lần chạy>/` kèm `manifest.json`.
- Lệnh chạy DuckDB trong một container và đọc Postgres bằng tài khoản `POSTGRES_USER` của `.env` ở chế độ chỉ đọc, nên dữ liệu trong cơ sở dữ liệu giữ nguyên.

### Ghi ra thư mục

- Mặc định ghi vào `deploy/archive`, hoặc vào `--out THƯ_MỤC`.
- `manifest.json` gồm phiên bản mô hình, số dòng và sha256 từng tệp.
- `dxos archive check <thư mục>` đọc lại từng tệp và so số dòng và sha256 với manifest; lệch thì thoát với mã 1.

### Ghi vào kho đối tượng

- `--store` ghi vào bucket `S3_ARCHIVE_BUCKET` (mặc định `dxos-archive`) của SeaweedFS đang chạy trong stack, ở đường `<mô hình>/<lần chạy>/`.
- Bucket riêng, không đi qua gateway và tự tạo ở lần ghi đầu.
- Kho là một phần dữ liệu của SeaweedFS nên `dxos backup` sao lưu cùng các tệp tải lên.
- `manifest.json` trong kho gồm thêm `since` và `upTo`, hai đầu của khoảng `decided_at` mà lần chạy lấy; số dòng và sha256 trong đó tính từ chính các byte đã nằm trong kho.

> [!NOTE]
> DuckDB ghi thẳng tới `s3://` bằng khóa `S3_ACCESS_KEY` và `S3_SECRET_KEY` của `.env`.
> Khóa đi vào container qua biến môi trường nên không nằm trên dòng lệnh, trong log hay trong thông báo lỗi.

| Lệnh | Việc |
|---|---|
| `dxos archive list` | Liệt kê các lần chạy trong kho |
| `dxos archive check --store <mô hình>/<lần chạy>` | Đọc lại từng tệp từ kho và so với manifest; một tệp lệch hoặc không đọc được thì thoát với mã 1 |

Không đọc được kho (khóa sai, SeaweedFS không chạy) thì lệnh báo lỗi và thoát với mã 1, không coi là kho trống.

### Truy vấn một lần chạy

`dxos archive query <mô hình>/<lần chạy> --file <tệp>.parquet` dựng bảng tạm `archive` từ đúng một tệp Parquet có trong manifest của lần chạy đó rồi nhận một câu `SELECT`, `WITH` hoặc `EXPLAIN`.

- Lệnh kiểm số dòng và SHA-256 của tệp với manifest trước khi chạy câu SQL.
- Không có `--file`, có ký tự đại diện hoặc tệp không có trong manifest thì lệnh thoát với mã 1.
- Hỗ trợ tham số ràng buộc bằng `--param`, và tắt truy cập đường dẫn ngoài trước khi chạy câu SQL.
- Không cần cấp quyền cơ sở dữ liệu cho công cụ báo cáo.
- Chạy trên máy cài đặt bằng khóa kho đối tượng trong `.env`, nên chỉ người có quyền vận hành thư mục triển khai mới dùng được.

Ví dụ và cú pháp tham số nằm trong [`OPERATIONS.md`](../04_operate/OPERATIONS.md#lưu-trữ-hồ-sơ-đã-đóng).

### Theo lịch

`dxos archive auto` ghi, với mỗi mô hình có quy trình, các hồ sơ đã đóng quá `ARCHIVE_AFTER_DAYS` ngày (mặc định 365) mà kho chưa giữ.

- Lần chạy lấy khoảng từ `upTo` của lần chạy trước tới hạn của hôm nay, nên một hồ sơ nằm trong đúng một lần chạy; không có hồ sơ mới thì không ghi gì.
- `dxos archive schedule install` cài `dxos-archive.timer` (systemd user timer) chạy lệnh đó lúc 03:30 mỗi ngày và bù lượt bị lỡ khi máy tắt, mỗi lần ghi vào `deploy/archive.log`; `dxos archive schedule uninstall` gỡ.
- Máy không có systemd thì chạy `dxos archive auto` từ cron mỗi ngày.

> [!NOTE]
> Timer của user chỉ chạy khi user còn phiên đăng nhập, trừ khi bật `loginctl enable-linger <user>`.

### Mạng

Lần chạy đầu DuckDB tải extension `postgres` và `httpfs` từ mạng và lưu ở `deploy/duckdb`; các lần sau chạy không cần mạng.

## Cầu nối MQTT (tùy chọn)

Thiết bị hiện trường thường nói MQTT chứ không gọi HTTP.
Overlay `deploy/docker-compose.mqtt.yml` thêm một broker MQTT và một cầu nối nhỏ: cầu nối nhận bản tin theo chủ đề rồi tạo hồ sơ qua API dữ liệu chung bằng một client máy, như mọi ứng dụng ngoài.
Lõi không đổi và không giữ trạng thái thiết bị; stack mặc định cũng không đổi.

### Bật

1. Chép `deploy/mqtt/mqtt.env.example` thành `deploy/mqtt.env` (ngoài Git) và điền `MQTT_PASSWORD`, sinh bằng `openssl rand -hex 24`.
2. Áp dụng mô hình có loại hồ sơ nhận số đo, ví dụ mẫu "Sự cố thiết bị" (`plant`) của thư viện mẫu, rồi đăng ký client của cầu nối: `dxos client add itot-mqtt --model plant --role SENSOR --env MQTT_BRIDGE`.
   Dán hai dòng `MQTT_BRIDGE_CLIENT_ID` và `MQTT_BRIDGE_CLIENT_SECRET` mà lệnh in ra vào `deploy/mqtt.env`.
3. Đặt `COMPOSE_FILE=docker-compose.yml:docker-compose.mqtt.yml` trong `deploy/.env`, rồi chạy `dxos start`.
4. Tắt bằng cách bỏ dòng `COMPOSE_FILE` rồi chạy `docker compose up -d --remove-orphans`; muốn xóa cả dữ liệu của broker thì `docker volume rm <dự án>_mqtt_data`.

- Broker không chạy khi `MQTT_PASSWORD` trống và ghi lý do vào log.
- Client chưa đăng ký hoặc mô hình chưa áp dụng thì cầu nối ghi lý do vào log và thử lại, nên đăng ký hoặc áp dụng sau đó là đủ.

### Broker

- Mosquitto 2.0.23; mọi kết nối cần `MQTT_USER` và `MQTT_PASSWORD`, không có kết nối ẩn danh.
- Cổng 1883 chỉ mở ở `127.0.0.1`; đặt `MQTT_BIND=0.0.0.0` (và `MQTT_HOST_PORT` nếu cần) trong `deploy/.env` để mở cho thiết bị.
- Phiên của cầu nối được giữ và bản tin đi bằng QoS 1: cầu nối tắt thì broker giữ bản tin (tối đa 10.000 bản, mỗi bản tối đa 64 KB) và giao khi nó chạy lại.
- Dữ liệu của broker nằm ở volume `mqtt_data`; đây là hàng đợi chứ không phải kho lưu, và `dxos backup` không sao lưu nó.

> [!WARNING]
> Broker nói MQTT thường, không TLS.
> Khi mở ra mạng không tin cậy thì đặt sau VPN hoặc sau một proxy TLS.

### Tuyến

Cầu nối đọc danh sách tuyến từ biến `MQTT_BRIDGE_ROUTES` trong `deploy/mqtt.env` (một dòng JSON, được giữ khi cập nhật bản cài), hoặc nếu không đặt thì từ `deploy/mqtt/bridge.json`, tuyến sự cố của mẫu `plant`.
Mỗi tuyến nối một chủ đề với một loại hồ sơ:

| Khóa | Ý nghĩa |
|---|---|
| `topic` | Bộ lọc chủ đề của MQTT, có thể dùng `+` và `#` |
| `model`, `entity` | Loại hồ sơ sẽ nhận hồ sơ; vai của client phải ghi được vào đó |
| `record` | Các trường của hồ sơ; giá trị là hằng hoặc chuỗi có mẫu |
| `when` | Tùy chọn: `{"field": "reading", "op": ">", "value": 80}`; chỉ bản tin có trường của payload thỏa điều kiện mới thành hồ sơ (`op` là `>`, `>=`, `<`, `<=`, `==` hoặc `!=`) |
| `skip_if_open` | Tùy chọn: `{"field": "device", "value": "{topic.1}"}`; bỏ qua bản tin khi loại hồ sơ (có quy trình) còn một hồ sơ chưa đóng với trường đó bằng giá trị đó |
| `key` | Tùy chọn: mã quan sát, thường `{payload.observation}`; không đặt thì dùng hash của cả bản tin |

Trong chuỗi, `{topic.N}` là mức thứ N của chủ đề (từ 0) và `{payload.tên}` là một trường của payload JSON; chuỗi chỉ gồm một mẫu giữ nguyên kiểu của giá trị, nên số vẫn là số.
Ví dụ, bản tin `{"metric": "Nhiệt độ (°C)", "reading": 91.5, "observation": "pump-01-1"}` gửi tới `plant/pump-01/reading` tạo một sự cố cho `pump-01` khi `reading` vượt 80 và `pump-01` chưa có sự cố đang mở.

### Độ tin cậy

- Cầu nối chỉ xác nhận bản tin với broker sau khi xử lý xong, nên bản tin không mất khi cầu nối hoặc lõi tạm ngừng.
- Lỗi tạm (lõi ngừng, 5xx, 429, mạng, token) được thử lại, giãn cách tới 30 giây, cho đến khi qua; lỗi 401 và 403 cũng được thử lại vì đó là lỗi cấu hình chứ không phải lỗi của bản tin.
- Bản tin lõi từ chối bằng 400 hoặc 409, bản tin không phải JSON, thiếu trường mà tuyến cần hoặc không khớp tuyến nào được ghi vào log rồi bỏ qua, không làm cầu nối dừng.
- Mỗi hồ sơ gửi kèm `Idempotency-Key` sinh từ `model`, `entity` và `key`, nên bản tin giao hai lần chỉ tạo một hồ sơ trong 24 giờ khóa còn được giữ; sau đó chỉ một trường khai `unique` (như `observation` của mẫu `plant`) mới chặn được dòng trùng.
- Cầu nối gọi cổng `apisix` trong mạng Docker, với địa chỉ công khai của `GATEWAY_PUBLIC_URL` ở header `Host`, nên token do Keycloak cấp có cùng issuer với token của mọi ứng dụng khác.
- Log ở `docker compose logs mqtt-bridge`.

### Thử

`python3 examples/itot-simulator/simulator.py run --transport mqtt` publish số đo của thiết bị giả lập; cách chạy cả đường đi ở [`examples/itot-simulator/README.md`](../../examples/itot-simulator/README.md).
Gửi tay một bản tin:

```
docker compose exec mosquitto sh -c 'mosquitto_pub -h 127.0.0.1 -u "$MQTT_USER" -P "$MQTT_PASSWORD" -q 1 -t plant/pump-01/reading -m "{\"metric\":\"Nhiệt độ\",\"reading\":91.5,\"observation\":\"pump-01-1\"}"'
```

### Giới hạn

- MQTT 3.1.1, QoS 0 và 1, không TLS; một broker và một cầu nối, không chạy nhiều bản sao.
- Cầu nối chỉ tạo hồ sơ; việc xác nhận hay mở lại một sự cố là việc của người xử lý hoặc của hệ thống giám sát qua API.
- Điều kiện `when` so một trường của payload với một giá trị; công thức phức tạp hơn nằm ở thiết bị hoặc ở hệ thống giám sát.
- Lõi không giữ trạng thái thời gian thực của thiết bị, nên cầu nối không tạo bản sao số.
- Giấy phép các thành phần của hai image (Mosquitto, Python) và thành phần đi kèm ở ghi chú về cầu nối MQTT của [`DEPENDENCIES.txt`](../../DEPENDENCIES.txt).
