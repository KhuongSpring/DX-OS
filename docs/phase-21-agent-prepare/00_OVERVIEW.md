# Phase 21: Agent chuẩn bị, người bấm

| Mục | Giá trị |
|---|---|
| Trạng thái | Draft |
| Mức độ | Quan trọng |
| Nhóm ưu tiên | A |
| Module chính | `dx-model`, `dx-engine`, `authoring/`, frontend |
| Người phụ trách | KhuongSpring |
| Phụ thuộc | [Phase 20](../phase-20-agent-read/00_OVERVIEW.md) đã đóng |

## 1. Tham chiếu

| Nguồn yêu cầu | Nội dung | Mức độ | Phạm vi trong phase này |
|---|---|---|---|
| Quyết định D1 đến D8 của [phase 20](../phase-20-agent-read/01_PLAN.md#quyết-định-thiết-kế-đã-chốt) | Agent có người chủ, không ghi thẳng vào hồ sơ | Quan trọng | Phần chuẩn bị |
| Quyết định E1 đến E7 ở [`01_PLAN.md`](./01_PLAN.md#quyết-định-thiết-kế-đã-chốt) | Cách lưu, bấm và ghi lịch sử | Quan trọng | Toàn bộ |
| `ROADMAP.md`, mục "Agent làm việc qua quy trình" | Agent làm việc trên hồ sơ | Quan trọng | Phần còn lại |

## 2. Lý do

- Vấn đề đang gặp: sau phase 20 Agent biết phiếu nào thiếu gì, nhưng người vẫn phải tự gõ lại từng ghi chú và từng trường.
- Vì sao tách khỏi phase 20: phần này thêm chỗ lưu, đổi lịch sử chống sửa và đổi form trên web; nên dựng khi phần đọc đã chạy đúng quyền.

## 3. Tổng quan sửa đổi

Agent lưu một "bản chuẩn bị": tạo hồ sơ này, sửa trường kia, hoặc làm bước này với ghi chú này.
Bản chuẩn bị nằm riêng, không đụng hồ sơ, và chỉ người chủ thấy.
Người chủ mở nó trên web, thấy form hay bước đã điền sẵn cùng căn cứ và chỗ chưa chắc, sửa nếu cần rồi tự bấm.
Lịch sử hồ sơ ghi người bấm, và ghi rằng Agent của người đó đã chuẩn bị.

| Module hoặc lớp | Có thay đổi | Ghi chú ngắn |
|---|---|---|
| `dx-model` (định dạng tệp mô hình) | Có | `ai.agents` nhận thêm `prepare` |
| `dx-core` (thư viện dùng chung) | Không | |
| `dx-engine` (API chung, quy trình, áp dụng mô hình) | Có | Bản chuẩn bị, dấu "Agent chuẩn bị" trong lịch sử, webhook |
| `dx-monitor` (giám sát) | Không | |
| `authoring/` (dịch vụ MCP) | Có | Công cụ chuẩn bị |
| Frontend (web) | Có | Hộp việc, trang hồ sơ, form điền sẵn, dòng lịch sử |
| Data / Migration | Có | Bảng bản chuẩn bị, cột mới ở lịch sử |
| Infra / Deploy / CI | Có | Một phạm vi đồng ý mới ở Keycloak |
| Docs | Có | |

## 4. Phạm vi

- Trong phạm vi:
  - Chuẩn bị ba việc: tạo hồ sơ (cả các dòng), sửa trường, làm một bước của quy trình.
  - Mỗi bản có căn cứ bắt buộc và chỗ chưa chắc.
  - Người chủ xem, sửa, bấm, hoặc bỏ.
  - Lịch sử và webhook cho biết bước nào do Agent chuẩn bị.
- Ngoài phạm vi:
  - Bấm một lần cho nhiều bản chuẩn bị.
  - Agent đính kèm tệp; người tự thêm tệp ở form.
  - Soạn sẵn việc giao hồ sơ cho người khác.
  - Mở bớt bước để Agent tự làm không cần người bấm.
  - Chuyển bản chuẩn bị cho người khác bấm.
  - Màn theo dõi cho quản trị viên.
- Giả định: người chủ có web; ở chế độ lõi không có web thì ứng dụng ngoài gọi API để bấm.
- Ranh giới lõi và mô hình: bản chuẩn bị dùng chung cho mọi loại hồ sơ; lõi không biết bước nào là "duyệt", nên mọi bước đều do người bấm.

## 5. Ưu điểm và hạn chế

- Ưu điểm:
  - Người không phải gõ lại, nhưng vẫn là người quyết định và để lại dấu vết.
  - Bấm đi qua đúng API và đúng phép kiểm đang có, không có đường ghi thứ hai.
- Hạn chế:
  - Mỗi việc vẫn cần một lần mở và một lần bấm; đây là chủ ý.
  - Bản chuẩn bị cũ đi khi hồ sơ thay đổi.
- Trade-off lớn: xem [`04_TRADEOFFS_RISKS.md`](./04_TRADEOFFS_RISKS.md).

## 6. Kết quả đầu ra mong đợi (Definition of Done)

- Demo được, với một tệp mở rộng (`extends`) mẫu đổi trả hàng `retail` để bật `ai.agents: prepare`:
  - Agent của nhân viên chuẩn bị "Yêu cầu bổ sung" cho ba phiếu thiếu minh chứng, mỗi phiếu một lý do.
  - Nhân viên thấy ba phiếu đó trong Hộp việc, mở từng phiếu, sửa một câu ghi chú rồi bấm.
  - Lịch sử ghi tên nhân viên, kèm "Agent chuẩn bị", và phiếu bị sửa ghi rõ đã được sửa trước khi bấm.
- Sản phẩm bàn giao: mã, migration, tài liệu, script kiểm.
- Tiêu chí đo được:
  - Không có lời gọi nào từ cửa Agent làm thay đổi một hồ sơ hay lịch sử của nó.
  - Bản chuẩn bị chỉ người chủ đọc được; quản trị viên cũng không.
  - Bấm từ bản chuẩn bị bị từ chối đúng như khi bấm tay: sai quyền, hồ sơ đã đổi, thiếu trường, tự duyệt.
  - Một bản chuẩn bị dùng được đúng một lần, kể cả khi bấm hai lần liền nhau.
  - Kiểm chuỗi lịch sử vẫn đạt với dòng cũ, dòng mới, và phát hiện được khi dấu "Agent chuẩn bị" bị sửa.
  - Loại hồ sơ chỉ khai `read` thì Agent không chuẩn bị được.
- Với mẫu `retail` và một mô hình chưa bật công tắc: áp dụng được vào hệ thống rỗng, áp dụng lại cùng tệp không làm gì, và `python3 e2e/api/check_conformance.py <tên mô hình>` đạt mà không sửa mã lõi.
- Bằng chứng: cột "Kết quả" của [`03_TEST_PLAN.md`](./03_TEST_PLAN.md).

## 7. Phụ thuộc và thứ tự

- Cần từ phase trước: đăng nhập của nhân viên, công tắc `ai.agents`, danh sách API của Agent, API "làm được gì, còn thiếu gì".
- Phase sau cần từ phase này: chưa có phase nào được lên; việc mở bớt bước cho Agent tự làm và màn theo dõi cho quản trị viên chờ người dùng thật.

## 8. Câu hỏi mở và quyết định cần chốt

| # | Câu hỏi | Lựa chọn và khuyến nghị | Cần trước | Kết luận |
|---|---|---|---|---|
| Q1 | Agent có được chuẩn bị cả bước duyệt và từ chối không | A: mọi bước, B: chỉ bước được khai trong mô hình; khuyến nghị A vì người vẫn là người bấm và lõi không biết bước nào là quyết định, đổi lại phải có căn cứ và không bấm hàng loạt | WP21-01 | A: mọi bước, căn cứ bắt buộc, không bấm hàng loạt |
| Q2 | Người sửa bản chuẩn bị trước khi bấm thì lịch sử ghi gì | A: ghi thêm "đã sửa trước khi bấm", B: chỉ ghi "Agent chuẩn bị"; khuyến nghị A để biết nội dung gửi lên khác bản Agent soạn, dù dấu này không chứng minh người bấm đã đọc căn cứ | WP21-02 | A: ghi thêm "đã sửa trước khi bấm" |
| Q3 | Bản chuẩn bị giữ bao lâu | Khuyến nghị 30 ngày rồi tự xóa, đổi được bằng cấu hình | WP21-01 | 30 ngày, đổi được bằng cấu hình |
| Q4 | Webhook có báo bước do Agent chuẩn bị không | Khuyến nghị có, thêm một trường, bên nhận cũ bỏ qua được | WP21-02 | Có, thêm một trường |

## 9. Tài liệu cần cập nhật khi xong

- [ ] `README.md`, `README_EN.md`, `CHANGELOG.md` (chỉ ghi trạng thái cuối).
- [ ] Swagger (springdoc), `docs/03_integrate/API.md`, `docs/03_integrate/DATA.md`, `docs/03_integrate/INTEGRATIONS.md` (trường mới của webhook).
- [ ] `docs/02_build/MODEL.md` (giá trị `prepare`), `docs/02_build/AI.md`, `docs/01_start/FEATURES.md`.
- [ ] `docs/04_operate/OPERATIONS.md` (thời hạn giữ), `authoring/README.md`, `deploy/.env.example`.
- [ ] `website/docs/huong-dan/nguoi-xu-ly.md`, `nguoi-nop.md`.
- [ ] `ARCHITECTURE.md`.
- [ ] `ROADMAP.md`: bỏ mục "Agent làm việc qua quy trình" khỏi phần sắp làm.
- [ ] `docs/dynamic-core/mang-tri-thuc/AGENT_VA_TAI_LIEU.md`: chuyển hai liên kết tới thư mục phase sang tài liệu được giữ lại.
- [ ] `docs/dynamic-core/BACKLOG.md`: gộp việc còn lại của cả hai phase, rồi xóa hai thư mục phase.
- [ ] Đồng bộ bản tiếng Anh và đóng dấu `docs/translations.json`.
