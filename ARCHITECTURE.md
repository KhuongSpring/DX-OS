# Kiến trúc

Lõi nhận một tệp mô hình và phục vụ nghiệp vụ mà tệp đó khai báo.
Hướng thiết kế và phạm vi đầy đủ ở [`docs/dynamic-core/README.md`](./docs/dynamic-core/README.md); tài liệu này mô tả phần đã chạy.

## 1. Ba tầng

![Sơ đồ kiến trúc DX-OS: người dùng, ứng dụng và Agent gọi vào qua cổng APISIX, lõi dx-engine nối Keycloak, PostgreSQL, SeaweedFS và ClamAV, cùng trợ lý nghiệp vụ và dịch vụ soạn mô hình bằng AI](website/docs/images/video/architecture.gif)

- **Tầng 1, lõi (headless):** không có giao diện, không có trang nào do đội viết; mọi thứ qua API.
  Lõi dùng nguyên bản Keycloak (định danh), APISIX (cổng API), PostgreSQL và SeaweedFS (dữ liệu), Flowable (quy trình).
- **Tầng 2:** giao diện đọc metadata của lõi, cùng portal, màn hình giám sát, trợ lý nghiệp vụ, dịch vụ soạn mô hình bằng AI và lệnh `dxos`.
- **Tầng 3:** chỉ là tệp mô hình, không có mã.
- Chữ người dùng đọc do frontend quyết định: backend trả thông báo tiếng Anh kèm `errorCode`, frontend dịch theo `frontend/src/shell/backendMessages.ts`.

## 2. Module backend

| Module | Vai trò |
|---|---|
| `dx-model` | Định dạng tệp mô hình: đọc YAML, kiểm tra, báo lỗi theo dòng và cột; không phụ thuộc Spring |
| `dx-core` | Thư viện dùng chung: bảo mật, audit, lưu trữ và quét tệp, trạng thái hệ thống, client Keycloak |
| `dx-engine` | Dịch vụ chạy được, gồm phần điều khiển, API chung và Flowable nhúng |
| `dx-monitor` | Dịch vụ giám sát chạy riêng, không phụ thuộc module nào ở trên |

`dx-model` không phụ thuộc module nào; `dx-core` không phụ thuộc `dx-engine`; mã lõi không chứa tên thực thể, vai hay luồng của một lĩnh vực.

## 3. Định danh và token

Keycloak giữ tài khoản, mật khẩu và vai; realm `dxos` được nhập một lần từ [`sso/realm-dxos.json`](./sso/realm-dxos.json).

| Client | Dùng cho |
|---|---|
| `dxos-web` | Người dùng đăng nhập vào ứng dụng web |
| `dxos-monitor` | Đăng nhập vào màn hình giám sát |
| `dxos-cli` | Lệnh `dxos plan`, `dxos apply` và `dxos gitops`; tài khoản dịch vụ giữ vai `ADMIN` |
| `dxos-backend-admin` | Tài khoản dịch vụ của backend gọi Admin API: tạo client, vai, nhóm và quản trị người dùng |
| `dxos-assistant` | Trợ lý nghiệp vụ liên kết với tài khoản của từng người bằng PKCE; trợ lý gọi Core bằng phiên của chính người đó, không có tài khoản dịch vụ riêng |
| `dxos-authoring` | Dịch vụ soạn mô hình đổi token của quản trị viên để gọi các API soạn của lõi |
| `dxos-agent` | Agent của người dùng đăng nhập bằng PKCE, người dùng đồng ý trước; token chỉ gọi được dịch vụ `authoring` |
| `dxos-agent-records` | Dịch vụ `authoring` đổi token của Agent để đọc hồ sơ thay người dùng; mang vai mô hình và đơn vị của người đó, không mang `ADMIN` |
| `dxos-m-<mô hình>` | Chỉ để chứa vai của mô hình, không cho ai đăng nhập |
| `dxos-app-<tên>` | Một ứng dụng ngoài gọi API bằng token máy; tài khoản dịch vụ giữ đúng một vai của một mô hình |

- Vai `ADMIN` của nền tảng nằm ở `realm_access`, vai của mô hình ở `resource_access.dxos-m-<mô hình>.roles`, đơn vị ở claim `groups`.
- APISIX kiểm token ở biên; backend kiểm lại chữ ký, thời hạn và audience `dxos-api`.
- Vai và đơn vị đọc từ token đã ký, nên đổi vai hay đơn vị có hiệu lực sau tối đa khoảng 5 phút (token sống 300 giây).
- Admin API của Keycloak 26.8 chỉ nhận token có audience của chính nó, nên `dxos-backend-admin` mang scope `kc-admin-api`; xem [`sso/README.md`](./sso/README.md).
- Dự án (`engine.project`, `engine.model_project`, `engine.client_project`) gom mô hình và ứng dụng ngoài để quản trị; token và quyền đọc ghi dữ liệu không biết đến dự án, nên dự án không phải ranh giới cô lập.
- Thành viên (`engine.project_member`, cấp `MEMBER` hoặc `ADMIN`) chia việc quản trị người dùng: backend đọc phạm vi của người gọi từ cơ sở dữ liệu ở mỗi yêu cầu (`UserScope`), nên quản trị viên dự án chỉ xem và gán vai của mô hình trong dự án mình, và đổi cấp có hiệu lực ngay, không đợi token hết hạn.

## 4. Áp dụng một mô hình

Mô hình đi qua một đường duy nhất, từ hệ thống rỗng hay từ phiên bản đang chạy.

### Xem trước

`POST /api/v1/models/plan` không đổi bảng hay bản ghi nào, chỉ trả về:

- Thay đổi theo ba mức `SAFE`, `MIGRATION`, `LOSS`; đổi kiểu trường và đổi họ mẫu quy trình bị từ chối.
- Dòng đang vi phạm quy tắc mới: siết hoặc thêm `required`, `min`, `max`, `pattern`, danh sách lựa chọn, `required_when` hay `valid_when` là `MIGRATION` kèm số dòng và bị từ chối đến khi dữ liệu được sửa; nới hoặc bỏ là `SAFE`.
  Là `SAFE`: thêm `required` vào trường tệp, và thêm một trường mới không bắt buộc (trừ trường `code`) dù trường đó có các luật khác.
  Hồ sơ đã đóng không bị xét và giữ nguyên giá trị; kế hoạch đếm riêng ở `closedRows`, và ràng buộc trong cơ sở dữ liệu chừa các dòng đó theo `id`.
  Đổi `ui:` hay `documents:` là `SAFE` và không bị chặn khi còn hồ sơ đang xử lý.
- Số hồ sơ đang xử lý của các quy trình bị ảnh hưởng, và các câu lệnh pgschema sẽ chạy.
- Với mỗi hành động mới đòi thêm trường bằng `require`: `CHANGE_ACTIONS` nêu hành động và trường (cùng đổi nhãn, vai, `needs_note`), và `impacts` đếm hồ sơ đang ở trạng thái nguồn mà còn thiếu trường; mức vẫn `SAFE`, hành động từ chối các hồ sơ đó đến khi trường được bổ sung.
- `affected` nêu chỗ thay đổi kéo tới, gồm chỗ phải xem lại và chỗ chỉ cần biết, theo [bảng luật lan](./docs/dynamic-core/mang-tri-thuc/BANG_LUAT_LAN.md); `unseen` nêu chỗ lõi không nhìn thấy; cả hai chỉ để tham khảo, không chặn áp dụng.

### Áp dụng

`POST /api/v1/models/apply?base=N&accept=<mức>` (ADMIN) chạy khi `base` đúng phiên bản đang chạy, mức rủi ro không vượt `accept` và không có dòng vi phạm.
Từng bước được ghi vào `engine.apply_step`:

1. `RENAME_FIELD`: đổi tên cột theo `renamed_from`, cùng ràng buộc và chỉ mục mang tên trường.
2. `CHANGE_SCHEMA`: pgschema đưa schema `m_<tên mô hình>` về trạng thái đích, gồm bảng, cột hệ thống, ràng buộc `CHECK`, chỉ mục và quyền đọc của `report_ro`.
3. `DROP_FILES`: xóa dòng và đối tượng tệp đính kèm của thực thể bị bỏ khỏi mô hình.
4. `ENSURE_CLIENT`, `ENSURE_ROLE`, `ENSURE_UNIT`: client `dxos-m-<mô hình>`, vai của mô hình dưới client đó, và đơn vị là nhóm Keycloak.
5. `SAVE_VERSION`: lưu nội dung, mã băm và phiên bản luật của từng quy trình trong một giao dịch; từ đây phiên bản có hiệu lực.

Các bảo đảm:

- Bảo vệ dữ liệu nằm ở lõi: kế hoạch của pgschema có thao tác xóa bảng hoặc cột mà so sánh mô hình không có thì áp dụng dừng lại.
- Không có giao dịch chung giữa PostgreSQL, Keycloak, Flowable và SeaweedFS.
  Mỗi bước chạy lại được an toàn, nên áp dụng bị gián đoạn thì áp dụng lại để làm tiếp.
- Tệp không đổi vẫn được so với bảng và Keycloak thật: thứ bị mất thành thay đổi `REPAIR_*` (action `repair`), chạy bằng chính các bước trên và không tăng phiên bản; bảng hoặc cột thừa bị từ chối.
  Việc kiểm chỉ chạy khi xem kế hoạch hoặc áp dụng, không chạy lúc backend khởi động.
- `POST /api/v1/models/{model}/rollback` đi qua đúng đường này với nội dung phiên bản trước và ghi thành phiên bản mới.
- Lõi từ chối vai `ADMIN` của nền tảng, đổi `booking` hoặc bỏ quy trình khi thực thể còn hồ sơ đang xử lý, và xóa thực thể còn hồ sơ đang chạy quy trình.
- Các luật khác của quy trình đổi được khi còn hồ sơ đang xử lý: hồ sơ đó chạy nốt theo luật lúc được nộp, hồ sơ mới theo luật mới.
- Bỏ trường, vai hay đơn vị mà luật cũ của hồ sơ đang mở còn dùng bị từ chối.

### Giữ mô hình và áp dụng dở

- Mỗi mô hình có một khóa Postgres riêng cho lần áp dụng, nên các mô hình khác nhau áp dụng song song.
- Mô hình được giữ từ bước đầu đến khi registry nạp xong phiên bản mới: người dùng chưa vào được và `GET /api/v1/models` báo `held`.
- Một bước lỗi làm lần áp dụng dừng và mô hình vẫn bị giữ, kể cả sau khi backend khởi động lại, vì trạng thái suy ra từ `engine.apply_run`, nơi lưu tệp, các lần đổi tên và mức đã xác nhận.
- `POST /api/v1/models/{model}/resume` hoàn tất lần dở mà không cần tệp.
- `POST /api/v1/models/{model}/abandon` đưa các bảng về phiên bản đang chạy; cột và bảng mà lần dở đã thêm bị xóa cùng dữ liệu.
- `POST /api/v1/models/{model}/retire` làm mô hình chỉ đọc: ghi bị từ chối `409` (`MODEL_RETIRED`); `reopen` mở lại.
- `POST /api/v1/models/{model}/remove` chạy như một lần áp dụng loại `remove`, nên bước lỗi thì `resume` được.
  Lịch sử thay đổi và audit giữ nguyên.
  Áp dụng lại cùng tên thì mã hồ sơ và phiên bản đếm tiếp.
- Chạy thử một bản nháp dựng mô hình tạm `dxtrial_<mã>` ở schema riêng, không có client, vai hay tài khoản Keycloak.
  Registry tìm thấy nó theo tên nhưng không liệt kê, nên tác vụ nền và webhook bỏ qua.
  Lệnh gọi đóng một vai hoặc một người của vai (`TrialPeople`) đi thẳng vào `DataService` với người dùng giả lập có id và đơn vị riêng, chỉ có vai đó; lịch sử ghi vào bảng riêng, không vào chuỗi hash.
  Bản tạm bị xóa khi kết thúc, hết hạn hoặc khi backend khởi động lại.
- Lúc khởi động và sau mỗi lần áp dụng, registry đọc phiên bản mới nhất của từng mô hình bằng bộ kiểm hiện hành.
  Phiên bản vi phạm một luật được siết thêm mà bỏ phần vi phạm vẫn an toàn thì mô hình chạy với phần đó bị bỏ và `GET /api/v1/models` ghi `warnings`; không bỏ được thì mô hình bị loại khỏi hoạt động, ghi `leftOut` kèm `problems`, các yêu cầu dữ liệu của nó trả 409 và số đo `dxos_models_left_out` đếm nó.

### Vai và đơn vị

- Vai của mỗi mô hình nằm trong client riêng, nên hai mô hình dùng cùng tên vai không va nhau.
- Vai bỏ khỏi tệp mô hình vẫn còn ở client cùng người giữ nhưng không cho quyền gì, vì quyền chỉ theo vai mà mô hình đang khai báo; khai báo lại thì kế hoạch hỏi xác nhận, và xóa hẳn vai hay client làm tay ở Keycloak.
- Đơn vị là cơ cấu tổ chức nên mọi mô hình dùng cùng nhóm Keycloak theo tên; đơn vị chỉ cho phạm vi dòng, còn quyền làm gì do vai của từng mô hình quyết định.

### Tệp mô hình lúc khởi động

`ModelBootstrap` áp dụng các tệp ở `ENGINE_MODEL_FILE` (tên cách nhau bởi dấu phẩy, tìm trong `ENGINE_MODEL_DIR`) khi backend khởi động, trên một luồng riêng chờ Keycloak một lần, lần lượt từng tệp, với người thực hiện `bootstrap`.
Chỉ tệp chưa từng áp dụng, có kế hoạch an toàn và không có lần áp dụng dở mới được áp dụng; tệp lỗi không chặn tệp sau.

## 5. Một yêu cầu đi qua API chung

![Đường đi của một yêu cầu: Client gọi APISIX, dx-engine kiểm token, quyền và quy tắc, rồi ghi PostgreSQL và khởi động quy trình Flowable trong cùng một giao dịch](website/docs/images/vi/request-path.png)

- **Tên và truy vấn:** tên bảng và cột chỉ lấy từ mô hình đã kiểm, giá trị luôn đi qua tham số; tên trường hay toán tử không có trong mô hình bị từ chối (400).
- **Quyền:** các phạm vi của những vai người gọi có được hợp lại: `all` và `read` chạm mọi dòng, `own` chạm dòng do người gọi tạo, `unit` chạm dòng thuộc đơn vị của người gọi, `assigned` chạm dòng giao cho người gọi.
  Thực thể con (`owner_via`) xét các phạm vi này trên bản ghi cha, qua nhiều cấp, và không gắn được vào bản ghi cha ngoài tầm với (403).
  Thực thể con không có quy trình bị khóa khi bản ghi cha đã ở trạng thái cuối (409), trừ việc thêm mới ở thực thể khai `after_close: add`.
- **Quy tắc:** bắt buộc, duy nhất, lựa chọn, `min`, `max` và `pattern` vừa được API kiểm để báo lỗi theo từng trường, vừa là ràng buộc trong cơ sở dữ liệu.
  `required_when` chỉ kiểm ở API, trên hồ sơ sau khi gộp giá trị mới vào bản ghi hiện có.
- **Mã hồ sơ:** trường `code` nhận số từ `engine.record_counter` trong giao dịch tạo hồ sơ, nên hai hồ sơ không trùng mã và hồ sơ lỗi không làm mất số; lần áp dụng điền mã cho hồ sơ có sẵn khi một trường `code` mới được thêm.
- **Gửi lại:** tạo hồ sơ và hành động nhận header `Idempotency-Key`, ghi vào `engine.idempotency` cùng giao dịch với việc làm; hai yêu cầu cùng khóa chạy cùng lúc chỉ làm một lần, và khóa giữ 24 giờ.
- **Tài liệu API:** `GET /api/v1/meta/models/{model}/openapi` sinh OpenAPI của mô hình đang chạy ngay lúc gọi, nên luôn khớp tệp mô hình; người có vai của mô hình đọc được.

## 6. Quy trình và trạng thái

Trạng thái của hồ sơ chỉ đổi qua quy trình.

- Flowable chạy nhúng, dùng chung nguồn dữ liệu và giao dịch Spring; bảng của nó nằm ở schema `engine`.
- Họ mẫu quy trình (`approval`, `work_item`, `reservation`) khai báo trạng thái và hành động; một thực thể có thể ghi đè từng cái, hoặc tự khai báo `states` và `actions` không cần họ mẫu.
  Quy trình sinh từ khai báo lúc áp dụng; lõi không nạp tệp BPMN tự viết.
- Quy tắc chung của mọi họ mẫu: vai và quyền của người làm, người tạo không tự quyết định, lý do khi từ chối hoặc trả lại, rút lại giữ bản ghi.
- Họ `reservation` kiểm khi tạo và sửa: khung giờ hợp lệ và số lượt chạy cùng lúc không vượt sức chứa; dòng tài nguyên bị khóa đến hết giao dịch.
- API chung từ chối mọi yêu cầu có cột `status` (403).
  `POST .../{id}/actions/{action}` kiểm người được làm và trạng thái đầu, hoàn tất tác vụ, rồi bước kế của quy trình ghi trạng thái mới.
- Hồ sơ đã giao thì chỉ người được giao thực hiện được hành động của vai xử lý.
- Hành động có thể kèm `when`, so một trường với một giá trị trên bản ghi đã khóa; chưa đạt thì bị từ chối 409 với `data.reason` là `CONDITION_NOT_MET`, và giá trị trống không đạt.
- Hành động sai trạng thái bị từ chối (409); lỗi sau bước quy trình làm cả hồ sơ, quy trình lẫn dòng lịch sử quay về như cũ.
- Hạn xử lý lưu ở cột `handle_by` khi hồ sơ chờ người xử lý; `overdue` được tính khi đọc.
- `GET /api/v1/models/{model}/data-catalog` (ADMIN) mô tả dữ liệu của mô hình đang chạy: trường, vai được truy cập, số dòng, liên kết giữa các thực thể, nơi dữ liệu đi vào và đi ra.

## 7. Sự kiện và hành động sau quyết định

- Bảng `engine.outbox` nhận thông điệp trong giao dịch của thay đổi; `OutboxDispatcher` giao sau khi giao dịch xong, thử lại với thời gian chờ tăng dần, mỗi khóa một thông điệp.
  ADMIN xem thông điệp theo trạng thái và thử lại thông điệp chưa gửi; thông điệp đã gửi bị xóa sau 30 ngày.
- Hành động hoàn tất của khối `after:` đi qua outbox; hiện có `add_to_group` và `remove_from_group` của Keycloak.
- Hồ sơ quá hạn ghi một dòng lịch sử cho mỗi hạn, và dòng `due_soon` trước hạn một khoảng `ENGINE_DUE_SOON_BEFORE`.
  Mỗi mức của `escalate` đến hạn ghi một dòng `escalated`, gửi webhook và đưa hồ sơ vào Hộp việc của vai nhận, không đổi trạng thái hay người giữ hồ sơ.
- Hành động khai `check: <tên đích>` hỏi đích đó trước khi trạng thái đổi, trong giao dịch giữ khóa hồ sơ; đích từ chối hoặc không trả lời theo `on_error` thì hồ sơ giữ nguyên và dòng `check_denied` hoặc `check_unavailable` được ghi.
- Khi mô hình có đích webhook (khóa `webhook` hoặc `DXOS_WEBHOOK_URL`), mỗi dòng lịch sử có thêm một thông điệp `record.event` trong outbox cùng giao dịch, gửi kèm chữ ký và giao theo thứ tự trong một hồ sơ.
  Việc áp dụng mô hình và thay đổi tài khoản đi qua chủ đề `admin.event`; bên nhận lỡ tin kéo lại bằng `GET /api/v1/events`.
  Cấu trúc thông điệp, chữ ký, thử lại và đích dạng `chat` ở [`docs/03_integrate/INTEGRATIONS.md`](./docs/03_integrate/INTEGRATIONS.md).

## 8. Tệp đính kèm và mẫu in

- Trường kiểu `file` gắn tệp: byte ở SeaweedFS, siêu dữ liệu ở `engine.attachment`, quét ClamAV, quyền theo quyền của bản ghi, phần mở rộng và số tệp mỗi hồ sơ theo cấu hình.
- Khi tệp hoặc hồ sơ bị gỡ, đối tượng trong kho bị xóa qua thông điệp `file.delete` sau một khoảng trễ, để bản sao lưu luôn có đủ tệp của mọi dòng trong bản dump.
- Khối `documents` của thực thể là các mẫu in có cấu trúc, kiểm khi đọc mô hình: chỗ trống chỉ gồm trường của thực thể và cột của hồ sơ.
  In một hồ sơ đi qua quyền đọc của hồ sơ, ghi `audit_log` rồi trả PDF dàn bằng Apache PDFBox với phông Noto Sans nhúng; mẫu không có điều kiện, vòng lặp hay biểu thức, nên không có gì để chạy.

## 9. Quản trị người dùng và nhật ký

- Quản lý tài khoản (ADMIN) đi qua Admin API của Keycloak bằng tài khoản dịch vụ `dxos-backend-admin`; Keycloak vẫn giữ tài khoản, mật khẩu và vai.
- Chỉ gán được vai và đơn vị mà một mô hình đang chạy khai báo (404 với cái khác); vai `ADMIN` của nền tảng không có đường nào qua API này, và ADMIN không khóa được chính mình (409).
- Mật khẩu tạm do hệ thống sinh, trả về một lần và phải đổi ở lần đăng nhập đầu; không ghi vào log hay audit.
- Mỗi thay đổi tài khoản thành công và mỗi lần áp dụng, quay về, tiếp tục hay hủy bỏ mô hình ghi một bản ghi `audit_log` kèm người thực hiện lấy từ token; ghi audit lỗi chỉ để lại dòng log, thay đổi vẫn thành công.
  `GET /api/v1/audit-logs` lọc được theo đối tượng (`targetType`, `targetId`).
- Thay đổi làm thẳng ở Keycloak Admin Console không đi qua đây; sự kiện quản trị của Keycloak (giữ 90 ngày) là nơi tra cứu.
- Các hành động ghi và cách tra cứu ở [`docs/04_operate/MONITORING.md`](./docs/04_operate/MONITORING.md).

## 10. Toàn vẹn và phục hồi

- **Lịch sử chống sửa:** các dòng `engine.record_event` nối thành một chuỗi hash, trong đó dòng mới chỉ băm hành động, đối tượng, trạng thái, thời điểm, mã người thực hiện và dấu Agent soạn sẵn, còn tên, ghi chú và chi tiết nằm ngoài chuỗi; mỗi giờ backend ghi một điểm neo vào kho đối tượng, ngoài Postgres.
  `dxos history verify` hay `GET /api/v1/history/verify` (ADMIN) tính lại chuỗi và so với các điểm neo.
  Chuỗi phát hiện chứ không ngăn việc sửa; bên nhận webhook giữ `hash` của tin đã nhận thì có thêm một điểm neo ngoài máy chủ (`examples/history-witness`).
- **Hồ dữ liệu:** `dxos archive` xuất hồ sơ đã tới trạng thái cuối và lịch sử của chúng ra Parquet kèm `manifest.json` ghi số dòng và sha256, vào một thư mục hoặc (`--store`) vào bucket riêng của SeaweedFS.
  `dxos archive schedule install` đặt lịch hằng ngày cho hồ sơ đã đóng quá `ARCHIVE_AFTER_DAYS`.
- **Tự phục hồi:** mọi service chạy lâu có `restart: unless-stopped`; `dxos reconcile` đưa stack về đúng khai báo và chạy mỗi phút bằng systemd user timer.
- **GitOps:** `dxos gitops` kéo theo chu kỳ hạ tầng (`deploy/`, cấu hình cổng vào, tag image) từ một kho DX-OS và các tệp mô hình từ một kho của người triển khai, xác minh chữ ký commit nếu bật, rồi báo lệch, chờ duyệt hoặc tự áp dụng.
  Nâng cấp hạ tầng đi qua `install.sh --upgrade` và `update.sh`.
- **Sao lưu:** `deploy/backup.sh` chụp bản sao lưu mã hóa của Postgres và kho tệp; `verify` nạp bản dump vào Postgres tạm và kiểm mọi tệp đính kèm đều có.
- Cách dùng từng việc ở [`docs/04_operate/OPERATIONS.md`](./docs/04_operate/OPERATIONS.md) và [`docs/03_integrate/INTEGRATIONS.md`](./docs/03_integrate/INTEGRATIONS.md).

## 11. Dữ liệu

| Schema | Nội dung |
|---|---|
| `engine` | Phiên bản mô hình, lịch sử áp dụng, dòng lịch sử của bản ghi, bảng của Flowable |
| `m_<mô hình>` | Bảng nghiệp vụ sinh từ mô hình |
| `public` (bảng `audit_log`) | Nhật ký truy cập, thao tác quản trị và lượt đọc của Agent |
| `monitor` | Dữ liệu của màn hình giám sát |
| `keycloak` (cơ sở dữ liệu riêng) | Tài khoản, vai, phiên |

Flowable đặt `search_path` của kết nối nó dùng về `engine` và không trả lại, nên truy vấn vào bảng ngoài `engine` luôn ghi rõ schema.

- **Ghi và đọc:** dịch vụ lõi là kết nối ghi duy nhất vào dữ liệu nghiệp vụ.
  Vai `report_ro` chỉ đọc, thấy mọi dòng của mọi bảng nghiệp vụ và không áp quyền `own`, `unit`, `assigned` của người xem, nên chỉ cấp cho công cụ báo cáo của người vận hành; cách kết nối ở [`docs/03_integrate/REPORTING.md`](./docs/03_integrate/REPORTING.md).
- **Số liệu theo quyền:** các API dưới đây dùng cùng dòng và bộ lọc với danh sách, nên quyền theo dòng được áp dụng; công cụ báo cáo cần quyền theo dòng dùng chúng thay cho `report_ro`.
  - `GET /api/v1/data/{model}/{entity}/stats`: số liệu tổng quan.
  - `.../report`: nhóm theo một trường và tính đếm, tổng, trung bình, nhỏ nhất, lớn nhất trên trường số; tên trường và phép tính được kiểm theo mô hình nên không phần nào của yêu cầu thành SQL.
  - `.../quality` (ADMIN, chỉ nhận số đếm): độ điền, thiếu theo điều kiện, kiểm lại ràng buộc, độ mới.
- **Phả hệ:** `GET /api/v1/models/{model}/data-lineage` dựng từ tệp mô hình, với mỗi trường: nơi giá trị đi vào, mọi chỗ trong mô hình dùng nó và nơi nó đi ra.
  Lõi giữ nguyên giá trị đã nhập nên phả hệ không có bước biến đổi nào.

## 12. Triển khai

- Compose chạy lõi (`postgres`, `keycloak`, `seaweedfs`, `backend`, `apisix`), dịch vụ soạn mô hình `authoring` và Tầng 2 (`frontend`, `portal`, `monitor`, `assistant-control`); `clamav` chạy với profile `av`, có sẵn trong cấu hình mặc định.
- `dxos start --core` chỉ chạy lõi: không có Tầng 2, kể cả trợ lý, và gateway không có route của nó.
  Keycloak Admin Console mặc định không mở ra gateway.
- Gateway kiểm token cho mọi route API; các route không kiểm token nằm trong danh sách công khai kiểm bởi `e2e/api/check_routes.py`.
- `dxos start <tệp>...` đưa các tệp mô hình vào qua `deploy/model/` và in kết quả của `ModelBootstrap` cho từng tệp.
- Dịch vụ [`assistant/`](./assistant/README.md) đề xuất giá trị trường, đọc và ghi qua API Core bằng phiên đăng nhập của người dùng.
  Mô hình của nó là bộ phân loại hồ sơ tiếng Việt do đội tự huấn luyện ([`tools/classifier/`](./tools/classifier/README.md)), suy luận ngay trong tiến trình trên CPU với trọng số đóng gói trong image.
  Nó có SQLite riêng và không truy cập cơ sở dữ liệu nghiệp vụ.
  Nó chạy trên network nội bộ không có đường ra Internet.
  Core kiểm quyền cùng `modelVersion` và `version` trong giao dịch ghi.
- Dịch vụ [`authoring/`](./authoring/README.md) soạn tệp mô hình bằng AI, qua MCP cho Agent của người dùng hoặc qua ô hội thoại của Console: đổi token của quản trị viên rồi gọi các API soạn của lõi, không giữ dữ liệu và không áp dụng được.
- Dịch vụ AI của ô hội thoại và của lượt rà bản nháp do người triển khai cấu hình; chỉ dịch vụ soạn gọi ra đó, lõi không gọi mô hình nào mà chỉ lưu cảnh báo kèm hash của nội dung đã rà.
- Agent của người dùng nối vào dịch vụ này qua MCP ở `/mcp` và đăng nhập tại Keycloak; token của Agent chỉ gọi được dịch vụ này.
  Ai cũng có công cụ đọc hồ sơ, thêm công cụ soạn sẵn việc khi đã đồng ý quyền đó lúc đăng nhập; chỉ quản trị viên có thêm công cụ soạn mô hình.
  Mỗi nhóm công cụ đổi token qua một client riêng, và lõi chặn theo client: nhóm soạn không đọc được hồ sơ, nhóm hồ sơ không ghi hồ sơ, và chỉ đọc, soạn sẵn ở những loại mà mô hình mở bằng `ai.agents`.
  Phiên của Agent do Keycloak giữ; mỗi người xem và thu hồi phiên của mình, quản trị viên của mọi người, qua API của lõi, và dịch vụ từ chối phiên đã thu hồi ngay ở yêu cầu kế tiếp.
  Nó ở network riêng, tới được lõi, Keycloak và cổng vào, và có đường ra ngoài stack.
- Chi tiết vận hành ở [`docs/04_operate/OPERATIONS.md`](./docs/04_operate/OPERATIONS.md), log và audit ở [`docs/04_operate/MONITORING.md`](./docs/04_operate/MONITORING.md), webhook và lịch sử chống sửa ở [`docs/03_integrate/INTEGRATIONS.md`](./docs/03_integrate/INTEGRATIONS.md).

Đường đi của một bản nháp mô hình soạn bằng AI:

![Đường đi của một bản nháp: Agent hoặc quản trị viên gọi dịch vụ soạn, dịch vụ soạn hỏi dịch vụ AI, đổi token ở Keycloak và lưu bản nháp ở dx-engine; quản trị viên xem lại rồi áp dụng](website/docs/images/vi/authoring-path.png)

## 13. Dịch vụ nền và nguyên lý kỹ thuật

| Dịch vụ nền | Đáp ứng |
|---|---|
| Định danh và SSO | Keycloak; vai sinh từ mô hình, quản trị người dùng ở bảng điều khiển |
| Cổng API | APISIX kiểm token, giới hạn tốc độ, định tuyến |
| Dữ liệu có cấu trúc | PostgreSQL; schema và ràng buộc sinh từ mô hình |
| Dữ liệu phi cấu trúc | SeaweedFS và quét ClamAV, gắn vào trường `file` |
| Động cơ luồng công việc | Flowable nhúng; họ mẫu `approval`, `work_item`, `reservation` |
| Lõi không có giao diện | `dx-engine` chỉ phục vụ API; giao diện thuộc Tầng 2 |

| Nguyên lý kỹ thuật | Đáp ứng |
|---|---|
| Phân tách theo vòng đời dữ liệu, đẩy lịch sử xuống hồ dữ liệu | `dxos archive --store` ghi hồ sơ đã đóng ra Parquet kèm manifest và hash, đặt lịch hằng ngày (mục 10) |
| Hội tụ dữ liệu hành chính (IT) và vận hành (OT) | Chương trình giả lập thiết bị tạo hồ sơ sự cố qua API (`examples/itot-simulator`), cùng quy trình, quyền và lịch sử với hồ sơ hành chính |
| Quản trị dữ liệu, phả hệ và nguồn gốc | Tệp mô hình là danh mục dữ liệu; danh mục, số đo chất lượng và phả hệ từng trường đọc từ đó (mục 11); lịch sử hồ sơ chống sửa |
| Zero-Trust, GitOps, kiểm dịch mã độc, tự phục hồi | Token kiểm ở gateway và backend; ClamAV từ chối tệp khi chưa quét được; `dxos gitops` kéo hạ tầng và mô hình từ git; `dxos reconcile` và `restart: unless-stopped` |

## 14. Quyết định đã chốt

Mỗi quyết định ghi theo mẫu: bối cảnh, phương án, quyết định, hệ quả.
Lý do chọn từng công cụ ở [trang thành phần](https://khuongspring.github.io/DX-OS/docs/dependencies); mục này chỉ ghi các quyết định về cấu trúc.

### QĐ-1: API chung đọc mô hình lúc chạy

- **Bối cảnh:** lõi phải phục vụ nhiều nghiệp vụ mà không biết trước thực thể nào, và đổi mô hình khi hệ thống đang chạy.
- **Phương án:** sinh mã cho từng thực thể; dùng một nền dựng backend từ bảng có sẵn (Supabase, Strapi, Directus); một API chung đọc mô hình lúc chạy.
- **Quyết định:** API chung đọc mô hình đang chạy rồi mới dựng truy vấn.
- **Hệ quả:** không có mã sinh ra để bảo trì, và đổi thực thể chỉ cần đổi mô hình; đổi lại, việc chống chèn SQL, quyền theo dòng và hiệu năng nằm trong mã tự viết (mục 5).

### QĐ-2: Một PostgreSQL cho dữ liệu, lịch sử, hàng đợi và quy trình

- **Bối cảnh:** ghi một hồ sơ, đổi trạng thái và ghi sự kiện phải thành công hoặc hỏng cùng nhau.
- **Phương án:** mỗi thành phần một kho riêng; một cơ sở dữ liệu cho tất cả.
- **Quyết định:** một PostgreSQL, mỗi mô hình một schema, Flowable dùng chung (mục 11); Keycloak giữ cơ sở dữ liệu riêng.
- **Hệ quả:** một giao dịch bao trùm cả ba việc; đổi lại, PostgreSQL là điểm lỗi đơn, và sao lưu phải chụp cả dữ liệu lẫn kho tệp (mục 10).

### QĐ-3: Flowable nhúng, BPMN sinh từ khai báo

- **Bối cảnh:** người triển khai cần quy trình duyệt mà không viết BPMN, và quy trình không được đi vòng quy tắc của lõi.
- **Phương án:** trình thiết kế BPMN kéo thả; nạp tệp BPMN tự viết; họ mẫu có tham số hoặc `states` và `actions` khai báo.
- **Quyết định:** Flowable chạy nhúng trong `dx-engine`; lõi sinh BPMN từ họ mẫu hoặc từ khai báo (mục 6).
- **Hệ quả:** mọi quy trình chịu cùng bộ quy tắc bất biến; đổi lại, không nạp được BPMN tự viết và không có trình kéo thả.

### QĐ-4: Áp dụng mô hình theo kế hoạch có thứ tự, không giao dịch chung

- **Bối cảnh:** một lần đổi mô hình chạm PostgreSQL, Keycloak, Flowable và SeaweedFS, mà bốn thành phần không chung một giao dịch.
- **Phương án:** một giao dịch phân tán; đổi tay từng thành phần; xem trước một kế hoạch rồi chạy từng bước.
- **Quyết định:** xem trước, rồi áp dụng từng bước ghi vào `engine.apply_step`, mỗi bước chạy lại được an toàn (mục 4).
- **Hệ quả:** lần áp dụng dừng giữa chừng thì lõi giữ mô hình, và quản trị viên chọn tiếp tục hoặc hủy bỏ; lõi không tự thử lại và không tự quay lui.

### QĐ-5: Trục sự kiện bằng bảng outbox, không có message broker

- **Bối cảnh:** hệ thống ngoài cần biết hồ sơ đổi, mà việc gửi không được làm hỏng hay chặn thay đổi.
- **Phương án:** một message broker; gọi thẳng hệ thống ngoài trong giao dịch; ghi sự kiện vào bảng cùng giao dịch rồi gửi sau.
- **Quyết định:** bảng `engine.outbox` trong PostgreSQL, gửi webhook có chữ ký, thử lại khi bên nhận lỗi, và API kéo sự kiện theo `eventId` (mục 7).
- **Hệ quả:** không mất sự kiện khi bên nhận lỗi; đổi lại, giao ít nhất một lần nên bên nhận phải khử trùng theo `eventId`.

### QĐ-6: Vai theo từng mô hình, đơn vị dùng chung

- **Bối cảnh:** hai mô hình có thể dùng cùng tên vai, còn đơn vị là cơ cấu tổ chức chung của cả hệ thống.
- **Phương án:** vai và đơn vị cùng chung toàn hệ thống; cả hai riêng từng mô hình; vai riêng từng mô hình, đơn vị chung.
- **Quyết định:** vai của mỗi mô hình nằm trong client `dxos-m-<mô hình>`; đơn vị là nhóm Keycloak theo tên, chỉ cho phạm vi dòng (mục 3 và 4).
- **Hệ quả:** hai mô hình dùng cùng tên vai không va nhau; đổi vai hay đơn vị có hiệu lực sau tối đa khoảng 5 phút vì đọc từ token đã ký; kế hoạch áp dụng ghi "Dùng chung đơn vị" khi đơn vị đã có ở mô hình khác, và Console nhắc khi người giữ vai chỉ thấy hồ sơ của đơn vị mình chưa thuộc đơn vị nào mô hình khai.

### QĐ-7: Lịch sử chống sửa bằng chuỗi hash và điểm neo ngoài cơ sở dữ liệu

- **Bối cảnh:** lịch sử hồ sơ phải cho thấy khi bị sửa, kể cả bởi người có quyền trên cơ sở dữ liệu.
- **Phương án:** chặn mọi quyền sửa; nối các dòng thành một chuỗi hash; chuỗi hash cộng điểm neo lưu ở nơi khác.
- **Quyết định:** các dòng `engine.record_event` nối thành chuỗi hash, và mỗi giờ lõi ghi một điểm neo vào kho đối tượng, ngoài PostgreSQL (mục 10).
- **Hệ quả:** chuỗi phát hiện chứ không ngăn việc sửa; bên nhận webhook giữ `hash` của tin đã nhận thì có thêm một điểm neo ngoài máy chủ.
- Dòng phiên bản 2 không cam kết tên, ghi chú và chi tiết, nên các trường đó sửa hoặc xóa được mà chuỗi vẫn nguyên và việc sửa chúng không bị phát hiện; dòng phiên bản 1 đã phát hành giữ cam kết đầy đủ.

### QĐ-8: Thành phần nguồn mở dùng nguyên bản, giấy phép OSI

- **Bối cảnh:** sản phẩm phải là nguồn mở, và lõi không được phụ thuộc vào một nhà cung cấp.
- **Phương án:** viết lại các thành phần; sửa hoặc vá mã thượng nguồn; dùng nguyên bản và cấu hình.
- **Quyết định:** image chính thức ghim tag và digest, không sửa mã thượng nguồn, giấy phép thuộc danh sách OSI hoặc là ngoại lệ có nêu lý do, và được máy kiểm ở mỗi pull request.
- **Hệ quả:** thay một thành phần là đổi cấu hình hoặc địa chỉ; đổi lại, phần dự án cần mà thượng nguồn không có phải tự viết ở lớp nối.

### QĐ-9: Bộ phân loại tại chỗ cho đề xuất một trường

- **Bối cảnh:** trợ lý cần gợi ý một nhãn trong tập giá trị mà nghiệp vụ cho phép và đưa ra căn cứ từ hồ sơ để cán bộ kiểm.
- **Phương án:** dò từ khóa, chạy mô hình ngôn ngữ tổng quát qua dịch vụ suy luận, hoặc huấn luyện một bộ phân loại nhỏ cho từng nhiệm vụ.
- **Quyết định:** chạy bộ phân loại hồi quy logistic tự huấn luyện trong trợ lý Node.js ở Tầng 2.
  API Core vẫn quyết định quyền và phiên bản lúc ghi.
- **Hệ quả:** trọng số nhỏ, có thể tái tạo từ dữ liệu được mô tả và so sánh với dò từ khóa ở cùng độ phủ.
  Một nghiệp vụ mới cần nhãn, dữ liệu và kiểm định riêng.
  Các đề xuất yếu bị từ chối theo ngưỡng và quyết định lưu thuộc người có thẩm quyền.
  [Thiết kế và kết quả đo](./docs/02_build/AI.md)

### QĐ-10: Soạn mô hình bằng AI qua bản nháp do người áp dụng

- **Bối cảnh:** người dùng thường không muốn viết YAML, và người không viết được thì cũng khó đọc YAML để kiểm.
- **Phương án:** gộp vào trợ lý; để AI áp dụng thẳng; dịch vụ soạn riêng chỉ lưu bản nháp.
- **Quyết định:** dịch vụ `authoring` riêng phục vụ MCP và ô hội thoại, chỉ được đọc, kiểm tệp và lưu nháp; lõi từ chối mọi API khác từ client của nó, không gọi mô hình ngôn ngữ, và người xem lại rồi áp dụng.
- **Hệ quả:** tắt dịch vụ thì nền tảng chạy như cũ.
  Dịch vụ AI do người triển khai chọn và không đi kèm sản phẩm.
  Ai đưa terminal hoặc mật khẩu quản trị cho Agent thì Agent đi vòng được ranh giới này.
  [Dịch vụ soạn mô hình](./authoring/README.md)

### QĐ-11: Agent luôn có người chủ, không ghi hồ sơ

- **Bối cảnh:** nhân viên muốn hỏi Agent của mình về hồ sơ đang xử lý và nhờ nó soạn trước, nhưng nội dung hồ sơ do người khác viết có thể chứa lời dụ Agent.
- **Phương án:** Agent là một tài khoản riêng mang vai; Agent ghi thay người bằng tài khoản của họ; Agent của từng người đọc và soạn sẵn, người bấm.
- **Quyết định:** Agent dùng quyền của người chủ để đọc và soạn sẵn; bản soạn sẵn nằm riêng, và chỉ vào hồ sơ khi người chủ tự bấm.
  Loại hồ sơ mặc định đóng, mở bằng `ai.agents` trong tệp mô hình, và lõi là nơi chặn.
- **Hệ quả:** mọi lần đọc và soạn có người chịu trách nhiệm trong nhật ký; lịch sử hồ sơ ghi người bấm, kèm dấu Agent soạn sẵn.
  Nội dung đã đọc nằm ở dịch vụ AI mà người chủ dùng, ngoài tầm kiểm soát của DX-OS.
