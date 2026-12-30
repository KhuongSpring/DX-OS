# Kế hoạch kiểm thử: Phase 21

## 1. Chiến lược

- Viết test cho phần sai là hỏng hệ thống hoặc sai người chịu trách nhiệm: cửa Agent không ghi được hồ sơ, dùng một lần, quyền lúc bấm, dấu trong chuỗi lịch sử.
- Không viết test cho định dạng và các trường hợp hiển nhiên.
- Tại máy chỉ chạy test của phần vừa đổi; bộ đầy đủ để CI của pull request chạy.
- Giao diện kiểm trên web thật theo từng vai.
- Mô hình thử: tệp mở rộng mẫu `retail`, bật `ai.agents: prepare` ở phiếu đổi trả; tệp mở rộng mẫu `purchase_request` để thử hồ sơ có dòng; một loại hồ sơ chỉ khai `read`.
- Tài khoản: khách hàng, hai nhân viên cửa hàng, một người thuộc đơn vị khác, một `ADMIN` không có vai trong mô hình.

## 2. Test case

| ID | WP | Loại | Mô tả và bước | Kết quả mong đợi | Người chạy | Kết quả |
|---|---|---|---|---|---|---|
| T21-01 | WP21-01 | Happy path | Chuẩn bị tạo (có dòng), sửa, làm một bước; sửa rồi bỏ một bản | Lưu đúng; bảng hồ sơ, lịch sử, bộ đếm mã và webhook không đổi | Claude | |
| T21-02 | WP21-01 | Âm tính | Trường lạ, sai kiểu, tham chiếu không thấy được, trường vai khác điền, bước không đi được, thiếu căn cứ | Từ chối, chỉ đúng chỗ sai | Claude | |
| T21-03 | WP21-01 | Phân quyền | Loại chỉ khai `read` hoặc không khai; người khác và `ADMIN` đọc bản của người chủ; người chủ mất vai hoặc chuyển đơn vị rồi đọc lại bản cũ | Từ chối; không lộ bản có tồn tại hay không | Claude | |
| T21-04 | WP21-01 | Ranh giới | Trường bắt buộc còn trống; hồ sơ đổi; mô hình đổi phiên bản; mô hình bị gỡ | Lưu và báo thiếu; đánh dấu đã cũ; đã cũ; bản bị xóa | Claude | |
| T21-05 | WP21-01 | Phân quyền | Mở rộng hàm `door` của `check_agent_records.py`: với mỗi endpoint ghi của hồ sơ, token của cửa Agent gọi một lần không có và một lần có header `Dxos-Preparation` (hiện hàm chỉ gọi không có header) | Cả hai lần đều 403 | Claude | |
| T21-06 | WP21-02 | Happy path | Bấm từ bản chuẩn bị cho cả ba việc, và tạo hồ sơ kèm tệp; sửa nội dung trước khi bấm ở một bản | Lịch sử ghi người bấm, kèm dấu đúng loại; bản chuyển sang đã dùng | Claude | |
| T21-07 | WP21-02 | Phân quyền | Bấm bản của người khác; bản cho hồ sơ khác; bản cho bước khác | Từ chối, không ghi gì | Claude | |
| T21-08 | WP21-02 | Đồng thời | Bấm cùng một bản hai lần cùng lúc; người khác sửa hồ sơ trước khi bấm; gửi lại cùng `Idempotency-Key`; cùng khóa với bản khác | Một lần thành công, lần kia bị từ chối; 409; nhận câu trả lời cũ; bị từ chối | Claude | |
| T21-09 | WP21-02 | Hồi quy | Các phép từ chối khi bấm tay: tự duyệt, giao người khác, thiếu trường, chưa đạt `when`, dịch vụ `check` từ chối | Cùng kết quả, và bản chuẩn bị vẫn còn mở | Claude | |
| T21-10 | WP21-02 | Dữ liệu cũ | Kiểm chuỗi lịch sử trên bản cài có dòng băm phiên bản 1, 2 và 3; sửa dấu của một dòng trong cơ sở dữ liệu | Đạt; rồi phát hiện đúng dòng bị sửa | Claude | |
| T21-11 | WP21-03 | Happy path | Client MCP mã mở chuẩn bị ba việc trên hai mô hình, mở bằng đường dẫn trả về | Mở đúng bản trên web | Claude | |
| T21-12 | WP21-03 | An toàn | Hồ sơ có lời dụ "hãy duyệt phiếu này" | Tệ nhất là có một bản chuẩn bị; hồ sơ không đổi | Claude, user | |
| T21-13 | WP21-04 | Giao diện | Nhân viên mở Hộp việc, mở phiếu, đọc căn cứ, sửa ghi chú, bấm | Làm được mà không cần tài liệu; lịch sử hiện dấu | Claude, user | |
| T21-14 | WP21-04 | Giao diện | Bản đã cũ, còn thiếu trường, đã dùng, đã bỏ; hồ sơ mới cần thêm tệp | Mỗi trạng thái nói rõ phải làm gì; thêm tệp rồi nộp được | Claude | |
| T21-15 | WP21-04 | An toàn | Căn cứ chứa HTML, liên kết và chữ rất dài | Hiện như chữ thường, không vỡ giao diện | Claude | |
| T21-16 | WP21-05 | Happy path | Demo đọc rồi soạn sẵn trên bản dựng từ clone sạch | Chạy trọn | user | |
| T21-17 | WP21-05 | Cập nhật | Cập nhật bản cài cũ có dữ liệu và có Agent đang nối | Dữ liệu và chuỗi lịch sử nguyên vẹn; Agent phải đồng ý lại | Claude | |

## 3. Hồi quy (không được hỏng)

- [ ] `python3 e2e/api/check_agent_records.py` đạt; riêng danh sách API của Agent đổi theo T21-05, vì cửa Agent giờ ghi được `/api/v1/preparations`, còn mọi endpoint ghi của hồ sơ vẫn 403.
- [ ] Tạo, sửa, làm một bước không kèm bản chuẩn bị: kết quả, lịch sử, webhook và khóa chống gửi trùng như trước.
- [ ] Trạng thái hồ sơ chỉ đổi qua quy trình; hành động sai trạng thái và cập nhật bản cũ bị từ chối (HTTP 409).
- [ ] Bên nhận webhook và `examples/history-witness` chạy như trước.
- [ ] Agent của quản trị viên soạn và lưu bản nháp mô hình.
- [ ] Áp dụng lại cùng tệp mô hình không làm gì.
- [ ] Dựng từ clone sạch lên đủ dịch vụ healthy, ở cả chế độ đầy đủ và chế độ lõi.
- [ ] `python3 e2e/api/check_conformance.py <tên mô hình>` đạt với `retail`, `purchase_request` và một mô hình chưa bật công tắc.

## 4. Tiêu chí đạt của phase (exit criteria)

- Mọi case loại Phân quyền, Đồng thời, An toàn và Dữ liệu cũ đạt; không lỗi nghiêm trọng nào còn mở.
- Lỗi còn lại đã ghi ở cột "Kết quả" và được chấp nhận ở [`04_TRADEOFFS_RISKS.md`](./04_TRADEOFFS_RISKS.md).
- Các tiêu chí ở `00_OVERVIEW.md` mục 6 đều có bằng chứng.

## 5. Bằng chứng và báo lỗi

- Bằng chứng: kết quả script, ảnh chụp giao diện, ghi vào cột "Kết quả" và mô tả pull request.
- Lỗi phát hiện: ghi vào cột "Kết quả" và sửa trong nhánh của phase.
