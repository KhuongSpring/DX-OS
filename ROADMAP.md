# Lộ trình

Tài liệu này nói DX-OS định đi tiếp về đâu.
Chi tiết từng việc, lý do và giới hạn đã biết nằm ở [`docs/dynamic-core/BACKLOG.md`](./docs/dynamic-core/BACKLOG.md); việc đã xong ghi ở [`CHANGELOG.md`](./CHANGELOG.md).
Lộ trình không gắn ngày; thứ tự trong mỗi nhóm là thứ tự định làm.

## Hướng đi

DX-OS là lõi không giao diện: khai báo nghiệp vụ trong một tệp mô hình, lõi dựng cơ sở dữ liệu, tài khoản, API, quy trình và lịch sử.
Mọi việc dưới đây giữ hướng đó: thêm nghiệp vụ là thêm tệp, không thêm mã vào lõi.

## Tiếp theo

- **Thử với đơn vị thật:** đưa DX-OS cho một đơn vị có quy trình duyệt để kiểm các giả thuyết về nhu cầu, vì nhu cầu hiện là giả thuyết.
- **Nâng Spring Boot lên dòng mới:** Spring Boot 4.1 được hỗ trợ nguồn mở đến 2027-07-31; Dependabot chỉ mở bản vá, nên việc nâng làm tay, kèm bộ kiểm của [`docs/04_operate/TESTING.md`](./docs/04_operate/TESTING.md).

## Sau đó

- **Agent chuẩn bị việc cho người:** Agent của mỗi người đã đọc được hồ sơ; bước tiếp là để nó soạn sẵn hồ sơ hoặc một bước quy trình kèm căn cứ, và người chủ xem, sửa rồi tự bấm.
  Agent luôn có một người chủ chịu trách nhiệm, không dùng tài khoản máy.
  Agent chỉ làm việc khi được gọi; tác tử tự nghe sự kiện thuộc mục "Đã cân nhắc và không làm".
- **Quy trình:** thêm họ mẫu (Kiểm tra định kỳ, Đánh giá và chọn lọc) khi có đủ ba miền chạy được bằng tham số.

## Định hướng xa hơn

Các ý dưới đây là hướng muốn đi, DX-OS chưa có.

- **Dùng lại:** một kho quy trình công khai, nơi mỗi quy trình đi kèm tệp mô hình, hướng dẫn cho Agent, bài kiểm tự động và dữ liệu mẫu, có dấu đã kiểm và đưa bản cập nhật tới nơi đang dùng.
- **Nối các nơi:** một mạng tri thức, ở đó tri thức ở yên nơi sinh ra, và một bản đồ chỉ cho Agent biết phải hỏi ở đâu mà không gom dữ liệu về một chỗ; tệp mô hình đã khai mỗi nơi giữ gì và ai được xem, nên bản đồ có thể sinh ra từ đó.
- **Thành chuẩn:** khi đủ nhiều nơi cùng mô tả quy trình theo một cách, định dạng tệp mô hình có thể thành chuẩn chung để các công cụ khác cùng đọc.

## Đã cân nhắc và không làm

Tìm trong nội dung tệp, hỏi đáp có trích nguồn và tác tử nghe sự kiện, ủy quyền có thời hạn, quyền theo từng trường và vài việc khác đã được cân nhắc rồi giữ nguyên; lý do ở mục "Giới hạn chấp nhận" của [`BACKLOG.md`](./docs/dynamic-core/BACKLOG.md), và chỉ mở lại khi có yêu cầu thật.

## Đóng góp vào lộ trình

Việc mới đi qua issue trên GitHub: mô tả vấn đề, đề xuất và phạm vi ảnh hưởng, theo mẫu issue của kho.
Cách đóng góp ở [`CONTRIBUTING.md`](./CONTRIBUTING.md).
