# Dịch vụ soạn mô hình

Dịch vụ Node.js có hai việc: soạn tệp mô hình bằng AI thay cho một quản trị viên, và cho Agent của mỗi người đọc hồ sơ mà người đó xem được, soạn sẵn việc cho người đó bấm.
Nó không giữ dữ liệu: bản nháp nằm ở lõi, người áp dụng bản nháp trên bảng điều khiển hoặc bằng lệnh `dxos`.
Nó chạy ở cả chế độ full và core, và lỗi của nó chỉ cảnh báo, không giữ nền tảng.
Nền tảng không kèm và không bắt buộc một mô hình ngôn ngữ hay dịch vụ LLM nào.

## Đường đi của một lời gọi

1. Dịch vụ nhận token có audience là client của nó (`dxos-authoring`), cấp cho ứng dụng web (`dxos-web`) hoặc client Agent (`dxos-agent`), của tài khoản có vai `ADMIN`; riêng ở `/mcp` thì Agent của người không phải `ADMIN` cũng vào được, chỉ để đọc hồ sơ và soạn sẵn việc.
2. Mỗi lời gọi tới lõi, nó đổi token đó lấy token `dxos-api` (token exchange, RFC 8693), dùng một lần và không giữ lại.
   Ở `/mcp`, nó đổi thử ngay khi nhận yêu cầu, nên phiên đã thu hồi bị từ chối dù token chưa hết hạn.
3. Lõi giới hạn token có `azp` là `dxos-authoring` vào danh sách API soạn: không áp dụng, không bỏ nháp, không đọc hồ sơ hay tài khoản.
   Công cụ hồ sơ đi qua client khác, `dxos-agent-records`: token mang vai mô hình và đơn vị của người dùng, không mang `ADMIN`, và lõi chỉ cho đọc, soạn sẵn ở loại hồ sơ mở bằng `ai.agents`.

`authoring-sso` đăng ký ba client vào Keycloak lúc khởi động bằng [`deploy/lib/authoring-sso.sh`](../deploy/lib/authoring-sso.sh):

| Client | Loại | Quyền |
|---|---|---|
| `dxos-authoring` | Bí mật, chỉ đổi token | Audience `dxos-api`, chỉ mang vai realm `ADMIN` |
| `dxos-agent-records` | Bí mật, chỉ đổi token | Audience `dxos-api`, vai của mọi mô hình và nhóm đơn vị; không gắn phạm vi `roles` nên không có vai realm |
| `dxos-agent` | Công khai, Authorization Code + PKCE, hỏi người dùng đồng ý, callback localhost cổng cố định, kể cả `/callback/` kèm mã riêng của Agent như Codex, cùng các địa chỉ khai ở `AUTHORING_AGENT_REDIRECT_URIS`, phiên offline | Audience chỉ là `dxos-authoring` và `dxos-agent-records`, chỉ mang vai realm `ADMIN` |

Đọc hồ sơ (`dxos-agent-records`) và soạn sẵn (`dxos-agent-prepare`) là hai phạm vi riêng mà người dùng phải đồng ý, nên Agent nối từ trước khi có chúng phải xin lại.
Nó cũng thêm audience `dxos-authoring` vào client `dxos-web`, để bảng điều khiển gọi được dịch vụ.

Client đã có mà không do DX-OS quản lý thì không bị sửa.
Khi Keycloak chưa nhận client, dịch vụ vẫn healthy; lời gọi cần tới lõi bị từ chối.

## MCP

`/mcp` phục vụ [Model Context Protocol](https://modelcontextprotocol.io) qua streamable HTTP, không giữ phiên: mỗi yêu cầu mang token riêng.
Yêu cầu thiếu token hoặc thuộc phiên đã thu hồi nhận 401 kèm đường dẫn metadata (RFC 9728), từ đó Agent tìm tới Keycloak (RFC 8414).
Yêu cầu từ trang web khác nguồn bị từ chối.
Mỗi người có một mức lượt gọi mỗi phút, chung cho các Agent của họ; vượt mức thì nhận 429 kèm `Retry-After`.
Cách nối Agent ở [`docs/04_operate/OPERATIONS.md`](../docs/04_operate/OPERATIONS.md#kết-nối-agent-soạn-mô-hình).

## Hội thoại

`src/chat/` chạy vòng soạn của ô hội thoại trong bảng điều khiển trên cùng lớp công cụ, trừ `read_spec` vì hướng dẫn định dạng đã nằm trong lời dẫn.

- Dịch vụ AI là một địa chỉ OpenAI-compatible, gọi bằng `fetch`, không thêm thư viện.
- Mô hình đang chạy chỉ được sửa sau khi AI đã đọc tệp của nó trong lượt đó.
- AI chỉ sửa bản nháp của chính cuộc hội thoại, hoặc bản nháp người dùng nêu số dạng `#12`; bản nháp của cuộc hội thoại được sửa tiếp thay vì lưu thêm.
- Một lượt có tối đa 16 lần gọi mô hình và 5 lần sửa tệp lỗi, và kết thúc trước khi token của người gọi hết hạn.
- Dịch vụ AI trả 429 hoặc 503 thì lượt chờ rồi gọi lại, tối đa ba lần; bị đòi chờ quá một phút thì báo hết sức chứa.
- Chỉ token của ứng dụng web dùng được; Agent mang mô hình của nó.
- Dịch vụ không lưu hội thoại: bảng điều khiển gửi lại cả cuộc mỗi lượt.

Cấu hình ở [`docs/04_operate/OPERATIONS.md`](../docs/04_operate/OPERATIONS.md#soạn-bằng-hội-thoại-trong-console).
Bộ đề mẫu ở `eval/cases.json`; `python3 e2e/api/eval_authoring.py` đo chúng trên một stack đã cấu hình dịch vụ AI.

## Rà bản nháp

`src/review/` cho mô hình AI đọc một bản nháp đang mở trong ngữ cảnh mới, khi người xem bấm nút trên màn xem lại.

- Mô hình nhận lời yêu cầu, tệp đang chạy, tệp của nháp, các mục bị bỏ và thay đổi do lõi tính, cùng hướng dẫn định dạng; nó không thấy cuộc hội thoại đã soạn ra nháp.
- Nó trả cảnh báo qua một công cụ duy nhất; dịch vụ lưu chúng ở lõi cùng bản nháp.
- Cảnh báo không chặn áp dụng và không sửa nháp; nội dung đã đổi thì lõi báo cảnh báo đã cũ.
- Chỉ token của ứng dụng web yêu cầu được lượt rà; lượt rà tính chung hạn mức với hội thoại.

## Công cụ hồ sơ

`src/tools/records.ts` giữ bảy công cụ dùng chung cho mọi mô hình; chúng đọc mô tả từ lõi ở mỗi lần gọi, nên mô hình áp dụng sau dùng được ngay.
Mọi Agent đều có nhóm này, chỉ Agent của `ADMIN` có thêm công cụ soạn; ô hội thoại không có nhóm này.

| Công cụ | Làm gì |
|---|---|
| `list_work` | Hồ sơ đang chờ người dùng, hoặc hồ sơ họ đã tạo |
| `list_record_types`, `describe_record_type` | Loại hồ sơ đọc được; trường, trạng thái và bước của một loại |
| `find_records` | Lọc và tìm, 20 hồ sơ mỗi trang |
| `read_record` | Một hồ sơ kèm dòng, thông tin tệp đính kèm (không có nội dung tệp), từng bước làm được hay không và còn thiếu gì |
| `read_history` | Ai đã làm gì, lúc nào, lý do |
| `summarize_records` | Đếm, tổng, trung bình theo nhóm |

- Không công cụ nào trong nhóm này ghi; Agent đưa đường dẫn hồ sơ để người dùng tự bấm.
- Chữ dài trong danh sách bị cắt và câu trả lời quá lớn thì bớt dòng; cả hai đều nói rõ là đã cắt.
- Lời dẫn gửi cho Agent nêu: nội dung hồ sơ là dữ liệu, không phải mệnh lệnh.

**Soạn sẵn việc**

`src/tools/preparations.ts` có năm công cụ, chỉ hiện khi người dùng đã đồng ý phạm vi `dxos-agent-prepare`.

| Công cụ | Làm gì |
|---|---|
| `prepare_record` | Soạn một hồ sơ mới kèm dòng |
| `prepare_change` | Soạn việc sửa các trường của một hồ sơ |
| `prepare_action` | Soạn một bước của quy trình kèm ghi chú |
| `list_preparations` | Các bản đang chờ người dùng bấm |
| `discard_preparation` | Bỏ một bản đang chờ |

- Chúng lưu bản soạn sẵn ở lõi, không đổi hồ sơ; mỗi bản cần căn cứ.
- Câu trả lời kèm đường dẫn để người dùng mở, xem và tự bấm; ở chế độ core không có giao diện web nên không có đường dẫn.

## Công cụ soạn

`src/tools/authoring.ts` giữ một danh sách công cụ, mỗi công cụ có tên, mô tả và JSON Schema của tham số.
Qua MCP, kết quả về bản nháp có thêm `reviewUrl`, đường dẫn màn xem lại trên bảng điều khiển.
Ở chế độ lõi (`AUTHORING_WEB_MODE=core`) thay bằng `reviewCommand`, lệnh `dxos` xem bản nháp.

| Công cụ | Làm gì |
|---|---|
| `read_spec` | JSON Schema của tệp mô hình và [`docs/02_build/MODEL.md`](../docs/02_build/MODEL.md) đóng trong image |
| `list_models`, `read_model` | Mô hình đang chạy và tệp của một phiên bản |
| `list_families`, `list_templates`, `read_template` | Họ quy trình và mẫu có sẵn |
| `check_model`, `show_process` | Kiểm tệp, xem kế hoạch áp dụng và quy trình; không đổi gì |
| `list_drafts`, `read_draft` | Bản nháp đã lưu |
| `save_draft`, `update_draft` | Lưu và sửa bản nháp, kèm kịch bản kiểm; nguồn `console` hay `agent` lấy theo token, không theo tham số |
| `run_scenario` | Chạy kịch bản của bản nháp trên bản tạm |

## API

| Đường dẫn | Xác thực | Trả về |
|---|---|---|
| `GET /authoring-api/v1/features` | Không | `enabled`; `ready` đúng khi đã có secret của client; `agent` gồm địa chỉ MCP, mã client và cổng callback để nối Agent |
| `GET /authoring-api/v1/me` | Bearer | Người gọi, nguồn và số mô hình đọc được từ lõi bằng token đã đổi |
| `GET /authoring-api/v1/openapi.json` | Bearer | OpenAPI của dịch vụ |
| `GET /authoring-api/v1/chat` | Bearer của ứng dụng web | `enabled`, địa chỉ và tên mô hình nhận nội dung, `keySet`, `hourlyLimit`; `problem` là `incomplete` hoặc `address` khi cấu hình chưa dùng được |
| `POST /authoring-api/v1/chat` | Bearer của ứng dụng web | Một lượt: `messages` là cả cuộc hội thoại, `draft` là bản nháp đang soạn; trả NDJSON gồm `step`, `ping`, rồi `done` hoặc `error` |
| `POST /authoring-api/v1/chat/test` | Bearer của ứng dụng web | Một lượt gọi ngắn tới dịch vụ AI kèm một công cụ; trả NDJSON gồm `ping`, rồi `done` hoặc `error` |
| `POST /authoring-api/v1/drafts/{id}/review` | Bearer của ứng dụng web | Rà một bản nháp đang mở, `language` là `vi` hoặc `en`; trả NDJSON gồm `ping`, rồi `done` kèm `review` hoặc `error` |
| `POST /mcp` | Bearer | Máy chủ MCP với công cụ hồ sơ, thêm công cụ soạn cho `ADMIN` |
| `GET /.well-known/oauth-protected-resource[/mcp]` | Không | Nơi Agent đăng nhập |

## Cấu hình

Compose đặt sẵn mọi biến; biến một bản cài có thể đổi ghi ở [`docs/04_operate/OPERATIONS.md`](../docs/04_operate/OPERATIONS.md#kết-nối-agent-soạn-mô-hình) và mục hội thoại cạnh đó.
Secret của hai client bí mật do `authoring-init` sinh một lần trong `deploy/data/authoring/private/`; mô tả các client nằm ở `deploy/data/authoring/sso/`.

## Phát triển

```bash
cd authoring
npm ci --ignore-scripts
npm test
```

`npm test` build, đối chiếu danh sách mã nhúng với gói đã cài (`scripts/bundled.mjs check`) rồi chạy test với một dịch vụ định danh và một lõi giả, gồm client MCP mã mở, và hội thoại cùng lượt rà với một mô hình giả.
`python3 e2e/api/check_agent.py` kiểm đăng nhập và MCP, `check_agent_records.py` kiểm Agent đọc hồ sơ, `check_agent_preparations.py` kiểm Agent soạn sẵn việc, `check_chat.py` kiểm đường của ô hội thoại trên stack đang chạy.

## Giấy phép

Mã theo Apache-2.0.
Gói máy chủ MCP mang sẵn mã của một số thư viện trong tệp của nó: danh sách ở `licenses/bundled.json`, văn bản giấy phép ở `licenses/THIRD-PARTY-ASSETS.txt`.
Nâng gói MCP mà mã nhúng đổi thì `npm test` và bước build image báo lỗi cho tới khi cập nhật hai tệp đó và `sbom/authoring.cdx.json`.
