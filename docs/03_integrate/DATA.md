# API dữ liệu: danh sách, lọc, tạo và sửa hồ sơ

`/api/v1/data/{model}/{entity}` là đường dẫn của hồ sơ trong một mô hình: danh sách, tạo, xem, sửa, xóa và các hành động của quy trình.

- Mã lỗi ở [Mã lỗi và giới hạn tốc độ](./ERRORS.md), cách lấy token ở [Xác thực](./AUTH.md).
- Trường và hành động của từng mô hình nằm trong OpenAPI riêng của nó (`GET /api/v1/meta/models/{model}/openapi`).
- Các ví dụ dưới đây chạy trên ứng dụng duyệt đơn `order_approval`.

## Danh sách

`GET /api/v1/data/{model}/{entity}` trả về trong `data`:

```json
{
  "items": [ { "id": 1, "status": "approved" } ],
  "page": 0,
  "size": 2,
  "totalElements": 1,
  "totalPages": 1
}
```

| Tham số | Việc |
|---|---|
| `page`, `size` | Trang đếm từ 0; `size` tối đa 200, vượt thì lấy 200 |
| `sort`, `order` | Trường sắp xếp và `asc` hoặc `desc` |
| `filter.<trường>[.<phép>]` | Lọc theo một trường, ví dụ `filter.status=approved`; nhiều bộ lọc thì hồ sơ phải khớp tất cả |
| `q` | Các từ cần tìm |

**Phép lọc**

| Phép | Tìm hồ sơ có trường | Dùng cho | Ví dụ |
|---|---|---|---|
| `eq`, hoặc không ghi phép | Bằng giá trị | Trường một giá trị | `filter.level=Cao` |
| `ne` | Khác giá trị | Trường một giá trị | `filter.status.ne=approved` |
| `lt`, `lte`, `gt`, `gte` | Nhỏ hơn, nhỏ hơn hoặc bằng, lớn hơn, lớn hơn hoặc bằng | Trường một giá trị | `filter.date.gte=2026-01-01` |
| `in` | Bằng một trong các giá trị, cách nhau bằng dấu phẩy | Trường một giá trị | `filter.status.in=submitted,returned` |
| `like` | Chứa đoạn chữ, không phân biệt hoa thường nhưng phân biệt dấu | Trường `text`, `code`, `choice`, `unit`, `user` | `filter.title.like=máy in` |
| `contains` | Có giá trị đó trong danh sách | Trường nhiều giá trị, và chỉ nhận phép này | `filter.friends.contains=12` |

- Trường không có giá trị (`null`) thì không khớp phép nào, kể cả `ne`; chuỗi rỗng `""` của trường `text` là một giá trị và vẫn được so như mọi chuỗi khác.
- Hai phép trên cùng một trường tạo thành khoảng, ví dụ `filter.amount.gte=1000&filter.amount.lt=2000`.
- Phép hoặc trường không có, hay giá trị sai kiểu thì trả `400`; `data` nêu tên trường hoặc bộ lọc sai.
- Trường `file` không giữ giá trị để lọc.

**Giá trị theo kiểu trường**

| Kiểu | Giá trị |
|---|---|
| `number` | Số, dấu chấm trước phần lẻ, ví dụ `1500.5` |
| `boolean` | `true` hoặc `false` |
| `date` | `YYYY-MM-DD` |
| `datetime` | Ngày giờ ISO 8601 có múi giờ, ví dụ `2026-12-14T07:50:00Z`; dấu `+` của múi giờ viết là `%2B` |
| `choice` | Đúng lựa chọn khai trong mô hình |
| `unit` | Tên đơn vị (`name`), không phải nhãn |
| `user` | Mã tài khoản |
| `reference` | `id` của hồ sơ được tham chiếu |

**Cột có sẵn**

- Mọi loại hồ sơ lọc được theo `id`, `version`, `created_by`, `created_at`, `updated_at`.
- Loại hồ sơ có quy trình lọc được thêm theo `status`, `assignee`, `decided_by`, `decided_at` và `handle_by` (hạn xử lý).

`q` là các từ cần tìm:

- Mỗi từ phải có, không phân biệt hoa thường và dấu, trong ít nhất một trường `text`, `code` hoặc `choice` một lựa chọn của thực thể.
- Tối đa 8 từ và 200 ký tự; lỗi `400` khi thực thể không có trường nào như vậy.
- Chỉ khớp văn bản đã chuẩn hóa NFC; truy vấn có `q` bị cắt sau 10 giây.

## Giá trị và thời gian

- Thời điểm là giờ UTC theo ISO 8601 có `Z`, ví dụ `2026-12-14T07:50:27.392854Z`.
- Trường `date` là `YYYY-MM-DD`; trường `boolean` là `true` hoặc `false`; trường nhiều lựa chọn là mảng chuỗi; trường `reference` nhiều hồ sơ là mảng id, tối đa 200.
- Trường `formula`, `rollup` và `copy` chỉ đọc: hồ sơ trả về kèm giá trị máy chủ tính, gửi giá trị lên thì bị từ chối.
- Hồ sơ trả về kèm `webUrl`, trang của hồ sơ trên giao diện web ([xem](./EXTENSIONS.md#liên-kết-sang-giao-diện-web-của-dx-os)); không có khi chạy `dxos start --core`.

## Tạo hồ sơ cùng dòng và tệp

- Dòng của hồ sơ (hồ sơ con không có quy trình) gửi kèm ở `_lines`: tối đa 200 dòng một lần, tất cả ghi trong một giao dịch.
- Tệp đi cùng gửi bằng `multipart/form-data` vào cùng địa chỉ, với `record` là chuỗi JSON.
- Khuôn đầy đủ ở [Ghi hồ sơ cùng dòng và tệp](../02_build/MODEL.md#ghi-hồ-sơ-cùng-dòng-và-tệp).

## Sửa hồ sơ

- Sửa nhận `version` và `modelVersion` đã đọc.
- Hồ sơ đã đổi thì `409` với `ERR_CONCURRENT_MODIFICATION`, kể cả khi giá trị không đổi; dòng của hồ sơ đổi cũng tính là hồ sơ đã đổi.
- Mô hình đã đổi thì `409` với `data.reason` là `MODEL_VERSION_CHANGED`.
- Gặp một trong hai lỗi trên thì đọc lại hồ sơ rồi sửa tiếp.
- Mô hình có thể giới hạn trạng thái người nộp được sửa (`409` với `RECORD_LOCKED`) và vai được điền một trường (`403` với `FIELD_ROLE_ONLY`); đọc lại hồ sơ không làm hai lỗi này hết.

> [!WARNING]
> Trạng thái chỉ đổi qua hành động của quy trình (`.../{id}/actions/<tên>`), không sửa trực tiếp trường `status`.

## Khóa chống gửi trùng

Tạo hồ sơ và hành động nhận header `Idempotency-Key`: 1 đến 128 ký tự `A-Za-z0-9._:-`.

- Gửi lại cùng khóa và cùng nội dung thì nhận lại câu trả lời lần đầu, kèm header `Idempotent-Replayed: true`, và không làm lại.
- Cùng khóa với yêu cầu khác (nội dung hay đích khác) thì `409` với `data.reason` là `IDEMPOTENCY_KEY_REUSED`.
- Khóa sai khuôn thì `400`.
- Yêu cầu bị từ chối không giữ khóa.
- Khóa thuộc về người gửi và giữ 24 giờ.

Dùng một khóa cho mỗi việc muốn làm đúng một lần, ví dụ mã đơn của ứng dụng, để gửi lại khi mạng lỗi mà không tạo hồ sơ thứ hai.

## Bấm từ bản Agent soạn sẵn

Tạo, sửa và hành động nhận header `Dxos-Preparation` là số của một [bản soạn sẵn](./API.md#bản-soạn-sẵn-của-agent) của người gọi.

- Yêu cầu vẫn mang đủ nội dung như khi không có header, và được xét quyền, quy tắc như mọi lần ghi.
- Mỗi bản dùng được một lần; yêu cầu bị từ chối thì bản vẫn chờ.
- Dòng lịch sử có thêm `prepared`: `agent` khi nội dung đúng như Agent soạn, `edited` khi người bấm đã sửa hoặc kèm thêm tệp.
  Người làm trong lịch sử vẫn là người bấm.

| Trường hợp | Trả về |
|---|---|
| Bản đã dùng | `409`, `data.reason` là `PREPARATION_USED` |
| Bản dành cho hồ sơ, việc hoặc bước khác | `409`, `data.reason` là `PREPARATION_FOR_ANOTHER` |
| Bản của người khác hoặc không còn | `404` |

Gửi lại cùng `Idempotency-Key` và cùng bản thì nhận câu trả lời lần đầu; cùng khóa với bản khác thì `409` `IDEMPOTENCY_KEY_REUSED`.

## Đọc tiếp

- [Mã lỗi và giới hạn tốc độ](./ERRORS.md)
- [API](./API.md): các đường dẫn còn lại của lõi.
