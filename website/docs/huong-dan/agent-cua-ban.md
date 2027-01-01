# Dùng Agent của bạn

Agent là trợ lý AI chạy trên máy của bạn, ví dụ Claude Code hay Codex.
Nối nó vào DX-OS thì bạn hỏi bằng lời thay vì mở từng hồ sơ: việc gì đang chờ, phiếu nào thiếu gì, vì sao phiếu này bị trả lại.

> [!IMPORTANT]
> Agent đọc hồ sơ và có thể soạn sẵn việc cho bạn, nhưng không ghi được vào hồ sơ.
> Duyệt, từ chối, sửa và nộp vẫn do bạn bấm trên web.

## Trước khi nối

- Quản trị viên phải mở loại hồ sơ đó cho Agent.
  Trang **Agent của tôi** ghi rõ Agent của bạn đọc và soạn sẵn được ở những loại nào.
- Những gì Agent đọc được sẽ gửi tới dịch vụ AI mà Agent dùng.
  Chỉ nối Agent mà tổ chức của bạn cho phép.
- Máy của bạn cần cài sẵn Agent.
  Nếu DX-OS nằm ở máy khác thì địa chỉ của nó phải bắt đầu bằng `https`.

## Nối Agent

1. Mở **Agent của tôi** trên menu.
2. Sao chép lệnh dành cho Agent bạn dùng, dán vào cửa sổ dòng lệnh trên máy của bạn.
3. Trình duyệt mở trang đăng nhập: đăng nhập bằng tài khoản DX-OS của bạn.
4. DX-OS hỏi có cho `DX-OS agent` đọc những hồ sơ bạn xem được và soạn sẵn việc cho bạn không: bấm đồng ý.

> [!WARNING]
> Chỉ đồng ý khi chính bạn vừa chạy lệnh nối.

## Hỏi Agent

- "Việc gì đang chờ tôi, cái nào quá hạn?"
- "Phiếu số 12 còn thiếu gì để duyệt được?"
- "Vì sao phiếu này bị trả lại?"
- "Số tiền của phiếu này có cao hơn các phiếu cùng loại không?"

Agent đưa được đường dẫn tới hồ sơ; mở ra, đối chiếu rồi tự quyết định.

- Trong các loại hồ sơ đã mở, Agent thấy đúng những hồ sơ bạn xem được.
- Với tệp đính kèm, Agent thấy tên, kích thước, loại tệp, người và lúc tải lên; không thấy nội dung tệp.
- Agent có thể hiểu sai hoặc bỏ sót, nên việc quan trọng thì kiểm lại trên hồ sơ.
- Hệ thống ghi lại dưới tên bạn việc Agent đọc và soạn: lúc nào, hồ sơ hay danh sách nào; không ghi nội dung.

## Nhờ Agent soạn sẵn

Ở loại hồ sơ ghi **đọc và soạn sẵn**, Agent soạn được ba việc: một hồ sơ mới, việc sửa một hồ sơ, hoặc một bước như duyệt hay từ chối kèm ghi chú.

- "Soạn giúp tôi phiếu đổi hàng: bàn bị xước, số tiền 300 nghìn."
- "Phiếu số 12 thiếu ảnh, soạn sẵn lời yêu cầu bổ sung."

1. Mở đường dẫn Agent đưa, hoặc mục **Agent của bạn soạn sẵn** ở đầu Hộp việc.
2. Đọc **Căn cứ** và **Agent chưa chắc**, rồi đối chiếu với hồ sơ.
3. Sửa chỗ chưa đúng, thêm tệp nếu cần.
4. Bấm **Lưu**, hoặc **Xem và thực hiện** với một bước; không dùng thì bấm **Bỏ việc này**.

- Chỉ bạn thấy những gì Agent của mình soạn sẵn; việc đó chỉ vào hồ sơ khi bạn bấm.
- Lịch sử ghi bạn là người làm, kèm dấu **Agent soạn sẵn**, và ghi rõ khi bạn đã sửa trước khi gửi.
- **Đã cũ** nghĩa là hồ sơ hoặc quy trình đã đổi sau khi Agent soạn: xem lại kỹ, hoặc bỏ rồi nhờ soạn lại.
- Việc để lâu không ai bấm sẽ tự xóa, mặc định sau 30 ngày.

> [!WARNING]
> Căn cứ do Agent viết và có thể sai.
> Bạn chịu trách nhiệm về việc mình bấm.

## Ngắt Agent

Mục **Phiên Agent của bạn** ở cùng trang liệt kê các kết nối đang mở.

- **Thu hồi** cắt một kết nối.
- **Ngắt mọi Agent** cắt tất cả; lần nối sau DX-OS hỏi lại bạn có đồng ý không.

Agent bị cắt không đọc hay soạn được gì nữa từ lần hỏi kế tiếp; việc nó đã soạn vẫn chờ bạn ở Hộp việc.
Mất máy hoặc nghi có người dùng Agent của bạn thì ngắt ngay ở đây.

## Khi không nối được

| Bạn thấy | Cách làm |
|---|---|
| Agent của tôi ghi chưa có loại hồ sơ nào mở | Nhờ quản trị viên mở loại hồ sơ bạn cần |
| Trang đồng ý hiện lại sau khi bạn bấm đồng ý | Bấm đồng ý thêm một lần; việc này xảy ra khi bạn mở DX-OS ở tab khác trong lúc nối |
| Agent báo `invalid_scope` | Đăng nhập lại; với Claude Code là lệnh `claude mcp login dxos` |
| Agent báo lỗi chứng chỉ | Hỏi người quản trị hệ thống cách khai chứng chỉ nội bộ cho Agent |
| Agent báo gọi quá nhiều | Chờ một phút rồi hỏi lại; web của bạn vẫn dùng bình thường |
| Agent nói không soạn sẵn được | Loại hồ sơ đó chỉ mở để đọc, hoặc bạn không có quyền làm việc đó; nếu Agent nối từ trước thì đăng nhập lại |
| Agent nói không đọc được một loại hồ sơ | Loại đó chưa mở cho Agent, hoặc vai của bạn không xem được nó |
