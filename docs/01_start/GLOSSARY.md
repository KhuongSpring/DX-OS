# Thuật ngữ

Các từ dùng trong tài liệu và giao diện của DX-OS.
Mỗi từ được giải thích trong một hoặc hai dòng, kèm tài liệu để đọc kỹ hơn.

## 1. Sản phẩm và kiến trúc

| Thuật ngữ | Nghĩa | Xem thêm |
|---|---|---|
| DX-OS | Lõi dynamic nguồn mở cho hệ thống hồ sơ có quy trình: khai báo nghiệp vụ trong một tệp mô hình, lõi dựng phần còn lại | [`README.md`](../../README.md) |
| Lõi, Tầng 1 | Phần chạy ngầm, không có giao diện, chỉ có API: định danh, cổng API, dữ liệu, quy trình, lịch sử, sự kiện | [`ARCHITECTURE.md`](../../ARCHITECTURE.md#1-ba-tầng) |
| Ứng dụng, Tầng 2 | Giao diện web, bảng điều khiển, portal, màn hình giám sát và lệnh `dxos`, dựng từ dữ liệu của lõi và gọi lõi qua cổng API | [`ARCHITECTURE.md`](../../ARCHITECTURE.md#1-ba-tầng) |
| Mô hình, Tầng 3 | Các tệp mô tả nghiệp vụ; thêm một nghiệp vụ mới là thêm một tệp, không viết mã | [`MODEL.md`](../02_build/MODEL.md) |
| Headless | Không có giao diện: lõi chỉ phục vụ API cho ứng dụng tầng trên | [`ARCHITECTURE.md`](../../ARCHITECTURE.md) |
| Cổng API, APISIX | Cổng duy nhất mở ra ngoài: kiểm token ở biên, giới hạn tốc độ, định tuyến đến web, API, Keycloak và giám sát | [`ARCHITECTURE.md`](../../ARCHITECTURE.md#3-định-danh-và-token) |
| `dx-engine` | Dịch vụ lõi chạy được: phần điều khiển, API chung và Flowable nhúng | [`ARCHITECTURE.md`](../../ARCHITECTURE.md#2-module-backend) |
| `dx-model` | Module đọc và kiểm tra tệp mô hình, báo lỗi theo dòng và cột; không phụ thuộc Spring | [`ARCHITECTURE.md`](../../ARCHITECTURE.md#2-module-backend) |
| `dx-core` | Thư viện dùng chung của backend: bảo mật, audit, lưu trữ, quét tệp, client Keycloak | [`ARCHITECTURE.md`](../../ARCHITECTURE.md#2-module-backend) |
| `dx-monitor` | Dịch vụ giám sát chạy riêng, không phụ thuộc các module còn lại | [`docs/04_operate/MONITORING.md`](../04_operate/MONITORING.md) |
| Bảng điều khiển | Trang `/console` của người triển khai (ADMIN): mô hình, mẫu có sẵn, soạn mô hình, bản nháp, xem kế hoạch, áp dụng, tích hợp, người dùng, ứng dụng ngoài, danh mục dữ liệu, dự án | [`TESTING.md`](../04_operate/TESTING.md) |
| Portal | Trang `/portal/` liệt kê các địa chỉ và trạng thái dịch vụ | [`README.md`](../../README.md) |
| Chế độ chỉ lõi | `dxos start --core` chỉ chạy Tầng 1, không có ứng dụng web, portal, giám sát và trợ lý | [`OPERATIONS.md`](../04_operate/OPERATIONS.md#chế-độ-chỉ-lõi) |
| Điểm mở rộng | Chỗ để người dùng viết thêm dịch vụ, bên nhận webhook, giao diện riêng hay route riêng ở ngoài lõi | [`EXTENSIONS.md`](../03_integrate/EXTENSIONS.md) |

## 2. Tệp mô hình

| Thuật ngữ | Nghĩa | Xem thêm |
|---|---|---|
| Tệp mô hình | Một tệp YAML khai báo thực thể, trường, vai, quyền và quy trình của một nghiệp vụ | [`MODEL.md`](../02_build/MODEL.md) |
| Bản nháp mô hình | Tệp mô hình đã lưu để người xem lại rồi mới áp dụng | [`API.md`](../03_integrate/API.md) |
| Chạy thử | Dựng bản nháp thành bản tạm để gọi các thao tác của nó với một vai, hoặc một người của vai, trước khi áp dụng; bản tạm tự xóa | [`MODEL.md`](../02_build/MODEL.md#chạy-thử-và-kịch-bản-kiểm) |
| Kịch bản kiểm | Tệp Arazzo mô tả các bước gọi API của mô hình và điều kiện đạt của từng bước | [`MODEL.md`](../02_build/MODEL.md#kịch-bản-kiểm) |
| Agent soạn mô hình | Trợ lý AI trên máy của quản trị viên, nối qua chuẩn MCP để soạn và lưu bản nháp | [`OPERATIONS.md`](../04_operate/OPERATIONS.md#kết-nối-agent-soạn-mô-hình) |
| Agent của tôi | Trợ lý AI trên máy của một người, nối qua chuẩn MCP để đọc những hồ sơ người đó xem được và soạn sẵn việc cho người đó bấm, ở các loại hồ sơ mà mô hình mở | [`MODEL.md`](../02_build/MODEL.md#cho-agent-đọc-hồ-sơ) |
| Định dạng (`format`) | Số phiên bản của cú pháp tệp mô hình; lõi tự nâng tệp cũ trong bộ nhớ, và `dxos model upgrade` ghi ra tệp mới | [`MODEL.md`](../02_build/MODEL.md#nâng-định-dạng) |
| Loại hồ sơ (thực thể, khóa `entities`) | Một thứ nghiệp vụ cần lưu, như đề xuất mua sắm hay thiết bị; mỗi loại hồ sơ thành một bảng dữ liệu | [`MODEL.md`](../02_build/MODEL.md#trường-và-đơn-vị) |
| Trường | Một cột của loại hồ sơ, có kiểu (`text`, `number`, `date`, `choice`, `reference`, `file`...) và các ràng buộc | [`MODEL.md`](../02_build/MODEL.md#trường-và-đơn-vị) |
| Vai | Nhóm quyền của một người dùng trong một mô hình; vai của mô hình nằm ở client `dxos-m-<mô hình>` trong Keycloak | [`ARCHITECTURE.md`](../../ARCHITECTURE.md#3-định-danh-và-token) |
| `ADMIN` | Vai của nền tảng, không thuộc mô hình nào: dùng bảng điều khiển và quản trị người dùng | [`OPERATIONS.md`](../04_operate/OPERATIONS.md) |
| Đơn vị | Cơ cấu tổ chức, là một nhóm Keycloak dùng chung cho mọi mô hình; chỉ quyết định phạm vi dòng, không quyết định quyền làm gì | [`MODEL.md`](../02_build/MODEL.md#trường-và-đơn-vị) |
| Quyền theo dòng | Mức một vai được chạm tới bản ghi: `all` mọi dòng, `read` mọi dòng chỉ đọc, `own` dòng mình tạo, `unit` dòng của đơn vị mình, `assigned` dòng giao cho mình | [`MODEL.md`](../02_build/MODEL.md#quyền-theo-vai) |
| Mẫu có sẵn | Mô hình mẫu chọn được ngay ở bảng điều khiển, nằm ở `backend/dx-engine/src/main/resources/templates/` | [`MODEL.md`](../02_build/MODEL.md) |
| Mã hồ sơ | Trường `type: code` cho mỗi hồ sơ một mã ngắn không trùng, như `HS-2026-00007`, để đọc, in và tra | [`MODEL.md`](../02_build/MODEL.md#mã-hồ-sơ-đọc-được) |
| `required_when` | Khóa làm một trường chỉ bắt buộc khi một trường khác có giá trị nhất định | [`MODEL.md`](../02_build/MODEL.md#bắt-buộc-có-điều-kiện) |
| `valid_when` | Khóa chỉ nhận giá trị của một trường khi hồ sơ thỏa điều kiện, thường so với một trường khác | [`MODEL.md`](../02_build/MODEL.md#kiểm-chéo-giữa-các-trường) |
| `formula`, `rollup`, `copy` | Ba khóa làm một trường do máy chủ điền: tính từ trường khác, cộng từ hồ sơ con, hoặc chép một lần từ hồ sơ được tham chiếu | [`MODEL.md`](../02_build/MODEL.md#trường-hệ-thống-điền) |
| Khối `ui` | Phần của tệp mô hình chọn biểu tượng, nhóm menu, cột, nhóm biểu mẫu và lời gợi ý | [`MODEL.md`](../02_build/MODEL.md#giao-diện-ui) |
| Tài liệu in | Khóa `documents` khai báo mẫu giấy xác nhận, phiếu hay biên bản; mỗi hồ sơ thành một tệp PDF | [`MODEL.md`](../02_build/MODEL.md#tài-liệu-in) |

## 3. Quy trình

| Thuật ngữ | Nghĩa | Xem thêm |
|---|---|---|
| Họ mẫu | Quy trình viết sẵn, trong bảng điều khiển gọi là mẫu quy trình: `approval` (chuỗi duyệt), `work_item` (công việc cần xử lý), `reservation` (chiếm dụng tài nguyên theo khung giờ) | [`MODEL.md`](../02_build/MODEL.md#quy-trình) |
| Trạng thái | Chỗ một hồ sơ đang đứng trong quy trình; chỉ quy trình đổi được cột trạng thái | [`MODEL.md`](../02_build/MODEL.md#tự-khai-báo-hoặc-mở-rộng-quy-trình) |
| Hành động | Một bước chuyển trạng thái do một vai thực hiện, có thể cần lý do, trường bắt buộc hoặc điều kiện `when` | [`MODEL.md`](../02_build/MODEL.md#tự-khai-báo-hoặc-mở-rộng-quy-trình) |
| Trạng thái cuối | Trạng thái đóng hồ sơ: sau đó hồ sơ bị đóng băng và ghi ai quyết định, lúc nào | [`MODEL.md`](../02_build/MODEL.md#tự-khai-báo-hoặc-mở-rộng-quy-trình) |
| Hộp việc | Danh sách việc đang chờ của một người; tự làm mới khi hồ sơ đổi | [`TESTING.md`](../04_operate/TESTING.md#giao-diện-web) |
| Hạn xử lý | Thời gian một hồ sơ được xử lý (`deadline`); quá hạn thì ghi vào lịch sử và nhắc | [`MODEL.md`](../02_build/MODEL.md#quy-trình) |
| Lịch làm việc | Ngày làm, giờ làm và ngày nghỉ khai ở `calendars`; quy trình chọn một lịch bằng `calendar` để hạn xử lý chỉ đếm trong giờ làm | [`MODEL.md`](../02_build/MODEL.md#lịch-làm-việc) |
| Leo thang | Các mức báo tiếp cho vai khác khi hồ sơ quá hạn lâu; chỉ báo qua webhook và Hộp việc của vai nhận, không đổi trạng thái hay người giữ hồ sơ | [`MODEL.md`](../02_build/MODEL.md#quy-trình) |
| Hành động hoàn tất | Thao tác chạy sau khi hồ sơ đến một trạng thái cuối, như thêm người vào nhóm Keycloak; chạy sau giao dịch và thử lại nếu lỗi | [`MODEL.md`](../02_build/MODEL.md#hành-động-hoàn-tất) |
| `check` | Khóa của một hành động cho một dịch vụ riêng quyết định trước khi trạng thái đổi; bị từ chối thì trả 403 | [`MODEL.md`](../02_build/MODEL.md#tự-khai-báo-hoặc-mở-rộng-quy-trình) |
| Rút lại | Người nộp lấy lại hồ sơ ở các trạng thái khai trong `withdraw` | [`MODEL.md`](../02_build/MODEL.md#quy-trình) |
| Quy tắc bất biến | Các quy tắc nằm trong lõi mà mô hình không tắt được: chỉ quy trình đổi trạng thái, người tạo không tự duyệt, mỗi bước để lại lịch sử | [`dynamic-core/README.md`](../dynamic-core/README.md#quy-trình-chung) |
| Flowable | Động cơ quy trình nhúng trong `dx-engine`; BPMN do lõi sinh từ tệp mô hình | [`ARCHITECTURE.md`](../../ARCHITECTURE.md#6-quy-trình-và-trạng-thái) |

## 4. Đổi mô hình khi hệ thống đang chạy

| Thuật ngữ | Nghĩa | Xem thêm |
|---|---|---|
| Kế hoạch (`plan`) | Kết quả xem trước một lần đổi: những gì sẽ đổi (với hành động của quy trình, hành động nào và thuộc tính nào), mức rủi ro, dòng đang vi phạm, hồ sơ đã đóng được giữ nguyên (`closedRows`) và số hồ sơ đang chờ sẽ bị một `require` mới chặn (`impacts`), chỗ mà thay đổi kéo tới (`affected`) và chỗ lõi không nhìn thấy (`unseen`); chưa đổi gì | [`ARCHITECTURE.md`](../../ARCHITECTURE.md#4-áp-dụng-một-mô-hình) |
| Áp dụng (`apply`) | Đưa hệ thống về đúng tệp mô hình, từng bước một và ghi lại từng bước | [`ARCHITECTURE.md`](../../ARCHITECTURE.md#4-áp-dụng-một-mô-hình) |
| `SAFE`, `MIGRATION`, `LOSS` | Ba mức rủi ro của kế hoạch: áp dụng được ngay; cần chuyển dữ liệu (hồ sơ chưa đóng mà vi phạm thì dừng); mất dữ liệu nên cần xác nhận riêng | [`ARCHITECTURE.md`](../../ARCHITECTURE.md#4-áp-dụng-một-mô-hình) |
| Ngừng dùng | Mô hình vẫn đọc được nhưng không ghi, không xử lý, không nhận phiên bản mới và các tác vụ nền bỏ qua; mở lại thì dùng tiếp | [`MODEL.md`](../02_build/MODEL.md#ngừng-dùng-và-gỡ-mô-hình) |
| Áp dụng dở | Một bước lỗi làm lần áp dụng dừng; mô hình bị giữ cho tới khi quản trị viên chọn tiếp tục (`resume`) hoặc hủy bỏ (`abandon`) | [`ARCHITECTURE.md`](../../ARCHITECTURE.md#giữ-mô-hình-và-áp-dụng-dở) |
| Sửa chữa (`repair`) | Áp dụng lại tệp không đổi để dựng lại thứ bị mất ở bảng hay Keycloak, không tăng phiên bản | [`ARCHITECTURE.md`](../../ARCHITECTURE.md#4-áp-dụng-một-mô-hình) |
| Quay lui (`rollback`) | Áp lại nội dung phiên bản trước, ghi thành một phiên bản mới | [`ARCHITECTURE.md`](../../ARCHITECTURE.md#4-áp-dụng-một-mô-hình) |
| `renamed_from` | Khai báo tên cũ của một trường để đổi tên mà giữ nguyên dữ liệu | [`MODEL.md`](../02_build/MODEL.md#đổi-mô-hình-khi-đã-có-dữ-liệu) |
| `pgschema` | Công cụ nguồn mở so bảng với tệp mô hình và đổi bảng cho khớp; lõi lo đổi tên và chặn mất dữ liệu | [`ARCHITECTURE.md`](../../ARCHITECTURE.md#4-áp-dụng-một-mô-hình) |
| GitOps | `dxos gitops` kéo hạ tầng và tệp mô hình từ git theo chu kỳ, rồi báo lệch, chờ duyệt hoặc tự áp dụng | [`OPERATIONS.md`](../04_operate/OPERATIONS.md) |
| `dxos lint` | Kiểm tệp mô hình bằng đúng bộ đọc của backend, không cần hệ thống đang chạy | [`MODEL.md`](../02_build/MODEL.md#kiểm-tệp-trước-khi-áp-dụng) |

## 5. Dữ liệu và sự kiện

| Thuật ngữ | Nghĩa | Xem thêm |
|---|---|---|
| Lịch sử chống sửa | Các dòng lịch sử của hồ sơ nối thành một chuỗi hash; sửa phần bất biến của một dòng, xóa hay chèn một dòng thì `dxos history verify` chỉ ra dòng đầu tiên bị đổi; tên, ghi chú và chi tiết của dòng mới nằm ngoài chuỗi | [`INTEGRATIONS.md`](../03_integrate/INTEGRATIONS.md) |
| Điểm neo | Mỗi giờ lõi ghi mốc của chuỗi hash vào kho đối tượng, ngoài PostgreSQL, để so lại khi kiểm | [`ARCHITECTURE.md`](../../ARCHITECTURE.md#10-toàn-vẹn-và-phục-hồi) |
| Outbox | Bảng trong PostgreSQL giữ các sự kiện chờ gửi, để gửi lại khi bên nhận lỗi | [`INTEGRATIONS.md`](../03_integrate/INTEGRATIONS.md) |
| Webhook | Thông báo mỗi thay đổi của hồ sơ tới một địa chỉ web hoặc kênh chat, có chữ ký để bên nhận kiểm tra | [`EXTENSIONS.md`](../03_integrate/EXTENSIONS.md#bên-nhận-webhook) |
| `Idempotency-Key` | Header cho yêu cầu tạo hồ sơ hay hành động: gửi lại cùng khóa và cùng nội dung chỉ làm một lần | [`EXTENSIONS.md`](../03_integrate/EXTENSIONS.md#3-gọi-dữ-liệu-và-quy-trình) |
| Hồ dữ liệu | Kho Parquet trong SeaweedFS chứa hồ sơ đã đóng và lịch sử của chúng, kèm manifest và hash; đọc bằng DuckDB | [`ARCHITECTURE.md`](../../ARCHITECTURE.md#10-toàn-vẹn-và-phục-hồi) |
| Danh mục dữ liệu | Trang cho biết dữ liệu của mỗi mô hình nằm ở đâu, ai được xem, đi vào và đi ra đâu, và chất lượng ra sao | [`ARCHITECTURE.md`](../../ARCHITECTURE.md#11-dữ-liệu) |
| Phả hệ | Với mỗi trường: nơi giá trị đi vào, những chỗ trong mô hình dùng nó và nơi nó đi ra | [`ARCHITECTURE.md`](../../ARCHITECTURE.md#11-dữ-liệu) |
| `report_ro` | Vai PostgreSQL chỉ đọc cho công cụ báo cáo; thấy mọi dòng, không áp quyền theo dòng | [`REPORTING.md`](../03_integrate/REPORTING.md) |
| OpenAPI theo mô hình | Tài liệu API sinh ngay lúc gọi từ mô hình đang chạy, nên luôn khớp tệp mô hình | [`API.md`](../03_integrate/API.md) |

## 6. Đăng nhập, vận hành và giấy phép

| Thuật ngữ | Nghĩa | Xem thêm |
|---|---|---|
| Keycloak, realm `dxos` | Dịch vụ đăng nhập một lần; giữ tài khoản, mật khẩu và vai | [`ARCHITECTURE.md`](../../ARCHITECTURE.md#3-định-danh-và-token) |
| Dự án | Tên gom các mô hình và ứng dụng ngoài của một hệ thống tích hợp, để lọc và xem phạm vi ảnh hưởng; không cấp quyền và không cô lập dữ liệu | [`OPERATIONS.md`](../04_operate/OPERATIONS.md#dự-án) |
| Thành viên và quản trị viên dự án | Người nằm trong phạm vi của một dự án, và người ngoài đó quản lý được thành viên và vai của các mô hình trong dự án; không cần vai `ADMIN`, không cấp quyền dữ liệu | [`OPERATIONS.md`](../04_operate/OPERATIONS.md#dự-án) |
| Client | Một ứng dụng đăng ký với Keycloak: `dxos-web` cho web, `dxos-cli` cho lệnh, `dxos-m-<mô hình>` giữ vai của mô hình, `dxos-app-<tên>` cho ứng dụng ngoài | [`ARCHITECTURE.md`](../../ARCHITECTURE.md#3-định-danh-và-token) |
| Token máy | Token một ứng dụng ngoài lấy bằng mã bí mật của nó; tài khoản dịch vụ giữ đúng một vai của một mô hình | [`EXTENSIONS.md`](../03_integrate/EXTENSIONS.md#dịch-vụ-riêng-gọi-api) |
| OIDC, PKCE | Cách giao diện ở tên miền khác đăng nhập người dùng, không giữ mã bí mật trong trình duyệt | [`EXTENSIONS.md`](../03_integrate/EXTENSIONS.md#giao-diện-ngoài) |
| Tự phục hồi (`reconcile`) | `dxos reconcile` đưa stack về đúng khai báo, tạo lại container bị xóa hay lệch; chạy mỗi phút bằng systemd timer | [`OPERATIONS.md`](../04_operate/OPERATIONS.md) |
| ClamAV | Dịch vụ quét mã độc tệp tải lên; tệp chưa quét được thì bị từ chối | [`OPERATIONS.md`](../04_operate/OPERATIONS.md#quét-mã-độc-tệp-tải-lên) |
| SPDX, REUSE | Hai dòng `SPDX-FileCopyrightText` và `SPDX-License-Identifier` ở đầu mỗi tệp mã và `REUSE.toml` cho tệp không chèn được; `reuse lint` kiểm cả cây | [`CONTRIBUTING.md`](../../CONTRIBUTING.md) |
| SBOM | Danh mục thành phần (CycloneDX) của backend, web và trang docs, ở `sbom/` | [`sbom/README.md`](../../sbom/README.md) |
| OSI | Tổ chức công nhận giấy phép nguồn mở; DX-OS dùng thành phần có giấy phép được OSI công nhận, trừ vài ngoại lệ có nêu lý do | [`DEPENDENCIES.txt`](../../DEPENDENCIES.txt) |
