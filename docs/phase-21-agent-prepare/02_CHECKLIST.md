# Checklist: Phase 21

Ký hiệu: `[ ]` chưa làm, `[~]` đang làm, `[x]` xong, `[-]` bỏ (ghi lý do).
Mã dòng: `WP21-{xx}-{lớp}-{nn}`; dòng BE và DATA ghi module trong ngoặc vuông.

## WP21-01: Bản chuẩn bị ở lõi

Kết quả đầu ra: lưu, sửa, liệt kê, bỏ được bản chuẩn bị; hồ sơ và lịch sử không đổi.

- [ ] WP21-01-DOC-01 Đọc lại plan theo kết quả phase 20.
- [ ] WP21-01-DOC-02 `API.md` và Swagger của `/api/v1/preparations`; `MODEL.md` cho `prepare`.
- [ ] WP21-01-BE-01 [dx-model] `ai.agents: prepare`, JSON Schema, kế hoạch nêu việc mở rộng.
- [ ] WP21-01-DATA-01 [dx-engine] Bảng `record_preparation`.
- [ ] WP21-01-BE-02 [dx-engine] Tách phép kiểm khi tạo và sửa thành bước gọi riêng, không đổi hành vi đang có.
- [ ] WP21-01-BE-03 [dx-engine] Tạo, sửa, liệt kê, xem, bỏ; chỉ người chủ, kiểm lại quyền trên hồ sơ đích mỗi lần đọc; đánh dấu đã cũ.
- [ ] WP21-01-BE-04 [dx-engine] Giới hạn số bản và dung lượng, dọn bản quá hạn, xóa khi gỡ mô hình.
- [ ] WP21-01-BE-05 [dx-engine] Thêm vào danh sách API của cửa Agent.
- [ ] WP21-01-FE-01 Công tắc trong trình soạn có ba mức: tắt, đọc, chuẩn bị.
- [ ] WP21-01-TEST-01 Case T21-01 đến T21-05.

## WP21-02: Người bấm và lịch sử

Kết quả đầu ra: bấm từ bản chuẩn bị cho cùng kết quả như bấm tay, lịch sử có dấu.

- [ ] WP21-02-DOC-01 `DATA.md`: header `Dxos-Preparation`; `INTEGRATIONS.md`: trường mới của webhook.
- [ ] WP21-02-DATA-01 [dx-engine] Cột của `record_event`, hàm băm phiên bản 3.
- [ ] WP21-02-BE-01 [dx-engine] Nhận header ở tạo, tạo kèm tệp, sửa, làm một bước; dùng đúng một lần trong cùng giao dịch.
- [ ] WP21-02-BE-04 [dx-engine] Khóa chống gửi trùng tính cả số của bản chuẩn bị.
- [ ] WP21-02-BE-02 [dx-engine] Dấu trong lịch sử, tự so để biết người có sửa.
- [ ] WP21-02-BE-03 [dx-engine] API lịch sử và webhook.
- [ ] WP21-02-TEST-01 Case T21-06 đến T21-10.

## WP21-03: Công cụ chuẩn bị của Agent

Kết quả đầu ra: Agent chuẩn bị được ba việc trên hai mô hình khác nhau.

- [ ] WP21-03-BE-01 [authoring] Năm công cụ, trả đường dẫn mở bản trên web.
- [ ] WP21-03-BE-02 [authoring] Hướng dẫn gửi kèm cho Agent.
- [ ] WP21-03-INFRA-01 Client scope mới cho việc soạn sẵn, cần đồng ý.
- [ ] WP21-03-TEST-01 Case T21-11, T21-12.

## WP21-04: Giao diện

Kết quả đầu ra: nhân viên hiểu, sửa và bấm được trên web thật.

- [ ] WP21-04-FE-01 Hộp việc: dấu trên hồ sơ, mục hồ sơ mới Agent soạn.
- [ ] WP21-04-FE-02 Khối bản chuẩn bị trên trang hồ sơ: việc, căn cứ, chỗ chưa chắc, mở, bỏ.
- [ ] WP21-04-FE-03 Form tạo, form sửa và ghi chú của bước điền sẵn.
- [ ] WP21-04-FE-04 Trạng thái đã cũ, còn thiếu, đã dùng.
- [ ] WP21-04-FE-05 Dấu trong dòng lịch sử; chữ hai ngôn ngữ; điện thoại.
- [ ] WP21-04-TEST-01 Case T21-13 đến T21-15.

## WP21-05: Tài liệu và đóng phase

Kết quả đầu ra: pull request của phase sẵn sàng merge vào `Khuong/main`.

- [ ] WP21-05-DOC-01 Các tài liệu ở mục 9 của [`00_OVERVIEW.md`](./00_OVERVIEW.md).
- [ ] WP21-05-TEST-01 Case T21-16, T21-17.
- [ ] WP21-05-DOC-02 Gộp việc còn lại vào `BACKLOG.md`, xóa hai thư mục phase.

## Đóng phase

- [ ] `./mvnw spotless:check` và `./mvnw compile` đạt cho toàn bộ module, `npx tsc --noEmit` đạt cho web và `authoring/`, và đã đọc lại diff.
- [ ] Comment mới trong diff ngắn, chỉ nêu hành vi hiện tại, bằng tiếng Anh, không có nhãn phase.
- [ ] Swagger khớp code, `@Operation` bằng tiếng Anh.
- [ ] `deploy/.env.example` và migration chạy được trên clone sạch và trên bản cài có dữ liệu cũ.
- [ ] `dx-model` không phụ thuộc module nào, `dx-core` không phụ thuộc `dx-engine`, mã lõi và `authoring/` không chứa tên thực thể, vai hay luồng của một lĩnh vực.
- [ ] Không có secret, mật khẩu hay dữ liệu thật trong diff.
- [ ] Giao diện mới đã xem trên web bằng tài khoản nhân viên, cả hai ngôn ngữ và cỡ điện thoại.
- [ ] CI của pull request vào `Khuong/main` xanh.
- [ ] Mọi tiêu chí ở `00_OVERVIEW.md` mục 6 đã đạt và có bằng chứng.
