# Phase 20: Agent của nhân viên đọc và báo

| Mục | Giá trị |
|---|---|
| Trạng thái | Draft |
| Mức độ | Quan trọng |
| Nhóm ưu tiên | A |
| Module chính | `dx-model`, `dx-core`, `dx-engine`, `authoring/`, frontend, deploy |
| Người phụ trách | KhuongSpring |
| Phụ thuộc | không |

## 1. Tham chiếu

| Nguồn yêu cầu | Nội dung | Mức độ | Phạm vi trong phase này |
|---|---|---|---|
| Quyết định D1 đến D8 ở [`01_PLAN.md`](./01_PLAN.md#quyết-định-thiết-kế-đã-chốt) | Agent chuẩn bị, người quyết định | Quan trọng | Phần đọc và báo; phần chuẩn bị ở [phase 21](../phase-21-agent-prepare/00_OVERVIEW.md) |
| `ROADMAP.md`, mục "Agent làm việc qua quy trình" | Đưa API hồ sơ thành công cụ cho Agent | Quan trọng | Một phần (đọc) |
| `docs/dynamic-core/BACKLOG.md`, dòng "Giới hạn của soạn mô hình bằng AI" | Agent không đọc và không vận hành hồ sơ | Theo dõi | Viết lại khi đóng phase |

## 2. Lý do

- Vấn đề đang gặp: Agent chỉ soạn được tệp mô hình, và chỉ của quản trị viên.
  Nhân viên có 40 phiếu chờ thì vẫn phải tự mở từng phiếu.
- Vì sao làm trước phase 21: Agent chưa ghi gì nên rủi ro thấp, mà đã có ích ngay.
  Phần đăng nhập, công tắc và giới hạn quyền dựng ở đây là nền cho phase 21.

## 3. Tổng quan sửa đổi

Tệp mô hình có thêm một công tắc cho từng loại hồ sơ; không khai thì Agent không đọc được.
Lõi mở một cửa riêng cho Agent: chỉ các API đọc, chỉ loại hồ sơ đã bật, đúng quyền của người chủ.
Dịch vụ MCP đang chạy có thêm bộ công cụ đọc hồ sơ và nhận cả người không phải `ADMIN`.
Web có trang để mỗi nhân viên tự nối và ngắt Agent của mình.

| Module hoặc lớp | Có thay đổi | Ghi chú ngắn |
|---|---|---|
| `dx-model` (định dạng tệp mô hình) | Có | Khóa `ai.agents` |
| `dx-core` (thư viện dùng chung) | Có | Biết token đi từ client nào, đếm lượt gọi của Agent riêng, lọc nhật ký |
| `dx-engine` (API chung, quy trình, áp dụng mô hình) | Có | Danh sách API của Agent, chặn loại hồ sơ chưa bật, API "làm được gì, còn thiếu gì", nhật ký đọc |
| `dx-monitor` (giám sát) | Có | Lượt đọc của Agent không tính là thao tác quản trị |
| `authoring/` (dịch vụ MCP) | Có | Công cụ đọc hồ sơ, đăng nhập của nhân viên |
| Frontend (web) | Có | Trang "Agent của tôi", công tắc trong trình soạn mô hình |
| Data / Migration | Không | |
| Infra / Deploy / CI | Có | Một client Keycloak mới, giới hạn tốc độ của cổng |
| Docs | Có | |

## 4. Phạm vi

- Trong phạm vi:
  - Bật Agent cho từng loại hồ sơ trong tệp mô hình; dòng con mở theo hồ sơ cha.
  - Agent xem việc đang chờ, tìm và đọc hồ sơ, đọc lịch sử, đếm và tính tổng.
  - Agent biết một hồ sơ làm được bước nào và còn thiếu gì.
  - Nhân viên nối Agent từ máy của mình tới bản cài có HTTPS, tự ngắt được.
  - Quản trị viên tra được Agent của ai đã đọc hồ sơ nào.
- Ngoài phạm vi:
  - Agent soạn bản chuẩn bị (phase 21).
  - Agent đọc nội dung tệp đính kèm; phase này chỉ thấy tên, loại và dung lượng.
  - Che riêng từng trường với Agent.
  - Agent tự nhận tin khi có việc mới; Agent chỉ làm khi người chủ gọi.
  - Agent không có người chủ.
- Giả định: người dùng có một Agent hỗ trợ MCP; bản cài nhiều người dùng đã có tên miền và HTTPS theo [`DEPLOY.md`](../04_operate/DEPLOY.md).
- Ranh giới lõi và mô hình: khóa `ai.agents` ở `dx-model`; chặn quyền ở `dx-engine`; công cụ đọc mô tả mô hình lúc chạy nên không chứa tên loại hồ sơ hay vai nào.

## 5. Ưu điểm và hạn chế

- Ưu điểm:
  - Áp dụng một mô hình có bật công tắc là Agent làm việc được ngay, không viết mã.
  - Không thêm đường đọc dữ liệu mới: Agent đi qua đúng API và đúng quyền của người chủ.
- Hạn chế:
  - Nội dung hồ sơ đi tới dịch vụ AI mà nhân viên dùng; DX-OS không kiểm soát được phần sau đó.
  - Người để Agent điều khiển trình duyệt đang đăng nhập thì DX-OS không phân biệt được.
- Trade-off lớn: xem [`04_TRADEOFFS_RISKS.md`](./04_TRADEOFFS_RISKS.md).

## 6. Kết quả đầu ra mong đợi (Definition of Done)

- Demo được, với một tệp mở rộng (`extends`) mẫu đổi trả hàng `retail_return` để bật công tắc:
  - Nhân viên cửa hàng nối Agent từ máy của mình, hỏi "phiếu nào đang chờ tôi, phiếu nào thiếu gì".
  - Agent trả lời đúng danh sách ở Hộp việc và chỉ ra phiếu chưa có minh chứng.
  - Nhân viên mở phiếu trên web rồi tự duyệt.
- Sản phẩm bàn giao: mã, tài liệu cho nhân viên và người triển khai, script kiểm trong `e2e/api/`.
- Tiêu chí đo được:
  - Token đi từ cửa Agent gọi bất kỳ API ghi nào đều nhận 403.
  - Token của Agent gọi thẳng lõi nhận 401.
  - Loại hồ sơ chưa bật không xuất hiện ở bất kỳ công cụ nào, và gọi thẳng tên thì bị từ chối, kể cả khi người chủ là `ADMIN`.
  - Agent gọi vượt mức thì chỉ Agent bị chặn, người chủ vẫn dùng web bình thường.
  - Với loại đã bật, Agent thấy đúng những hồ sơ người chủ thấy trên web, không hơn, kể cả quyền theo đơn vị.
  - Áp dụng một mô hình mới có bật công tắc thì Agent đang nối đọc được ngay, không khởi động lại dịch vụ.
  - Agent đã nối trước khi nâng bản phải được người dùng đồng ý lại mới đọc được hồ sơ.
  - Bỏ công tắc rồi áp dụng lại thì Agent mất quyền đọc ở lần gọi kế tiếp.
  - Mỗi lần Agent đọc có một dòng nhật ký, không chứa nội dung hồ sơ.
- Với mẫu `retail` và một mô hình chưa bật công tắc: áp dụng được vào hệ thống rỗng, áp dụng lại cùng tệp không làm gì, và `python3 e2e/api/check_conformance.py <tên mô hình>` đạt mà không sửa mã lõi.
- Bằng chứng: cột "Kết quả" của [`03_TEST_PLAN.md`](./03_TEST_PLAN.md).

## 7. Phụ thuộc và thứ tự

- Cần từ phase trước: không.
- Phase sau cần từ phase này: đăng nhập của nhân viên, công tắc `ai.agents`, danh sách API của Agent, API "làm được gì, còn thiếu gì".

## 8. Câu hỏi mở và quyết định cần chốt

| # | Câu hỏi | Lựa chọn và khuyến nghị | Cần trước | Kết luận |
|---|---|---|---|---|
| Q1 | Công tắc đặt ở đâu | A: từng loại hồ sơ, B: cả mô hình; khuyến nghị A vì một mô hình có thể vừa có đơn nghỉ phép vừa có bảng lương | WP20-02 | A: từng loại hồ sơ |
| Q2 | Agent có đọc nội dung tệp đính kèm không | A: chỉ tên, loại, dung lượng, B: tải được tệp; khuyến nghị A vì tệp hay chứa giấy tờ cá nhân, và tên tệp đủ để biết "thiếu minh chứng" | WP20-03 | A: chỉ tên, loại, dung lượng |
| Q3 | Có cho che riêng từng trường với Agent không | A: chưa, trường nhạy cảm thì không bật loại hồ sơ đó, B: thêm khóa ở trường; khuyến nghị A, ghi vào BACKLOG và làm khi có người cần | WP20-02 | A: chưa; ghi vào BACKLOG khi đóng phase |
| Q4 | Mẫu có sẵn nào bật công tắc | A: chỉ `retail` để làm ví dụ, B: không mẫu nào, C: mọi mẫu; khuyến nghị B và tài liệu chỉ cách bật, vì người dùng mẫu phải tự quyết việc gửi dữ liệu cho dịch vụ AI | WP20-02 | B: không mẫu nào bật; tài liệu chỉ cách bật |
| Q5 | Dòng con (`owner_via`) có mở theo hồ sơ cha không | A: luôn theo hồ sơ cha, B: công tắc riêng; khuyến nghị A vì Agent thấy tổng tiền mà không thấy các dòng thì báo sai là đủ hay thiếu | WP20-02 | A: theo hồ sơ cha, dòng con không có công tắc |
| Q6 | Hồ sơ đã mở trỏ tới loại chưa mở thì Agent thấy gì | A: chỉ thấy mã số, B: thấy cả tên; khuyến nghị A vì loại không có trường tên thì lõi lấy trường chữ đầu tiên, có thể là nội dung nhạy cảm | WP20-02 | A: chỉ mã số; kế hoạch nhắc loại nào chưa mở |

## 9. Tài liệu cần cập nhật khi xong

- [x] `README.md`, `README_EN.md`, `CHANGELOG.md` (chỉ ghi trạng thái cuối).
- [x] Swagger (springdoc) và `docs/03_integrate/API.md`.
- [x] `docs/02_build/MODEL.md` (khóa `ai.agents`), `docs/02_build/AI.md`, `docs/01_start/FEATURES.md`, `docs/01_start/GLOSSARY.md`.
- [x] `docs/04_operate/OPERATIONS.md` (nối Agent, biến môi trường, tra nhật ký), `authoring/README.md`.
- [x] `website/docs/huong-dan/nguoi-xu-ly.md`, `nguoi-nop.md` và `website/developers/huong-dan/nguoi-trien-khai.md`.
- [x] `ARCHITECTURE.md` (đường đi của Agent) và mục "Thêm một nghiệp vụ mới" ở `CONTRIBUTING.md`.
- [x] `deploy/.env.example` nếu đổi cấu hình.
- [x] `ROADMAP.md`: mục "Agent làm việc qua quy trình" ghi Agent luôn có người chủ, không dùng tài khoản máy.
- [x] `docs/dynamic-core/BACKLOG.md`: viết lại các dòng về phạm vi AI và Agent, thêm việc phát sinh.
- [x] Đồng bộ bản tiếng Anh và đóng dấu `docs/translations.json`.
