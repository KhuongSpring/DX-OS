# Bảng luật lan

> [!NOTE]
> Đã duyệt; phần Ảnh hưởng của [Báo trước khi sửa quy trình](./BAO_TRUOC_KHI_SUA.md) làm theo bảng này (`ModelEffects`).
> Bảng xếp 70 loại thay đổi mà kế hoạch áp dụng nêu.

## 1. Ba mức

| Mức | Khi nào | Người sửa làm gì |
|---|---|---|
| **Phải sửa** | Hồ sơ đang có bị luật mới chặn | Sửa hồ sơ hoặc sửa lại luật; kế hoạch đã đếm sẵn |
| **Phải xem lại** | Vẫn chạy, nhưng quyết định hoặc quyền đã khác | Đọc rồi quyết |
| **Chỉ cần biết** | Có người thấy khác đi, quyết định không đổi | Không phải làm gì |

Tệp gọi một tên không còn thì bị từ chối trước khi có kế hoạch.
Vì vậy "phải sửa" chỉ nói về hồ sơ, còn xóa hay đổi tên ở mức "chỉ cần biết".

## 2. Tám luật

- **Chỗ quyết định:** điều kiện của hành động, điều kiện bắt buộc và điều kiện hợp lệ của trường, hạn xử lý, người được làm lấy theo một trường, đặt chỗ, việc chạy khi tới một bước.
- **Chỗ chỉ hiện:** danh sách, form, gợi ý, mẫu in, trợ lý.

| Luật | Đi tới đâu | Mức | Dừng ở |
|---|---|---|---|
| Giá trị | Mọi chỗ đọc trường, đi tiếp qua công thức, tổng tự cộng và giá trị chép | Chỗ quyết định: phải xem lại. Chỗ chỉ hiện: chỉ cần biết | Chỗ quyết định hoặc chỗ chỉ hiện |
| Ô trống | Chỗ quyết định đọc trường, kể cả qua giá trị tính từ nó | Phải xem lại; trường tính trên đường đi: chỉ cần biết | Chỗ đó |
| Ai được làm | Vai được thêm hoặc bớt | Chỉ cần biết. Mở thêm người vào chỗ đang quyết định: phải xem lại | Vai |
| Đường đi | Vai làm hành động đã đổi, và hành động khác cùng trạng thái cùng đọc trường đó | Vai: chỉ cần biết. Hành động cùng trạng thái: phải xem lại | Trạng thái đến |
| Quyền và báo tin | Vai hay người được nêu | Chỉ cần biết | Vai |
| Nhập liệu | Người điền, ứng dụng ngoài, hồ sơ đang vi phạm | Chỉ cần biết. Hồ sơ vi phạm: phải sửa | Không đi tiếp |
| Tên mất | Chỗ từng đọc tên đó, theo bản cũ | Chỉ cần biết | Không đi tiếp |
| Không lan | Không đi đâu | Không có | Tại chỗ |

Luật "Ô trống" đứng riêng vì ô trống không đạt phép so sánh nào.
Khi số tiền được phép để trống, hồ sơ có thể không đi được nhánh nào trong hai nhánh chia theo số tiền, hoặc lọt vào nhánh viết bằng `not`.

## 3. Xếp từng loại

Cột "Hồ sơ đang mở": **ngay** là áp cho cả hồ sơ đang mở, **luật cũ** là hồ sơ đang mở chạy nốt theo luật cũ.

### Trường

| Thay đổi | Mã | Luật | Bị đụng | Hồ sơ đang mở |
|---|---|---|---|---|
| Thêm trường | `ADD_FIELD` | Không lan; bắt buộc thì Nhập liệu | Người tạo hồ sơ, khi trường bắt buộc | Ngay, trường tự tính được tính giá trị |
| Xóa trường | `DROP_FIELD` | Tên mất | Chỗ từng đọc trường | Ngay |
| Đổi tên trường | `RENAME_FIELD` | Tên mất | Chỗ từng đọc tên cũ | Ngay |
| Đặt bắt buộc nhập | `ADD_REQUIRED` | Nhập liệu | Vai ghi được trường, hồ sơ đang thiếu | Ngay |
| Bỏ bắt buộc nhập, bỏ điều kiện bắt buộc | `DROP_REQUIRED`, `DROP_REQUIRED_WHEN` | Ô trống | Chỗ quyết định đọc trường | Ngay |
| Đổi điều kiện bắt buộc | `CHANGE_REQUIRED_WHEN` | Nhập liệu; sửa điều kiện đã có thì thêm Ô trống | Vai ghi được trường, chỗ quyết định đọc trường | Ngay |
| Đổi, bỏ điều kiện hợp lệ | `CHANGE_VALID_WHEN`, `DROP_VALID_WHEN` | Nhập liệu | Vai ghi được trường | Ngay |
| Đổi, bỏ giá trị nhỏ nhất, lớn nhất | `CHANGE_MIN`, `DROP_MIN`, `CHANGE_MAX`, `DROP_MAX` | Nhập liệu | Vai ghi được trường | Ngay |
| Đổi, bỏ mẫu chuỗi | `CHANGE_PATTERN`, `DROP_PATTERN` | Nhập liệu | Vai ghi được trường | Ngay |
| Đặt không trùng, một hay nhiều trường | `ADD_UNIQUE`, `ADD_UNIQUE_KEY` | Nhập liệu | Vai ghi được trường, hồ sơ đang trùng | Ngay |
| Bỏ không trùng | `DROP_UNIQUE`, `DROP_UNIQUE_KEY` | Không lan | Không ai trong tệp | Ngay |
| Đổi danh sách lựa chọn | `CHANGE_OPTIONS` | Giá trị | Điều kiện và hạn đọc trường, vì lựa chọn mới có thể không nhánh nào nhận | Ngay |
| Đổi công thức, đổi cách tự cộng | `CHANGE_FORMULA`, `CHANGE_ROLLUP` | Giá trị | Chỗ đọc trường | Ngay, tính lại số; hồ sơ đã đóng giữ số cũ |
| Đổi nguồn chép giá trị | `CHANGE_COPY` | Giá trị | Chỗ đọc trường | Giá trị đã lưu không tính lại |
| Bỏ công thức, cách tự cộng, nguồn chép | `DROP_FORMULA`, `DROP_ROLLUP`, `DROP_COPY` | Giá trị, Ô trống, Ai được làm | Chỗ đọc trường, vai nay gõ tay được | Giá trị đã lưu giữ nguyên |
| Đổi giá trị mặc định | `CHANGE_DEFAULT` | Quyền và báo tin | Chỗ quyết định đọc trường | Không, chỉ hồ sơ mới |
| Đổi định dạng mã | `CHANGE_FORMAT` | Quyền và báo tin | Mẫu in có mã | Không, chỉ hồ sơ mới |
| Đổi vai điền trường, mở cho mọi vai điền | `CHANGE_FILLED_BY`, `DROP_FILLED_BY` | Ai được làm | Vai được thêm hoặc bớt; hành động bắt buộc trường mà vai làm nó mất quyền điền | Ngay |
| Trường đơn vị chỉ nhận đơn vị của người nộp | `CHANGE_FROM_MY_UNITS` | Nhập liệu | Người nộp | Ngay |
| Trường đơn vị nhận mọi đơn vị trở lại | `DROP_FROM_MY_UNITS` | Ai được làm | Người nộp, người xem hồ sơ theo đơn vị | Ngay |

### Loại hồ sơ

| Thay đổi | Mã | Luật | Bị đụng | Hồ sơ đang mở |
|---|---|---|---|---|
| Thêm loại hồ sơ | `ADD_ENTITY` | Không lan | Không ai | Không có |
| Xóa loại hồ sơ | `DROP_ENTITY` | Tên mất | Loại tham chiếu, cộng hay in dòng từ nó | Hồ sơ bị xóa |
| Đổi chủ sở hữu theo hồ sơ cha | `CHANGE_OWNER_VIA` | Ai được làm | Vai xem được hồ sơ cha và con | Ngay |
| Đổi việc thêm dòng sau khi hồ sơ cha đóng | `CHANGE_AFTER_CLOSE` | Ai được làm | Vai ghi dòng con | Ngay |
| Đổi cách hiển thị | `CHANGE_UI` | Không lan | Không ai | Ngay |
| Đổi tài liệu in | `CHANGE_DOCUMENTS` | Không lan | Không ai | Ngay |
| Đổi nhiệm vụ trợ lý | `CHANGE_AI_TASKS` | Không lan | Không ai | Ngay |
| Đổi nhãn | `CHANGE_LABEL` | Không lan | Không ai | Ngay |

### Quyền và Agent

| Thay đổi | Mã | Luật | Bị đụng | Hồ sơ đang mở |
|---|---|---|---|---|
| Cấp, mở rộng quyền | `GRANT_ACCESS`, `WIDEN_ACCESS` | Quyền và báo tin | Vai đó; kế hoạch đã hỏi xác nhận | Ngay |
| Thu hồi, thu hẹp, đổi quyền | `REVOKE_ACCESS`, `NARROW_ACCESS`, `CHANGE_ACCESS` | Quyền và báo tin | Vai đó, cùng loại hồ sơ có ô chọn trỏ tới loại này | Ngay |
| Mở thêm, thu lại phần cho Agent | `OPEN_AGENTS`, `CLOSE_AGENTS` | Quyền và báo tin | Người xem được loại hồ sơ và có Agent | Ngay |

### Quy trình

| Thay đổi | Mã | Luật | Bị đụng | Hồ sơ đang mở |
|---|---|---|---|---|
| Đổi trạng thái hoặc hành động | `CHANGE_FLOW` | Đường đi | Vai làm hành động đổi, hành động cùng trạng thái | Luật cũ |
| Đổi phần áp ngay của hành động | `CHANGE_ACTIONS` | Tùy phần đổi, theo năm hàng dưới | | Ngay |
| ↳ nhãn | | Không lan | Không ai | Ngay |
| ↳ vai, người duyệt | | Ai được làm | Vai được thêm hoặc bớt; đổi bên phải đồng ý, đổi hay bỏ người làm theo trường thì phải xem lại | Ngay |
| ↳ thêm trường bắt buộc | | Nhập liệu | Vai làm hành động, hồ sơ đang chờ mà thiếu | Ngay |
| ↳ bỏ trường bắt buộc | | Ô trống | Chỗ quyết định đọc trường | Ngay |
| ↳ ghi chú bắt buộc, kiểm với ứng dụng ngoài | | Nhập liệu | Vai làm hành động | Ngay |
| Đổi vai xử lý | `CHANGE_HANDLER` | Ai được làm | Vai cũ và vai mới | Ngay |
| Đổi trạng thái người nộp được sửa | `CHANGE_EDITABLE_IN` | Ai được làm | Người nộp; mở thêm sau một bước duyệt thì cả vai duyệt | Ngay |
| Đổi quyền tự quyết định | `CHANGE_SELF_DECISION` | Ai được làm | Vai duyệt | Luật cũ |
| Đổi việc thêm, bớt người khỏi nhóm khi tới bước | `CHANGE_COMPLETION` | Ai được làm | Vai làm bước đó, người bị thêm hoặc bớt | Luật cũ |
| Đổi khối đặt chỗ | `CHANGE_BOOKING` | Ai được làm, luôn phải xem lại | Người đặt chỗ; chỗ đã giữ không được kiểm lại | Ngay, từ lần ghi sau |
| Đổi hạn xử lý | `CHANGE_DEADLINE` | Quyền và báo tin | Vai xử lý, vai nhận báo quá hạn | Luật cũ |
| Đổi lịch làm việc | `CHANGE_CALENDAR` | Quyền và báo tin | Mọi quy trình dùng lịch đó; lịch không ai dùng thì không lan | Luật cũ |
| Đổi các cấp báo quá hạn | `CHANGE_ESCALATION` | Quyền và báo tin | Vai được thêm hoặc bớt | Ngay |
| Đổi thời gian tự đóng | `CHANGE_AUTO_CLOSE` | Quyền và báo tin | Người nộp, vai xử lý | Ngay |
| Thêm quy trình | `ADD_PROCESS` | Ai được làm | Dòng con nay khóa khi hồ sơ cha đóng | Loại chưa có hồ sơ |
| Bỏ quy trình | `DROP_PROCESS` | Ai được làm | Dòng con không còn khóa | Loại chưa có hồ sơ |

### Mô hình và hạ tầng

| Thay đổi | Mã | Luật | Bị đụng | Hồ sơ đang mở |
|---|---|---|---|---|
| Thêm vai, đơn vị, dùng chung đơn vị | `ADD_ROLE`, `ADD_UNIT`, `SHARE_UNIT` | Không lan | Không ai | Không có |
| Bỏ vai, bỏ đơn vị | `DROP_ROLE`, `DROP_UNIT` | Quyền và báo tin | Người giữ vai, người trong đơn vị | Ngay |
| Giữ nhãn đơn vị đã có | `UNIT_LABEL_KEPT` | Quyền và báo tin | Người sửa, vì nhãn trong tệp không được dùng | Không có |
| Khôi phục phần hạ tầng bị thiếu | `REPAIR_SCHEMA`, `REPAIR_CLIENT`, `REPAIR_ROLE`, `REPAIR_UNIT` | Không lan | Không ai | Không có |

## 4. Chưa nhìn thấy

Mọi kết quả đều kèm phần này.

- Ứng dụng ngoài gọi API và nơi nhận webhook: lõi biết tên, không biết họ dựa vào trường hay hành động nào.
- Mô hình khác dùng chung một đơn vị.
- Việc làm ngoài DX-OS.
