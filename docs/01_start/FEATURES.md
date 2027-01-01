# Tính năng

Những gì DX-OS làm được, gom theo năm nhóm và viết bằng lời thường.
Mỗi tính năng đối chiếu với bài kiểm của nó ở [ma trận bằng chứng](https://khuongspring.github.io/DX-OS/docs/evidence-matrix); giới hạn đã biết ở [`BACKLOG.md`](../dynamic-core/BACKLOG.md).

## Khai báo mô hình

Nghiệp vụ nằm trong một tệp mô hình; DX-OS dựng hồ sơ, bảng dữ liệu, tài khoản, vai, danh sách và biểu mẫu từ tệp đó.
Tệp viết theo kiểu cũ vẫn chạy được, và có lệnh đưa lên kiểu mới sau khi xem trước những gì sẽ đổi.

| Tính năng | Làm được gì |
|---|---|
| Mở rộng từ mẫu | Tệp chỉ ghi phần khác với một mẫu có sẵn; bảng điều khiển hiện đủ mô hình, xem kế hoạch, chạy thử và sửa bằng form được như tệp thường |
| Mã hồ sơ dễ đọc | Khuôn mã gồm tiền tố, năm và số thứ tự; mỗi hồ sơ một mã không trùng, kể cả khi nhiều người nộp cùng lúc |
| Quy tắc dữ liệu | Đúng/sai, ngày, chọn nhiều giá trị, giới hạn, mẫu chuỗi và điều kiện bắt buộc khai ngay trong tệp; cơ sở dữ liệu cũng từ chối giá trị sai |
| Tệp bắt buộc khi cần | Chỉ đòi chứng từ khi hồ sơ rơi vào trường hợp đã khai, như nghỉ ốm thì phải có giấy; thiếu tệp thì không lưu được |
| Ai điền gì, sửa khi nào | Một trường dành riêng cho vai điền nó, như ngày chi do thu ngân điền; người nộp chỉ sửa hồ sơ ở những trạng thái đã khai |
| Đơn vị theo người nộp | Có thể giới hạn để người nộp chỉ chọn đơn vị của mình; ai chỉ thuộc một đơn vị thì ô đó được điền sẵn |
| Giá trị điền sẵn | Biểu mẫu hiện sẵn các giá trị mặc định đã khai, như ngày tạo hay người đang đăng nhập, để sửa khi cần; trường lấy giờ tạo hồ sơ thì được ghi khi lưu |
| Không trùng khi ghép trường | Khai hai đến năm trường không được trùng nhau cùng lúc, như một người chỉ đăng ký một lần cho mỗi đợt; kế hoạch báo trước số dòng đang trùng |
| Chọn nhiều hồ sơ | Một hồ sơ nêu nhiều hồ sơ khác, như những người cùng tham gia; hồ sơ còn được nêu thì không xóa được |
| Trường tự tính | Giá trị tính từ trường khác, cộng từ các dòng con hoặc chép từ hồ sơ liên quan; máy chủ điền, người dùng không sửa |
| Hồ sơ có nhiều dòng | Một phiếu nhập cả các dòng hàng cùng lúc; dòng được in trong giấy tờ, ghi vào lịch sử và xuất kèm CSV |
| So sánh hai trường | Điều kiện so được hai trường của cùng hồ sơ, như ngày kết thúc không trước ngày bắt đầu |
| Quy trình tùy biến | Ba mẫu có sẵn (phê duyệt, công việc cần xử lý, đặt chỗ theo khung giờ có kiểm sức chứa), thêm bớt bước, giao cho vai riêng, hoặc tự khai báo |
| Luật của bước | Một bước có thể chỉ mở khi hồ sơ đạt điều kiện; từ chối và trả lại cần lý do; không ai tự duyệt hồ sơ của mình; hành động đòi một trường còn thiếu thì nút mờ và nêu trường cần điền |
| Hạn xử lý | Đếm theo giờ làm và ngày nghỉ, khác nhau theo mức ưu tiên hay loại việc, hoặc lấy từ một ngày giờ ghi trong hồ sơ; quá hạn có thể báo lên vai khác theo từng mức |
| Người xử lý theo hồ sơ | Hành động dành riêng cho người được ghi trong một trường của hồ sơ, hoặc cần từ hai bên cùng đồng ý trước khi hồ sơ chuyển; hồ sơ bị sửa trong lúc chờ thì các bên khác đã đồng ý phải đồng ý lại |
| Đổi nghiệp vụ khi đã có dữ liệu | Xem trước tác động, cảnh báo rủi ro, giữ nguyên dữ liệu khi đổi tên và quay về được phiên bản trước; hồ sơ đang mở chạy nốt theo luật quy trình lúc được nộp, trừ nhãn, vai xử lý, trường hành động đòi và cách chỉ định người, các mục này theo bản mới nhất; hồ sơ đã đóng giữ giá trị cũ và không cản luật mới của một trường, trừ luật không trùng |

## Soạn mô hình không cần viết tệp

Quản trị viên mô tả bằng lời; người bấm áp dụng luôn là quản trị viên.

| Tính năng | Làm được gì |
|---|---|
| Mô tả bằng lời | Trên bảng điều khiển, AI hỏi lại chỗ thiếu, tự kiểm tệp và lưu thành bản nháp; tạo mô hình mới hoặc sửa mô hình đang chạy |
| Trợ lý AI của chính mình | Nối trợ lý trên máy mình vào bản cài để soạn; xem hay cắt kết nối ngay trên bảng điều khiển |
| Xem lại rồi mới áp dụng | Tóm tắt bằng lời, chỉ ra phần bị bỏ, vẽ quy trình, bảng quyền và tác động lên dữ liệu |
| Chạy thử và kịch bản kiểm | Chạy bản nháp trên bản tạm với từng vai mà không đụng tới hồ sơ thật; kịch bản kiểm đi kèm mô hình và chạy được trước khi áp dụng |
| Nhờ AI rà bản nháp | Một lượt đọc độc lập nêu chỗ đáng ngờ so với điều đã yêu cầu; cảnh báo chỉ để tham khảo |
| AI là tùy chọn | Không cấu hình dịch vụ AI thì nền tảng vẫn chạy đủ; khi cấu hình, màn hình ghi rõ nội dung được gửi tới đâu và thử được kết nối |

## Quyền và dấu vết

| Tính năng | Làm được gì |
|---|---|
| Phân quyền đến từng dòng | Mỗi vai chỉ thấy và sửa phần việc của mình, của đơn vị mình hoặc được giao cho mình |
| Dấu vết kiểm chứng được | Lịch sử hồ sơ nối thành một chuỗi có dấu kiểm; xóa, chèn một dòng hoặc sửa phần cốt lõi của nó (hành động, trạng thái, thời điểm, người thực hiện) thì một lệnh chỉ ra đúng dòng đó |
| Danh mục dữ liệu | Một trang cho biết dữ liệu mỗi mô hình nằm ở đâu, ai được xem, đi vào và đi ra đâu, mỗi trường dùng vào việc gì, và dữ liệu đầy đủ, còn mới đến đâu |
| Lưu trữ hồ sơ cũ | Hồ sơ đã đóng lâu được ghi sang kho lưu trữ theo lịch mỗi ngày; bản lưu kiểm lại được và truy vấn bằng DuckDB |

## Mở rộng và kết nối

| Tính năng | Làm được gì |
|---|---|
| Báo ra ngoài | Mọi thay đổi của hồ sơ tới địa chỉ web hoặc kênh chat (Mattermost, Slack), có chữ ký để bên nhận kiểm tra và được gửi lại khi bên nhận lỗi |
| Mở cho ứng dụng bên ngoài | Mỗi mô hình có tài liệu API riêng, tự đổi theo mô hình; dịch vụ ngoài đăng ký với đúng một vai và mã bí mật riêng; giao diện ở tên miền khác đăng nhập theo chuẩn OIDC (Authorization Code với PKCE) |
| Thử gọi API | Trang tài liệu cho xem đặc tả OpenAPI của lõi và gửi thử yêu cầu tới bản cài của bạn |
| Bảng điều khiển cho người triển khai | Mẫu có sẵn, trình soạn mô hình (viết tệp hoặc dựng bằng form có sơ đồ quy trình), bản nháp, xem kế hoạch, áp dụng, lịch sử, quản lý người dùng và thống kê hồ sơ |
| Nhập từ bảng tính | Một lệnh đưa các dòng CSV vào thành hồ sơ, mỗi dòng qua đủ quyền, quy tắc và quy trình; dòng sai được báo kèm lý do; gửi lại cùng tệp không tạo hồ sơ trùng |
| Số đo thiết bị qua MQTT (tùy chọn) | Thêm một broker và một cầu nối nhỏ; bản tin thành hồ sơ qua đúng quyền và quy trình; gửi hai lần chỉ tạo một hồ sơ, và lõi ngừng thì bản tin được giữ lại |
| Thu số đo có sẵn (tùy chọn) | Bật thêm Prometheus đã nối sẵn với số đo của lõi về hồ sơ, hạn xử lý, hàng đợi sự kiện và lần áp dụng mô hình |
| Gom và quản trị theo dự án | Nhiều hệ thống dùng chung một bản cài thì mô hình và ứng dụng ngoài gom theo dự án; quản trị viên dự án tự gán vai cho thành viên mà không cần quyền cả hệ thống; đây là phân chia việc quản trị, không tách dữ liệu |
| In giấy tờ từ hồ sơ | Tệp mô hình khai báo mẫu giấy xác nhận, phiếu hay biên bản; hồ sơ thành PDF tiếng Việt cho đúng người được xem, chỉ in ở trạng thái mẫu cho phép; bảng dòng có dòng cộng, số tiền đọc được thành chữ |

## Dùng và vận hành

| Tính năng | Làm được gì |
|---|---|
| Giao diện theo khai báo | Tệp mô hình chọn biểu tượng, nhóm menu, cột, sắp xếp mặc định, cách chia nhóm biểu mẫu và lời gợi ý; chọn nhiều hồ sơ để xử lý cùng lúc, mỗi hồ sơ vẫn qua đủ luật |
| Xem theo trạng thái, tìm và xuất | Danh sách có quy trình xem được như bảng theo trạng thái; tìm theo chữ không cần gõ dấu; xuất CSV đúng phần người xem được quyền thấy |
| Hộp việc tự cập nhật | Khi hồ sơ đổi, hộp việc, danh sách, lịch và trang chi tiết đang mở tự làm mới; người duyệt thấy ai đã nộp, hồ sơ quá hạn hiện cả ở vai được báo lên, người nộp xem hồ sơ mình đã gửi |
| Không quyết định trên bản cũ | Hồ sơ hoặc dòng của nó đổi trong lúc người xử lý đang đọc thì quyết định bị từ chối để xem lại; ghi chú đang gõ còn nguyên, kể cả khi mất kết nối |
| Thống kê và báo cáo | Số hồ sơ theo trạng thái, thời gian xử lý, tỉ lệ đúng hạn; gộp theo người, đơn vị, danh mục hay tháng, lọc theo trạng thái và khoảng ngày |
| Lịch đặt chỗ | Ai được xem danh mục phòng hay thiết bị thì thấy tên ở mỗi lượt và xem riêng được từng phòng; kéo để đặt hay đổi giờ |
| Dùng thử ngay | Một lệnh tạo tài khoản thử cho từng vai cùng hồ sơ mẫu ở nhiều trạng thái |
| Ngừng dùng một mô hình | Mô hình vẫn đọc được nhưng không ghi; mở lại thì hạn xử lý dời đúng thời gian đã ngừng; gỡ hẳn khi không cần nữa, lịch sử vẫn giữ |
| Cài và vận hành đơn giản | Một lệnh cài, một lệnh chạy; sao lưu kiểm được, tự khởi động lại dịch vụ, quét mã độc cho tệp đính kèm, số đo vận hành đọc bằng công cụ giám sát có sẵn của bạn |
| Đăng nhập một lần | Qua Keycloak, có thể bắt quản trị viên nhập thêm mã một lần |
| [Trợ lý nghiệp vụ](../../assistant/README.md) | Mô hình AI do đội tự huấn luyện, chạy cùng bản cài; đọc nội dung hồ sơ để gợi ý cách điền kèm câu chữ làm căn cứ và chỉ ra hồ sơ nên xem lại; người dùng xác nhận trước khi lưu |
| Agent của tôi | Mỗi người nối trợ lý AI trên máy mình để hỏi việc đang chờ và hồ sơ còn thiếu gì; trợ lý đọc những hồ sơ người đó xem được, ở loại hồ sơ mà quản trị viên đã mở, và khi được phép thì soạn sẵn hồ sơ mới, việc sửa hoặc một bước kèm căn cứ; người đó xem, sửa rồi tự bấm |

## Mười hai mẫu có sẵn

Chọn được ngay ở bảng điều khiển: một cửa sinh viên, hỗ trợ kỹ thuật, sự cố thiết bị, đặt phòng, cấp quyền dịch vụ CNTT, mượn thiết bị, ghi chú, sổ tài sản, đặt lịch khám, đổi trả hàng, đề nghị mua sắm nhiều dòng và xin nghỉ phép.
