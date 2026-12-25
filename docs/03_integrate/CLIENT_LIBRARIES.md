# Sinh thư viện client từ OpenAPI

Mỗi mô hình đang chạy có một tài liệu OpenAPI riêng, viết ra từ chính tệp mô hình.

- Đưa tài liệu đó vào một công cụ sinh mã thì có thư viện client cho ngôn ngữ của ứng dụng.
- Thư viện có kiểu dữ liệu và hàm gọi sẵn cho từng thực thể và hành động.
- DX-OS không đóng gói công cụ này; bạn tự chạy nó khi cần.

## Lấy tài liệu OpenAPI

```bash
curl -s "$DXOS_BASE_URL/api/v1/meta/models/order_approval/openapi" \
  -H "Authorization: Bearer $TOKEN" -o openapi.json
```

- `$TOKEN` lấy như ở [Xác thực](./AUTH.md); mọi vai đã đăng ký của mô hình đều đọc được.
- Tài liệu là OpenAPI 3.0.1, khai báo `bearerAuth` (JWT), có các đường dẫn dữ liệu và hành động của mô hình đó.
- Lựa chọn, `min`, `max` và `pattern` của trường nằm ở schema ghi; schema đọc của loại hồ sơ có thể đóng không ghi chúng, vì hồ sơ đã đóng giữ cả giá trị mà luật hiện tại không còn nhận.
- Tài liệu theo mô hình đang chạy: áp dụng mô hình mới thì lấy lại và sinh lại thư viện.
- Đặc tả chung của lõi ở `GET /v3/api-docs`; bản chụp ở trang này của site là [`openapi.json`](pathname:///openapi.json).

## Sinh mã

OpenAPI Generator (Apache-2.0) đọc tài liệu và viết thư viện cho nhiều ngôn ngữ.

> [!NOTE]
> Cần Java 11 trở lên; lần đầu `npx` tải tệp jar của công cụ từ Maven Central.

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

Danh sách đầy đủ các ngôn ngữ: `npx @openapitools/openapi-generator-cli list`.

## Dùng thư viện

Thư viện chỉ lo kiểu dữ liệu và việc gọi; việc lấy token vẫn của ứng dụng:

- Lấy token như ở [Xác thực](./AUTH.md) và đưa vào cấu hình `bearerAuth` của thư viện.
- Token sống 300 giây, nên đặt token ở nơi lấy lại được khi hết hạn.
- Gửi `Idempotency-Key` cho lời gọi tạo hồ sơ và hành động ([xem](./DATA.md#khóa-chống-gửi-trùng)).

Ví dụ với thư viện Python vừa sinh (đã chạy với bản cài trên máy; mô hình `order_approval`):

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

Tên hàm có dạng `<việc>_<thực thể>` như `list_order_request`, `create_order_request`, `action_order_request_approve`.

> [!NOTE]
> Thư viện sinh ra thuộc ứng dụng của bạn, không thuộc DX-OS.
> Giữ nó ngoài kho của DX-OS và sinh lại khi mô hình đổi.

## Đọc tiếp

- [API](./API.md): các đường dẫn của lõi.
- [Mã lỗi và giới hạn tốc độ](./ERRORS.md): cách xử lý lỗi trong thư viện.
