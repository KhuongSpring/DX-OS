# Agent xử lý hồ sơ và gắn tài liệu vào bước

Phác thảo phần 2 và 3 của [mạng tri thức](../MANG_TRI_THUC.md).
Phần 2 đã có plan; phần 3 đang tạm gác và chưa chốt cách làm.
Cả hai là chức năng bổ sung, bật tắt được.

## Agent xử lý hồ sơ

Đã chốt và có plan riêng, chia hai phase:

| Phase | Agent làm được |
|---|---|
| [20: đọc và báo](../../phase-20-agent-read/00_OVERVIEW.md) | Xem việc đang chờ, đọc hồ sơ, biết còn thiếu gì |
| [21: chuẩn bị, người bấm](../../phase-21-agent-prepare/00_OVERVIEW.md) | Soạn sẵn hồ sơ, việc sửa hoặc một bước kèm căn cứ; người chủ xem rồi tự bấm |

- Agent nào cũng có một người chủ, dùng quyền của người đó, và người đó chịu trách nhiệm.
- Agent không ghi thẳng vào hồ sơ và chỉ làm việc khi được gọi.

## Gắn tài liệu vào từng bước

```text
Bước "kế toán duyệt" ──dựa vào──► Chính sách hoàn tiền, bản 3, trưởng CSKH giữ ──► bản gốc ở chỗ cũ
        │                                          │
        ▼                                          ▼
Người và Agent làm bước này                Lên bản 4 thì bước này
có ngay tài liệu cần đọc                   thành "cần xem lại"
```

**Mạng ghi gì cho mỗi tài liệu**

| Thông tin | Ví dụ |
|---|---|
| Bước nào dựa vào nó | Kế toán duyệt phiếu hoàn tiền |
| Bản gốc ở đâu | Đường dẫn tới tài liệu |
| Đang ở bản mấy | Bản 3 |
| Ai giữ | Vai trưởng CSKH |

**Ý tưởng cách làm: một tệp mô hình "Sổ tri thức"**

- Mỗi tài liệu là một hồ sơ có vòng đời: nháp, đang hiệu lực, cần xem lại, hết hiệu lực.
- Nó có người giữ, người duyệt và hạn xem lại, là những thứ DX-OS đã có.
- Nhờ vậy thử được sớm mà không phải xây hệ thống mới.
- Chỗ vướng: phải nối bước của quy trình này sang tài liệu ở mô hình khác, mà [giới hạn hiện tại](../BACKLOG.md) là không tham chiếu giữa các mô hình (câu C1).

**Quy tắc**

- Đường nối không tự mất vì lâu không dùng: thứ hiếm dùng có khi lại quan trọng nhất.
- Đường nối chỉ mất khi bước đó không cần tài liệu nữa, hoặc khi bước hay quy trình bị gỡ.
- Chức năng này tắt hoặc lỗi thì quy trình vẫn chạy như thường.

## Để sau

Chưa nằm trong phạm vi, chỉ xem lại khi ba phần chính đã có người dùng.

| Ý | Trả lời câu hỏi |
|---|---|
| Mô hình khác và ứng dụng ngoài khai mình đang dựa vào gì | Ngoài quy trình này, ai đang dựa vào nó? |
| Xuất mô tả mô hình theo định dạng công khai để kho tri thức bên ngoài tự đọc | Quy trình của DX-OS nối với phần còn lại của công ty ra sao? |
| Báo sớm khi hai bản nháp đang mở có vùng ảnh hưởng chồng nhau | Ai đang sửa cùng chỗ với tôi? |

## Ý nên cân nhắc

Các ý này thường gặp ở công cụ quản lý tri thức cho Agent, chưa chốt dùng cái nào.

| Ý | Dùng để |
|---|---|
| Mỗi điều ghi vào kèm bằng chứng | Người khác kiểm lại được, không phải tin lời |
| Tách "quan sát được" với "có người nói vậy" | Khớp với cách tách "biết chắc" và "chưa nhìn thấy" |
| Ai đọc cũng báo được "điều này đã cũ" | Phát hiện tài liệu cũ mà không phải hỏi định kỳ |
| Mỗi hành động ghi rõ Agent được đọc, phải chờ người duyệt, hay bị cấm | Agent biết giới hạn trước khi làm |

## Còn phải bàn

Cột cuối là hướng đang nghiêng về, chưa phải quyết định.

**Gắn tài liệu vào từng bước**

| # | Câu hỏi | Nghiêng về |
|---|---|---|
| C1 | Nối bước sang tài liệu ở mô hình khác bằng cách nào? | Chỉ ghi mã tài liệu ở bước, không tạo tham chiếu trong cơ sở dữ liệu, để mỗi mô hình vẫn áp dụng và quay lui riêng được |
| C2 | Tài liệu gốc nằm ngoài DX-OS, làm sao biết nó đã đổi? | Người giữ báo bản mới trong DX-OS, kèm hạn xem lại định kỳ để phòng quên |
| C3 | Báo cho người phải xem lại bằng cách nào, khi Hộp việc chỉ liệt kê hồ sơ người đó làm được một bước? | Tài liệu là hồ sơ có quy trình: lên bản mới thì sang trạng thái "cần xem lại", với một bước giao cho vai phải xem lại |
| C4 | Ai thấy được gì? | Thấy tên tài liệu và người giữ; nội dung thì theo quyền ở nơi giữ bản gốc |
| C5 | Người giữ nghỉ thì sao? | Tài liệu gắn với vai, cá nhân chỉ đang giữ |
| C6 | Tài liệu gắn vào cả bước hay vào từng luật của bước, ví dụ luật "trên 5 triệu"? | Bắt đầu ở mức bước |
