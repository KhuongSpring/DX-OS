# Plan thực hiện: Phase 21

Plan tổng quan theo từng work package (WP).
Việc chi tiết nằm ở [`02_CHECKLIST.md`](./02_CHECKLIST.md).
Thứ tự làm: Spec → Swagger → Code.

## Nhánh và pull request

- Một nhánh tách từ `Khuong/main` mới nhất, và một pull request vào `Khuong/main`.
- Các WP là các commit trên nhánh đó; CI và bot chạy ở mỗi lần push.
- Không tạo issue cho từng WP; mô tả pull request ghi các việc đã xong.

## Thứ tự và phụ thuộc

```text
WP21-01 bản chuẩn bị ở lõi ── WP21-02 người bấm và lịch sử ── WP21-04 giao diện ──┐
          └──────────────── WP21-03 công cụ của Agent ────────────────────────────┤
                                                                                   └─ WP21-05 tài liệu, đóng phase
```

WP21-02 và WP21-03 làm song song được.

## WP21-01: Bản chuẩn bị ở lõi

- Mục tham chiếu: E1, E2, E5, E6, Q1, Q3.
- Mục tiêu: Agent lưu được điều nó định làm, mà không đụng vào hồ sơ.

**Hành vi thay đổi**

| Tình huống | Hành vi hiện tại | Hành vi sau thay đổi |
|---|---|---|
| Agent muốn sửa hồ sơ | 403 | Vẫn 403; lưu được bản chuẩn bị |
| Loại hồ sơ khai `ai.agents: prepare` | Giá trị lạ | Agent đọc và chuẩn bị được |
| Loại hồ sơ khai `ai.agents: read` | Agent đọc được | Không đổi, không chuẩn bị được |
| Hồ sơ đổi sau khi chuẩn bị | | Bản chuẩn bị được đánh dấu là đã cũ |

**Hướng làm**

- Theo mã của phần đọc:
  - `DataService.access` cố ý không trả quyền ghi cho cửa Agent, nên phép kiểm lúc lưu phải hỏi riêng quyền ghi của người chủ, và không mở quyền ghi ở hàm này.
  - Với hồ sơ đã lưu, bước đi được và trường còn thiếu lấy từ phép kiểm của `GET …/{id}/actions`, không viết lại.
  - Bản chuẩn bị tạo mới chưa có mã hồ sơ nên không gọi được đường đó: kiểm nội dung bằng phần kiểm tách từ `DataService.create`.
  - `AgentRecordsPolicy` chỉ có các đường `GET`; các đường của bản chuẩn bị được thêm từng dòng, và danh sách trong `check_agent_records.py` đổi theo.
  - `agents` ở mô tả loại hồ sơ có thêm giá trị `prepare`; trang "Agent của tôi" và trình soạn phải hiện được giá trị này.
- `dx-model`: `ai.agents` nhận thêm `prepare`, bao gồm cả `read`; kế hoạch nêu việc mở rộng.
- `dx-engine`: API `/api/v1/preparations` để tạo, sửa, liệt kê, xem và bỏ.
- Một bản chuẩn bị gồm:

| Phần | Nội dung |
|---|---|
| Đích | Mô hình, loại hồ sơ, mã hồ sơ (trống khi tạo mới) |
| Việc | Tạo, sửa trường, hoặc một bước của quy trình |
| Nội dung | Giá trị các trường và các dòng, hoặc ghi chú của bước |
| Căn cứ | Bắt buộc: dựa vào đâu mà đề xuất như vậy |
| Chỗ chưa chắc | Tùy chọn |
| Phiên bản | Phiên bản hồ sơ và phiên bản mô hình lúc chuẩn bị |

- Lúc lưu, lõi kiểm bằng đúng phép kiểm của lúc ghi: trường có thật, kiểu, lựa chọn, tham chiếu, vai được điền, bước đi được từ trạng thái hiện tại.
  Giá trị sai thì từ chối để Agent sửa; trường bắt buộc còn trống thì vẫn lưu và trả danh sách còn thiếu, vì có thứ chỉ người mới bổ sung được, như tệp.
  Để dùng chung, tách phần kiểm trong `DataService.create` và `update` thành bước gọi được riêng.
- Chỉ người chủ đọc và bỏ được; tạo và sửa chỉ từ cửa Agent.
  Mỗi lần liệt kê hay mở, lõi kiểm lại quyền hiện tại của người chủ trên hồ sơ đích, vì bản chuẩn bị chứa dữ liệu của hồ sơ đó.
  Không còn quyền thì bản đó không hiện và không mở được, rồi tự xóa theo hạn.
- Có giới hạn số bản đang mở mỗi người và dung lượng mỗi bản.
- Một việc dọn định kỳ xóa bản quá hạn, theo cách của `IdempotencyCleanup`; gỡ mô hình thì xóa các bản của mô hình đó.
- Thêm các API này vào danh sách của cửa Agent, trừ việc bấm.

**Phạm vi ảnh hưởng**

- Module: `dx-model`, `dx-engine`.
- File chính: `ModelParser.java`, `ModelDiff.java`, `DataService.java`, `ApplyService.java` (gỡ mô hình), gói mới cho bản chuẩn bị.
- Endpoint, bảng DB, biến môi trường: `/api/v1/preparations`; bảng `engine.record_preparation`; số ngày giữ.
- Vai và client bị ảnh hưởng: chỉ cửa Agent và người chủ.
- Tương thích ngược và dữ liệu cũ: bảng mới, không đổi dữ liệu cũ.

**Kết quả đầu ra**

- Lưu, sửa, liệt kê, bỏ được bản chuẩn bị cho ba việc; hồ sơ và lịch sử không đổi dòng nào.

**Phụ thuộc, lưu ý**: phần đọc đã vào `Khuong/main`, Q1, Q3.

## WP21-02: Người bấm và lịch sử

- Mục tham chiếu: E3, E4, Q2, Q4.
- Mục tiêu: người bấm qua đúng đường ghi đang có, và lịch sử nói được Agent đã chuẩn bị.

**Hành vi thay đổi**

| Tình huống | Hành vi hiện tại | Hành vi sau thay đổi |
|---|---|---|
| Tạo, sửa, làm một bước bình thường | Ghi tên người làm | Không đổi |
| Làm việc đó từ một bản chuẩn bị | | Ghi tên người làm, kèm dấu "Agent chuẩn bị" |
| Người sửa nội dung trước khi bấm | | Dấu ghi rõ là đã sửa |
| Bản chuẩn bị đã dùng, của người khác, hoặc cho hồ sơ khác | | Từ chối, không ghi gì |

**Hướng làm**

- Các API ghi đang có (tạo bằng JSON, tạo kèm tệp, sửa, làm một bước) nhận thêm header `Dxos-Preparation: <số>`.
  Không có API "bấm" riêng, nên không có đường ghi thứ hai phải giữ cho khớp quyền.
- Trong cùng giao dịch với việc ghi, lõi khóa bản chuẩn bị, kiểm đúng chủ, đúng đích, còn mở, rồi đánh dấu đã dùng.
- Khóa chống gửi trùng (`Idempotency-Key`) tính cả số của bản chuẩn bị.
  Gửi lại đúng yêu cầu cũ thì nhận câu trả lời cũ, không bị báo là bản đã dùng; cùng khóa mà khác bản thì bị từ chối như khi khác nội dung.
- `engine.record_event` có thêm một cột cho dấu này: trống, Agent chuẩn bị, hoặc Agent chuẩn bị rồi người sửa.
  Lõi tự so nội dung gửi lên với bản chuẩn bị để biết có sửa hay không, không tin lời bên gọi.
- Dấu nằm trong chuỗi lịch sử chống sửa: thêm phiên bản 3 của hàm băm cho dòng mới; dòng cũ vẫn kiểm bằng phiên bản 1 và 2, như lần đổi trước ở `V11`.
- API lịch sử và webhook có thêm trường này.

**Phạm vi ảnh hưởng**

- Module: `dx-engine`.
- File chính: `DataController.java`, `IdempotencyService.java`, `RecordWriter.java`, `DataService.java`, `EventLog.java`, `RecordEventPublisher`, migration mới.
- Endpoint, bảng DB, biến môi trường: header mới; cột mới của `record_event`.
- Vai và client bị ảnh hưởng: không vai nào thêm quyền.
- Tương thích ngược và dữ liệu cũ: bên nhận webhook cũ bỏ qua trường mới; dòng lịch sử cũ giữ nguyên hash.

**Kết quả đầu ra**

- Mọi phép từ chối của lúc bấm tay cho cùng kết quả khi bấm từ bản chuẩn bị; kiểm chuỗi lịch sử đạt trên bản cài có dữ liệu cũ.

**Phụ thuộc, lưu ý**: WP21-01, Q2, Q4.
Số của migration lấy theo số lớn nhất trên `Khuong/main` lúc merge.

## WP21-03: Công cụ chuẩn bị của Agent

- Mục tham chiếu: E1, E2, E7.
- Mục tiêu: Agent biến "phiếu này thiếu minh chứng" thành một bản chuẩn bị mở được ngay.

**Hướng làm**

- Công cụ, dùng chung cho mọi mô hình:

| Công cụ | Làm gì |
|---|---|
| `prepare_record` | Soạn sẵn một hồ sơ mới, cả các dòng |
| `prepare_change` | Soạn sẵn việc sửa vài trường |
| `prepare_action` | Soạn sẵn một bước cùng ghi chú |
| `list_preparations` | Các bản đang chờ chủ bấm, bản nào đã cũ, còn thiếu gì |
| `discard_preparation` | Bỏ một bản |

- Mỗi công cụ trả về đường dẫn để người mở đúng bản đó trên web.
- Hướng dẫn gửi kèm cho Agent:
  - Nói rõ với người dùng rằng chưa có gì được gửi đi.
  - Căn cứ phải chỉ ra trường hoặc hồ sơ cụ thể, không viết "hợp lệ".
  - Không chắc thì ghi vào chỗ chưa chắc, không đoán.
- Việc soạn sẵn là một client scope mới cần đồng ý, gắn mặc định vào `dxos-agent`, nên Agent đã nối phải đồng ý lại.
  Thêm `aud` mới bằng mapper gắn thẳng vào `dxos-agent` thì phiên đang nối tự có thêm quyền mà không ai được hỏi.
  Chỉ đổi chữ của phạm vi cũ thì phiên đang nối không bị hỏi lại.
  Phạm vi mới đi cùng đường với phạm vi hồ sơ trong `authoring-sso.sh`.

**Phạm vi ảnh hưởng**

- Module: `authoring/`, phạm vi đồng ý ở Keycloak.
- Tương thích ngược và dữ liệu cũ: công cụ đọc giữ nguyên.

**Kết quả đầu ra**

- Client MCP mã mở chuẩn bị được cả ba việc trên hai mô hình khác nhau.

**Phụ thuộc, lưu ý**: WP21-01.

## WP21-04: Giao diện

- Mục tham chiếu: E3, E4.
- Mục tiêu: người chủ đọc được Agent định làm gì và vì sao, trước khi thấy nút bấm.

**Hành vi thay đổi**

| Tình huống | Hành vi hiện tại | Hành vi sau thay đổi |
|---|---|---|
| Hộp việc | Hồ sơ đang chờ | Hồ sơ có bản chuẩn bị được đánh dấu; có mục riêng cho hồ sơ mới Agent soạn |
| Mở hồ sơ có bản chuẩn bị | | Khối ở đầu trang: việc đề xuất, căn cứ, chỗ chưa chắc, nút mở và nút bỏ |
| Mở việc tạo hoặc sửa | Form trống hoặc giá trị hiện tại | Form điền sẵn, trường do Agent điền được đánh dấu |
| Mở một bước | Ghi chú trống | Ghi chú điền sẵn, sửa được |
| Dòng lịch sử | Tên người | Tên người, kèm "Agent chuẩn bị" khi có |

**Hướng làm**

- Dùng lại form tạo, form sửa và nút hành động đang có; chỉ thêm giá trị điền sẵn và header.
- Căn cứ và chỗ chưa chắc luôn hiện, không nằm trong phần gập.
- Bản đã cũ thì nói hồ sơ đã đổi và cho xem lại; bản còn thiếu trường thì chỉ ra trường.
- Không có nút bấm cho nhiều bản cùng lúc.
- Nội dung do Agent viết hiện như chữ thường, không dựng thành liên kết hay định dạng.
- Đủ tiếng Việt và tiếng Anh, dùng được trên điện thoại.

**Phạm vi ảnh hưởng**

- Module: frontend.
- File chính: `InboxPage.tsx`, `caseParts.tsx`, `resources.tsx`, `dataProvider.ts`, `types.ts`, `shell/en/`.

**Kết quả đầu ra**

- Nhân viên chưa đọc tài liệu vẫn hiểu Agent đề xuất gì, sửa được và bấm được, trên web thật.

**Phụ thuộc, lưu ý**: WP21-02.

## WP21-05: Tài liệu và đóng phase

- Mục tiêu: tài liệu khớp hệ thống đang chạy, và phase 21 sẵn sàng vào `Khuong/main`.

**Hướng làm**

- Cập nhật các tài liệu ở [mục 9 của tổng quan](./00_OVERVIEW.md#9-tài-liệu-cần-cập-nhật-khi-xong).
- Chạy demo đọc rồi soạn sẵn trên bản dựng từ clone sạch, và trên một bản cài cũ được cập nhật.
- Gộp việc còn lại vào `docs/dynamic-core/BACKLOG.md`, xóa thư mục phase.

**Kết quả đầu ra**

- CI của pull request vào `Khuong/main` xanh; không còn thư mục phase trong repo.

**Phụ thuộc, lưu ý**: các WP trên.

## Thay đổi hợp đồng (API, schema, cấu hình)

| Loại | Đối tượng | Thay đổi | Phá tương thích? |
|---|---|---|---|
| Endpoint | `/api/v1/preparations` | Mới | Không |
| Endpoint | Tạo (cả kèm tệp), sửa và làm một bước ở `/api/v1/data/...` | Nhận thêm header `Dxos-Preparation` | Không |
| Endpoint | `GET /api/v1/data/{model}/{entity}/{id}/events` | Thêm trường cho dấu "Agent chuẩn bị" | Không |
| Webhook | Thông điệp của hồ sơ | Thêm trường tương ứng | Không |
| Tệp mô hình | `entities.<tên>.ai.agents` | Nhận thêm `prepare` | Không |
| Bảng DB | `engine.record_preparation` | Bảng mới | Không |
| Bảng DB | `engine.record_event` | Cột mới; dòng mới băm bằng phiên bản 3 | Không |
| MCP | `/mcp` | Thêm năm công cụ | Không; Agent đã nối phải đồng ý lại |
| Biến môi trường | Số ngày giữ bản chuẩn bị | Mới, có mặc định | Không |

## Dữ liệu, migration và rollback

- Migration: thêm bảng, thêm cột và hàm băm phiên bản 3, thuộc `db/migration/engine`, chạy lúc khởi động.
- Dữ liệu cũ: không sửa dòng lịch sử nào.
- Rollback: hạ `ai.agents` về `read` là dừng việc chuẩn bị; quay về bản trước cần khôi phục bản sao lưu, như mọi bản có migration.

## Quyết định kế thừa từ phần đọc

| # | Quyết định | Lý do ngắn |
|---|---|---|
| D1 | Agent nào cũng có một người chủ; người đó quyết định và chịu trách nhiệm | Agent làm sai thì biết hỏi ai |
| D2 | Agent chỉ đọc và chuẩn bị, không bao giờ ghi thẳng vào hồ sơ | DX-OS không kiểm được lời "chủ tôi đã đồng ý" của Agent |
| D3 | Mặc định đóng với Agent, bật trong tệp mô hình | Việc bật được xem trước và lưu phiên bản như mọi thay đổi |
| D4 | Chặn ở lõi, không trông vào Agent hay dịch vụ MCP | Hồ sơ có thể chứa lời dụ Agent |
| D5 | Một cổng MCP, hai client đổi token: một cho soạn mô hình, một cho hồ sơ | Phần soạn không đọc được hồ sơ, phần hồ sơ không mang quyền `ADMIN` |
| D6 | Phần "còn thiếu gì" do lõi trả lời | Một chỗ tính, khớp với lúc bấm thật |
| D7 | Vài công cụ chung đọc mô tả mô hình lúc chạy, không sinh công cụ cho từng mô hình | Thêm quy trình không phải thêm mã, và Agent ít chọn nhầm công cụ |
| D8 | Agent nối được từ máy khác | Mỗi nhân viên một Agent thì Agent không ở trên máy chủ |
| D9 | Dòng con mở theo hồ sơ cha; tham chiếu tới loại chưa bật chỉ hiện mã số | Hồ sơ đọc được thì đọc trọn, còn loại chưa bật không lộ gì |

## Quyết định thiết kế đã chốt

| # | Quyết định | Lý do ngắn |
|---|---|---|
| E1 | Bản chuẩn bị lưu riêng, không tạo hồ sơ nháp trong bảng dữ liệu | Hồ sơ chưa ai nộp không lẫn vào danh sách, báo cáo và mã số |
| E2 | Căn cứ là bắt buộc | Người có thứ để kiểm, không chỉ thấy "nên duyệt" |
| E3 | Bấm qua đúng API ghi đang có, kèm số của bản chuẩn bị | Quyền và phép kiểm chỉ có một chỗ |
| E4 | Lịch sử ghi người bấm là người làm; Agent chỉ là dấu kèm theo | Người chịu trách nhiệm là người bấm |
| E5 | Chỉ người chủ thấy bản chuẩn bị của mình | Đó là bản nháp cá nhân, chưa phải hồ sơ |
| E6 | Kiểm lúc lưu để Agent sửa sớm, kiểm lại đầy đủ lúc bấm | Hồ sơ có thể đổi giữa hai lúc |
| E7 | Công cụ chung cho mọi mô hình | Như D7 |
