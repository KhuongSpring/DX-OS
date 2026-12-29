# Trade-off và rủi ro: Phase 20

## 1. Trade-off

| # | Quyết định | Phương án | Chọn | Được | Mất | Chi phí đảo ngược |
|---|---|---|---|---|---|---|
| TO1 | Agent làm bằng danh nghĩa ai | A: người chủ, B: tài khoản máy riêng | A | Luôn có người chịu trách nhiệm, không phải cấp quyền thêm | Không có Agent chạy khi vắng chủ | Vừa |
| TO2 | Chỗ đặt công cụ hồ sơ | A: cùng dịch vụ MCP đang có, B: dịch vụ mới | A | Một địa chỉ để nối, dùng lại đăng nhập và thu hồi | Tên `authoring` hẹp hơn việc nó làm | Vừa |
| TO3 | Quyền của phần hồ sơ | A: client đổi token riêng, B: nới client đang có | A | Hai phần không đọc được của nhau | Thêm một client để đồng bộ | Thấp |
| TO4 | Công cụ | A: vài công cụ chung, B: sinh một bộ cho mỗi mô hình | A | Không phình theo số mô hình | Agent phải hỏi mô tả trước khi đọc | Thấp |
| TO5 | Tên và chỗ của công tắc | A: `ai.agents` ở loại hồ sơ, B: khóa mới ở đầu tệp | A | Cùng chỗ với phần AI đang có, bật được từng loại | Mô hình nhiều loại phải khai nhiều lần | Cao, vì là định dạng công khai |
| TO6 | Nhật ký đọc | A: mỗi lần đọc một dòng ở `audit_log`, B: không ghi | A | Tra được Agent của ai đã đọc gì | Bảng chỉ thêm không xóa nên lớn dần | Thấp |

## 2. Rủi ro

| # | Rủi ro | Xác suất | Ảnh hưởng | Giảm thiểu | Dấu hiệu sớm | Dự phòng |
|---|---|---|---|---|---|---|
| R1 | Agent đọc được loại hồ sơ chưa bật qua một đường phụ | Vừa | Cao | Một chỗ chặn duy nhất, danh sách API mặc định đóng, T20-03 và T20-04 | Endpoint mới không qua `DataService.access` | Tắt dịch vụ MCP; quy trình không bị ảnh hưởng |
| R2 | Dữ liệu nhạy cảm tới dịch vụ AI bên ngoài | Vừa | Cao | Mặc định tắt, kế hoạch nói rõ, trang nối nói trước, không đưa nội dung tệp | Người dùng hỏi "vì sao Agent biết" | Bỏ công tắc và áp dụng lại |
| R3 | Người tin Agent rồi bấm duyệt theo quán tính | Cao | Vừa | Agent phải nêu căn cứ và chỗ chưa chắc; bấm duyệt vẫn ở trang hồ sơ | Thời gian từ lúc mở tới lúc duyệt rất ngắn | Tổ chức tắt Agent cho loại hồ sơ đó |
| R4 | Hồ sơ chứa lời dụ Agent báo sai | Vừa | Vừa | Agent không có quyền ghi; hướng dẫn gửi kèm coi nội dung là dữ liệu | T20-13 | Người vẫn đọc hồ sơ trước khi duyệt |
| R5 | Nối từ máy khác hỏng vì chứng chỉ nội bộ chưa được tin | Vừa | Vừa | G4 đã đúng với chứng chỉ được tin; trang "Agent của tôi" chỉ cách khai chứng chỉ gốc | Agent báo `UNABLE_TO_VERIFY_LEAF_SIGNATURE` | Dùng tên miền có chứng chỉ công khai, theo `DEPLOY.md` |
| R6 | Client hồ sơ bị cấu hình lệch nên token thiếu vai, hoặc mang `ADMIN` | Thấp | Cao | Cấu hình theo G2, thử lại sau khi thêm `profile`, đồng bộ lại mỗi lần khởi động, T20-05 | Hộp việc của Agent khác với web | Gắn vai vào client lúc áp dụng mô hình |
| R7 | Nhánh của phase sống lâu, lệch `Khuong/main` | Vừa | Vừa | Merge `Khuong/main` vào thường xuyên, CI trên pull request | Conflict ở `DataService.java` | |

## 3. Nợ kỹ thuật chấp nhận

- Chưa che riêng từng trường với Agent: có trường nhạy cảm thì không bật loại hồ sơ đó.
- Chưa cho Agent đọc nội dung tệp đính kèm.
- Chưa kiểm Agent chạy trên web như claude.ai.
- `audit_log` chỉ thêm, chưa có thời hạn lưu, và lớn nhanh hơn khi mỗi lần Agent đọc là một dòng.

## 4. Điều kiện dừng và rollback

- Dừng và xem lại plan khi: G1 hoặc G4 sai mà không có cách khác, hoặc phải sửa hơn một chỗ mới chặn được loại hồ sơ chưa bật.
- Rollback: bỏ công tắc trong mô hình, hoặc tắt dịch vụ MCP; không có dữ liệu nào phải hoàn lại.

## 5. Tác động ngoài phase

- Lên phase 21: dùng lại đăng nhập, công tắc và danh sách API; API ghi bản chuẩn bị phải được thêm vào danh sách một cách chủ ý.
- Lên lõi và các mô hình khác: API đọc thêm sau này mặc định đóng với Agent.
- Lên người dùng đang nối Agent soạn mô hình: phải đồng ý lại một lần sau khi nâng bản.
