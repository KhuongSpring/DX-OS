# Mã lỗi và giới hạn tốc độ

Mọi phản hồi của API bọc trong cùng một khung, và lỗi có `errorCode` ổn định để ứng dụng xử lý theo mã, không theo câu chữ của `message`.

- Phân trang, lọc và khóa chống gửi trùng ở [API dữ liệu](./DATA.md).
- Các ví dụ dưới đây là phản hồi thật của ứng dụng duyệt đơn `order_approval` chạy trên máy.

## Khung phản hồi

```json
{
  "success": false,
  "message": "title: is required",
  "data": { "title": "is required" },
  "timestamp": "2026-12-14T07:50:43.615754026Z",
  "errorCode": "ERR_VALIDATION"
}
```

- `success` là `true` khi thành công, và khi đó `data` là kết quả.
- `errorCode` chỉ có khi lỗi; xử lý theo trường này.
- `data` của lỗi có thể chứa chi tiết: lỗi theo từng trường, hoặc `reason` nói vì sao.
- `timestamp` là giờ UTC theo ISO 8601.

## Mã trạng thái và `errorCode`

| HTTP | `errorCode` | Khi nào | Ứng dụng nên |
|---|---|---|---|
| 400 | `ERR_VALIDATION` | Thiếu trường bắt buộc hoặc giá trị sai quy tắc; `data` là `{ "<trường>": "<lý do>" }` | Sửa dữ liệu rồi gửi lại |
| 400 | `ERR_BAD_REQUEST` | Nội dung gửi lên thiếu hoặc không đọc được, hoặc một tham số sai kiểu | Sửa yêu cầu |
| 400 | `ERR_MODEL_INVALID` | Tệp mô hình có lỗi khi áp dụng; `data` liệt kê từng lỗi | Sửa tệp mô hình |
| 401 | `ERR_UNAUTHENTICATED` | Không có token hoặc token sai hay hết hạn; cổng API trả kèm `WWW-Authenticate: Bearer realm="dxos"` | Lấy token mới rồi gọi lại |
| 403 | `ERR_FORBIDDEN` | Vai của client không được làm việc này | Dùng client đúng vai; đừng thử lại cùng lời gọi |
| 403 | `ERR_ACTION_NOT_ALLOWED` | Vai không được làm hành động này của quy trình; `data.reason` nói lý do, ví dụ `HANDLER_ONLY`; ghi một trường mà mô hình dành cho vai khác là `FIELD_ROLE_ONLY`; chọn đơn vị ngoài các đơn vị của người gọi là `UNIT_OUT_OF_REACH`; hoặc `CHECK_DENIED` khi dịch vụ kiểm tra trước khi chuyển trạng thái từ chối ([xem](./INTEGRATIONS.md#kiểm-tra-trước-khi-chuyển-trạng-thái)) | Dùng client của vai xử lý; với `FIELD_ROLE_ONLY`, dùng client có vai được liệt kê trong `filled_by` của trường; với `UNIT_OUT_OF_REACH`, chọn một đơn vị của người gọi, hoặc nhờ quản trị viên thêm người gọi vào đơn vị đó |
| 404 | `ERR_NOT_FOUND` | Không có hồ sơ, mô hình hoặc đường dẫn | Kiểm mã và đường dẫn |
| 405 | `ERR_METHOD_NOT_ALLOWED` | Đường dẫn không nhận phương thức này | Đổi phương thức |
| 409 | `ERR_INVALID_STATE` | Hồ sơ không ở trạng thái cho hành động này (`data.reason` là `WRONG_STATE`), hoặc hồ sơ, hay hồ sơ cha của nó, đã đóng nên không ghi được (`RECORD_CLOSED`), hoặc người nộp hay người tạo hồ sơ ghi ngoài các trạng thái `editable_in` của quy trình (`RECORD_LOCKED`), hoặc gỡ tệp cuối cùng của một trường đang bắt buộc, kể cả theo `required_when` (`FILE_REQUIRED`), hoặc `Idempotency-Key` đã dùng cho yêu cầu khác (`IDEMPOTENCY_KEY_REUSED`), hoặc bản Agent soạn sẵn đã dùng (`PREPARATION_USED`) hay dành cho việc khác (`PREPARATION_FOR_ANOTHER`), hoặc đã có 50 bản đang chờ (`TOO_MANY_PREPARATIONS`), hoặc mô hình đã đổi (`MODEL_VERSION_CHANGED`), hoặc mô hình đã ngừng dùng nên không ghi được (`MODEL_RETIRED`), hoặc xóa một hồ sơ còn được hồ sơ khác liệt kê trong trường nhiều hồ sơ (`STILL_REFERENCED`), hoặc lượt đặt chỗ chưa tới giờ bắt đầu mà hành động phải chờ (`NOT_STARTED`) | Đọc lại hồ sơ; dùng khóa mới cho yêu cầu mới; với `NOT_STARTED`, gọi lại từ giờ bắt đầu của lượt |
| 409 | `ERR_CONCURRENT_MODIFICATION` | Có người sửa hồ sơ hoặc dòng của hồ sơ trước bạn hoặc cùng lúc với bạn | Đọc lại hồ sơ rồi sửa tiếp |
| 413 | `ERR_PAYLOAD_TOO_LARGE` | Tệp đính kèm quá lớn | Gửi tệp nhỏ hơn |
| 415 | `ERR_UNSUPPORTED_MEDIA_TYPE` | `Content-Type` không được hỗ trợ | Gửi `application/json`, hoặc `multipart/form-data` khi gửi kèm tệp |
| 429 | `ERR_TOO_MANY_REQUESTS` | Gọi quá ngưỡng; có header `Retry-After` (giây) | Chờ chừng đó giây rồi gọi lại |
| 500 | `ERR_INTERNAL` | Lỗi không lường trước ở backend | Thử lại sau; báo quản trị viên nếu lặp lại |
| 503 | `ERR_SCAN_UNAVAILABLE`, `ERR_CHECK_UNAVAILABLE` | Dịch vụ quét mã độc hoặc bên kiểm tra không trả lời | Thử lại sau |

Ví dụ lỗi `403` khi người nộp đơn thử duyệt đơn:

```json
{
  "success": false,
  "message": "Only APPROVER can do this",
  "data": { "reason": "HANDLER_ONLY" },
  "errorCode": "ERR_ACTION_NOT_ALLOWED"
}
```

Mỗi mô hình có bảng lỗi riêng cho từng đường dẫn trong OpenAPI của nó (`GET /api/v1/meta/models/{model}/openapi`).

## Giới hạn tốc độ

Vượt ngưỡng thì `429`:

- Từ backend: `ERR_TOO_MANY_REQUESTS` và header `Retry-After`.
- Từ gateway: `X-RateLimit-Limit`, `X-RateLimit-Remaining` và `X-RateLimit-Reset`.

> [!TIP]
> Chờ theo `Retry-After` thay vì gọi lại ngay.
> Ngưỡng, cách đếm và cách tắt khi thử tải ở [Giám sát và nhật ký](../04_operate/MONITORING.md).

## Đọc tiếp

- [Xác thực](./AUTH.md): lấy token và xử lý `401`.
- [API dữ liệu](./DATA.md): phân trang, lọc, khóa chống gửi trùng.
- [Câu hỏi thường gặp](../01_start/FAQ.md).
