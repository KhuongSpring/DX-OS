# Trade-off và rủi ro: Phase 21

## 1. Trade-off

| # | Quyết định | Phương án | Chọn | Được | Mất | Chi phí đảo ngược |
|---|---|---|---|---|---|---|
| TO1 | Agent ghi tới đâu | A: chỉ bản chuẩn bị, B: ghi thẳng những bước được khai | A | Người bấm mọi việc, không phải đoán ai bấm | Mỗi việc thêm một lần bấm | Thấp: mở thêm sau được |
| TO2 | Chỗ lưu | A: bảng riêng, B: hồ sơ ở trạng thái nháp | A | Không lẫn vào danh sách, báo cáo, mã số | Thêm bảng và việc dọn | Vừa |
| TO3 | Cách bấm | A: API ghi đang có kèm số bản chuẩn bị, B: API bấm riêng | A | Một chỗ kiểm quyền | Các API ghi có thêm một header | Thấp |
| TO4 | Dấu "Agent chuẩn bị" | A: nằm trong chuỗi băm, B: chỉ là chú thích | A | Sửa dấu thì bị phát hiện | Thêm một phiên bản hàm băm phải giữ mãi | Cao |
| TO5 | Bấm hàng loạt | A: không có, B: có | A | Người phải mở từng hồ sơ | Chậm hơn khi có nhiều phiếu | Thấp |

## 2. Rủi ro

| # | Rủi ro | Xác suất | Ảnh hưởng | Giảm thiểu | Dấu hiệu sớm | Dự phòng |
|---|---|---|---|---|---|---|
| R1 | Người bấm theo quán tính vì mọi thứ đã điền sẵn | Cao | Cao | Căn cứ và chỗ chưa chắc luôn hiện, không bấm hàng loạt, lịch sử ghi có sửa hay không | Hầu hết bản được bấm mà không sửa, chỉ vài giây sau khi mở | Tổ chức hạ công tắc về `read` |
| R2 | Agent viết căn cứ nghe hợp lý nhưng sai | Vừa | Cao | Hướng dẫn đòi chỉ ra trường hoặc hồ sơ cụ thể; người thấy hồ sơ ngay cạnh | Căn cứ không nhắc trường nào | Bỏ bản, làm tay |
| R3 | Đổi hàm băm làm hỏng kiểm chuỗi của bản cài cũ | Thấp | Cao | Theo cách của `V11`, T21-10 trên dữ liệu cũ | Kiểm chuỗi báo dòng cũ | Khôi phục bản sao lưu |
| R4 | Tách phép kiểm khỏi `DataService` làm đổi hành vi đang có | Vừa | Cao | Tách trước, không đổi gì khác, chạy bộ kiểm quy trình rồi mới dùng | Bộ kiểm hiện có đỏ | Hoàn lại phần tách, kiểm bằng giao dịch hoàn tác |
| R5 | Bản chuẩn bị giữ dữ liệu cá nhân lâu hơn cần thiết | Vừa | Vừa | Tự xóa sau hạn, chỉ người chủ đọc được và phải còn quyền trên hồ sơ | Bảng lớn dần | Giảm số ngày giữ |
| R6 | Agent tạo quá nhiều bản | Vừa | Thấp | Giới hạn số bản đang mở | Hộp việc đầy bản chuẩn bị | Bỏ hết và ngắt Agent |

## 3. Nợ kỹ thuật chấp nhận

- Agent chưa đính kèm được tệp.
- Chưa có số liệu về tỷ lệ người sửa trước khi bấm; dữ liệu đã nằm trong lịch sử để làm sau.
- Người chủ nghỉ thì bản chuẩn bị của họ không chuyển cho ai, tự hết hạn.

## 4. Điều kiện dừng và rollback

- Dừng và xem lại plan khi: phase 20 cho thấy nhân viên không dùng Agent để đọc việc, hoặc phép kiểm không tách được mà không đổi hành vi.
- Rollback: hạ công tắc về `read`; quay về bản trước cần khôi phục bản sao lưu.

## 5. Tác động ngoài phase

- Lên lõi và các mô hình khác: mọi dòng lịch sử mới dùng hàm băm phiên bản 3, kể cả mô hình không bật Agent.
- Lên ứng dụng ngoài: dùng được `Dxos-Preparation` nếu tự làm màn hình bấm.
- Lên phase 20: Agent đã nối phải đồng ý lại một lần nữa, vì có thêm phạm vi soạn sẵn.
