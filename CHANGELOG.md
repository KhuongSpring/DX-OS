# Changelog

Nhật ký thay đổi của DX-OS.
Định dạng theo [Keep a Changelog](https://keepachangelog.com/vi/1.1.0/).

Mỗi phiên bản có một mục tóm tắt các điểm cốt lõi; mục Chưa phát hành gom những gì sau phiên bản mới nhất.

## [Unreleased]

Mỗi người nối được Agent AI của mình để đọc những hồ sơ họ xem được và soạn sẵn việc, ở loại hồ sơ mà mô hình mở; việc Agent soạn chỉ vào hồ sơ khi chính người đó xem và bấm.
Nâng cấp từ `2.4.2` giữ nguyên dữ liệu; migration `V21` và `V22` chạy khi backend khởi động, không cần biến cấu hình mới.
Ba hành vi đổi khi nâng cấp:

- Agent đã nối để soạn mô hình bị báo `invalid_scope` và phải đăng nhập lại một lần (`claude mcp login dxos`), vì quyền xin đã rộng hơn.
- Dòng lịch sử mới băm theo phiên bản 3, có thêm dấu Agent soạn sẵn; ứng dụng tự kiểm chuỗi thì thêm [công thức này](./docs/03_integrate/INTEGRATIONS.md#công-thức-hash).
- Lệnh nối Agent chuyển từ **Tích hợp** → **Agent (MCP)** sang trang **Agent của tôi**; trang cũ giữ phần cắt phiên của người khác.

### Tính năng

- Kế hoạch đổi mô hình nêu ai và cái gì bị đụng khi sửa quy trình: chỗ phải xem lại và chỗ chỉ cần biết (`affected`), kèm chỗ lõi không nhìn thấy (`unseen`); `dxos plan` in cùng kế hoạch.
  Chỉ để tham khảo, không đổi mức rủi ro hay điều kiện áp dụng; bỏ một vai hay đơn vị khỏi mô hình hiện thành `DROP_ROLE`, `DROP_UNIT`.
- Khóa `ai.agents: read` trong tệp mô hình mở một loại hồ sơ, kèm các dòng con, cho Agent của những người xem được nó; mặc định mọi loại đều đóng.
  Kế hoạch áp dụng nêu loại nào được mở và nội dung sẽ tới đâu, và cần xác nhận khi mở loại đang dùng.
- Khóa `ai.agents: prepare` cho Agent soạn sẵn một hồ sơ mới, việc sửa hoặc một bước của quy trình, kèm căn cứ và chỗ nó chưa chắc; bản soạn sẵn nằm riêng, không đổi hồ sơ, và chỉ người chủ thấy.
- Hộp việc và trang hồ sơ hiện việc Agent đã soạn: mở ra là form hoặc ghi chú đã điền, người dùng xem, sửa rồi tự bấm.
  Lịch sử hồ sơ, API và webhook có dấu `prepared`, phân biệt bấm nguyên bản với đã sửa trước khi bấm.
- API `/api/v1/preparations`, header `Dxos-Preparation` khi tạo, sửa và làm một bước, và năm công cụ MCP soạn sẵn.
  Bản không ai đổi trong 30 ngày tự xóa; đổi số ngày bằng `AGENT_PREPARATION_DAYS`.
- Trang **Agent của tôi** cho mọi người đăng nhập: lệnh nối, loại hồ sơ Agent đọc và soạn sẵn được, phiên đang mở và nút ngắt.
- Bảy công cụ MCP đọc hồ sơ, dùng chung cho mọi mô hình: việc đang chờ, tìm hồ sơ, đọc một hồ sơ và chỗ còn thiếu, lịch sử, tổng hợp.
- `GET /api/v1/data/{model}/{entity}/{id}/actions` trả từng bước của trạng thái hiện tại: người gọi (với Agent là người chủ của nó) làm được không, vì sao không, còn thiếu trường nào.
- Nhật ký quản trị có dòng `AGENT_READ` khi Agent đọc hồ sơ, các bước của nó, thông tin tệp đính kèm, danh sách, số liệu, lịch sử hoặc Hộp việc, không kèm nội dung, và dòng `AGENT_PREPARE` khi Agent soạn, đổi hoặc bỏ một bản soạn sẵn; `GET /api/v1/audit-logs` nhận `exceptAction` để bỏ một loại hành động.
- Lượt gọi của Agent đếm riêng theo người, nên một người gọi quá nhiều không chặn web của chính họ hay Agent của người khác.
  Gateway còn một ngưỡng chung chống dồn dập cho mỗi địa chỉ mạng: 3000 lượt mỗi phút cho mọi Agent ở sau địa chỉ đó.
- Thêm mẫu Xin nghỉ phép để người lao động nộp đơn và trưởng đơn vị duyệt, trả lại để bổ sung hoặc từ chối.
- Phả hệ trường nêu mọi chỗ trong mô hình gọi tên trường: thêm tổng hợp và chép giá trị, khóa không trùng, đặt chỗ, hạn xử lý, hành động hoàn tất, trợ lý, danh sách, form và mẫu in, kể cả chỗ nằm ở loại hồ sơ khác.

### Sửa lỗi

- Câu trả lời đến muộn của lựa chọn trước không còn ghi đè lựa chọn đang chọn ở Danh mục dữ liệu, Thống kê, Người dùng, Thành viên dự án và Hàng đợi sự kiện.
- Đổi bộ lọc ở Hàng đợi sự kiện hay từ tìm ở Người dùng, bảng không còn hiện dòng của lựa chọn trước khi đang tải hoặc khi tải hỏng.
- Trạng thái tên `constructor` không còn làm trắng Hộp việc, danh sách và trang hồ sơ.
- Thực thể dòng con tên `constructor` không còn làm hỏng form của hồ sơ cha.
- Nhãn trùng tên thuộc tính của JavaScript, như `constructor`, không còn làm trang trắng ở giao diện tiếng Anh.
- Tệp mô hình đang soạn và cuộc hội thoại sinh mô hình còn nguyên khi người soạn sang trang khác rồi quay lại; tải lại, đóng tab hoặc đăng xuất khi còn phần chưa lưu thì được hỏi trước.
- Lưu bản nháp, áp dụng mô hình hoặc lưu hồ sơ xong khi người dùng đã sang trang khác thì họ vẫn ở trang đó; phần viết thêm vào tệp mô hình trong lúc chờ được giữ là chưa lưu.
- Kế hoạch xem trước không còn hiện cho nội dung đã sửa trong lúc chờ kế hoạch, nên không áp dụng nhầm phần chưa xem.
- Phiên đăng nhập hết hạn khi đang nhập dở thì trang giữ nguyên và mời đăng nhập lại ở cửa sổ riêng; đăng nhập xong thì thao tác vừa bấm chạy tiếp.
  Đăng nhập bằng tài khoản khác thì trang tải lại và bỏ thao tác đó.
- Mất mạng một lúc, hoặc chính người đó đăng nhập lại ở thẻ khác, không còn làm trang tự tải lại và mất phần đang nhập.
- Bảng điều khiển mở đúng lúc mất kết nối có nút **Thử lại**, nên không phải tải lại trang và mất bản đang soạn.
- Keycloak chưa sẵn sàng lúc mở web thì trang báo lỗi kèm nút **Thử lại**, thay cho trang trắng.
- Lưu hồ sơ bị từ chối thì form hiện câu giải thích, không còn hiện mã lỗi dưới trường khi mô hình có trường tên `reason`.
- Script mô phỏng IT/OT chờ rồi gửi lại khi gateway từ chối vì quá nhiều yêu cầu trong một phút.
- Khung soạn tệp mô hình hiện đủ khung chú thích và gợi ý, kể cả ở các dòng đầu.
- Bản web phát hành đúng DOMPurify ghi trong lockfile và SBOM, kể cả phần trình soạn thảo Monaco dùng.

### Phụ thuộc

- Backend: AWS SDK 2.61.2.
- Trang tài liệu: `js-yaml` 4.3.3, `ws` 7.5.16 và 8.23.4, các bản đã vá lỗ hổng mức HIGH.
- Giao diện web: Vite 8.4.2, `@dagrejs/dagre` 3.1.5, Biome 2.6.11 và `@vitejs/plugin-react` 6.3.1.


## [2.4.2] - 2026-12-28

Quyết định gửi từ web chỉ được nhận khi người duyệt đã xem nội dung mới nhất của hồ sơ, kể cả khi chỉ dòng của hồ sơ đổi; tệp mô hình mở rộng từ mẫu (`extends`) dùng được ở sơ đồ, Điền form, bản nháp, chạy thử và kịch bản kiểm; bản chạy thử tạo được hồ sơ kèm dòng và trả mã từ chối như API thật; có thêm mẫu Đề nghị mua sắm, và bản tiếng Anh của hướng dẫn đóng góp, chính sách bảo mật và quy tắc ứng xử.
Nâng cấp từ `2.4.1` giữ nguyên dữ liệu, không có migration mới và không cần biến cấu hình mới.
Bốn hành vi đổi khi nâng cấp:

- Ghi lên hồ sơ bằng `version` đọc trước khi dòng của nó đổi bị từ chối `409`.
- Hồ sơ đang chờ nhiều bên (`approvals`) mà có người đổi nội dung thì các bên khác đã đồng ý phải đồng ý lại.
- `POST /model-trials/{trialId}/calls` trả `200` khi lần gọi bị từ chối vì dữ liệu sai, vì `version` cũ hoặc vì dịch vụ của `check` không trả lời; mã từ chối nằm ở `data.status`.
- Trạng thái hay hành động đặt `null` trong tệp dùng `extends` bị tắt ở lần áp dụng sau; tên không có trong mẫu lẫn họ quy trình thì tệp bị từ chối.

### Tính năng

- Thêm mẫu Đề nghị mua sắm với nhiều dòng hàng, tổng dự kiến tự tính và quy trình trưởng đơn vị duyệt, trả lại hoặc từ chối.

### Sửa lỗi

- Các lỗi về lịch làm việc và công thức trong tệp mô hình được hiển thị bằng tiếng Việt khi giao diện dùng tiếng Việt.
- Bổ sung bản dịch tiếng Anh còn thiếu cho tên và mô tả của các mẫu có sẵn trong Bảng điều khiển.
- Dòng của hồ sơ đổi thì `version` của hồ sơ tăng, nên người duyệt không quyết định được trên nội dung cũ của dòng: hành động gửi kèm `version` đã đọc trước đó trả `409` (`ERR_CONCURRENT_MODIFICATION`).
  **Đổi hành vi khi nâng cấp:** biểu mẫu sửa và ứng dụng ngoài gửi `version` đọc trước khi dòng đổi cũng nhận `409`, và phải đọc lại hồ sơ.
- Hai lần ghi cùng lúc chờ khóa của nhau thì một lần nhận `409` (`ERR_CONCURRENT_MODIFICATION`) để đọc lại rồi gửi lại.
- Hồ sơ, tệp hay dòng của hồ sơ đổi thì lượt đồng ý của những người khác bị xóa và họ được chờ đồng ý lại, nên hồ sơ cần nhiều bên đồng ý (`approvals`) không chuyển bằng lượt đồng ý trên nội dung cũ.
  **Đổi hành vi khi nâng cấp:** hồ sơ đang chờ nhiều bên mà có người đổi nội dung thì các bên khác đã đồng ý phải đồng ý lại.
- Bản chạy thử và kịch bản kiểm tạo được hồ sơ gửi kèm dòng (`_lines`), kể cả dòng có tệp bắt buộc, nên kịch bản của mẫu Đề nghị mua sắm chạy đúng và áp dụng bản nháp từ mẫu này không bị chặn.
- Lần gọi bị từ chối trong bản chạy thử trả mã như API thật: `400` khi dữ liệu sai, `409` khi `version` cũ và `503` khi dịch vụ của `check` không trả lời, nên kịch bản và danh sách bước ở Bảng điều khiển kiểm được cả các lần từ chối này.
  Bước gặp `503` chỉ đạt khi điều kiện nêu đúng trường hợp đó, như `$statusCode == 503`; điều kiện rộng như `$statusCode != 200` thì bước không đạt.
  Bước hỏng vì lỗi của máy chủ thì báo cáo nêu lý do và nhật ký backend có nguyên nhân.
  **Đổi hành vi khi nâng cấp:** `POST /model-trials/{trialId}/calls` trả `200` ở ba trường hợp này, mã từ chối nằm ở `data.status`.
- Sơ đồ quy trình, Điền form, bản nháp kèm kịch bản, chạy thử, kịch bản kiểm và `dxos model test` đọc tệp mô hình dùng `extends` như tệp đầy đủ đã ghép với mẫu; tệp không đọc được thì báo cùng lỗi như Xem kế hoạch.
  Điền form hiện cả vai, quyền, trường và quy trình lấy từ mẫu, và chỉ ghi vào tệp phần khác mẫu.
- Trạng thái hay hành động đặt `null` trong tệp dùng `extends` bị tắt thật, kể cả khi mẫu không nhắc tới nó.
  **Đổi hành vi khi nâng cấp:** trước đây trạng thái hay hành động có sẵn trong họ quy trình vẫn còn dù tệp đặt `null`, nên lần áp dụng sau của tệp sẽ tắt nó; tên không có trong mẫu lẫn họ quy trình thì tệp bị từ chối.
- Điền form xóa được trường, loại hồ sơ hay bước quy trình có tên `constructor` khỏi tệp.
- Điền form xóa khóa đầu tiên của một nhóm thì xóa cả chú thích của khóa đó, và tắt một bước có chú thích phía trên thì ghi `<tên bước>: null`.
- Điền form chỉ mở khi đã tải xong các mẫu quy trình, nên bỏ một bước của quy trình luôn được ghi đúng vào tệp; không tải được thì báo lỗi kèm nút Thử lại.
- Chạy kịch bản và chạy thử ở Bảng điều khiển luôn dùng đúng bản nháp đang xem: bản nháp vừa được người khác sửa thì báo để xem lại bản mới.
  API nhận thêm `?revision=` cho hai việc này.
- Kịch bản đã lưu mà lần chạy ngay sau đó hỏng thì bấm chạy lại được, không bị báo là bản nháp vừa được sửa.
- Lỗi của tệp mô hình dùng `extends`, lỗi của khóa `format` và lỗi khai sai kiểu trường được hiển thị bằng tiếng Việt khi giao diện dùng tiếng Việt; lỗi tìm thấy sau khi ghép với mẫu có thêm ghi chú số dòng tính theo tệp đã ghép.

### Tài liệu

- `CONTRIBUTING_EN.md` là bản tiếng Anh của `CONTRIBUTING.md`; `README_EN.md` trỏ tới bản này và `check_translations.py` kiểm hai bản khớp nhau.
- `SECURITY_EN.md` và `CODE_OF_CONDUCT_EN.md` là bản tiếng Anh của `SECURITY.md` và `CODE_OF_CONDUCT.md`; các trang tiếng Anh trỏ tới hai bản này và `check_translations.py` kiểm từng cặp khớp nhau.
- `CONTRIBUTING.md` và `CONTRIBUTING_EN.md` hướng dẫn người đóng góp từng bước, từ chọn việc tới khi pull request được gộp, kèm những chỗ hay sót và phần nhóm lo.
- `README.md` và `README_EN.md` có mục cảm ơn người đóng góp và người gắn sao.

### Phát hành

- SBOM và số phiên bản của `backend`, `frontend`, `assistant`, `authoring` và `website` theo `2.4.2`; `e2e/web` chỉ có số phiên bản.

## [2.4.1] - 2026-12-25

Tệp mô hình khai thêm được ai điền trường nào, người nộp sửa được ở trạng thái nào, hạn riêng cho từng hồ sơ và tệp bắt buộc theo điều kiện; Hộp việc, Thống kê và lịch đặt chỗ cho biết ai nộp, ai xử lý và phòng nào; biểu mẫu hiện sẵn giá trị mặc định và danh sách lọc được theo người; hồ sơ đã đóng không còn chặn luật mới của một trường, trừ luật không trùng.
Nâng cấp từ `2.4.0` giữ nguyên dữ liệu, không có migration mới và không cần biến cấu hình mới.
Sáu hành vi đổi khi nâng cấp:

- Hành động `start` của họ `work_item` ghi người bấm làm người nhận khi hồ sơ chưa giao cho ai, trừ khi một bước sau cần người khác.
- `report` tính tháng theo giờ Việt Nam.
- Tìm người không kèm `model` chỉ dành cho ADMIN và quản trị viên dự án.
- Tệp PDF, ảnh, Office và ZIP có nội dung không khớp đuôi tệp bị từ chối.
- Hành động đưa lượt đặt chỗ tới trạng thái vắng mặt trước giờ bắt đầu bị từ chối.
- Metadata của một loại hồ sơ chỉ dành cho người đọc được loại hồ sơ đó và ADMIN.

### Tính năng

- Hành động `start` của họ `work_item` ghi người bấm làm người nhận khi hồ sơ chưa giao cho ai và người đó nhận được hồ sơ, trừ khi một bước xử lý sau đó cần người khác; lịch sử có thêm dòng giao việc.
  Danh sách của quy trình `work_item` mặc định hiện cột người xử lý.
  **Đổi hành vi khi nâng cấp:** hồ sơ đã nhận thì người xử lý khác phải được giao lại mới làm tiếp được.
- `required_when` đặt được trên trường `file`: điều kiện đúng thì tạo, sửa và gỡ tệp cuối cùng bị từ chối khi trường không có tệp, và biểu mẫu web đánh dấu bắt buộc.
- Người duyệt thấy tên người tạo ở Hộp việc và trang hồ sơ; `list.columns` và mẫu in nhận `created_by`, tệp CSV có cột người tạo, `/inbox` trả `createdBy`.
- Báo cáo (`report`) và trang Thống kê nhóm được theo người: trường `user`, người tạo, người được giao và người quyết định, kèm tên hiển thị.
- Báo cáo theo trường ở trang Thống kê lọc được theo trạng thái và khoảng ngày; trang này và API `report` nhóm được theo trường `reference`, kèm tên từng mục mà người xem đọc được.
  **Đổi hành vi khi nâng cấp:** `report` tính tháng của một thời điểm theo giờ Việt Nam, như mã hồ sơ và giờ làm việc.
- Hạn xử lý khác nhau giữa các hồ sơ: `deadline` nhận dạng theo một trường lựa chọn, `due_at` lấy hạn của một trạng thái từ một trường ngày giờ, và hạn được tính lại khi trường đó đổi.
- Khóa `filled_by` của trường nêu các vai được điền trường đó; vai khác chỉ đọc, ghi bị từ chối `403` (`FIELD_ROLE_ONLY`) và biểu mẫu của họ không có ô nhập.
- Khóa `from_my_units` của trường `unit` chỉ nhận đơn vị người gọi thuộc về (`403` `UNIT_OUT_OF_REACH` khi ngoài nhóm), tự điền khi người gọi chỉ thuộc một đơn vị; biểu mẫu chỉ liệt kê các đơn vị đó.
- Hồ sơ đã leo thang nằm trong Hộp việc của vai nhận `escalate` đến khi có hạn mới hoặc được quyết định.
- `dxos lint` cảnh báo khi một loại hồ sơ có nhiều vai `handler` mà chỉ một số hành động khai `role`, vì các hành động còn lại (như từ chối và trả lại) mọi vai `handler` đều làm được.
- Khóa `editable_in` của quy trình giới hạn các trạng thái người nộp được sửa hồ sơ và dòng của hồ sơ; ngoài đó ghi bị từ chối `409` (`RECORD_LOCKED`) với người chỉ có quyền `own` và với người tạo hồ sơ, kể cả khi họ có quyền `all`, `unit` hoặc `assigned`, trừ khi quy trình khai `allow_self_decision: true`; người khác có các quyền đó vẫn sửa được.
- `dxos lint` cảnh báo khi hành động của người nộp đòi một trường mà `editable_in` không cho họ ghi ở trạng thái đó.
- Mẫu in in số có dấu phân cách, có dòng Cộng cho cột số (`lines.total`) và đọc số thành chữ tiếng Việt (`{{trường|words}}`); trình soạn mô hình nhập được khối bảng dòng.
- Khóa `label` ở đầu tệp mô hình đặt tên hiện trên menu, Hộp việc, thống kê, danh sách mô hình và màn gán vai, hai mô hình trùng tiêu đề thì hiện kèm tên; các mẫu có sẵn đã khai nhãn.
- Gợi ý ô tính và ô chép trên biểu mẫu ghi bằng nhãn trường và loại hồ sơ thay cho tên.
- Lịch đặt chỗ ghi tên phòng hoặc thiết bị ở mỗi ô, có ô chọn để xem riêng một phòng, và gộp các lượt cùng giờ thành "+n" khi không đủ chỗ.
  Lịch mở ra ở 7 giờ và chỉ hiện lượt còn giữ chỗ; bấm nhãn trạng thái để xem cả lượt đã hoàn tất, bị từ chối, vắng mặt hay đã rút.
  Lượt người khác vừa đặt tự hiện trên lịch đang mở, và lượt người xem không được sửa thì không kéo được.
- Biểu mẫu tạo hồ sơ và dòng mới hiện sẵn giá trị `default` để người nộp sửa hoặc xóa; trường có `default: now` ghi chú rằng để trống thì lấy lúc tạo hồ sơ.
  Nút Lưu của biểu mẫu tạo bấm được ngay, và lưu khi còn thiếu trường bắt buộc thì báo lỗi ở ô đó.
  Số có nhiều chữ số hơn mức trình duyệt giữ được thì ô để trống và ghi chú giá trị sẽ lấy.
  Metadata trả thêm `defaultValue` và `mandatory` của mỗi trường.
- Danh sách trên web lọc được theo người tạo, người xử lý, trường `user` và trường `reference`; trường trỏ tới loại hồ sơ mà người xem không đọc được thì không có bộ lọc.
- Hành động đưa lượt đặt chỗ tới trạng thái vắng mặt chỉ làm được từ giờ bắt đầu của lượt; metadata nêu các hành động này ở `process.afterStart`.
  Người chỉ làm được hành động này thấy lượt ở Hộp việc từ giờ bắt đầu, trừ khi lượt đã leo thang tới vai của họ.
  **Đổi hành vi khi nâng cấp:** gọi `no_show` trước giờ bắt đầu trả `409` (`NOT_STARTED`) và lượt vẫn giữ chỗ.
- Gợi ý ở `ui.hints` hiện cả ở ô ngày giờ, ô chọn người và ô chọn hồ sơ.

### Sửa lỗi

- Hồ sơ đã đóng không còn chặn việc thêm hoặc siết một luật của mô hình (trường bắt buộc, danh sách lựa chọn, `min`, `max`, `pattern`, `required_when`, `valid_when`): chúng giữ nguyên giá trị, kế hoạch nêu số lượng ở `closedRows`, còn hồ sơ chưa đóng vẫn bị xét.
  Lựa chọn và đơn vị đã bỏ vẫn hiện nhãn cũ ở các hồ sơ đó và lọc được trên danh sách; metadata trả chúng ở `formerOptions`, tính trên các hồ sơ người gọi đọc được.
  Trong OpenAPI của mô hình, lựa chọn, `min`, `max` và `pattern` nằm ở schema ghi; schema đọc của loại hồ sơ có thể đóng không ghi chúng.
  Ô lọc trạng thái gồm cả trạng thái mà mô hình đã bỏ nhưng hồ sơ cũ còn mang.
- Tính lại công thức và tổng khi áp dụng mô hình bỏ qua hồ sơ đã đóng theo luật quy trình mà chính hồ sơ đó chạy.
- Sửa phần bảng bị lệch khỏi tệp mô hình bị từ chối kèm số dòng khi còn hồ sơ chưa đóng vi phạm ràng buộc phải dựng lại.
- Áp dụng được mô hình có tên loại hồ sơ và tên trường dài, thay vì báo lỗi hệ thống.
- Thêm được quy trình cho một loại hồ sơ đang có mà chưa có hồ sơ nào, thay vì báo lỗi hệ thống.
- Kế hoạch trên web và trong `dxos plan` ghi bằng chữ các thay đổi `min`, `max` thay cho mã; `dxos plan` ghi thêm khóa ghép, `filled_by`, `from_my_units` và `editable_in`.
- `GET /people?ids=` không tra thêm tên sau 5 giây và trả `502` khi còn mã chưa tra; web hiện `…` trong lúc chờ tên và chỉ hiện mã tài khoản khi không tra được.
- Danh sách hiện cột theo thứ tự khai ở `list.columns`, và người chưa tự chọn cột thấy ngay cột mới khi mô hình đổi.
- Không tra được tên người thì tên tệp in ghi mã tài khoản và các mẫu in khác vẫn dùng được; nhật ký chỉ ghi đã in khi tệp đã tạo xong.
- Lịch đặt chỗ đọc được trên điện thoại, không còn tải lại liên tục khi khoảng đang xem có hơn 5000 lượt, và báo lỗi khi không tải được thay vì hiện lịch trống.
- Trang Thống kê ghi nhãn của trạng thái mà bản mô hình mới đã bỏ, và báo cáo theo trường ghi số có dấu phân cách.
- Hộp việc và số việc quá hạn không còn gồm hồ sơ mà điều kiện `when` chặn mọi hành động của người xem, trừ khi điều kiện đọc trường vai của họ điền (`filled_by`) hoặc hồ sơ đã leo thang tới vai của họ.
- Mở hồ sơ từ danh sách hay Hộp việc không còn gọi hai lần lịch sử, người xử lý và tệp.
- Gõ tìm trong danh sách không còn mất con trỏ khỏi ô tìm.
- Lỗi tệp mô hình nói rõ phải đặt trong dấu nháy khi một chuỗi có dấu phẩy nằm trong `{ }`.
- Hồ sơ ghi kèm dòng được cộng tổng một lần sau dòng cuối và xét `required_when`, `valid_when` trên tổng đó; lỗi nêu tên trường của hồ sơ cha.
- Biểu mẫu nhập dòng hiện tổng tạm theo các dòng đang nhập, và lỗi của `required_when`, `valid_when` hiện bằng tiếng Việt.
- Biểu mẫu không còn chặn hồ sơ mà API nhận khi `required_when` đọc trường chép, giá trị mặc định hay ô của dòng.
- Kế hoạch áp dụng từ chối luật `required_when`, `valid_when` đọc một công thức hay tổng được tính trong cùng lượt khi còn hồ sơ chưa đóng, vì hồ sơ vi phạm sẽ lọt qua.
- Trình soạn mô hình không còn biến khối bảng dòng của mẫu in thành ô văn bản rỗng, và đổi tên trường hay loại hồ sơ thì khối đổi theo.
- In hồ sơ có chuỗi rất dài không dấu cách không còn mất hàng phút.
- Áp dụng, ngừng dùng hay gỡ mô hình trên bảng điều khiển cập nhật menu và màn hình ngay, không cần tải lại trang.
- Bỏ một trường mà chỉ luật cũ của các hồ sơ đã đóng dùng không còn làm lỗi Hộp việc và lượt tự đóng.
- Hồ sơ đến hạn tự đóng vẫn đóng được khi một thao tác hoàn tất bị bỏ qua vì hồ sơ thiếu người dùng hoặc nhóm.
- Lịch sử hồ sơ ghi bằng chữ các dòng sắp đến hạn và các dòng của dịch vụ kiểm tra (`check`), kèm lý do dịch vụ từ chối; dòng tự động ghi người thực hiện là "Hệ thống".
- Trang hồ sơ đang mở tự hiện dòng lịch sử mới và lượt đồng ý của người khác trong vài giây, kể cả những việc không đổi hồ sơ như sửa dòng, quá hạn hay dịch vụ kiểm tra từ chối.
- Mất mạng rồi nối lại thì hộp việc, danh sách, lịch và trang hồ sơ đang mở hiện những gì đã đổi trong lúc đó.
- Trang hồ sơ không còn tự đóng khi một lượt đọc hỏng vì hệ thống bận, khởi động lại hay mất kết nối; trang nêu lý do và có nút đọc lại.
  Ghi chú đang gõ còn nguyên khi đóng hộp thoại rồi mở lại, kể cả sau khi hành động bị từ chối.
- Hồ sơ đổi trong lúc người xử lý đang gõ ghi chú, hoặc đã khác bản mà danh sách hiện khi họ duyệt theo lô, thì quyết định bị từ chối để xem lại bản mới.
- Nút của hành động cần nhiều bên đồng ý chỉ hiện với người còn được chờ, `GET .../{id}/approvals` trả thêm `awaitsCaller`, và lý do từ chối một hành động hiện theo ngôn ngữ của giao diện.
- Mở nhiều tab trên `http://localhost` không còn làm web đứng: tab bị ẩn đóng kênh sự kiện, hiện lại thì đọc dữ liệu mới.
- Mục Khôi phục của `OPERATIONS.md` nêu cách nạp bản sao lưu trên máy đã có dữ liệu cũ và đủ bốn dòng lỗi vô hại khi nạp Postgres.
- Trang Mô hình hiện đủ thẻ bằng một yêu cầu dù có bao nhiêu mô hình, và ghi "Tự khai báo" cho loại hồ sơ tự khai quy trình.
  `GET /models?summary=true` trả thêm `summary`: các loại hồ sơ kèm họ quy trình, số vai và số đơn vị của từng mô hình.
- `DEPENDENCIES.txt` nêu cả các ngoại lệ giấy phép nằm trong Keycloak, trong ClamAV và của bộ máy quét CodeQL.
- Dòng leo thang trong lịch sử ghi mô tả của vai nhận thay cho tên vai.
- Lọc một trường số bằng giá trị không phải số trả `400` kèm "must be a number", kể cả khi giá trị rỗng.
- Số có quá 1000 chữ số, như `1e400000`, bị từ chối `400` khi lọc và khi ghi, kèm tên trường.
- Kịch bản kiểm sinh từ quy trình đặt chỗ dùng ngày đã qua, nên bước Vắng mặt chạy được.
- Sửa một hồ sơ trên web không ghi lại các trường số mà người dùng không đổi, nên số có nhiều chữ số không bị làm tròn.
- Nút xử lý hàng loạt xét cả các hồ sơ đã chọn ở trang khác của danh sách.
- Ứng dụng web khác nguồn nằm trong `CORS_ALLOWED_ORIGINS` đọc được giờ máy chủ và tên tệp tải về.

### Bảo mật

- Ô chọn người của trường `user` chỉ tìm trong những người có vai của mô hình; tìm không kèm `model` chỉ dành cho ADMIN và quản trị viên dự án.
- Tệp đính kèm PDF, ảnh, Office và ZIP có các byte đầu không khớp đuôi (ví dụ tệp HTML đặt tên `.pdf`) bị từ chối.
- Trang tài liệu dùng `parse5` 8.1.1 và `postcss-selector-parser` 7.2.1, dịch vụ soạn mô hình dùng `hono` 4.13.28: các bản đã sửa CVE-2026-133245 (mức cao), CVE-2026-144684 và CVE-2026-154431.
- Trang tài liệu bỏ gói vẽ sơ đồ Mermaid mà không trang nào còn dùng, bớt 116 gói.
- Backend dùng Spring Boot 4.1.4, mang Tomcat 11.0.30 đã sửa CVE-2026-118028.
- **Đổi hành vi khi nâng cấp:** `GET /api/v1/meta/models/{model}/entities/{entity}` trả `403` (`NO_ROLE_FOR_ENTITY`) cho người không có vai nào đọc được loại hồ sơ; `ADMIN` vẫn đọc được.

### Tài liệu

- API dữ liệu có bảng đủ các phép lọc, dạng giá trị theo kiểu trường và các cột có sẵn.

### Phát hành

- SBOM và số phiên bản của `backend`, `frontend`, `assistant`, `authoring`, `e2e/web` và `website` theo `2.4.1`.
- SBOM của `frontend` có mã băm của từng gói npm.

### Phụ thuộc

- Backend: Spring Boot 4.1.4 và AWS SDK 2.60.3; test dùng WireMock 3.13.3.
- Workflow: `github/codeql-action` 4.39.7 và `actions/upload-pages-artifact` 5.0.1.

## [2.4.0] - 2026-12-18

Mô hình khai thêm được giá trị mặc định tự điền, khóa duy nhất ghép trường, tham chiếu nhiều hồ sơ, hồ sơ có dòng và điều kiện so hai trường; quản trị viên chạy thử bản nháp, ngừng dùng và gỡ một mô hình.
Có migration `V15` đến `V20`, chạy khi backend khởi động.
Gateway nâng lên APISIX 3.21; mô hình đã áp dụng không khai `after_close: add` thì không còn thêm được ghi chú vào hồ sơ đã đóng.

### Tính năng

- Điều kiện so được hai trường số hoặc ngày của cùng hồ sơ (`ends >= starts`); khóa `valid_when` chỉ nhận giá trị khi hồ sơ thỏa điều kiện.
- Trường do máy chủ điền, chỉ đọc qua API: `formula` tính từ các trường khác, `rollup` cộng hoặc đếm hồ sơ con, `copy` chép một lần từ hồ sơ được tham chiếu.
  Áp dụng mô hình tính lại cho hồ sơ chưa đóng; hồ sơ đã đóng giữ số cũ.
- Form tạo và sửa có bảng nhập các dòng (hồ sơ con không có quy trình), trang hồ sơ liệt kê dòng; hồ sơ và dòng ghi trong một lần gửi (`_lines`).
- Hồ sơ con không có quy trình không còn mục riêng trên menu; mở từ trang hồ sơ cha.
- Gửi tệp cùng lúc tạo hồ sơ (`multipart/form-data`); trường tệp nhận `required` và `require`.
- Mẫu in có khối `lines` in bảng dòng.
- Lịch sử của hồ sơ ghi các dòng thêm, đổi, xóa (`lines_changed`).
- Xuất CSV cho chọn kèm dòng; cột tham chiếu trong CSV và bản in PDF ghi tên, cột người dùng trong bản in ghi họ tên.
- Hành động có `require` báo trước trường còn thiếu: nút mờ kèm chú thích nêu nhãn trường, nút "Điền trường còn thiếu" mở form sửa khi người xem được sửa; hành động hàng loạt nêu số hồ sơ thiếu trường trước khi chạy và các hồ sơ đó bị từ chối như trước.
- `default` nhận `today` cho trường `date`, `now` cho `datetime` và `me` cho `user`: hồ sơ mới được điền ngày, lúc tạo và người đang đăng nhập.
- `unique` ở mức loại hồ sơ khai khóa không trùng ghép từ hai đến năm trường, ví dụ một người chỉ đăng ký một lần cho mỗi đợt; kế hoạch báo số dòng đang trùng trước khi thêm khóa.
- Trường `reference` nhận `multiple: true` để một hồ sơ nêu nhiều hồ sơ khác: API nhận và trả mảng id, lọc bằng `filter.<tên>.contains`, form chọn nhiều hồ sơ, danh sách và CSV ghi tên.

### Sửa lỗi

- Hồ sơ cha đã ở trạng thái cuối thì hồ sơ con `owner_via` không có quy trình và tệp của nó không còn thêm, sửa, xóa hay chuyển được (`409`, `RECORD_CLOSED`).
  Khai `after_close: add` trên loại hồ sơ con để vẫn thêm mới được; mẫu Một cửa và Mượn thiết bị khai khóa này cho ghi chú.
  **Đổi hành vi khi nâng cấp:** mô hình đã áp dụng không khai khóa này thì không còn thêm được ghi chú vào hồ sơ đã đóng.

### Bảo mật

- Trang tài liệu dùng `css-what` 8.1.0, `uuid` 11.1.1 và `semver` đã vá; dựng trang cần Node 20.19 trở lên.
- Dịch vụ soạn mô hình dùng SDK MCP 2.5.0, gói này mang sẵn `fast-uri` 3.1.9 đã sửa bốn cảnh báo.
- Gateway nâng từ APISIX 3.11 lên 3.21 (Debian 12): có các bản vá của `openid-connect` và của việc so khớp đường dẫn.
  Gateway chỉ nhận token lấy qua địa chỉ công khai của bản cài (`GATEWAY_PUBLIC_URL`, `KEYCLOAK_HOSTNAME`), `localhost`, `127.0.0.1`, `host.docker.internal` hoặc `apisix:9080` trong mạng Docker.
  Trên máy 12 nhân, gateway cần giới hạn bộ nhớ từ 512 MB nếu có đặt giới hạn.
  Header `X-Forwarded-Proto`, `Host`, `Port` chỉ được giữ khi proxy gọi tới từ địa chỉ riêng.

  Khi nâng cấp bản có `deploy/apisix/local.yaml`, `update.sh` kiểm tệp đó theo schema của 3.21 trước khi đổi gateway.

### Mô hình

- Chạy thử và kịch bản kiểm đóng được nhiều người: vai có hàng theo người tạo hoặc người nhận, hoặc vừa tạo vừa xử lý hồ sơ mà không được tự quyết định, có thêm `VAI#2`, vai có hàng theo đơn vị có thêm một người mỗi đơn vị (`VAI@ĐƠN_VỊ`).
  `x-dxos-role` nhận vai hoặc người; kịch bản tạo từ quy trình thêm bước từ chối người ngoài phạm vi.
  Kịch bản chỉ có vai chạy như trước.
- Quản trị viên **ngừng dùng**, **mở lại** và **gỡ hẳn** một mô hình ở tab Mô hình của Console, qua API (`/retire`, `/reopen`, `/remove`) hoặc bằng `dxos model retire|reopen|remove`.
  Mô hình ngừng dùng vẫn đọc được, từ chối ghi `409` (`MODEL_RETIRED`), không nhận phiên bản mới và hồ sơ của nó không nằm trong việc đang chờ ở Hộp việc.
  Gỡ hẳn cần gõ tên mô hình; mô hình đang chạy còn hồ sơ đang xử lý thì bị từ chối, mô hình đã ngừng dùng thì gỡ được cùng các hồ sơ đó; lịch sử và audit được giữ.
  Mở lại dời hạn xử lý của hồ sơ đang xử lý đúng thời gian ngừng và tính `auto_close` từ lúc mở lại, nên thời gian ngừng không bị tính vào hạn; hồ sơ được dời hạn tăng `version`.
- Thông điệp quản trị có thêm `MODEL_RETIRED`, `MODEL_REOPENED`, `MODEL_REMOVED`.
- Migration `V15` thêm bảng cho việc ngừng dùng và gỡ mô hình; `V19` ghi lúc mở lại.
- Hành động của người xử lý có khóa `by_field` (chỉ người ghi trong một trường `user` của hồ sơ thực hiện, vẫn cần vai) và `approvals` (từ hai bên, vai hoặc `field:trường`, cùng đồng ý trước khi hồ sơ chuyển).
  Trường trống hoặc người đó không còn giữ vai thì mọi người giữ vai thực hiện được.
  Trang hồ sơ có mục **Các bên cần đồng ý** (`GET .../{id}/approvals`).
  Hộp việc không hiện hồ sơ vì hành động này cho người đã đồng ý.
  Mỗi lượt đồng ý ghi một dòng lịch sử `approval`; migration `V20`.
  Đổi người trong trường của một bên `field:` thì lượt đồng ý của bên đó bị xóa; người hợp với nhiều bên đồng ý cho bên theo trường trước.
  `GET .../{id}/designation` cho web biết người xem có thực hiện được hành động theo trường không, kể cả khi người được ghi đã bị khóa hay mất vai; lỗi tải hiện nút "Thử lại".
- Quản trị viên **chạy thử** một bản nháp trước khi áp dụng: Console dựng bản tạm, chọn vai và gọi các thao tác của mô hình; hồ sơ, lịch sử, webhook và audit thật không bị đổi.
  Tối đa ba bản tạm mở cùng lúc; mở thêm thì bản cũ nhất của cùng người đóng lại.
- Trang xem lại bản nháp chia bốn tab **Thay đổi**, **Chạy thử**, **Kịch bản**, **Rà soát AI**, kèm cột **Trước khi áp dụng** đứng yên; bấm vào dòng bản nháp là mở.
  Chạy thử có các bước gợi ý, biểu mẫu theo trường và nút hành động; kịch bản hỏng được báo bằng một câu dễ đọc, câu kỹ thuật nằm trong **Chi tiết**.
- Bản nháp mang theo **kịch bản kiểm** là tệp Arazzo 1.0; `dxos model test` chạy kịch bản trên một tệp mô hình, `dxos apply --scenario` chạy trước khi áp dụng và dừng nếu hỏng.
  Tám mẫu có quy trình kèm kịch bản.
- Kịch bản kiểm đi theo mô hình: giữ theo từng phiên bản, quay về phiên bản trước lấy lại đúng kịch bản, mẫu mang kịch bản vào bản nháp, `dxos model export` ghi ra hai tệp.
  Console tạo kịch bản từ quy trình, sửa theo danh sách bước hoặc ghi lại lần chạy thử; agent soạn mô hình lưu và chạy kịch bản của bản nháp.
  API mới `PUT /models/{model}/scenario`; migration `V18`.
- API mới: `/model-drafts/{id}/trials`, `/model-trials/{id}/calls`, `/models/scenario/check`, `/models/scenario/run`, `/model-drafts/{id}/scenario/run`.
- Tên mô hình bắt đầu bằng `dxtrial_` bị từ chối.
- Migration `V16` thêm bảng cho bản chạy thử và cột kịch bản của bản nháp.
- Đổi luật quy trình khi còn hồ sơ đang mở được áp dụng ngay.
  Hồ sơ đang mở chạy nốt theo luật lúc được nộp, hồ sơ mới theo luật mới.
  Bản ghi có thêm `process_version`; metadata thực thể có thêm `processVersion` và `processVersions`.
  Hộp việc, danh sách, trang chi tiết và thao tác hàng loạt dựng nút theo luật của từng hồ sơ.
  Đổi `booking` hoặc bỏ quy trình khi còn hồ sơ mở vẫn bị từ chối.
  Bỏ trường, vai hay đơn vị mà luật cũ của hồ sơ đang mở còn dùng bị từ chối, kèm số hồ sơ.
- Migration `V17` thêm bảng `engine.process_version`; lần khởi động đầu thêm cột `process_version` cho các bảng hồ sơ có sẵn.

### Tài liệu

- Site tài liệu có trang **Thử gọi API** (`/developers/api`): xem đặc tả OpenAPI của lõi và gửi thử tới bản cài của bạn, bằng RapiDoc phục vụ từ chính site.

### Phát hành

- SBOM và số phiên bản của `backend`, `frontend`, `assistant`, `authoring`, `e2e/web` và `website` theo `2.4.0`.

### Phụ thuộc

- Image: Prometheus 3.17.0, SeaweedFS 4.57 và PostgreSQL 16.16.
  SeaweedFS 4.57 từ chối khóa ký ngắn hơn 16 ký tự, nên `S3_SECRET_KEY` trong `deploy/.env` phải từ 16 ký tự trở lên trước khi nâng cấp.
- Công cụ dựng: Maven 3.10.3 và `github/codeql-action` 4.39.6.
- `springdoc-openapi` 3.2.1, `react-admin` 5.15.8, `setup-node` 7.2.0, `jose` 6.2.19 và `@playwright/test` 1.65.2.

## [2.3.0] - 2026-12-14

Bản đầu tiên phát hành từ `KhuongSpring/DX-OS`: web có hướng dẫn ngắn đi kèm bản cài, site tài liệu chia khu dự án và khu nhà phát triển, và thư mục `docs/` xếp theo hành trình đọc.
Không có migration mới.
Địa chỉ image đổi sang `ghcr.io/khuongspring`, nên triển khai bản này là một lần cài mới.

### Triển khai

- Repository chuyển sang `KhuongSpring/DX-OS`: trang tài liệu ở `khuongspring.github.io/DX-OS`, image ở `ghcr.io/khuongspring/dxos-*`, và `install.sh` mặc định kéo image từ địa chỉ mới.
  Link cũ tới repository, issue và PR tự chuyển hướng; trang tài liệu cũ chuyển sang địa chỉ mới.

### Giao diện

- Thanh trên của web có dấu "?" mở một hướng dẫn ngắn đi kèm bản cài, đọc được khi không có mạng, mỗi mục dẫn tới trang đầy đủ của tài liệu.
- Địa chỉ trang tài liệu mà dấu "?" mở tới đặt bằng `DOCS_URL` trong `deploy/.env`; web server báo lại ở `/config.json`.

### Tài liệu

- Site tài liệu có bốn tầng: trang chủ; các trang con Tính năng và Cách hoạt động ở thanh trên; trang giới thiệu **Nhà phát triển** (`/developers/`) với ví dụ gọi API, các nhóm API, ba cách nối và câu hỏi thường gặp; rồi tài liệu (`/docs/` về dự án, `/developers/docs/` về cài, nối, tích hợp và vận hành, mỗi nơi có trang chào và thanh bên riêng). Trong khu nhà phát triển, thanh trên đổi sang thanh trên riêng của khu đó.
- Trang chủ của site tài liệu và cổng `/portal/` có lối vào **Nhà phát triển**.
- Thư mục `docs/` chia theo hành trình đọc: `01_start`, `02_build`, `03_integrate`, `04_operate`, `05_reference`; bản tiếng Anh ở `docs/en/` theo cùng cấu trúc.
- Đã gỡ các tài liệu riêng cho cuộc thi: hồ sơ trình bày, chỉ số mục tiêu, đối chiếu giáo trình, đánh giá, trang dành cho giám khảo, rà soát PoF và câu hỏi hội đồng; mục "Hồ sơ dự thi" ở thanh bên đổi thành "Tham chiếu". Trang chủ không còn nút tới bản chạy công khai mà dẫn tới hướng dẫn chạy thử.
- Kịch bản trình diễn thành hướng dẫn chạy thử ở `docs/01_start/DEMO.md`, và hướng dẫn kiểm thử chuyển sang `docs/04_operate/TESTING.md`.
- `docs/01_start/QUICKSTART.md` chỉ còn cách dùng DX-OS; việc nối vào ứng dụng có sẵn ở `docs/01_start/CONNECT.md`, và `docs/03_integrate/README.md` giúp chọn cách nối.
- Hai trang chào dạng thẻ cho `/docs/` và `/developers/docs/`; trang tài liệu có tab mã theo ngôn ngữ, hộp ghi chú, nhãn phương thức, tìm kiếm chạy trong trình duyệt (tiếng Việt và tiếng Anh), nút sao chép Markdown, `llms.txt` và `openapi.json`.
- Bảy trang mới cho người tích hợp, mỗi ví dụ mã đã chạy với bản cài trên máy: Xác thực (lấy token, gọi API bằng curl, Python, Node.js, Java và PHP), API dữ liệu, Mã lỗi và giới hạn tốc độ, Nhận webhook (bên nhận bằng bốn ngôn ngữ), Sinh thư viện client, Câu hỏi thường gặp và Changelog.

### Phát hành

- SBOM và số phiên bản của `backend`, `frontend`, `assistant`, `authoring`, `e2e/web` và `website` theo `2.3.0`.
- Workflow `Rerun` đọc được log có mã màu terminal, nên job đỏ vì lỗi mạng hay hạn mức được chạy lại.

### Phụ thuộc

- Site tài liệu thêm plugin tìm kiếm chạy tại chỗ (MIT); `lunr-languages` (MPL-1.1) vào bằng một mục ngoại lệ có lý do ở `.github/licenses/dependency-exceptions.json`.

## [2.2.1] - 2026-12-07

Sửa và bổ sung sau bản `2.2.0`: thanh trạng thái dịch vụ ở màn hình giám sát hiện đúng trạng thái của dịch vụ ổn định, trang chủ tài liệu và portal có giao diện mới song ngữ, sáng và tối, và hồ sơ cho giám khảo có một cửa vào.
Nâng cấp từ `2.2.0` giữ nguyên dữ liệu và không có migration mới.

### Giám sát

- Lịch sử trạng thái dịch vụ giữ sự kiện cuối cùng trước cửa sổ thời gian, nên một dịch vụ không đổi trạng thái trong cửa sổ hiện đúng trạng thái đó và không hiện "không có dữ liệu".

### Giao diện

- Trang chủ GitHub Pages là một landing page có tiếng Việt và tiếng Anh, giao diện sáng và tối: nút **Dùng thử trực tiếp** mở portal của bản đang chạy, mục dùng thử ghim link tới mật khẩu chung trong kịch bản trình diễn, và các mục đều dẫn tới tài liệu.
- Nút đổi ngôn ngữ của trang tài liệu là hai nút VI và EN cạnh nhau, ngôn ngữ đang dùng được tô đầy; thanh trên và chân trang cùng bộ màu với trang chủ.
- Portal (`/portal/`) cùng giao diện với trang chủ tài liệu, có nút VI/EN và nút sáng/tối (khóa `dxos.theme`, mặc định theo hệ thống); phần kiểm trạng thái dịch vụ và khóa ngôn ngữ `dxos.locale` giữ nguyên.

### Tài liệu

- Trang **Dành cho giám khảo** là cửa vào duy nhất tới bằng chứng: ba cách tự kiểm, bảng đối chiếu đề với bằng chứng, bảng H-P-D-I và bảng các workflow CI.
- Hai README rút gọn mục giám khảo thành ba bước kèm link tới trang đó, và có thêm badge Scorecard, REUSE, Backend, Frontend, Compliance và SBOM.
- Số liệu về bản phát hành, commit, pull request, issue và người đóng góp ở `docs/dynamic-core/DANH_GIA.md`, `website/docs/pof-audit.md`, `website/docs/council-qa.md` và `website/docs/evidence-matrix.md` theo bản `2.2.1`.

### Phát hành

- Workflow `Scorecard` gửi kết quả lên API của OpenSSF (`publish_results: true`, quyền `id-token: write`), để badge Scorecard ở README có điểm.
- SBOM, `docs/DEPENDENCY_INVENTORY.md` và số phiên bản của `backend`, `frontend`, `assistant`, `authoring`, `e2e/web` và `website` theo `2.2.1`.

### Phụ thuộc

- Giao diện web nâng `@dagrejs/dagre` lên 3.1.4 và `@vitest/coverage-v8` lên 5.1.2; `@types/node` 24.19.4 ở `assistant` và `authoring`; `github/codeql-action/upload-sarif` 4.39.5.

## [2.2.0] - 2026-12-06

Soạn mô hình không cần viết YAML: mô tả bằng lời trên bảng điều khiển hoặc dùng Agent của mình, xem lại bản nháp rồi tự áp dụng.
Ứng dụng web sắp xếp lại menu và khung trang, dùng lời thường thay từ kỹ thuật, và hộp việc có thêm hồ sơ đã gửi.
Nâng cấp từ `2.1.2` giữ nguyên dữ liệu; một migration mới thêm bảng bản nháp mô hình.

### Soạn mô hình

- Bản nháp mô hình: `/api/v1/model-drafts` lưu, liệt kê, xem lại, áp dụng và bỏ bản nháp; bản nháp soạn trên phiên bản cũ của mô hình bị từ chối khi áp dụng; `dxos model draft list|show|apply`.
- Màn xem lại bản nháp ở trang **Bản nháp**: tóm tắt bằng lời dựng từ dữ kiện của lõi, mục bị bỏ, phần thay đổi, sơ đồ quy trình, ma trận quyền và kế hoạch áp dụng.
- Dịch vụ `authoring` chạy ở cả chế độ full và core, có MCP ở `/mcp` cho Agent của quản trị viên; đăng nhập tại Keycloak, Agent chỉ soạn và lưu nháp.
- **Sinh mô hình từ mô tả**: hội thoại với một dịch vụ AI tương thích OpenAI do người triển khai đặt bằng `AUTHORING_LLM_*`; chưa đặt thì nút ẩn.
- **Nhờ AI rà**: một lượt AI đọc bản nháp so với lời yêu cầu và bản đang chạy; cảnh báo không chặn áp dụng.
- Trang **Dịch vụ AI** ở mục **Tích hợp**: trạng thái, dịch vụ và mô hình đang dùng, các biến cần đặt và nút **Thử kết nối**.
- Trang **Agent (MCP)** và `/api/v1/agent-sessions`: lệnh nối điền sẵn, xem và thu hồi phiên Agent.
- Client `dxos-agent` nhận cả callback `/callback/<mã>` mà Codex gửi; trang **Agent (MCP)** và tài liệu có một lệnh nối Codex kèm cổng callback và cấu hình `mcp_config.json` để sao chép cho Antigravity.
- `dxos start` và `dxos update` chờ `authoring-sso` xong, nên Agent đăng nhập ngay sau khi đổi `AUTHORING_AGENT_REDIRECT_URIS` không bị từ chối.
- `AUTHORING_AGENT_REDIRECT_URIS` khai thêm callback cho Agent không dùng cổng cố định; tài liệu có cấu hình mẫu cho Antigravity.
- Cổng phục vụ `/.well-known/openid-configuration/realms/dxos` và trả `404` cho đường dẫn `/.well-known/*` không có.

### Giao diện web

- Menu bên trái chia mục quản trị thành **Mô hình**, **Bản nháp**, **Danh mục dữ liệu**, **Tích hợp**, **Người dùng** và **Dự án**; mỗi trang có tiêu đề và nút **Quay lại** về đúng trang vừa đứng.
- Trang **Mô hình** có tìm kiếm, sắp xếp, lọc theo dự án và các nút tạo mô hình mới; trang **Bản nháp** tìm theo mã.
- Trình soạn lưu được tệp đang soạn thành bản nháp.
- Hộp việc nêu người xử lý, lúc tạo và lúc cập nhật; người nộp xem hồ sơ đã gửi ở tab **Tôi đã gửi** (`GET /api/v1/inbox/mine`).
- **Thống kê** có mục riêng trên menu; bảng theo trạng thái bỏ bộ lọc và ô tìm.
- Cửa sổ hẹp hơn 1024 px tự thu gọn menu; màn xem lại bản nháp đưa kế hoạch lên trước tệp mô hình.
- Hộp việc ở cửa sổ hẹp hơn 900 px hiện danh sách thẻ.
- Quản trị viên chưa có vai nghiệp vụ được gợi ý gán vai ngay ở Hộp việc.
- Trang đăng nhập có tiếng Việt và tiếng Anh.
- `/portal/` báo "ngừng" khi dịch vụ trả lỗi hoặc không trả lời.
- Ô nhập và ô chọn dùng chung một kiểu viền.
- Hàng đợi sự kiện không còn hiện số hồ sơ `#0` ở dòng thay đổi quản trị.
- Trang **Bản nháp** mặc định hiện mọi trạng thái.
- Trang **Danh mục dữ liệu** đưa cảnh báo chất lượng lên đầu, giải thích từng đích dữ liệu, và bảng trường cho biết mỗi trường được dùng vào việc gì.
- Giao diện gọi thực thể là "loại hồ sơ", nói bằng lời thường thay cho tên công cụ bên trong, và bước xóa trong lần áp dụng nêu rõ dữ liệu bị mất.

### Tài liệu

- Hướng dẫn người dùng, README, ảnh chụp và video theo bố cục và cách gọi mới của ứng dụng web.
- Tài liệu kiến trúc, vận hành và kiểm thử, cùng README của các module, nêu phần soạn mô hình.
- Bộ trả lời câu hỏi hội đồng, ma trận bằng chứng và bản đánh giá theo đề theo bản này.
- Bài trình bày chung kết và kịch bản trình diễn gồm 11 slide; Slide 6 có hai demo: soạn mô hình bằng một câu và Agent qua MCP bị ép áp dụng thẳng.
- Sơ đồ kiến trúc có thêm Agent qua MCP, dịch vụ soạn mô hình bằng AI, trợ lý nghiệp vụ và dịch vụ AI tùy chọn; phần Giới thiệu và Điểm nổi bật của README viết gọn, nói rõ AI chỉ lưu bản nháp.
- `DEPENDENCIES.txt`, `docs/DEPENDENCY_INVENTORY.md` và SBOM theo các phiên bản dưới đây.

### Phụ thuộc

- `dompurify` của ứng dụng web và trang tài liệu lên `3.5.1`, sửa CVE-2026-144292 (mức cao).
- Image nền của `assistant`, `authoring` và ví dụ cửa hàng đồ gia dụng lên `node:24.23.0-alpine` (Alpine 3.25), sửa CVE-2026-140044 của `busybox` cùng CVE-2026-107494 và CVE-2026-124709 của `openssl` (mức cao).

### Phân quyền

- Lõi giới hạn token của dịch vụ soạn vào các API soạn, mặc định từ chối mọi API khác.
- `authoring-sso` đăng ký client `dxos-authoring`, `dxos-agent` và thêm audience của dịch vụ soạn vào client web lúc khởi động, kể cả với realm đã có.

## [2.1.2] - 2026-12-03

Sửa và bổ sung sau bản `2.1.1`: giám sát không còn báo kết nối Hộp việc là phản hồi chậm và cảnh báo khi proxy che địa chỉ client, bài trình bày chung kết cùng bộ trả lời câu hỏi hội đồng được viết lại, và các phụ thuộc được cập nhật.
Nâng cấp từ `2.1.1` giữ nguyên dữ liệu và không có migration mới.

### Giám sát

- Kết nối của Hộp việc (`/api/v1/inbox/stream`) được giữ mở theo thiết kế nên không còn bị ghi là "Phản hồi chậm"; `monitor.gateway.slow-exempt-paths` mặc định có `/inbox/stream`, và người triển khai thêm kênh dài khác vào danh sách này.
- `dxos doctor` báo `WARN` khi cấu hình đứng sau proxy HTTPS mà mọi yêu cầu gần đây đều tới từ một địa chỉ riêng của mạng Docker, và nhắc dòng `header_up CF-Connecting-IP {remote_host}` còn thiếu.
- Màn hình giám sát ghi chú điều đó ở mục "Nguồn truy cập gây nhiều sự việc nhất" thay vì xếp hạng một địa chỉ; `GET /api/v1/monitor/suspects` trả thêm `sharedAddress`.

### Phát hành

- Workflow `Rerun` đọc log của job lỗi thêm một lần sau một phút khi ba lần đọc đầu không được, và nêu lý do không đọc được trong tóm tắt.

### Tài liệu

- `docs/TRINH_BAY.md` mô tả bài chung kết gồm 12 slide: nỗi đau, mục tiêu, năm bậc từ "mọi lĩnh vực" đến "thành chuẩn", và lời kêu gọi.
- `docs/DEMO.md` theo cùng 12 slide, với phần trình diễn nối ứng dụng có sẵn rồi thử lách, thử sửa, thử đổi.
- Bộ trả lời câu hỏi hội đồng chia theo mã nguồn, giấy phép và hướng phát triển, ghi slide dễ gặp từng câu.
- `DEPENDENCIES.txt`, `docs/DEPENDENCY_INVENTORY.md`, `docs/IMAGE_PACKAGES.md`, văn bản giấy phép của backend và SBOM theo các phiên bản dưới đây; liên kết tới tài khoản dùng thử ở hai README trỏ đúng mục.

### Phụ thuộc

- Giao diện web dùng `react-router-dom` 7.18; trang tài liệu nâng `websocket-driver` lên 0.8, `http-proxy-middleware` lên 2.0.12 và `ws` lên 7.5.14 và 8.23.1, để quét phụ thuộc không còn báo lỗ hổng HIGH và CRITICAL.
- AWS SDK `2.59.0`, JaCoCo `0.8.16` và Maven `3.10.2` (backend); `@biomejs/biome` `2.6.9` (giao diện web); image `eclipse-temurin` mới.

## [2.1.1] - 2026-12-01

Sửa và bổ sung sau bản `2.1.0`: ô số của form nhận số kiểu Việt Nam, báo lỗi rõ khi tải tệp quá lớn hoặc nhập sai lúc tạo người dùng, kế hoạch và hộp thoại gán vai nói rõ đơn vị dùng chung, đăng nhập được khi đứng sau proxy HTTPS, kiểm tự động mã lõi không chứa từ của một lĩnh vực và bộ phân loại đạt điều kiện phát hành, cùng bản vá Spring Boot `4.1.3`.
Nâng cấp từ `2.1.0` giữ nguyên dữ liệu và không có migration mới.
Một trường `text` nhận tối đa 10.000 ký tự khi ghi; hồ sơ đã có giá trị dài hơn vẫn đọc được.

### Lõi chạy ngầm

- Tệp tải lên vượt `spring.servlet.multipart.max-file-size` (mặc định 10 MB) nhận `413` với `ERR_PAYLOAD_TOO_LARGE`.
- Tạo người dùng với tên đăng nhập, email, họ tên hoặc mật khẩu tạm sai khuôn nhận `400` kèm "trường: lý do", ví dụ `username: contains characters that are not allowed` hay `temporaryPassword: does not meet the password policy: minimum length 8`.
  `firstName` và `lastName` của Keycloak gộp thành `fullName`; trùng tên đăng nhập hoặc email vẫn là `409`, và lỗi không nêu đầu vào nào vẫn là `502`.
- Một trường `text` nhận tối đa 10.000 ký tự, kể cả khi không có `pattern`; dài hơn thì API nhận `400` với `must be at most 10000 characters`.
- Kế hoạch áp dụng ghi `SHARE_UNIT` ("Dùng chung đơn vị đã có ở mô hình khác") khi một mô hình khai đơn vị mà mô hình khác đã khai, và `UNIT_LABEL_KEPT` khi nhãn khai khác nhãn đơn vị đang có; cả hai mức `SAFE`.
  Đơn vị vẫn là một nhóm Keycloak dùng chung cho cả hệ thống và chỉ thu hẹp các dòng một vai thấy; quyền vào mô hình vẫn đi theo vai của chính mô hình.
- `GET /api/v1/users/options` trả thêm `unitScoped` cho mỗi vai (vai chỉ thấy hồ sơ của đơn vị mình) và `units` cho mỗi mô hình (các đơn vị nó khai).
- `head.at` của `GET /api/v1/history/verify` (`dxos history verify`) và `at` của điểm neo mới là thời điểm ISO 8601 theo UTC.

### Giao diện

- Ô số của form hồ sơ nhận số theo cách ngôn ngữ giao diện viết số (tiếng Việt: `15.000.000` và `1,5`), giữ nguyên chữ đang gõ, và từ chối chữ không phải số hoặc số vượt `Number.MAX_SAFE_INTEGER` bằng một thông báo.
- Nút Tải lên kiểm dung lượng trước khi gửi: tệp trên 10 MB không được gửi đi và người dùng thấy "Tệp vượt quá 10 MB, hãy chọn tệp nhỏ hơn."; `413` từ backend có thông báo riêng.
- Giá trị và tiêu đề dài liền một chuỗi nằm trong thẻ của trang chi tiết; form ngăn trường `text` quá 10.000 ký tự trước khi gửi.
- Trình soạn YAML nêu lỗi cú pháp bằng một dòng chữ kèm dòng và cột; nút Xem kế hoạch khóa khi tệp sai cú pháp.
- Hộp thoại Tạo người dùng kiểm tên đăng nhập (không có dấu cách, dài 3 đến 255 ký tự) và email trước khi gửi, và hiện lý do Keycloak từ chối bằng tiếng Việt.
- Hộp thoại người dùng ghi chú vai chỉ thấy hồ sơ của đơn vị mình, và cảnh báo khi người giữ vai đó chưa thuộc đơn vị nào mà mô hình khai, vì danh sách hồ sơ của họ sẽ rỗng.
- Khi đổi mã đăng nhập lấy token thất bại, ứng dụng web hiện "Đăng nhập thất bại" kèm nút Thử lại và không chuyển hướng lặp.

### Triển khai

- Đứng sau proxy HTTPS (`KEYCLOAK_HOSTNAME` được đặt), Keycloak đọc các header `X-Forwarded-*`: mọi địa chỉ trong discovery là `https://`, đăng nhập vào được ứng dụng và sự kiện đăng nhập ghi địa chỉ client.
- `Caddyfile` mẫu ghi `CF-Connecting-IP` bằng địa chỉ thật của client, để giới hạn tốc độ tính theo từng client.
- `deploy/.env.example` nêu rằng khi `KEYCLOAK_HOSTNAME` được đặt thì chỉ proxy được gọi tới gateway.

### Tài liệu

- `docs/DEPLOY.md` hướng dẫn đưa DX-OS lên máy chủ có tên miền và HTTPS: biến cần đổi, lệnh cần chạy, kiểm tra, cập nhật và lỗi thường gặp; `docs/OPERATIONS.md` gom nội dung theo chủ đề.
- `docs/MODEL.md`, `docs/API.md`, `docs/EXTENSIONS.md`, `docs/STORAGE.md`, `docs/QUICKSTART.md`, `ARCHITECTURE.md` và bản tiếng Anh của chúng nêu giới hạn 10.000 ký tự, mã `413`, lỗi `400` theo trường, đơn vị dùng chung và cách trình soạn nêu lỗi cú pháp.
- `docs/TRINH_BAY.md` và `docs/DEMO.md` trình bày bài chung kết theo chuỗi nỗi đau, giải pháp, lợi ích, kèm lời nói của từng slide.
- `docs/dynamic-core/BACKLOG.md` có cột Issue, mỗi việc còn lại ghi số issue trên GitHub hoặc "chưa có".

### Phát hành

- Bước `The core code names no business domain` của job `Check required files` (`python3 .github/scripts/check_core_vocabulary.py`) báo lỗi khi mã của lõi (mô-đun backend, ứng dụng web, cổng và `sso`) có từ của một lĩnh vực như "sinh viên" hay `onestop`; thư mục mẫu mô hình và bản dịch tên mẫu được phép.
  Ví dụ điều kiện ở trình soạn trường là `loai == Khẩn`.
- `python3 tools/classifier/evaluate.py --task <task> --input <bộ nghiệm thu> --check` thoát với mã 1 khi đúng trên câu có đề xuất dưới 95%, độ phủ dưới 50% hoặc còn câu cần từ chối chưa được từ chối.
  Workflow `Assistant` chạy lệnh cho `onestop`, `itaccess`, `support` và `clinic`, cùng bài kiểm thử ở `tools/classifier/tests`.

### Phụ thuộc

- Spring Boot `4.1.3` (backend); `jose` `6.2.18`, `@fastify/swagger` `9.9.5` và `@types/node` `24.19.2` (trợ lý); `@playwright/test` `1.65.1` (kiểm thử đầu-cuối); `github/codeql-action/upload-sarif` `4.39.4`.
- Node `24.22.3` cho image `assistant`, ứng dụng ví dụ `appliance-store` và job SBOM của CI.
- SBOM, `docs/DEPENDENCY_INVENTORY.md` và `docs/IMAGE_PACKAGES.md` cập nhật theo các phiên bản trên.

## [2.1.0] - 2026-11-27

Thêm và sửa sau bản `2.0.2`: dự án gom mô hình và ứng dụng ngoài kèm quản trị theo dự án, `dxos connect` và `webUrl` để nối ứng dụng ngoài, ứng dụng mẫu `appliance-store`, kế hoạch đổi mô hình báo tác động lên hồ sơ đang chờ, ghi có điều kiện theo phiên bản, tìm hồ sơ theo chữ, `dxos import` nhập hồ sơ từ tệp CSV, thời gian ở từng trạng thái, cầu nối MQTT và Prometheus tùy chọn, trình dựng mô hình ở bảng điều khiển, văn bản giấy phép đi kèm mọi image, và trợ lý nghiệp vụ dùng bộ phân loại tự huấn luyện, chạy cùng stack.
Nâng cấp từ `2.0.2` giữ nguyên dữ liệu; hai migration mới thêm bảng dự án và thành viên dự án.

### Lõi chạy ngầm

- Kế hoạch đổi mô hình nêu hành động nào đổi (`CHANGE_ACTIONS` ghi nhãn, vai, `needs_note`, `check` và `require` thêm hoặc bỏ), và thêm `impacts`: với mỗi hành động mới đòi thêm trường bằng `require`, số hồ sơ đang ở trạng thái nguồn còn thiếu trường đó.
  Mức vẫn `SAFE`; hành động từ chối các hồ sơ đó đến khi trường được bổ sung.
  `dxos plan` in `impacts` cùng phần còn lại của kế hoạch, và bảng điều khiển hiện một dải cảnh báo cho mỗi hành động.
- `dxos start` và `dxos doctor` phân biệt cổng do chính stack giữ với cổng do chương trình ngoài giữ.
  Stack chạy dở (PostgreSQL chạy, APISIX chưa có) thì `dxos start` dựng nốt các dịch vụ còn thiếu; cổng do chương trình ngoài giữ vẫn báo `FAIL`, nêu rõ `dxos stop` không giải phóng được và nên đổi khóa nào trong `deploy/.env`.
- Dự án gom mô hình và ứng dụng ngoài của một hệ thống tích hợp để lọc và xem phạm vi ảnh hưởng; dự án không cấp quyền, không cô lập dữ liệu và không đổi vai `dxos-m-<mô hình>`.
  Một mô hình và một ứng dụng ngoài mỗi bên thuộc tối đa một dự án, ứng dụng có dự án riêng của nó nên ứng dụng của dự án này gọi được mô hình của dự án khác, và bên chưa khai nằm ở nhóm chưa phân loại.
  Dự án nằm ngoài tệp mô hình, nên đổi dự án không tạo phiên bản mới.
- `GET`, `POST /api/v1/projects`, `PUT`, `DELETE /api/v1/projects/{name}` quản lý dự án (ADMIN); xóa dự án còn mô hình hoặc ứng dụng trả 409.
  `PUT /api/v1/models/{model}/project` và `PUT /api/v1/clients/{name}/project` đưa một mô hình hoặc ứng dụng vào dự án, `null` đưa ra khỏi dự án; `POST /api/v1/clients` nhận `project` tùy chọn.
  `GET /api/v1/models`, `GET /api/v1/clients` và danh mục dữ liệu trả `project`, `null` khi chưa phân loại.
  Nhật ký quản trị ghi `PROJECT_CREATED`, `PROJECT_UPDATED`, `PROJECT_DELETED`, `MODEL_PROJECT_CHANGED` và `CLIENT_PROJECT_CHANGED`.
- Bảng điều khiển có tab Dự án, bộ lọc dự án ở tab Mô hình đang chạy và Ứng dụng ngoài, ô chọn dự án ngay trên từng mô hình và ứng dụng, nhãn "Dùng chéo dự án", và dự án ở Danh mục dữ liệu.
- `dxos project list|add|remove`, `dxos model project <mô hình> <dự án|->`, `dxos client project <tên> <dự án|->`, và `--project` cho `dxos client add` và `dxos connect`.
  Client trình duyệt (`dxos client browser`) chưa có dự án; `docs/OPERATIONS.md` nêu khi nào nhiều dự án dùng chung một bản cài và khi nào tách bản cài hoặc realm Keycloak.
- Dự án có thành viên và quản trị viên: `GET /api/v1/projects/{name}/members`, `PUT`, `DELETE /api/v1/projects/{name}/members/{userId}` (thân `{"level": "MEMBER"|"ADMIN"}`) và `GET /api/v1/projects/mine`.
  Thành viên là người nằm trong phạm vi của dự án, không tự cấp quyền; xóa dự án xóa luôn danh sách thành viên.
- Quản trị viên của một dự án không cần vai `ADMIN`: `GET /api/v1/users` chỉ thấy thành viên các dự án mình, và gán, gỡ vai của mô hình thuộc dự án cho thành viên của dự án đó.
  Tạo, khóa, đặt lại mật khẩu, đơn vị và mô hình chưa phân loại chỉ `ADMIN` làm được; vượt phạm vi trả 403, backend kiểm ở mỗi lần gọi.
  Đây là quản trị theo dự án, không phải cô lập giữa các tổ chức.
- Nhật ký quản trị ghi thêm `project` ở `USER_ROLE_GRANTED`, `USER_ROLE_REVOKED`, và ghi `PROJECT_MEMBER_ADDED`, `PROJECT_MEMBER_CHANGED`, `PROJECT_MEMBER_REMOVED`.
- Bảng điều khiển: tab Dự án có cột và hộp thành viên, đổi dự án của một mô hình hỏi xác nhận, và quản trị viên của dự án vào được Bảng điều khiển với hai tab Người dùng và Thành viên dự án.
- `dxos project member list|add|remove`; `add` nhận `--admin`.
- Ghi có điều kiện: `PATCH` một hồ sơ, hành động và giao việc nhận thêm `version` và `modelVersion`; hồ sơ hoặc mô hình đã đổi thì trả 409, `data.reason` là `MODEL_VERSION_CHANGED` khi mô hình đổi; `PATCH` kèm `version` cũ trả 409 kể cả khi giá trị không đổi.
- `GET /api/v1/meta/models` trả `modelVersion` của từng mô hình và thực thể, `process.effects` (việc hoàn tất xếp vào hàng đợi, `asynchronous: true`) và `aiTasks`.
- Thực thể khai báo được khối `ai.tasks` trong tệp mô hình: tên bộ phân loại, các trường `text` đầu vào và một trường `choice` đơn trị nhận đề xuất; lõi chỉ kiểm khai báo, không gọi model.
- `dxos connect <mô hình> --role R [--role R ...]` đăng ký một client cho mỗi vai và ghi `DXOS_BASE_URL` cùng các biến của chúng vào `.env` của ứng dụng, đăng nhập thử rồi in hai dòng cần thêm vào `docker-compose.yml`; chạy lại thì giữ nguyên secret đã có, và client mất secret cần `--rotate`.
- Ứng dụng chạy cùng máy với DX-OS không cần đổi `PUBLIC_HOST`: container gọi DX-OS qua `host.docker.internal` với `extra_hosts`; `docs/QUICKSTART.md` đường 2 và `examples/order_approval` theo cách này.
- `examples/appliance-store`: ứng dụng bán hàng của một cửa hàng điện máy, không liên quan đến dự án, thêm quy trình đổi trả (mẫu `retail_return` dùng nguyên) và bảo hành (`extends: support_desk`).
  Làm được hết trên Console, có lệnh `dxos` tương đương; ứng dụng đọc trạng thái từ DX-OS khi mở trang và nhận webhook nếu bật.
  README có ba phép thử cho thấy luật theo vai, lịch sử chống sửa và kế hoạch đổi quy trình nằm ở DX-OS.
- Backend có `extra_hosts: host.docker.internal:host-gateway`, nên webhook tới ứng dụng cùng máy dùng địa chỉ `http://host.docker.internal:<cổng>/...` trong `deploy/webhooks/targets.yml`.
- Hồ sơ trong API dữ liệu và thông điệp webhook, cùng feed `GET /api/v1/events`, mang `webUrl`, trang của hồ sơ trên giao diện web; ứng dụng ngoài đưa người duyệt sang đó bằng liên kết này (xem `docs/EXTENSIONS.md`).
  Chế độ `dxos start --core` không có `webUrl`.
- Phiên bản đã lưu vi phạm một luật kiểm được siết thêm thì mô hình vẫn chạy khi bỏ phần vi phạm được an toàn: hiện là `auto_close` gọi hành động cần ghi chú, `auto_close` đó bị bỏ và có cảnh báo, áp dụng tệp đã sửa là xóa cảnh báo.
  Không bỏ được thì mô hình bị loại khỏi hoạt động, yêu cầu dữ liệu của nó trả 409 kèm lý do và số đo `dxos_models_left_out` đếm nó.
  `GET /api/v1/models` ghi `leftOut`, `problems` và `warnings`, bảng điều khiển hiện cả hai trường hợp trên thẻ của mô hình, và tệp mới vi phạm luật vẫn bị từ chối.
- API danh sách, `stats`, `report` và `quality` nhận `q`: mỗi từ phải có, không phân biệt hoa thường và dấu, trong ít nhất một trường chữ, mã hoặc lựa chọn đơn của hồ sơ; điều kiện nằm cùng câu SQL với quyền theo dòng nên không trả hồ sơ ngoài quyền, và truy vấn có `q` bị cắt sau 10 giây.
- Cầu nối MQTT tùy chọn (`deploy/docker-compose.mqtt.yml`, bật bằng `COMPOSE_FILE`): một broker Mosquitto có mật khẩu và một cầu nối nhận bản tin theo chủ đề khai báo rồi tạo hồ sơ qua API dữ liệu chung bằng client máy; bản tin giao hai lần chỉ tạo một hồ sơ, bản tin bị từ chối hoặc sai khuôn được ghi log và bỏ qua, và lõi ngừng thì bản tin được giữ ở broker đến khi xử lý.
  `examples/itot-simulator` có `--transport mqtt`.
- Prometheus tùy chọn (`deploy/docker-compose.prometheus.yml`, bật bằng `COMPOSE_FILE`): đọc số đo `dxos_*` của lõi bằng `METRICS_PASSWORD`, mở ở `127.0.0.1`.
- Người dùng đóng hoặc tải lại trang không còn bị ghi thành lỗi server: luồng SSE của Hộp việc ngắt kết nối thì không có ERROR trong nhật ký và không có bản ghi audit `SERVER_ERROR`.
- `dxos plan` in kế hoạch bằng chữ: mức rủi ro, mỗi thay đổi một dòng, hồ sơ đang xử lý, tác động lên hành động, dòng vi phạm và lệnh `dxos apply --accept` cần dùng; `--json` in JSON đầy đủ như trước.
- `dxos apply` in tên mô hình, phiên bản và từng bước đã chạy bằng chữ, in thông báo máy chủ khi áp dụng lỗi và in phản hồi JSON đầy đủ với `--json`.
- `stats` của thực thể có quy trình trả `timeInStatus`: mỗi trạng thái có số lượt vào, thời gian trung bình và lâu nhất, sắp theo trung bình giảm dần.
  Mỗi lần vào lại tính một lượt, lượt đang mở tính đến `computedAt`, trạng thái cuối không tính; cùng quyền theo dòng, bộ lọc và mức cắt 10 giây như các số khác.
- Tệp mô hình có khóa viết hai lần trong cùng một khối bị `dxos lint`, `dxos plan` và áp dụng từ chối, kèm dòng của lần viết thứ hai; mô hình đã lưu có khóa trùng vẫn chạy và hiện cảnh báo.
- `dxos import <mô hình> <thực thể> <tệp.csv> --client TÊN` tạo mỗi dòng của tệp CSV thành một hồ sơ qua API dữ liệu chung, nên mỗi dòng đi qua quyền, ràng buộc, quy tắc và quy trình của thực thể; dòng bị từ chối được báo kèm số dòng và lý do, gửi lại cùng tệp không tạo trùng trong 24 giờ, và `--dry-run` kiểm tệp mà không tạo gì.
- `dxos av on`, `dxos av off` và các lệnh khác tạo lại backend khởi động lại APISIX sau đó, nên gateway không trả 502 vì giữ địa chỉ của container cũ.
- `dxos uninstall --purge` xóa cả kho sao lưu trong `deploy/backups`; kho ở `BACKUP_DIR` hoặc `BACKUP_REPOSITORY` ngoài thư mục cài được giữ nguyên.
- `dxos connect` cảnh báo khi `.env` của ứng dụng cho tài khoản khác đọc được, như trên ổ Windows gắn vào WSL (`/mnt/c`), nơi `chmod` không có tác dụng.
- `dxos start` nêu khóa `APISIX_HOST_PORT` hoặc `POSTGRES_HOST_PORT` cần đổi khi Docker không mở được cổng.
- Trong WSL, `dxos doctor` và `dxos start` hỏi cả Windows: cổng mà một chương trình ở phía Windows giữ độc quyền bị báo `FAIL` nêu đúng khóa `*_HOST_PORT`, và `dxos start` thoát mã 1 thay vì báo thành công khi Docker vẫn khởi động được container; cổng do chính stack giữ không bị báo.
- `dxos doctor` báo `WARN`, không báo `FAIL`, cho cổng đang dùng khi Docker không trả lời, vì không biết container của stack có giữ cổng đó không.
- Realm `dxos` không bắt buộc `lastName`, nên người dùng có tên một từ không bị hỏi thêm hồ sơ ở lần đăng nhập đầu; realm đã import từ trước chỉnh tay theo `sso/README.md`.

### Giao diện

- Bản build web không còn kèm các dịch vụ ngôn ngữ TypeScript, HTML, CSS và JSON của Monaco mà trình soạn YAML không dùng, nên nhỏ đi hơn một nửa (từ 18 MB còn 8,4 MB).
- Mở một mẫu hoặc một mô hình ở bảng điều khiển khi bản đang soạn có thay đổi chưa áp dụng thì hỏi trước khi thay; chọn Hủy giữ nguyên bản đang soạn.
- Web có test đơn vị bằng Vitest (`npm test` trong `frontend/`), chạy ở workflow `Frontend`.
- Trình dựng mô hình có thêm hai trang cho mỗi thực thể: Giao diện và Mẫu in.
  Giao diện sửa biểu tượng, nhóm và thứ tự trong menu, cột và cách sắp xếp của danh sách, nhóm trường trên form và gợi ý của từng trường.
  Mẫu in sửa tên mẫu, nhãn, tên tệp, tiêu đề, các trạng thái được in và các khối nội dung (tiêu đề, văn bản, bảng trường, dòng ký, đổi được thứ tự).
  Lỗi của Core thuộc `ui` hoặc `documents` hiện ở đúng trang đó, và mỗi trang có hướng dẫn về những gì khối nhận.
  Lỗi của Core về hai khối này hiện bằng tiếng Việt khi giao diện ở tiếng Việt.
- Đổi tên một trường hay một vai trò trong trình dựng mô hình đổi theo mọi chỗ đang dùng tên đó, đúng các chỗ hộp xác nhận khi xóa liệt kê, nên Xem kế hoạch không còn báo tham chiếu tới tên cũ.
  Với trường: `required_when` của trường khác, `require` và `when` của hành động, cột, cách sắp xếp, nhóm trường và gợi ý trong `ui`, và `file`, `title`, `text`, `fields` và `signatures` của mẫu in; với vai trò: `role` của hành động và `escalate.to`.
- Thông báo lỗi của trợ lý nghiệp vụ hiện bằng tiếng Anh khi giao diện ở tiếng Anh.
- Danh sách hồ sơ có ô "Tìm theo chữ" ở đầu bộ lọc; nó thay ô lọc riêng của trường mã, vì mã cũng được tìm.
- Trang Thống kê có thẻ "Thời gian trung bình ở từng trạng thái", đánh dấu trạng thái giữ hồ sơ lâu nhất; bấm một dòng mở danh sách hồ sơ ở trạng thái đó.
- Hộp việc trống có nút tạo hồ sơ cho từng loại hồ sơ người dùng được tạo.
- Duyệt, từ chối, yêu cầu bổ sung, chuyển tiếp, rút lại, nhận việc, giao việc và thao tác hàng loạt gửi kèm phiên bản của hồ sơ và của mô hình mà màn hình đã đọc, nên không ai quyết định trên nội dung đã đổi mà họ chưa thấy.
  Khi hồ sơ đã đổi, màn hình báo "Hồ sơ vừa được thay đổi, hãy xem lại." và đọc lại hồ sơ; khi mô hình đã đổi, màn hình báo hãy tải lại trang.
- Kế hoạch đổi mô hình hiện "Hồ sơ hiện có được cấp mã" bằng tiếng Việt khi thêm một trường kiểu `code`.
- Hủy hộp thoại nhập lý do, của một hồ sơ hay của thao tác hàng loạt, thì ghi chú vừa gõ bị xóa, nên không lọt sang thao tác khác; gửi lỗi thì ghi chú được giữ để gửi lại.
- Thẻ danh sách trên điện thoại hiện số và ngày theo ngôn ngữ đang chọn như trang chi tiết, ví dụ `1.500.000` và `20/11/2026`; trang chi tiết cũng định dạng số theo ngôn ngữ đang chọn.
- Chế độ Điền form của trình soạn mô hình là một trình dựng mô hình: cây cấu trúc của mô hình, trường dữ liệu dạng bảng có ô tìm, ma trận quyền vai trò × thực thể, quy trình chia Tổng quan, Trạng thái, Hành động, Thời hạn và Tự động hóa, và bấm trạng thái hay mũi tên trên sơ đồ thì mở chỗ sửa nó.
- Trình dựng mô hình hỏi lại trước khi xóa trường, vai trò hay thực thể đang được dùng; lỗi Core chặn áp dụng và cảnh báo của form được tách màu, đánh dấu trên cây và liệt kê kèm liên kết tới chỗ sửa; cạnh tên tệp có nhãn khi còn thay đổi chưa áp dụng.
- Ở chế độ form, "Viết được gì trong tệp" nằm dưới khung chính và chỉ nêu phần đang sửa; biểu tượng xóa màu đỏ.
- Nhãn của form theo nghiệp vụ, ở cả tiếng Việt và tiếng Anh: Trường dữ liệu, Vai trò, Quyền truy cập, Mẫu quy trình, Kế thừa quyền từ hồ sơ liên quan, Kết nối gửi sự kiện, Nhóm người dùng (Keycloak).
- Bảng kế hoạch có nhãn tiếng Việt và tiếng Anh cho định dạng mã, mẫu chuỗi, điều kiện bắt buộc nhập, cách hiển thị và tài liệu in, và cho các quy tắc bắt buộc có điều kiện, số phần tử, giá trị nhỏ nhất, giá trị lớn nhất và mẫu chuỗi ở dòng vi phạm.
- Form sửa và form tạo chỉ gửi các trường mô hình khai báo cho thực thể, nên `webUrl` và các khóa khác API thêm vào hồ sơ không còn bị gửi lại và làm lưu hồ sơ bị từ chối.
  Khi máy chủ trả 400 mà không lỗi nào thuộc trường trên form, form hiện nguyên thông báo của máy chủ.
- Lịch sử xử lý của hồ sơ tách đang tải, chưa có hoạt động và tải lỗi kèm nút "Thử lại"; dòng thêm tệp và gỡ tệp hiện tên tệp.

### Tệp mô hình

- Mẫu Một cửa in "Kết quả xử lý hồ sơ" sau khi duyệt, nên cùng một mẫu không gọi hồ sơ Hoãn thi hoặc Phúc khảo là giấy xác nhận.
- Mẫu `onestop`, `support_desk` và `clinic_appointment` khai sẵn nhiệm vụ phân loại.

### Trợ lý nghiệp vụ

- Trợ lý dùng bộ phân loại hồ sơ tiếng Việt do đội tự huấn luyện, chạy trên CPU trong chính dịch vụ, để gợi ý loại hồ sơ, mức ưu tiên hoặc dịch vụ trong các mẫu `onestop`, `support_desk` và `clinic_appointment`, kèm cụm chữ của hồ sơ làm căn cứ; người dùng sửa, hủy hoặc xác nhận, Core kiểm quyền và phiên bản trước khi ghi.
- Hộp việc có nút **Rà loại hồ sơ** để rà tối đa 25 hồ sơ mỗi lượt (`POST /assistant-api/v1/me/reviews`) và mở đề xuất từng hồ sơ được đánh dấu **Cần rà**, kèm độ tự tin của từng gợi ý.
- `ASSISTANT_CLASSIFIERS_DIR` chọn thư mục trọng số khác, và `GET /assistant-api/v1/me` trả thêm `model.classifiers`.
- Mã huấn luyện, dữ liệu, thẻ mô hình và trọng số ở `tools/classifier/`; trọng số theo Apache-2.0, dữ liệu theo CC-BY-4.0 trong phạm vi đội có quyền (câu huấn luyện và tập chỉnh do Claude soạn), câu lạc đề từ MASSIVE (gồm dữ liệu SLURP) được tải lúc huấn luyện.
- Trợ lý chạy cùng stack ở chế độ full (nhóm `app` của `deploy/docker-compose.yml`) và `dxos update` kéo image của nó; chế độ core không có trợ lý.
- `dxos start`, `dxos update` và `reset.sh` khởi động trợ lý sau nền tảng và không chờ nó, nên trợ lý lỗi hay bị dừng chỉ có cảnh báo, Core và ứng dụng vẫn chạy.
- Hai biến tùy chọn của trợ lý nằm ở `deploy/.env`, kiểm tra ở workflow `Assistant`, và `assistant/REMOVAL.md` có danh sách các chỗ cần xóa để gỡ trợ lý.
- Image trợ lý chỉ chứa Node.js và mã của trợ lý, không có npm, corepack và yarn.
- Trợ lý chạy trên network nội bộ riêng, không có đường ra ngoài stack.
- Người dùng hủy liên kết ở trang Trợ lý nghiệp vụ (`DELETE /assistant-api/v1/me/core/link`): refresh token bị thu hồi ở Keycloak, token đã lưu bị xóa và các đề xuất đang chờ bị hủy.
- `docker compose run --rm assistant-init dist/rotate.js /bootstrap` thay master key và mã hóa lại state.
- `docs/AI.md` tổng hợp phần AI: luồng xử lý, dữ liệu và giấy phép, kết quả nghiệm thu và cách đo lại; `docs/API.md` liệt kê các đường dẫn `/assistant-api/v1`.

### Tài liệu

- Trang docs có nút đổi ngôn ngữ và bộ tài liệu tiếng Anh cho tính năng, bắt đầu nhanh, viết tệp mô hình, API, kiến trúc, giám sát, tích hợp, điểm mở rộng, báo cáo, kho tệp, cỡ cấu hình, thuật ngữ và hướng dẫn theo vai.
  Mỗi tài liệu có bản `_EN` trong `docs/en/`, `README_EN.md` trỏ tới chúng, và bước `Docs` của CI đỏ khi một tài liệu đổi ở một thứ tiếng mà thứ tiếng còn lại chưa được xem lại.

### Giấy phép

- `docs/DEPENDENCY_INVENTORY.md` liệt kê từng gói dự án dùng ở bất kỳ bước nào (npm kể cả gói dev, Maven kể cả test và plugin build, GitHub Actions, image, công cụ, phông, model), mỗi gói có phiên bản và giấy phép của đúng phiên bản đó; `.github/scripts/check_license_inventory.py` sinh mục này và `check` báo đỏ ở mỗi pull request khi thiếu gói hoặc có giấy phép ngoài danh sách OSI (`.github/licenses/osi-approved.json`) mà chưa có lý do.
- Mỗi image do dự án phát hành (`backend`, `monitor`, `frontend`, `portal`, `sso`, `assistant`, `clamav`) kèm `LICENSE`, `NOTICE` và văn bản giấy phép của thư viện nó chứa ở `/licenses`; image `backend` có thêm giấy phép của `pgschema` và các mô-đun Go của nó.
- Image `sso` kèm danh sách và văn bản giấy phép của 438 thư viện trong bản Keycloak (`THIRD-PARTY-LICENSES-keycloak.txt`), image `clamav` kèm giấy phép GPL-2.0 của ClamAV và của các phần bên thứ ba dựng sẵn trong nó, và mỗi image kèm `SOURCES.txt` nêu nơi lấy nguồn của gói hệ điều hành và thành phần GPL của image nền; các thư viện đó đều có trong `docs/DEPENDENCY_INVENTORY.md`.
- CI đọc tệp giấy phép trong gói npm và Maven đi vào sản phẩm (`check_license_texts.py`) và báo đỏ khi văn bản hạn chế việc sử dụng hoặc không phải giấy phép mở.
- Quét mã độc chạy bằng image `clamav` của dự án, dựng trên image ClamAV chính thức và bỏ `libclamunrar` (giấy phép UnRAR, không phải OSI); backend từ chối tệp tải lên có chữ ký RAR dù tên tệp đổi đuôi, vì ClamAV không mở được RAR.
- Image `frontend`, `portal` dùng `nginx:1.30-alpine-slim`, image `assistant` và ứng dụng ví dụ `appliance-store` dùng `node:24.16.0-alpine`, ví dụ `order_approval` dùng `python:3.12-alpine`; số gói ngoài OSI trong các image này giảm rõ (xem `docs/IMAGE_PACKAGES.md`).
- `docs/IMAGE_PACKAGES.md` liệt kê gói bên trong các image bên thứ ba mà stack chạy, kèm giấy phép từng gói và cột Ngoài OSI; `check_image_packages.py` kiểm đủ bảng ở mỗi pull request và đọc lại image hằng tuần.
- `LICENSE` và `NOTICE` đi kèm GitHub Release cùng `dxos-install.sh` và `dxos-lint.jar`; SBOM của web và trang docs khai Apache-2.0 cho gói gốc; README của mỗi ví dụ nêu giấy phép; `check_licenses.py` kiểm mọi nơi dự án khai giấy phép (`package.json`, `pom.xml`, `CITATION.cff`, chân trang trang docs) đều là Apache-2.0.
- `dxos-lint.jar` kèm `LICENSE`, `NOTICE` và giấy phép của SnakeYAML ở `META-INF`; `pom.xml` và `package.json` khai Apache-2.0; phông Codicons (CC-BY-4.0) trong bản build web có ghi công ở `third-party-licenses.txt`.
- Mọi câu về giấy phép ở README, NOTICE, `DEPENDENCIES.txt` và trang docs nêu cùng danh sách ngoại lệ ngoài OSI.
- Danh sách ngoại lệ nêu cả dữ liệu đóng trong thư viện PDFBox của image `backend` và lớp nền được phân phối lại của các image phát hành.
- Ghi công MASSIVE và SLURP, nguồn của câu lạc đề khi huấn luyện bộ phân loại.
- `third-party-licenses.txt` của web và trang docs kèm cả tệp thông báo bên thứ ba của thư viện, và văn bản chuẩn của giấy phép cho gói không kèm tệp giấy phép.
- `check_licenses.py` kiểm `DEPENDENCIES.txt` nêu SHA-256 của từng tệp trọng số trong image trợ lý và mã băm khớp tệp thật.
- Thẻ dữ liệu của bộ phân loại nêu rằng điều khoản của Anthropic cấm dùng phần do Claude soạn để huấn luyện chatbot hoặc mô hình sinh văn bản, và bên thứ ba có thể tải dữ liệu công khai về làm vậy.
- Hai video của trang Hình ảnh dùng WebM (VP9) thay cho MP4 (H.264), định dạng có bằng sáng chế.

### Phát hành

- CI đo độ phủ test của backend (JaCoCo, in bảng vào tóm tắt lượt chạy) và của web (Vitest).
- Workflow `Rerun` đọc log của job lỗi tối đa ba lần và chờ một đến hai phút trước khi chạy lại job lỗi vì mạng hoặc hạn mức.
- Image phát hành có nhãn `org.opencontainers.image.licenses=Apache-2.0`.
- Script sao lưu ghim image `restic` theo digest.
- Lệnh `dxos` chia theo nhóm vào `deploy/lib/` (`model.sh`, `client.sh`, `project.sh`, `archive.sh`).
- `demo.sh`, `keycloak-admin-scope.sh` và `assistant-sso.sh` nằm ở `deploy/lib/`, `mqtt.env.example` nằm ở `deploy/mqtt/`; ai chạy tay hoặc chép các tệp này thì dùng đường dẫn mới.
- Các script của `deploy/` đọc `.env` như Compose: bỏ dấu nháy, chú thích sau giá trị và ký tự xuống dòng của Windows.
- `online-check.sh` và `dxos` điền `PUBLIC_HOST`, `APISIX_HOST_PORT` vào `GATEWAY_PUBLIC_URL` và giữ `https` của địa chỉ.
- Nâng cấp ghi biến mới trên dòng riêng khi `.env` không có dòng trống cuối, và chỉ thêm profile `av` khi quét mã độc đang bật.
- `deploy/.env.example` xếp lại theo mục, chú thích ngắn chỉ tới hướng dẫn, phần tinh chỉnh nằm cuối, có thêm biến của MQTT và Prometheus.

## [2.0.2] - 2026-11-19

Sửa và bổ sung sau bản `2.0.1`: cài mới tạo được tài khoản `admin`, Hộp việc đưa hồ sơ mới lên đầu, kế hoạch mở rộng quyền chờ duyệt, điều kiện nối nhiều phép, hướng dẫn bắt đầu nhanh và chữ ký cho bản phát hành.
Nâng cấp từ `2.0.1` giữ nguyên dữ liệu.

### Lõi chạy ngầm

- `dxos start` tạo tài khoản `admin` và in mật khẩu tạm trên bản cài mới, vì tài khoản dịch vụ giữ vai ADMIN không được tính là đã có admin.
- `dxos update` và `install.sh --upgrade` so sánh danh sách file runtime theo thứ tự `C`, nên cập nhật giữ đủ file ở mọi locale của máy.
- `GET /api/v1/inbox` xếp hồ sơ quá hạn trước, rồi hồ sơ thay đổi gần nhất trước, và mỗi mục có thêm `updatedAt`; hồ sơ vừa tạo, nộp lại hoặc mở lại nằm ở đầu Hộp việc.
- Danh sách của thực thể có quy trình mở theo thay đổi gần nhất trước và hiện cột Cập nhật lúc, trừ khi mô hình khai `ui.list`.
- Kế hoạch đổi mô hình xếp việc cấp thêm hoặc mở rộng quyền của một vai ở mức `MIGRATION` kèm câu hỏi, nên `dxos apply` đòi `--accept MIGRATION` và `dxos gitops` ở chế độ `auto` để nó chờ duyệt.
- Điều kiện `when` của hành động và `required_when` của trường ghép được nhiều phép so sánh bằng `and`, `or`, `not` và ngoặc; điều kiện một phép viết như cũ.
- Tệp của bản phát hành và image `dxos-*` được ký bằng Sigstore khi phát hành, kiểm bằng `gh attestation verify` (xem `docs/OPERATIONS.md`).
- Chuỗi hash của lịch sử giữ cách xác minh phiên bản 1 cho dữ liệu đã phát hành; sự kiện mới dùng phiên bản 2 và không đưa tên, ghi chú hoặc chi tiết tự do vào chuỗi.

### Giao diện

- Nút Xuất CSV chờ rồi hỏi lại khi cổng API từ chối vì hết hạn mức (429), thay vì dừng hoặc bỏ tên người, và báo khi có tên người không tra được nên được ghi bằng mã.

### Ứng dụng ngoài

- `dxos client add` và `dxos client rotate` nhận `--env <TIỀN_TỐ>` và chỉ in hai dòng `<TIỀN_TỐ>_CLIENT_ID` và `<TIỀN_TỐ>_CLIENT_SECRET`, nối thẳng vào tệp `.env` của ứng dụng được.
- `dxos client test <tên>` đăng nhập bằng client đó, gọi API của mô hình của nó và nêu bước nào hỏng; mã bí mật lấy từ tệp, biến môi trường hoặc hỏi lúc chạy, không nằm trên dòng lệnh.
- `dxos start` in bước tiếp theo và liên kết tới hướng dẫn bắt đầu nhanh.
- `docs/QUICKSTART.md` đi từ máy sạch đến một quy trình chạy được, có đường không cần code và đường có code; `examples/order_approval` là ví dụ chạy được của đường có code.

### Phát hành

- Workflow `Release Images` và `Release Package` đặt quyền ghi ở job cần ghi, còn cấp workflow chỉ đọc.
- CI tự chạy lại khi một job lỗi vì mạng hoặc hạn mức của dịch vụ tải về (Maven Central, GitHub API): bước dựng image chạy lại trong job, workflow `Rerun` chạy lại job lỗi, và kiểm giấy phép của phiên bản giữ câu trả lời của GitHub trong cache.
- `backend/Dockerfile` tải Maven một lần cho cả hai image và thử `repo1.maven.org` khi host mặc định từ chối.
- Workflow `Platform` dựng năm image một lần và giữ trong cache theo hash của mã nguồn, các job kiểm đầu-cuối nạp image từ đó thay vì tự dựng; thời gian chờ giữa các lần chạy lại có thêm phần ngẫu nhiên.

## [2.0.1] - 2026-11-17

Bổ sung và sửa sau bản `2.0.0`, nâng cấp từ `2.0.0` giữ nguyên dữ liệu, migration mới tự chạy khi backend khởi động.

### Giấy phép

- `DEPENDENCIES.txt` khai thêm công cụ cần có trên máy chạy (Docker Engine, Docker Compose v2, curl, jq, Git, OpenSSH, Python) và draw.io, kèm trang chủ và mã nguồn của các thành phần ngoài SBOM.
- Mã, tài liệu, ảnh chụp màn hình, video và sơ đồ cùng theo Apache-2.0; `CODE_OF_CONDUCT.md` viết bằng lời của dự án vì Contributor Covenant theo CC BY 4.0, giấy phép không thuộc danh sách OSI; `check_licenses.py` chặn giấy phép ngoài danh sách OSI trong `REUSE.toml`.
- Mọi tệp mã và cấu hình (CSS, HTML, `Dockerfile`, `pom.xml`, `nginx.conf`, `.env.example`, `.gitleaks.toml`) có dòng `SPDX-License-Identifier`; `REUSE.toml` và `LICENSES/` khai giấy phép và bản quyền cho tệp không chèn được chú thích, và job `Check licenses` chạy `reuse lint`.
- Mã Java của backend định dạng bằng google-java-format (Apache-2.0) qua Spotless, chạy `./mvnw spotless:apply`; mã của kho theo Apache-2.0.
- `check_upstream_licenses.py` đọc giấy phép của dự án gốc ở đúng phiên bản đang dùng của từng image và bản tải về (tag của image, hoặc `ARG` của Dockerfile), và làm job đỏ khi giấy phép khác bản đã khai, ngoài danh sách OSI, không xác định được hoặc không đọc được; mục không đọc được theo cách đó khai `refs`, `text` hoặc `unverified` trong `component-catalog.json`.
- `check_licenses.py sbom <tệp>` kiểm giấy phép của SBOM sinh lại từ pull request ở job SBOM của Compliance và của Dependencies, nên bản mới của một thư viện được kiểm trước khi `sbom/` được sinh lại; `python3 -m unittest discover -s .github/scripts/tests` chạy các ca kiểm của hai script.

### Lõi chạy ngầm

- SpotBugs với find-sec-bugs chạy ở bước `verify` của backend và làm hỏng build khi có phát hiện mà `backend/spotbugs-exclude.xml` chưa giải thích; workflow `Backend` in số phát hiện của từng module.
- Số đo vận hành theo định dạng Prometheus ở `GET /actuator/prometheus` của dịch vụ lõi: hồ sơ theo trạng thái và quá hạn của từng thực thể có quy trình, tuổi và số sự kiện chưa chuyển trong hàng đợi, số lần áp dụng mô hình thành công hoặc thất bại.
  Endpoint chỉ đọc được trong mạng Docker, đòi mật khẩu `METRICS_PASSWORD` (người dùng `metrics`), và nhãn chỉ gồm tên mô hình, thực thể, trạng thái và kết quả nên số chuỗi không tăng theo dữ liệu.
  Cách đọc, cấu hình scrape, truy vấn Grafana và quy tắc cảnh báo ở `docs/MONITORING.md`.
- `dxos lint <tệp>...` kiểm tệp mô hình bằng bộ đọc của backend mà không cần hệ thống đang chạy, in `tệp:dòng:cột: nội dung` và thoát 0, 1 hoặc 2. Nó chạy `dxos-lint.jar` trong image backend, hoặc trên Java 21 qua `DXOS_LINT_JAR`; Release kèm `dxos-lint.jar`.
- `dxos conformance <mô hình>` chạy các kiểm rào chắn của lõi trên hệ thống đang chạy và từ chối stack có `PUBLIC_HOST` khác `localhost` khi thiếu `--allow-test-users`.
- `examples/model-repo` có workflow `model-lint.yml` kiểm tệp mô hình trên runner của GitHub bằng `dxos-lint.jar`.
- Quét mã độc tệp tải lên bật sẵn trong `.env` sinh từ `.env.example` (`av` trong `COMPOSE_PROFILES`, `STORAGE_SCAN_HOST=clamav`); `dxos av off` tắt và `dxos doctor` báo `WARN` khi tắt.
  `install.sh --upgrade` giữ quét tắt ở bản chưa từng bật.
- Nhóm chế độ lõi của job `API end-to-end` chạy với ClamAV: `check_demo.py` kiểm tệp sạch tải lên và tải về, tệp EICAR bị từ chối 422 và không lưu, tệp bị từ chối 503 khi ClamAV dừng, rồi tải lại được khi ClamAV chạy lại.
  `DXOS_REQUIRE_SCAN=1` làm script hỏng khi stack không quét.
- `dxos start --core` chỉ chạy Tầng 1 (cổng vào, Keycloak, dịch vụ lõi, PostgreSQL, kho tệp); `dxos start --full` chạy đủ, và các lệnh `stop`, `status`, `update`, `reconcile` giữ chế độ đã lưu ở `DXOS_MODE`.
- Dịch vụ lõi không kèm Swagger UI; đặc tả OpenAPI ở `/v3/api-docs` và `/api/v1/meta/models/{model}/openapi`.
- Keycloak Admin Console mặc định không mở ra gateway; đặt `KEYCLOAK_ADMIN_CONSOLE=true` trong `deploy/.env` để mở.
- Job `Gateway surface` của workflow `Platform` kiểm bằng `e2e/api/check_surface.py` rằng cả hai chế độ không trả Swagger UI hay Admin Console, và nhóm kiểm API chạy thêm trên chế độ lõi.
- Portal bỏ thẻ Keycloak Admin và Swagger, thêm thẻ Bảng điều khiển.
- `dxos gitops` kéo hạ tầng và tệp mô hình từ git.
  Nguồn hạ tầng so `deploy/`, cấu hình cổng vào và tag image của bản cài với một kho DX-OS, rồi nâng cấp bằng luồng của `dxos update`; `auto` cho hạ tầng chỉ nhận commit có chữ ký hợp lệ.
  Nguồn mô hình so từng tệp với mô hình đang chạy.
  Cả hai báo lệch, chờ `dxos gitops approve` hoặc tự áp dụng; `dxos gitops install` chạy mỗi 5 phút bằng systemd user timer và `dxos doctor` kiểm các biến `GITOPS_*`.
- `dxos plan --check` thoát với mã 0 khi mô hình đang chạy giống tệp, 2 khi kế hoạch có thay đổi và 1 khi bị từ chối.
- `examples/model-repo` là kho tệp mô hình mẫu, kèm workflow dán kế hoạch vào pull request.
- Kế hoạch (`POST /api/v1/models/plan`, `dxos plan`) của một mô hình chưa chạy không để lại schema `m_<mô hình>` trong PostgreSQL; schema chỉ có khi áp dụng.
- `e2e/api/load_test.py` đo thông lượng, p50, p95, p99 và lỗi của API chung ở nhiều mức người dùng đồng thời, và đo đăng nhập riêng; `e2e/api/load_override.yml` ghim mọi dịch vụ vào N nhân và đặt giới hạn bộ nhớ để một máy đóng vai máy nhỏ hơn.
  Kết quả theo số nhân và cấu hình nhỏ nhất đạt ngưỡng nằm ở `docs/SIZING.md`.
- Flowable dùng id UUID sinh trong bộ nhớ, nên lấy id không cần thêm kết nối cơ sở dữ liệu và backend không còn treo khi có từ 50 người dùng đồng thời.
- Hành động của quy trình có thêm khóa `check: <tên đích>`: dịch vụ riêng được hỏi trước khi trạng thái đổi và có thể từ chối (403, `CHECK_DENIED`).
  Đích có `on_error` (`deny` mặc định hoặc `allow`) cho lúc dịch vụ không trả lời (503, `CHECK_UNAVAILABLE`, hồ sơ giữ nguyên) và `bypass` cho vận hành.
  Lịch sử ghi `check_denied`, `check_unavailable`, `check_skipped`.
- Image phát hành lên GHCR kèm SBOM (SPDX) và thông tin dựng (SLSA); mỗi tag là một chỉ mục gồm image và manifest attestation, đọc theo digest bằng `docker buildx imagetools inspect` (cách kiểm ở `docs/OPERATIONS.md`).

### Ứng dụng ngoài

- Route riêng của bản cài nằm trong `apisix/local.yaml`, được kiểm trước khi ghép với cấu hình lõi và giữ nguyên qua cập nhật.
- Ứng dụng ngoài đổi sang vai khác của cùng mô hình bằng `dxos client role`, nút Đổi vai ở tab Ứng dụng ngoài hoặc `PUT /api/v1/clients/{name}`, giữ nguyên tên và mã bí mật; token đã cấp giữ vai cũ đến khi hết hạn.
- `dxos client browser add` đăng ký public OIDC client dùng Authorization Code với PKCE S256 cho giao diện ở tên miền khác, đồng thời thêm origin chính xác vào allowlist CORS; backend và `dxos doctor` từ chối wildcard, HTTP ngoài loopback, path hoặc URI không hợp lệ.
- `CORS_ALLOWED_ORIGINS` mặc định chỉ nhận `http://localhost:5173` và `http://127.0.0.1:5173`; giao diện thử chạy ở cổng khác trên máy phát triển phải thêm origin của nó vào biến này.

### Tệp mô hình

- Kế hoạch của một lần đổi `access` ghi mỗi vai đổi mức thành một dòng `vai: cũ → mới`, phân loại là cấp thêm, thu hồi, mở rộng, thu hẹp hoặc đổi ở API kế hoạch, `dxos plan` và tab Kế hoạch; mức rủi ro vẫn là `SAFE`.
- Khóa `extends: <mẫu>` cho một tệp bắt đầu từ mẫu của thư viện và chỉ ghi phần khác: lõi ghép lúc xem kế hoạch và áp dụng, lưu tệp đã ghép kèm tên và hash của mẫu; `POST /api/v1/models/merge` và `dxos model merge` in tệp đầy đủ, còn `dxos lint` kiểm phần của tệp ngắn và để `dxos plan` kiểm phần ghép.
- Kiểu trường `code` sinh mã hồ sơ đọc được theo khuôn `format`, ví dụ `HS-{year}-{seq:5}`: chữ cố định, năm tạo và số thứ tự có độ dài cố định, đếm riêng theo mô hình, thực thể và trường, và đếm lại mỗi năm khi khuôn có `{year}`.
  Mã gán một lần lúc tạo hồ sơ, không ghi hay sửa được, tra bằng `filter.<trường>`; thêm trường vào thực thể đã có hồ sơ là thay đổi `MIGRATION` và điền mã cho hồ sơ cũ.
- Thực thể khai báo mẫu in bằng khóa `documents`: tiêu đề, đoạn văn, bảng trường và khối chữ ký với chỗ trống `{{trường}}`, kèm tên tệp và trạng thái cho in.
  `GET /api/v1/data/{model}/{entity}/{id}/documents` liệt kê mẫu và `.../documents/{tên}` trả PDF tiếng Việt cho người đọc được hồ sơ; mỗi lần in vào `audit_log`, và màn hình hồ sơ có nút In.
- Format hiện hành là `1`; lõi tự nâng format `0` trong bộ nhớ, API `/models/upgrade` và `dxos model upgrade` cho xem diff trước khi tùy chọn ghi nguyên tử, còn format tương lai hoặc thiếu bước migration bị từ chối.
- Lần áp dụng đầu của tệp đã nâng format tạo thêm một phiên bản không đổi bảng hay quyền nào, và `dxos plan --check` trả 2 cho đến lúc đó.
- Mẫu trống và đặc tả cho trình soạn YAML của bảng điều khiển (`model-v1.schema.json`) dùng format `1`; tệp format `0` dán vào vẫn lập được kế hoạch, chỉ bị trình soạn gạch chân dòng `format`.
- Thêm mẫu đặt lịch khám và phiếu đổi trả hàng trong thư viện mẫu của bảng điều khiển.
- Trường nhiều lựa chọn nhận `default` là một danh sách các lựa chọn.
- `escalate` trong quy trình khai các mức leo thang khi hồ sơ quá hạn, mỗi mức có thời gian sau hạn, vai nhận và số lần nhắc lại; mỗi thông báo là một dòng lịch sử `escalated` gửi qua webhook của mô hình, không đổi trạng thái hồ sơ, và sau lúc dịch vụ tắt chỉ gửi mức mới nhất đã đến hạn.
- Trường `date` làm nguồn của điều kiện `when` và `required_when`, so sánh bằng `==`, `!=`, `<`, `<=`, `>` và `>=`.
- `calendars` khai các lịch làm việc (ngày làm, khoảng giờ, ngày nghỉ) và `calendar` trong quy trình đếm `deadline` theo lịch đó: `m` và `h` chỉ đếm qua giờ làm, `d` là ngày làm, hồ sơ vào ngoài giờ tính từ lần mở cửa kế tiếp; không khai `calendar` thì hạn đếm liên tục như trước.
  Đổi lịch là thay đổi `SAFE` (`CHANGE_CALENDAR`) và bị từ chối khi quy trình còn hồ sơ mở, như đổi `deadline`; kế hoạch, bảng điều khiển (ô chọn lịch ở form quy trình, nhãn tiếng Việt và tiếng Anh) và trình soạn YAML đều hiểu khóa mới.

### Dữ liệu

- `GET /api/v1/data/{model}/{entity}/quality` đo chất lượng các dòng người gọi được xem (ADMIN đo mọi dòng của thực thể và chỉ nhận số đếm): độ điền của từng trường, số bản ghi thiếu trường bắt buộc có điều kiện, số giá trị vi phạm lựa chọn, `min`, `max` hay `pattern`, và độ mới theo `staleDays`; mỗi thực thể trong tab Danh mục dữ liệu có mục Chất lượng dữ liệu kèm thời điểm đo và số bản ghi được xét, và ô chọn số ngày cho độ mới.
- `GET /api/v1/models/{model}/data-lineage` nêu cho từng trường của mô hình đang chạy nơi giá trị đi vào, các quy tắc đọc nó và nơi nó đi ra (ADMIN); tab Danh mục dữ liệu hiện phả hệ này ở mục Nguồn gốc của từng trường.
- `GET /api/v1/data/{model}/{entity}/report` nhóm các dòng người gọi được xem theo một trường lựa chọn, đơn vị, đúng/sai, trạng thái hoặc tháng của một ngày và tính đếm, tổng, trung bình, nhỏ nhất, lớn nhất trên trường số, với cùng bộ lọc và quyền theo dòng như `stats`; trường hoặc phép tính mô hình không cho phép là 400 và số nhóm bị giới hạn.
  Trang Thống kê có mục Báo cáo theo trường.

### Giao diện

- Lịch của thực thể đặt chỗ tải đủ các lượt của khoảng đang xem từng trang 200 lượt (tối đa 5000) thay vì chỉ trang đầu, và báo số lượt đang hiện trên tổng số khi khoảng vượt mức đó.
- Ô chọn bản ghi tham chiếu tìm theo trường tên của thực thể được chọn (`filter.<trường>.like`), nên chọn được bản ghi ngoài 25 mục tải sẵn; không có kết quả khớp thì ô nói rõ.
- `npm run lint` trong `frontend/` phân tích tĩnh mã web bằng Biome (cấu hình ở `frontend/biome.json`) và chạy ở workflow `Frontend`; phát hiện nghiêm trọng làm job đỏ, cảnh báo về phụ thuộc của hook và khóa theo chỉ số mảng chỉ hiện trong kết quả.
- Lưu biểu mẫu bỏ trường tệp khỏi dữ liệu tạo/sửa hồ sơ, giữ tệp đính kèm hiện có khi sửa thông tin khác.
- Trình sửa mô hình chọn `default` của trường nhiều lựa chọn từ danh sách `options`, và trình soạn YAML không còn cảnh báo khi `default` là danh sách.
- Các mức leo thang hiện ở ghi chú dưới sơ đồ quy trình, ở dòng lịch sử của hồ sơ kèm vai được báo và lần nhắc, và ở kế hoạch khi tệp đổi các mức này; trình soạn YAML gợi ý các khóa `escalate`, `after`, `to` và `repeat`.
- Ở màn hình điện thoại, hộp việc và danh sách hồ sơ hiện mỗi hồ sơ là một thẻ, và thanh đầu giữ chỗ cho tên trang; bài `e2e/tests/phone.spec.ts` kiểm bảng điều khiển và hộp việc không rộng hơn màn hình 390 px.
- Trường `code` không có ô nhập ở biểu mẫu; trang hồ sơ nêu mã trên đầu kèm nút sao chép, danh sách có cột mã đầu tiên và ô tìm theo một phần của mã.
- Ở màn hình lịch, ô lượt đặt và các nút chuyển chế độ xem bo góc vừa phải thay vì thành hình quả trứng.
- Bộ lọc dạng khoảng ngày (`từ`, `đến`) và tìm theo một phần của mã gửi đúng `filter.<trường>.<phép>` tới API.

### Tài liệu

- Đối chiếu toàn bộ giáo trình DX-OS với thuật ngữ, kiến trúc và hợp đồng hiện tại của lõi, gồm phân tích riêng DX-Ticket và các khoảng trống đã có issue theo dõi.
- `CONTRIBUTING.md` ghi rõ tính năng mới đi kèm kiểm tự động (test backend hoặc mục kiểm trong `e2e/api/check_*.py`) và issue, pull request viết được bằng tiếng Việt hoặc tiếng Anh; README có huy hiệu OpenSSF Best Practices mức passing.
- `.github/CODEOWNERS` khai ba thành viên là người sở hữu của mọi đường dẫn, ruleset của `main` đòi một người trong số đó duyệt, và workflow `Scorecard` chạy OpenSSF Scorecard mỗi tuần và khi đẩy lên `main`, đưa kết quả vào tab Security mà không công bố ra ngoài.
- `docs/INTEGRATIONS.md` ghi cấu hình và kết quả kiểm webhook `chat` với Mattermost Team Edition 11.7.15: thông báo, hiển thị tiếng Việt, gửi lại khi lỗi và khả năng trùng tin.
- Bài so sánh luồng ticket cơ bản ở `examples/effort-benchmark/`: mã API/xử lý của Lab với khai báo Core, cách đếm tái lập và kết quả kiểm API/UI.
- `docs/TARGETS.md` ghi cách đo và kết quả của các chỉ số mục tiêu: mức 1, 2 và 3 của một hệ thống, quy tắc đếm mã tự viết (`tools/count_own_code.py`), thời gian dựng và đổi, bài thử có hướng dẫn kèm một bản mô phỏng người mới, và chi phí hạ tầng của cấu hình tham chiếu.
- Ba trang hướng dẫn sử dụng theo vai ở trang docs: người nộp hồ sơ, người xử lý hồ sơ và người triển khai.
- Trang docs có tài liệu sản phẩm: viết tệp mô hình, API, cài đặt và vận hành, giám sát, tích hợp, báo cáo, điểm mở rộng, kiến trúc (kèm sơ đồ), tương thích giữa các bản và kịch bản trình diễn; chúng được chép từ `docs/` và `deploy/` mỗi lần dựng trang, nên mỗi tài liệu chỉ có một nơi để sửa, và workflow Docs chạy lại khi các tệp đó đổi.
- Ảnh màn hình và hai video ngắn của sản phẩm (từ yêu cầu đến hồ sơ được duyệt và in; đổi mô hình và áp dụng): mục Hình ảnh trong `README.md` và `README_EN.md`, và trang Hình ảnh và video ở trang docs với đủ bộ ảnh tiếng Việt và tiếng Anh, giao diện điện thoại và giao diện tối.
- `ROADMAP.md` nêu hướng phát triển theo nhóm, và `docs/COMPATIBILITY.md` nêu cách giữ tương thích giữa các bản cho API, tệp mô hình, webhook và cơ sở dữ liệu, kèm cách báo trước khi bỏ một phần.
- `README.md` và `README_EN.md` có mục đối chiếu với đề thi theo bốn không gian H, P, D, I, cột Tầng trong bảng cấu trúc repository và đoạn nói DX-OS khác Supabase, Strapi, Directus ở chỗ nào.
- `website/docs/dependencies.md` ghi giấy phép của Supabase, Directus và Strapi và lý do không dùng làm nền.
- Hướng dẫn kết nối công cụ báo cáo bằng `report_ro` ở `docs/REPORTING.md`: giữ PostgreSQL trong mạng riêng, kết nối Apache Superset, xoay mật khẩu và truy vấn dữ liệu xuyên hai mô hình.
- Mục Dữ liệu cá nhân ra nước ngoài ở `docs/OPERATIONS.md` nêu khi nào cấu hình làm phát sinh nghĩa vụ đánh giá tác động theo Luật 91/2025/QH15 và Nghị định 356/2025/NĐ-CP, đối chiếu với bản đăng trên Công báo.
- Hướng dẫn phát triển dịch vụ, bên nhận webhook, giao diện và trang mở rộng ở `docs/EXTENSIONS.md`: quyền, gateway, chạy local, kiểm thử, đóng gói, nâng cấp và ranh giới hỗ trợ hiện tại.
- Windows 10/11 cài và chạy DX-OS qua WSL2 và Docker Desktop: bảng Yêu cầu hệ thống ở `README.md` và `README_EN.md` ghi đường này, và `docs/OPERATIONS.md` có mục Windows (WSL2).
- Hướng dẫn tích hợp REST cho ứng dụng ngoài ở `docs/EXTENSIONS.md`: bảng giá trị lấy ở đâu, ví dụ PowerShell cho bước lấy token, đọc OpenAPI và gọi dữ liệu, và bảng xử lý `401`, `403`, `409`, `429`, `503` và timeout.
- Điều kiện tải chữ ký virus của ClamAV và hạn hỗ trợ của image đang ghim ở `DEPENDENCIES.txt` và `docs/OPERATIONS.md`.

## [2.0.0] - 2026-11-11

Lõi dynamic thay cho hai ứng dụng nghiệp vụ viết tay của bản `1.1.1`.
Không có đường nâng cấp dữ liệu từ `1.1.x`; bản cũ nằm ở tag `v1.1.1`.

### Lõi và tệp mô hình

- Một tệp mô hình khai báo thực thể, trường, vai, quyền, đơn vị và quy trình; `dx-model` đọc và kiểm tra, báo lỗi theo dòng và cột.
- API chung `/api/v1/data/{model}/{entity}` với lọc, sắp xếp, phân trang, quy tắc bắt buộc, duy nhất và lựa chọn; metadata ở `/api/v1/meta/models`.
- Sửa hồ sơ nhận `version`: hồ sơ đã đổi thì trả 409 `ERR_CONCURRENT_MODIFICATION` và không ghi đè.
- Lỗi 403 `ERR_ACTION_NOT_ALLOWED` và 409 `ERR_INVALID_STATE` có `data.reason`, mã ổn định cho client; giao diện dịch lỗi theo mã này.
- Hành động của người xử lý nhận điều kiện `when`, một phép so sánh một trường với một giá trị như `amount > 5000000`; hồ sơ chưa đạt thì trả 409 `ERR_INVALID_STATE` với `data.reason` là `CONDITION_NOT_MET`, giá trị trống không đạt, nên một trạng thái rẽ nhánh theo ngưỡng được bằng hai hành động `when` loại trừ nhau; nút của hành động mờ trên giao diện và sơ đồ quy trình ghi điều kiện trên cạnh.
- Thống kê `GET /api/v1/data/{model}/{entity}/stats` cho thực thể có quy trình: tổng số, theo trạng thái, quá hạn, theo đơn vị, thời gian xử lý trung bình và tuổi hồ sơ đang mở, cùng bộ lọc và quyền như danh sách.
- Thực thể khai hạn xử lý có thêm `closedOnTime` và `closedLate` trong thống kê, đếm từ các dòng lịch sử `overdue`; trang thống kê hiện tỷ lệ hồ sơ đã đóng đúng hạn.
- Dòng `overdue` được ghi khi hồ sơ rời một hạn đã quá.
- Tên hành động của quy trình không được trùng tên một dòng lịch sử của hệ thống như `created`, `overdue` hay `due_soon`; tệp đặt tên đó bị từ chối ở bước kiểm.
- Dòng lịch sử `updated` ghi giá trị cũ và mới của từng trường đã đổi.
- Tám mẫu mô hình ở `backend/dx-engine/src/main/resources/templates/`: một cửa sinh viên, hỗ trợ kỹ thuật, sự cố thiết bị, đặt phòng, cấp quyền, mượn thiết bị, ghi chú, sổ tài sản.
- Vai `report_ro` chỉ đọc cho công cụ báo cáo của người vận hành.
- Kiểu trường `boolean` và `date`, trường `choice` hoặc `unit` có `multiple: true` để chọn nhiều giá trị (lưu thành mảng, lọc bằng `contains`).
- Trường có `min` và `max` (số hoặc ngày), `pattern` (khớp cả chuỗi) và `required_when`, một phép so sánh trường khác như `kind == Hoãn thi`; API kiểm các quy tắc này và cơ sở dữ liệu giữ `min`, `max`, `pattern` bằng ràng buộc `CHECK`.
- Thực thể có khối `ui:` chọn biểu tượng, nhóm và thứ tự menu, cột và sắp xếp mặc định của danh sách, nhóm trường của biểu mẫu và lời gợi ý; tệp cũ không cần sửa.
- Mẫu `asset_register` (sổ tài sản) dùng đủ các kiểu và khối `ui:` mới.

### Áp dụng và đổi mô hình

- Áp dụng vào hệ thống rỗng dựng schema `m_<mô hình>` (pgschema), bảng, ràng buộc, vai và nhóm Keycloak, phiên bản và lịch sử từng bước; áp dụng lại cùng tệp thì không làm gì, bảng hoặc Keycloak lệch thì kế hoạch ghi `repair` và sửa phần lệch.
- Đổi mô hình khi đã có dữ liệu: xem trước theo ba mức rủi ro, đổi tên bằng `renamed_from`, `default` cho trường bắt buộc mới, báo dòng vi phạm, xác nhận riêng khi mất dữ liệu, kế hoạch hết hiệu lực khi phiên bản đã đổi, quay về phiên bản trước.
- Mô hình bị giữ trong lúc áp dụng; áp dụng dừng giữa chừng thì tiếp tục (`resume`) hoặc hủy bỏ (`abandon`), kể cả sau khi backend khởi động lại.
- Mỗi mô hình có một lần áp dụng tại một thời điểm, các mô hình khác nhau áp dụng song song; yêu cầu dữ liệu, hành động quy trình và thao tác tệp giữ khóa đọc nên không hồ sơ nào lọt giữa kiểm và đổi bảng.
- Chốt chặn: không đổi hạn, quyền tự quyết, hành động hoàn tất, đặt chỗ hay trạng thái và hành động của quy trình (kể cả điều kiện `when`) khi còn hồ sơ đang xử lý; không xóa thực thể còn hồ sơ đang chạy quy trình; vai `ADMIN` của nền tảng không khai báo được.
- Trạng thái còn hồ sơ nằm ở đó không bỏ được, và trạng thái cuối còn hồ sơ đã đóng không đổi thành trạng thái thường; kế hoạch báo số dòng vi phạm.
- Đổi nhãn, vai của hành động, trường bắt buộc, các trạng thái rút lại hay danh sách vai xử lý có hiệu lực ngay với hồ sơ đang mở.
- Khai báo lại một vai còn người giữ thì kế hoạch lên mức `MIGRATION` và báo số người có lại quyền.
- Tệp mô hình lúc khởi động: `dxos start <tệp> [<tệp>...]` đưa một hay nhiều tệp vào, backend áp dụng lần lượt từng tệp nếu là tệp mới và có kế hoạch an toàn; tệp lỗi không chặn tệp sau, và mỗi tệp có một dòng kết quả.
- `dxos plan` và `dxos apply [--accept MỨC]` đổi mô hình từ dòng lệnh, đăng nhập bằng client `dxos-cli`.
- Siết `min`, `max`, `pattern`, bớt lựa chọn hoặc thêm `required_when` khi còn dòng vi phạm thì kế hoạch bị từ chối kèm số dòng; nới giới hạn hoặc đổi `ui:` áp dụng ngay, và đổi `ui:` không bị chặn khi còn hồ sơ mở.
- Đổi trường giữa một giá trị và nhiều giá trị bị từ chối; đổi tên trường kéo theo đổi tên các ràng buộc `CHECK` của nó.
- `GET /api/v1/meta/models/{model}/openapi` trả tài liệu OpenAPI của một mô hình đang chạy, sinh từ mô hình nên đổi theo mỗi lần áp dụng và quay về.

### Quyền và định danh

- Quyền theo vai và theo dòng (`all`, `read`, `own`, `unit`, `assigned`); thực thể con đi theo chuỗi `owner_via` nhiều cấp, chuỗi quay vòng bị từ chối.
- Đơn vị khai trong mô hình và đồng bộ thành nhóm Keycloak.
- Mỗi mô hình có một client `dxos-m-<mô hình>` chứa vai của nó, nên hai mô hình dùng cùng tên vai không vào được dữ liệu của nhau.
- Tài khoản dịch vụ `dxos-backend-admin` có quyền `manage-clients`, `view-clients`, `query-clients` và scope `kc-admin-api`, vì Admin API của Keycloak 26.8 chỉ nhận token có audience của nó.
  Realm đã import từ trước chạy `deploy/keycloak-admin-scope.sh` (`update.sh` gọi nó) và cấp các quyền client ở Keycloak Admin Console.
- Trường kiểu `user` giữ id tài khoản Keycloak: backend từ chối id không có thật khi tạo hồ sơ hoặc khi giá trị đổi, giao diện cho chọn người theo tên qua `GET /api/v1/people` và hiện tên ở danh sách, trang chi tiết và lịch sử.
- Tab Người dùng và API `/api/v1/users` (ADMIN): tìm kiếm, vai theo từng ứng dụng, gán và gỡ vai và đơn vị, tạo người dùng với mật khẩu tạm, khóa và mở, đặt lại mật khẩu.
- Thay đổi tài khoản và việc áp dụng, quay về, tiếp tục, hủy bỏ mô hình ghi `audit_log` (`USER_*`, `MODEL_*`); `GET /api/v1/audit-logs` lọc theo đối tượng.
- Keycloak từ chối tài khoản dịch vụ thì API trả 502 `ERR_ACCOUNT_SERVICE_DENIED`, tách khỏi `ERR_ACCOUNT_SERVICE_UNAVAILABLE` khi Keycloak không trả lời.
- Ứng dụng ngoài: `GET`, `POST /api/v1/clients`, `POST /api/v1/clients/{name}/secret` và `DELETE /api/v1/clients/{name}` (ADMIN), cùng `dxos client add|list|rotate|remove` và tab Ứng dụng ngoài ở bảng điều khiển; mỗi ứng dụng là một client `dxos-app-{tên}` giữ đúng một vai của một mô hình, mã bí mật chỉ hiện một lần và không vào log hay sự kiện.

### Quy trình và hồ sơ

- Ba họ mẫu trên Flowable nhúng, cùng giao dịch với việc ghi hồ sơ: `approval`, `work_item` và `reservation`; trạng thái chỉ đổi qua quy trình.
- Khối `process:` dùng `family`, `handler`, `states`, `actions`, `initial`, `allow_self_decision`, `deadline`, `auto_close` và `after`; khối `booking:` khai báo tài nguyên, khung giờ và sức chứa.
- Quy tắc chung của mọi quy trình: từ chối và trả lại cần lý do, người nộp sửa rồi nộp lại hoặc rút lại, người tạo không tự quyết định, hồ sơ đã giao thì chỉ người được giao xử lý.
- Hồ sơ lưu người quyết định và thời điểm quyết định.
- Giao việc, hộp việc `/api/v1/inbox` có phân trang, và dòng lịch sử của từng bản ghi ghi trong cùng giao dịch; người nhận phải nằm trong danh sách người xử lý, đọc hết các trang của Keycloak nên không giới hạn số người, và ô Giao cho tìm theo tên.
- Hạn xử lý theo bản ghi: hồ sơ quá hạn lên đầu hộp việc và có dòng quá hạn; hồ sơ có hạn dài hơn `DXOS_DUE_SOON_BEFORE` nhận thêm dòng `due_soon`.
- Hành động hoàn tất `add_to_group` và `remove_from_group` chạy qua outbox và được thử lại; trường trống thì bỏ qua và ghi dòng `completion_skipped`.
- Đặt chỗ so sức chứa với số lượt chạy cùng lúc ở mọi thời điểm của khung giờ, có khóa dòng tài nguyên.
- `auto_close` tùy chọn: hồ sơ chờ người nộp quá thời gian đó thì hệ thống làm thay họ một hành động và ghi dòng `auto_closed`; họ `work_item` viết `auto_close: 7d`, quy trình khác viết `auto_close: {after: 7d, action: <hành động>}`.
- Quy trình tự định nghĩa: `states` và `actions` thêm, ghi đè hoặc bỏ (`null`) từng phần của khung, hoặc khai báo toàn bộ khi không có `family`; `initial` chọn trạng thái đầu, `withdraw` là hành động dành riêng của người nộp.
- `handler` nhận một vai hoặc danh sách vai; mỗi hành động có thể giới hạn cho vai riêng bằng `role`, và `require` bắt buộc trường có giá trị trước khi hành động được thực hiện.
- Parser kiểm cả quy trình: hành động trỏ tới trạng thái có thật, mỗi trạng thái không phải cuối có lối ra và tới được từ trạng thái đầu, có trạng thái cuối; lỗi báo dòng và cột, kèm lựa chọn hợp lệ.
- Quy trình khác khung gốc chạy trên BPMN riêng sinh từ các trạng thái và hành động, được deploy khi áp dụng mô hình; quy trình giống khung dùng BPMN của khung.
- Hộp việc và danh sách người nhận việc tính theo vai của từng hành động.
- Metadata của thực thể có `handlerActions`, các hành động mà vai của người gọi được thực hiện.
- Người nộp chỉ rút lại được hồ sơ ở các trạng thái khai trong `withdraw`.
- Tạo hồ sơ và hành động nhận header `Idempotency-Key`: gửi lại cùng khóa và cùng nội dung thì trả lại câu trả lời lần đầu mà không làm lại, cùng khóa với yêu cầu khác là 409, yêu cầu lỗi không giữ khóa, và khóa giữ 24 giờ.

### Sự kiện, webhook và toàn vẹn

- Hàng đợi sự kiện bằng bảng outbox: thông điệp ghi trong giao dịch của thay đổi, giao sau đó, thử lại với thời gian chờ tăng dần và dừng sau `DXOS_OUTBOX_MAX_ATTEMPTS` lần.
  ADMIN xem và thử lại ở `GET /api/v1/outbox`, `POST /api/v1/outbox/{id}/retry` và tab Hàng đợi sự kiện.
- Webhook theo mô hình: mỗi dòng lịch sử gửi dạng JSON có chữ ký tới đích mà tệp mô hình chọn (`webhook: <tên đích>`), định dạng `json` hoặc `chat` cho Mattermost và Slack; các dòng của một hồ sơ tới đúng thứ tự.
- Thông điệp `admin.event` báo việc áp dụng mô hình và thay đổi tài khoản; mỗi thay đổi được ghi thành một dòng có `eventId`, và `GET /api/v1/events/admin` trả lại các dòng đó cho bên nhận bị lỡ, dù có đích webhook hay không.
- `GET /api/v1/events` cho bên nhận lỡ tin kéo lại theo `eventId`.
- Lịch sử hồ sơ nối thành chuỗi hash, mỗi giờ ghi một điểm neo ra kho đối tượng; `dxos history verify` và `GET /api/v1/history/verify` chỉ ra dòng bị sửa, xóa hoặc chèn.
- `examples/history-witness` cho bên nhận giữ `eventId` và `hash` rồi so với hệ thống.
- `dxos archive` xuất hồ sơ đã xong ra Parquet kèm `manifest.json`; `dxos archive check` kiểm lại.
- `dxos archive --store` ghi vào bucket riêng của SeaweedFS (`S3_ARCHIVE_BUCKET`); `archive list` liệt kê các lần chạy, `archive check --store` đọc lại từ kho và so với manifest.
- `dxos archive query` truy vấn chỉ đọc một tệp Parquet của một lần chạy bằng DuckDB (`--file`), kiểm tệp với manifest trước khi chạy, hỗ trợ tham số ràng buộc, đặt giới hạn tài nguyên và chặn truy cập đường dẫn ngoài.
- `dxos archive auto` ghi hồ sơ đã đóng quá `ARCHIVE_AFTER_DAYS` ngày, mỗi hồ sơ một lần; `dxos archive schedule install` chạy lệnh đó mỗi ngày bằng systemd user timer, `uninstall` gỡ; dữ liệu trong cơ sở dữ liệu giữ nguyên.
- `GET /api/v1/models/{model}/data-catalog` (ADMIN) và tab Danh mục dữ liệu ở bảng điều khiển: nơi dữ liệu của một mô hình đi vào (vai, ứng dụng ngoài) và đi ra (webhook, hành động hoàn tất, dòng sự kiện, lưu trữ), liên kết giữa các thực thể, số bản ghi, quyền theo vai và danh sách trường.
- `GET /api/v1/inbox/stream` báo cho giao diện khi một dòng lịch sử hồ sơ ghi xong, để hộp việc, danh sách và trang chi tiết đang mở tự đọc lại; khung không kèm nội dung hồ sơ, nhịp ping 20 giây, server đóng kênh sau 10 phút, tối đa 8 kênh cho mỗi người và 2000 kênh cùng lúc; route gateway giữ kiểm token và cho đọc 15 phút.
- `examples/itot-simulator` giả lập thiết bị tạo hồ sơ sự cố qua API; gửi lại cùng một quan sát thì lõi từ chối.

### Tệp đính kèm

- Trường kiểu `file` lưu tệp ở SeaweedFS, quyền theo quyền của bản ghi; loại tệp nhận được đặt bằng `engine.files.allowed-extensions`, mỗi hồ sơ tối đa 20 tệp, link tải luôn ở dạng đính kèm.
- ClamAV quét tệp khi bật bằng `dxos av on`; tệp nhiễm bị từ chối với 422 `ERR_FILE_INFECTED`, ClamAV không trả lời thì 503 `ERR_SCAN_UNAVAILABLE` và tệp không được lưu.
- Tệp gỡ khỏi hồ sơ rời kho sau `DXOS_FILE_DELETE_DELAY` (mặc định 24 giờ) để bản sao lưu luôn đủ tệp; tệp của giao dịch bị hủy xóa ngay.

### Giao diện

- Giao diện react-admin dựng từ metadata, có tiếng Việt và tiếng Anh chọn bằng nút VI và EN, có chế độ sáng và tối: hộp việc, chi tiết hồ sơ dạng thẻ với dòng thời gian, lịch đặt chỗ kéo thả được, trang thống kê.
  Danh sách mỗi thực thể cho chọn và sắp xếp cột bằng nút Cột, nhớ bộ lọc và sắp xếp đã chọn, và lưu bộ lọc thành truy vấn đặt tên ở nút Thêm bộ lọc; tất cả lưu trong trình duyệt.
  Lựa chọn ngôn ngữ dùng chung với portal; đổi ngôn ngữ khi trình soạn của bảng điều khiển còn bản chưa áp dụng thì hỏi xác nhận trước khi tải lại trang.
  Backend trả thông báo tiếng Anh kèm `errorCode`; bản tiếng Việt dịch theo `shell/backendMessages.ts` và `data.reason`, bản tiếng Anh hiện thông báo của backend.
- Bảng điều khiển `/console` cho ADMIN: thư viện mẫu, trình soạn YAML (Monaco) theo JSON Schema, xem kế hoạch, áp dụng, lịch sử áp dụng kèm tên người, quay về, sơ đồ quy trình, mô hình dừng giữa chừng (Tiếp tục, Hủy bỏ) và nút "Sửa phần lệch".
  API đọc cho bảng điều khiển: `/api/v1/models/schema`, `families`, `templates` và `{model}/versions`.
- Sơ đồ quy trình vẽ từ chính tệp đang soạn: vai xử lý của từng hành động, hạn xử lý, hành động của `auto_close`, hành động `after` và đặt chỗ, cho cả quy trình tự khai báo.
  Tệp được kiểm và vẽ lại sau 5 giây không gõ; tệp sai thì báo lỗi theo dòng và cột và giữ sơ đồ đúng gần nhất.
- Điền form gồm các tab Chung, Vai, Đơn vị và Thực thể (Chung, Trường, Quyền, Quy trình), nhãn tiếng Việt; vai, trường và thực thể đã khai báo chọn từ danh sách, đổi tên một vai thì quyền và vai xử lý đổi theo.
  Tab Quy trình sửa nhãn, thêm hoặc bỏ trạng thái và hành động của khung, giao một hành động cho vai riêng, bắt buộc điền trường, đặt hành động tự đóng, hoặc chọn không dùng khung để tự khai báo.
- Mỗi phần của form có mục "Phạm vi có thể làm": hệ thống chấp nhận gì, mở rộng được gì, tự tạo được gì.
  Cạnh trình soạn YAML có bảng "Viết được gì trong tệp" với tên trạng thái và hành động của từng khung, ví dụ mở rộng quy trình và ý nghĩa từng khóa; rê chuột lên một khóa hiện giải thích.
  `POST /api/v1/models/diagram` (ADMIN) chỉ đọc tệp, không so với mô hình đang chạy.
- Chi tiết hồ sơ chỉ hiện nút hành động mà vai của người dùng được làm; hồ sơ có quy trình không có nút xóa.
- Bảng kế hoạch nêu rõ trạng thái hay hành động nào được thêm hoặc bỏ, và lý do một thay đổi bị từ chối bằng tiếng Việt.
- Menu người dùng có "Tài khoản của tôi", mở Account Console của Keycloak.
- Giao diện vừa màn hình rộng 360 px.
- Danh sách của thực thể có quy trình cho chọn nhiều hồ sơ và thực hiện cùng một hành động, tối đa 50 hồ sơ mỗi lần; mỗi hồ sơ vẫn qua đủ luật của quy trình và hồ sơ bị từ chối báo lý do.
- Danh sách của thực thể có quy trình xem được như bảng theo trạng thái: mỗi cột một trạng thái với tối đa 10 thẻ và tổng số, bấm thẻ mở chi tiết, "Xem cả N hồ sơ" mở danh sách đã lọc theo trạng thái; lựa chọn danh sách hoặc bảng nhớ trong trình duyệt.
- Nút Xuất CSV ghi các dòng của danh sách theo bộ lọc và sắp xếp hiện tại, đúng phần người xem được quyền thấy, tối đa 10.000 dòng và báo khi bị cắt; tệp UTF-8 có BOM, giá trị đúng/sai và nhiều lựa chọn ở dạng đọc được, trường người dùng ghi tên, ô bắt đầu bằng `=`, `+`, `-`, `@`, tab hoặc xuống dòng được thêm dấu nháy để không chạy thành công thức.
- Ô nhập, cột, chi tiết và bộ lọc cho kiểu `boolean`, `date` và chọn nhiều giá trị; biểu mẫu báo giới hạn, mẫu chuỗi và điều kiện bắt buộc trước khi gửi.
- Menu, biểu tượng, cột và sắp xếp mặc định, nhóm trường và lời gợi ý theo khối `ui:`; cột người dùng đã chọn đè lên cột mặc định.
- Form soạn mô hình có ô cho nhiều giá trị, nhỏ nhất, lớn nhất, mẫu chuỗi và điều kiện bắt buộc.

### Cài đặt và vận hành

- Cài bằng một lệnh: `dxos-install.sh` phát hành kèm mỗi bản tải gói, kiểm SHA-256 và cài vào `~/.dxos`; `install.sh --upgrade` nâng cấp bản đã cài, giữ `.env` và dữ liệu.
- Lệnh `dxos`: `start`, `stop`, `status`, `logs`, `admin`, `update`, `doctor`, `backup`, `av`, `plan`, `apply`, `history`, `reconcile`, `archive`, `demo`, `client`, `uninstall`; `dxos start` tạo tài khoản `admin` đầu tiên với mật khẩu tạm.
- `dxos demo` tạo bốn tài khoản thử theo vai của mô hình Một cửa sinh viên và nộp khoảng 40 hồ sơ mẫu qua API chung; mật khẩu sinh ngẫu nhiên và in một lần; chạy lại không nộp trùng; `dxos demo remove` gỡ các tài khoản thử.
- `deploy/make_env.sh` sinh `.env` với mật khẩu ngẫu nhiên; cài và chạy stack không cần Python.
- Tự phục hồi: mọi service chạy lâu có `restart: unless-stopped`, `dxos reconcile` đưa stack về đúng khai báo và chạy mỗi phút bằng systemd user timer.
- `deploy/backup.sh` sao lưu mã hóa Postgres và kho tệp; `verify` nạp bản dump vào Postgres tạm và kiểm mọi tệp đính kèm có trong kho.
- Màn hình giám sát `/monitor/` gửi cảnh báo qua `ALERT_WEBHOOK_URL_ADMIN` hoặc `ALERT_WEBHOOK_URL`.
- Stack gồm `postgres` (image chính thức `postgres:16-bookworm`), `keycloak`, `seaweedfs`, `backend`, `apisix`, `frontend`, `portal`, `monitor` và `clamav` qua profile `av`.
- Biến tùy chọn `KEYCLOAK_HOSTNAME` trong `deploy/.env.example` (đặt bằng `GATEWAY_PUBLIC_URL` khi đứng sau proxy HTTPS) bật `KC_HOSTNAME` và `KC_HOSTNAME_BACKCHANNEL_DYNAMIC=true` cho Keycloak; không đặt thì Keycloak chạy như mặc định.

### Kiểm thử, CI và tài liệu

- Mười bốn script `deploy/dev/check_*.py` kiểm API, phục hồi, hồ sơ, đổi mô hình, quy trình, đặt chỗ, kịch bản trình diễn, chốt chặn, người dùng, tài liệu khớp OpenAPI, rào chắn của mọi mô hình, webhook, tệp mô hình lúc khởi động và các lệnh `dxos plan`, `apply`, `archive` cùng bộ mô phỏng IT/OT.
- Test WireMock cho client Keycloak, bộ gửi webhook và bộ dò dịch vụ; test chậm gắn `@Tag("slow")`.
- CI gồm tám workflow: `Backend`, `Frontend`, `Platform`, `Compliance`, `Dependencies`, `Docs`, `Release Images`, `Release Package`; action ghim theo SHA, mọi job có giới hạn thời gian.
  Mỗi pull request chạy hai nhóm kiểm API trên stack rỗng, một bài Playwright cho bảng điều khiển (`e2e/`), kiểm gói phát hành, SBOM khớp tệp khóa, giấy phép, tệp bắt buộc, cú pháp workflow và bí mật.
- `Release Package` chỉ phát hành tag `vX.Y.Z` nằm trên `main`, kiểm gói trước khi đăng và không ghi đè tệp đã có.
- `.github/rulesets/` lưu quy tắc của nhánh `main` và của tag `v*` để nhập vào GitHub.
- Trang tài liệu ở `website/` (Docusaurus) đăng lên GitHub Pages khi đẩy vào `main`.
- Tài liệu vận hành chia ba tệp ở `deploy/`: `OPERATIONS.md`, `MONITORING.md` và `INTEGRATIONS.md`; `docs/TESTING.md` là hướng dẫn kiểm.
- `docs/DEMO.md` ghi kịch bản trình diễn 15 phút: chuẩn bị, tài khoản thử, từng bước kèm kết quả mong đợi và cách xử lý sự cố.

### Gỡ bỏ và giấy phép

- Gỡ `bi/` (Superset), `chat/` (Mattermost), `ai/`, `data/`, trọng số và mã nhận diện bệnh lúa, luồng chẩn đoán, bộ đánh giá RAG, kho văn bản của HaUI, reranker mMARCO và Qwen; bản cũ ở tag `v1.1.1`.
  Portal chỉ còn ứng dụng chính, Keycloak Admin, màn hình giám sát và Swagger; biến `PORTAL_BI_URL` và `PORTAL_CHAT_URL` không còn dùng.
- Mã của dự án chỉ có một giấy phép, Apache-2.0.
- Mỗi bản build của ứng dụng web và của trang tài liệu kèm `third-party-licenses.txt` ở gốc, chép thông báo bản quyền của từng thư viện npm đóng gói trong đó (`frontend/scripts/third-party-licenses.mjs`).
- `.github/licenses/component-catalog.json` khai báo image và tệp tải về; `check_licenses.py` chỉ cho giấy phép OSI và chặn mục thiếu.
  `DEPENDENCIES.txt`, `NOTICE` và các tệp SBOM ghi đúng thành phần của bản phát hành; số phiên bản của backend, web và SBOM là `2.0.0`.

## [1.1.1] - 2026-10-30

- Workflow `Release Package` tạo GitHub Release cho mỗi tag `vX.Y.Z`, kèm gói `dx-os-X.Y.Z.tar.gz`, tệp `.sha256` và SBOM; ghi chú lấy từ mục tương ứng của CHANGELOG.
  Image GHCR của workflow `Release` có thêm tag theo phiên bản khi chạy trên tag.
- `deploy/install.sh` cài các file chạy sang một thư mục khác và dùng image dựng sẵn, nên stack chạy được khi không còn thư mục mã nguồn; job `install` của CI kiểm cách cài này.
- Mọi file mã nguồn có header `SPDX-License-Identifier` (`AGPL-3.0-only` trong `ai/`, `Apache-2.0` ở nơi khác); job `license` của CI kiểm header và giấy phép của từng dependency trong `sbom/`.
- `sbom/ai.cdx.json` ghi giấy phép của từng gói Python; `.github/scripts/enrich_sbom_licenses.py` bổ sung từ PyPI sau khi sinh SBOM.
- Image của Apache APISIX, PostgreSQL (pgvector), Superset, Mattermost, Ollama và Alpine ghim digest trong `deploy/docker-compose.yml`.
- Số phiên bản của backend, web và mobile khớp với phiên bản phát hành (`1.1.1`).
- Thêm `SECURITY.md`, biểu mẫu issue dạng form và `.mailmap`; `CONTRIBUTING.md` mô tả đúng luồng nhánh và quy trình phát hành.
- README có mục chạy ngoài thư mục mã nguồn và build từ mã nguồn không qua Docker; `ai/weights/README.md` ghi nguồn và SHA-256 của crop classifier.
- Tài liệu nội bộ nằm ở trang docs https://haui-implsolution.github.io/DX-OS-docs/; repository giữ `docs/TESTING.md` và `docs/images/`.
- Thư mục `.claude/` và `.codex/` không nằm trong repository.
- `COPYRIGHT.txt` ghi phiên bản của Keycloak, APISIX, Superset, Mattermost, nginx, cloudflared và thêm Alpine; image `cloudflared` ghim phiên bản và digest.

## [1.1.0] - 2026-10-30

- Bảng thành phần và giấy phép nằm ở `COPYRIGHT.txt`, trình bày bằng bảng văn bản thuần.
- Web và mobile hiển thị thông báo tiếng Việt cho lỗi `ERR_TOO_MANY_REQUESTS` và cho phản hồi `429` của gateway.
- `deploy/doctor.sh` kiểm Docker, RAM, ổ đĩa, `deploy/.env` và các cổng trước khi chạy hoặc cập nhật.
- Backend chạy trên Spring Boot 4.1.2 (Tomcat 11.0.27, Jackson 2.21.7 và 3.1.7); SBOM của backend không còn lỗi HIGH hoặc CRITICAL đã có bản vá.
- CI kiểm mọi route gateway không có token nằm trong danh sách công khai, quét SBOM đã phân giải của backend (chặn khi có lỗi đã có bản vá) và có luật phân lớp bằng ArchUnit.
- `deploy/online-check.sh` kiểm site công khai từ máy chủ (chạy bằng cron) và báo sang Mattermost khi site lỗi hoặc trở lại.
- Lưu ảnh và tệp đính kèm chạy trên SeaweedFS, kèm trang quản trị `seaweedfs-admin`.
  Bộ chạy đánh giá RAG dùng cùng image cho kho S3 của Langfuse.
  Biến cấu hình là `S3_*`, `APISIX_STORAGE_ADMIN_HOST_PORT` và `PORTAL_STORAGE_URL`.
  gRPC của filer chỉ nhận lời gọi ký bằng `S3_SECRET_KEY`, nên khóa này cần tối thiểu 16 ký tự; log của `seaweedfs` chỉ gồm cảnh báo và lỗi.
  `seaweedfs/migrate-uploads.sh` chuyển ảnh có sẵn vào bucket, chạy được trên CPU không có x86-64-v2.
- Link ảnh ký sau Cloudflare dùng `https`; portal đọc địa chỉ dịch vụ ở `/portal/config`, đường dẫn Cloudflare không cache, và chú thích thẻ hiện địa chỉ thật.
- `backup.sh` xóa snapshot cũ theo chính sách giữ cho mọi snapshot của dự án, kể cả khi danh sách thư mục sao lưu thay đổi.
- AI nạp sẵn model embedding lúc khởi động; hỏi đáp Farm về một bệnh đã nêu tên chỉ giữ nguyên nhân và cách phòng có trong nguồn, và dòng "Tên khoa học" được giữ trong evidence.
- Header `Idempotency-Key` của cả sáu endpoint tạo mới được đọc bằng `IdempotencyKey.parse` trong `dx-core-api`.
- Dependabot mở pull request cập nhật Maven, npm, GitHub Actions và image gốc của Dockerfile; Trivy quét thêm các image của bên thứ ba trong compose mỗi tuần và báo bằng cảnh báo.
- Backend giới hạn số lần gọi theo người dùng (`sub` của token) ở các lệnh tốn tài nguyên, trả `429` kèm `Retry-After`; `RATE_LIMIT_ENABLED=false` tắt khi thử tải.
- Route chẩn đoán AI của gateway chờ tới 95 giây, đủ cho chẩn đoán 50 đến 70 giây trên CPU và dưới giới hạn 100 giây của Cloudflare.

## [1.0.3] - 2026-10-29

- Sao lưu và khôi phục có mã hóa bằng `deploy/backup.sh`, có lệnh kiểm tra khôi phục và job CI chạy thử.
- Độ bền: tin chat lỗi tạm thời được gửi lại, cầu dao khi gọi AI service, mã request đi suốt từ gateway tới AI service.
- Bảo mật: xác thực hai bước và chính sách mật khẩu ở Keycloak, quét mã độc tệp tải lên bằng ClamAV, che thông tin cá nhân trong tin chat và câu hỏi gửi sang AI, container chạy không phải root, console MinIO mặc định chỉ mở trên máy chủ.
- Giám sát: cảnh báo vào kênh Ban quản trị khi một dịch vụ ngừng hoặc phục hồi, khi lỗi `5xx` dồn dập, khi một địa chỉ bị giới hạn tốc độ hoặc đăng nhập sai nhiều lần.
- Câu trả lời Qwen: Lab giữ đúng điều kiện và đối tượng của quy định; Farm trả lời được câu hỏi mô tả bệnh dài và câu "mô tả bệnh"; gỡ đường trả lời RAG legacy.
- Máy chủ có CPU yếu tắt được câu trả lời Qwen và giảm số đoạn đưa vào rerank bằng `deploy/.env`.
- Hỏi đáp Farm tìm bệnh từ triệu chứng trả tài liệu thay cho câu trả lời của Qwen; AI kiểm SHA-256 của crop classifier; mô tả triệu chứng gửi sang AI được che thông tin cá nhân.
- Vận hành và CI: sinh `deploy/.env` với mật khẩu ngẫu nhiên, quét lỗ hổng phụ thuộc bằng Trivy.
- Chatbot Farm/Lab dùng chung hybrid retrieval BM25/cosine, RRF và multilingual rerank; giữ truy xuất chẩn đoán/ticket legacy, mở rộng corpus canh tác và tổng hợp QA đa nguồn.
- Chatbot kiểm độ liên quan cosine trước rerank; truy vấn thiếu căn cứ không sinh câu trả lời.
  Cache BM25 theo metadata tài liệu, lấy top ứng viên cosine tại PostgreSQL và giữ snapshot nhất quán khi ingest đồng thời.
- Corpus Farm đã duyệt không lưu lại giá trị checksum khi promotion; fingerprint của mỗi lượt đánh giá nằm trong state ngoài Git.
- AI vẫn khởi động CV khi chưa có cache reranker; chatbot báo chưa sẵn sàng.
  Ingest corpus tổng quát rỗng thu hồi đúng loại tài liệu; evaluator đối chiếu evidence đã lọc theo policy khai báo.
- Qwen QA dùng khuôn JSON gọn, câu tổng quan Lab chọn dịch vụ đúng đối tượng; giữ giới hạn hàng đợi khi chạy đồng thời và công bố số đo mới nhất.
- Bộ chạy đánh giá so sánh bốn chiến lược trên 72 query, hiển thị ranking/điểm trên Langfuse local và đo tải search chatbot; dữ liệu đánh giá mới giữ trạng thái nháp.

- Chatbot Lab giữ thứ tự tài liệu truy xuất, từ chối yêu cầu thực hiện phê duyệt và không tự nhận thay đổi nghiệp vụ; vẫn hỗ trợ hỏi về quy định.
- Qwen giữ câu trả lời hợp lệ khi diễn đạt khác nguồn hoặc thiếu dấu chấm; xử lý mục phụ lỗi định dạng riêng, tiếp tục chặn mâu thuẫn bệnh và thông số điều trị.
- Qwen tổng hợp hỏi đáp web Farm/Lab và giải thích chẩn đoán Farm bằng khuôn cố định, có nguồn và kiểm nhất quán bệnh; ẩn phần sinh không đạt, chatbot thông báo theo lý do; lưu giải thích riêng, chỉ hiện cho nông dân sau duyệt.
- Màn hình giám sát và truy vết `/monitor/` cho quản trị viên, chạy riêng nên vẫn hoạt động khi backend dừng, giữ dữ liệu 30 ngày.
- Truy vết máy chủ công khai: log gateway kèm `X-Request-Id`, sự kiện đăng nhập của Keycloak và `audit_log` chỉ thêm.
- Giới hạn tốc độ theo IP thật ở gateway.
- Farm: báo cáo đang có lượt chẩn đoán AI chạy dở thì lượt thứ hai trả `409`.
- Bộ câu hỏi và nhãn đánh giá truy xuất RAG cho Farm/Lab, gồm 36 câu hỏi đáp và 6 lượt tham khảo chẩn đoán.
- Công cụ thu kết quả chỉ đọc, chấm Recall/nDCG bằng `ir_measures` và hiển thị câu hỏi, đoạn tài liệu, điểm trên Langfuse local.
- Thử tải endpoint truy xuất bằng k6, đo độ trễ, request/giây, tỷ lệ lỗi và tài nguyên Docker; xuất dữ liệu để kiểm tra lại.
- Bộ chạy đánh giá RAG độc lập bằng một lệnh, tự chuẩn bị Langfuse local, dùng lại cache và tự dọn sau khi xem.
- Mọi file Java và Python tự viết có dòng `SPDX-License-Identifier` với `Apache-2.0`.
- Tài liệu: README có mục API, CHANGELOG theo phiên bản, mật khẩu Keycloak băm Argon2id.

## [1.0.2] - 2026-10-23

- Model bệnh lá lúa DX-Farm EfficientNetV2-M (Healthy và 5 bệnh) thay detector cũ.
- Workflow `Release` phát hành image lên GHCR; `deploy/update.sh` cập nhật stack từ image đã phát hành.
- Overlay Cloudflare Tunnel cho máy chủ công khai, một biến `PUBLIC_HOST` quyết định các địa chỉ công khai, cấu hình Cloudflare được tổng hợp ở [trang docs](https://haui-implsolution.github.io/DX-OS-docs/); chạy được trên CPU ảo không có x86-64-v2.
- Farm: chẩn đoán kèm tài liệu tham khảo, nhắc khai phun chờ xác nhận, nhắc thu hoạch có giới hạn ngày, bật rule đốm nâu, thời tiết lưu theo giờ và chart thời tiết trên Superset.
- Lab: tri thức từ văn bản chính thức của HaUI kèm link tới trang gốc, cảnh báo thiết bị hỏng lặp lại, màn hình ticket và quy tắc mượn thiết bị, đặt phòng làm lại.
- Lab: kỹ thuật viên không đặt phòng hay mượn thiết bị, không ai duyệt lịch đặt phòng của chính mình; trùng mã phòng, mã tài sản hoặc mã loại sự cố trả `422` kèm câu tiếng Việt.
- Portal lấy địa chỉ BI, MinIO và chat từ cấu hình; web và mobile hiển thị tài liệu tham khảo của chẩn đoán; hộp thông báo trên mobile tải theo trang và có profile `preview` của EAS cho máy thật.

## [1.0.1] - 2026-10-15

- Farm: thời tiết theo thửa, danh sách báo cáo chưa chẩn đoán, thông báo chat kèm liên kết mở thẳng báo cáo, chart sản lượng thu hoạch.
- Mobile: thẻ thời tiết, hỏi đáp, giới hạn GPS lấy từ backend, icon và màn hình khởi động riêng của DX-Farm.
- BI: bản đồ Superset dùng nền vector tile OpenFreeMap có nhãn tiếng Việt; chart của dashboard Farm có `query_context` nên `/api/v1/chart/{id}/data` chạy được cho cả 9 chart.
- Backend ghi người tạo chẩn đoán, khóa việc chạy định kỳ giữa nhiều bản chạy; kỹ sư xem được dashboard BI.
- Webhook chat tạo lúc khởi động và backend đọc từ file; nhận ảnh nền đơn sắc.
- Tài liệu: sơ đồ kiến trúc dạng ảnh, README tiếng Anh, quy tắc ứng xử.

## [1.0.0] - 2026-10-13

Bản phát hành đầu tiên của DX-OS.

- Core dùng chung (`dx-core-api`, `dx-core`, `dx-host`): định danh và workspace, workflow, hộp duyệt, thông báo, lưu trữ, cổng AI và tri thức, bảo mật, trạng thái hệ thống.
- Hai ứng dụng chọn bằng `DXOS_APP`: DX-Farm (`app-farm`) và DX-Lab (`app-lab`).
- AI Service: nhận diện bệnh lá lúa, RAG theo namespace `farm` và `lab`, LangGraph.
- Web React dùng chung; mobile Expo cho nông dân.
- Hạ tầng Docker Compose: Keycloak, APISIX, PostgreSQL, MinIO, Superset, Mattermost, portal; E2E Farm và Lab trong CI.
- Farm: thửa và vụ mùa có trạng thái duyệt; nông dân gửi vị trí GPS có sai số tối đa 30 m; kỹ sư duyệt chẩn đoán từ ảnh và có thể yêu cầu chụp lại; ghi nhận phun thuốc tính khóa thời gian cách ly (PHI); đổi ngày thu hoạch dự kiến kèm lý do.
- Lab: ticket, mượn thiết bị và đặt phòng chạy trên workflow và hộp duyệt dùng chung của core; thống kê qua `GET /api/v1/lab-stats/summary` và 5 view `vw_lab_*` cho Superset.
- Quyền theo vai bằng `@PreAuthorize`; nông dân chỉ thấy thửa của hộ mình; quản trị viên tạo hộ kèm tài khoản Keycloak.
- Mobile đăng nhập Keycloak bằng PKCE, token lưu trong `expo-secure-store`; ảnh nén trước khi gửi; khi mất mạng, báo cáo, thửa và vụ mùa vào hàng đợi offline, mỗi mục một `Idempotency-Key`.
- Đăng nhập một lần giữa web, BI và portal, đăng xuất ở một nơi kết thúc phiên Keycloak; tài khoản chỉ có vai FARMER không vào Superset, Superset đọc dữ liệu bằng role chỉ-đọc `superset_ro`.
- Backend, Keycloak và frontend không publish cổng, mọi truy cập đi qua gateway; `deploy/demo/seed_demo.py` tạo tài khoản và dữ liệu demo.
- Tài liệu và nguồn mở: `LICENSE`, `LICENSES.md`, SBOM CycloneDX, `CONTRIBUTING.md`, mẫu issue và pull request.

[Unreleased]: https://github.com/KhuongSpring/DX-OS/compare/v2.4.2...main
[2.4.2]: https://github.com/KhuongSpring/DX-OS/compare/v2.4.1...v2.4.2
[2.4.1]: https://github.com/KhuongSpring/DX-OS/compare/v2.4.0...v2.4.1
[2.4.0]: https://github.com/KhuongSpring/DX-OS/compare/v2.3.0...v2.4.0
[2.3.0]: https://github.com/KhuongSpring/DX-OS/compare/v2.2.1...v2.3.0
[2.2.1]: https://github.com/HaUI-ImplSolution/DX-OS/compare/v2.2.0...v2.2.1
[2.2.0]: https://github.com/HaUI-ImplSolution/DX-OS/compare/v2.1.2...v2.2.0
[2.1.2]: https://github.com/HaUI-ImplSolution/DX-OS/compare/v2.1.1...v2.1.2
[2.1.1]: https://github.com/HaUI-ImplSolution/DX-OS/compare/v2.1.0...v2.1.1
[2.1.0]: https://github.com/HaUI-ImplSolution/DX-OS/compare/v2.0.2...v2.1.0
[2.0.2]: https://github.com/HaUI-ImplSolution/DX-OS/compare/v2.0.1...v2.0.2
[2.0.1]: https://github.com/HaUI-ImplSolution/DX-OS/compare/v2.0.0...v2.0.1
[2.0.0]: https://github.com/HaUI-ImplSolution/DX-OS/compare/v1.1.1...v2.0.0
[1.1.1]: https://github.com/HaUI-ImplSolution/DX-OS/compare/v1.1.0...v1.1.1
[1.1.0]: https://github.com/HaUI-ImplSolution/DX-OS/compare/v1.0.3...v1.1.0
[1.0.3]: https://github.com/HaUI-ImplSolution/DX-OS/compare/v1.0.2...v1.0.3
[1.0.2]: https://github.com/HaUI-ImplSolution/DX-OS/compare/v1.0.1...v1.0.2
[1.0.1]: https://github.com/HaUI-ImplSolution/DX-OS/compare/v1.0.0...v1.0.1
[1.0.0]: https://github.com/HaUI-ImplSolution/DX-OS/releases/tag/v1.0.0
