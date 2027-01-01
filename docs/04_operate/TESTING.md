# Hướng dẫn kiểm thử

Tài liệu này nói cách kiểm lõi, từng loại kiểm chạy ở đâu và những gì còn phải kiểm tay.
Kết quả của từng lần chạy nằm ở tab Actions của repository, tài liệu này không chép lại.
Mọi lệnh chạy từ gốc repo, trừ khi ghi khác; lệnh dựng stack ở [`README.md`](../../README.md).
Mức hoàn thiện của từng tính năng và bài kiểm của nó ở [`website/docs/evidence-matrix.md`](../../website/docs/evidence-matrix.md).

## 1. Chuẩn bị

| Cần có | Ghi chú |
|---|---|
| Docker và Docker Compose v2 | Backend `verify` dùng Testcontainers nên cần Docker chạy |
| JDK 21 | Dùng Maven wrapper trong repo; đặt `JAVA_HOME` về JDK 21 nếu máy mặc định bản khác |
| Node 22 trở lên | Cho `frontend`, `website` và `e2e`; riêng trợ lý cần Node 24.16 |
| Python 3 | Cho các script kiểm ở `e2e/api` |

## 2. Các loại kiểm

| Loại | Lệnh | Chạy ở CI |
|---|---|---|
| Định dạng, biên dịch, test của backend | `cd backend && ./mvnw verify` | Workflow `Backend` |
| Trợ lý, không cần key | `cd assistant && npm ci && npm test` (Node 24.16) | Workflow `Assistant` |
| Dịch vụ soạn mô hình, gồm danh sách mã nhúng của gói MCP | `cd authoring && npm ci --ignore-scripts && npm test` (Node 24.16) | Workflow `Authoring`, kèm build image và chạy thử dịch vụ |
| Điều kiện phát hành của bộ phân loại | `python3 tools/classifier/evaluate.py --task <task> --input tools/classifier/eval/acceptance/<task>.csv --check`; `python3 -m unittest discover -s tools/classifier/tests` | `Test the assistant` của `Assistant` |
| Kiểu của web | `cd frontend && npx tsc --noEmit` | Workflow `Frontend` |
| Phân tích tĩnh của web | `cd frontend && npm run lint` | Workflow `Frontend` |
| Test đơn vị của web (Vitest, 344 test: nhà cung cấp dữ liệu (`body()` và từng lời gọi), dòng nhập kèm hồ sơ và tổng tạm của chúng, điều kiện, thứ tự cột của danh sách, xuất CSV, định dạng số và thời gian, đường dẫn của mọi lời gọi API, sơ đồ quy trình, thông báo lỗi, điều hướng của bộ dựng mô hình, ghép tệp `extends` với mẫu và ghi lại phần khác mẫu, nơi dùng và đổi tên của trường và vai trò, hàng của quy trình, luồng sự kiện thay đổi trực tiếp, ngôn ngữ giao diện, phiên đăng nhập và vai trò, ghi đè tệp YAML giữ nguyên chú thích, chuỗi mô tả lịch sử hồ sơ (gồm nhãn cho mọi dòng hệ thống tự ghi) và kế hoạch áp dụng) | `cd frontend && npm test`; kèm độ phủ: `npm run coverage` | Workflow `Frontend` |
| Độ phủ | `python3 .github/scripts/check_coverage.py backend` sau `./mvnw verify`; `cd frontend && npm run coverage` | `Backend` (bảng ở tóm tắt của lượt chạy) và `Frontend` |
| Giấy phép và header | `python3 .github/scripts/check_licenses.py`; `python3 .github/scripts/check_license_inventory.py check` (thêm `--maven` cho gói Maven, cần JDK 21); `pipx run --spec reuse==6.3.0 reuse lint` | `Check licenses` của `Compliance`; Maven ở `Scan backend SBOM` của `Dependencies` |
| Văn bản giấy phép trong gói đi vào sản phẩm | `python3 .github/scripts/check_license_texts.py` (cần mạng) | `Check licenses` của `Compliance` |
| Mã lõi không có từ của một lĩnh vực | `python3 .github/scripts/check_core_vocabulary.py` | `Check required files` của `Compliance` |
| Gói trong image và văn bản giấy phép của image | `python3 .github/scripts/check_image_packages.py check` (thêm `--full` để đọc lại image, cần Docker); `python3 .github/scripts/check_third_party_notices.py check` (cần JDK 21) | `Check licenses` của `Compliance`; `Check image packages` theo lịch; `Scan backend SBOM` của `Dependencies` |
| Giấy phép của phiên bản đang dùng | `GITHUB_TOKEN=... python3 .github/scripts/check_upstream_licenses.py`; `python3 -m unittest discover -s .github/scripts/tests` | `Check upstream licenses` và `Check licenses` của `Compliance` |
| SBOM khớp tệp khóa | `python3 .github/scripts/check_sbom_fresh.py` | `Check SBOMs against lockfiles` của `Compliance` |
| Route của gateway | `python3 e2e/api/check_routes.py` | `Validate gateway routes` của `Platform` |
| Compose hợp lệ, dừng khi thiếu bí mật | `docker compose config` trong `deploy/` | `Validate the Compose file` của `Platform` |
| Gói phát hành và bộ cài | `.github/scripts/check_archive.sh <gói> <phiên bản>` | `Test the install` của `Platform` |
| Sao lưu và khôi phục | `deploy/backup.sh` rồi `verify` | `Test backup and restore` của `Platform` |
| API trên stack thật | Các script `e2e/api/check_*.py`, mục 4 | `Test the API` của `Platform`, ba nhóm, một nhóm chạy ở chế độ lõi và giữ quét mã độc |
| Bộ đề mẫu của hội thoại soạn mô hình | `python3 e2e/api/eval_authoring.py` trên stack đã cấu hình dịch vụ AI | Không chạy ở CI |
| Bề mặt của gateway | `python3 e2e/api/check_surface.py` | `Test gateway surface` của `Platform`, hai chế độ |
| Trình duyệt | Xem [`e2e/README.md`](../../e2e/README.md) | `Test in a browser` của `Platform` |
| Trích dẫn giữa các tài liệu | `python3 .github/scripts/check_doc_refs.py` | `Build the docs site` của `Docs` |
| Trang tài liệu | `cd website && npm ci && npm run build` | `Build the docs site` của `Docs` |
| Tải đồng thời và cấu hình nhỏ nhất | `python3 e2e/api/load_test.py` trên stack tạm; các bước và kết quả ở [`SIZING.md`](../04_operate/SIZING.md) | Không |
| Kiểm tay | Mục 6 | Không |

Sau khi đổi tài nguyên nên chạy `./mvnw clean verify`: tài nguyên cũ còn trong `target/` làm Flyway thấy hai migration cùng phiên bản.
`./mvnw spotless:apply` sửa định dạng khi `spotless:check` báo lỗi.
Test của client Keycloak, bộ gửi webhook và bộ dò dịch vụ dùng WireMock, không cần Docker.
Test chậm gắn `@Tag("slow")`, bỏ qua bằng `-DexcludedGroups=slow`.

### Test của backend

`./mvnw verify` chạy 661 test, khoảng một đến hai phút ở máy dev.
Test không cần Docker:

| Nhóm | Kiểm gì |
|---|---|
| Bộ đọc mô hình (`dx-model`) | `ModelParser` theo từng khối: vai, quyền, tham chiếu, quy trình, hạn, báo quá hạn, hành động hoàn tất, đặt chỗ, trợ lý, mẫu in, giao diện, thuộc tính của trường; mỗi lỗi nêu đúng dòng; `ConditionText` (thứ tự `and`, `or`, `not`, ngoặc, trích dẫn); `CodeFormat`; `ModelExtends`; `ModelLint` |
| Kế hoạch đổi mô hình (`ModelDiffTest`) | Từng loại thay đổi và mức rủi ro của nó: thêm, bỏ, đổi tên và đổi kiểu trường, ràng buộc chặt hơn hay lỏng hơn, quyền rộng ra hay hẹp lại, đổi quy trình, các câu hỏi, từ chối và dòng kiểm tra dữ liệu cũ |
| Chỗ bị đụng khi đổi mô hình (`ModelEffectsTest`) | Từng luật của bảng luật lan trên mẫu có sẵn và một mô hình hoàn tiền: chỗ phải xem lại đúng nguyên danh sách, chỗ cần biết có mặt, loại thay đổi chưa có luật hiện là chưa xét |
| Hạn theo lịch (`BusinessCalendarTest`, `DeadlinesTest`) | Hạn rơi vào nghỉ trưa, cuối tuần, ngày lễ, ngoài giờ, qua nửa đêm; hạn tính theo giờ và theo ngày làm |
| Sinh mã, SQL và BPMN | Mã hồ sơ từ bộ đếm và năm của ngày làm việc, hết số; tên đi vào SQL; bảng và ràng buộc sinh từ mô hình; BPMN của từng họ quy trình |
| Mẫu đóng gói sẵn (`BundledTemplatesTest`) | Mỗi mẫu đọc được, sinh đủ bảng, so với chính nó không đổi gì |
| Phần còn lại | Tìm không dấu và ký tự đại diện, chặn mẫu chuỗi chạy vô hạn, câu chữ gửi vào kênh chat, PDF của mẫu in, tài liệu OpenAPI, giới hạn tốc độ theo người dùng, cột của màn giám sát |
| Bộ lọc yêu cầu (`RequestFiltersTest`) | Tài khoản bị giới hạn client, giới hạn tốc độ trả 429 kèm `Retry-After`, mật khẩu đọc số đo, mã yêu cầu và địa chỉ ghi vào nhật ký, giới hạn số dòng từ chối |
| Client Keycloak (`KeycloakAdminClientTest`, `KeycloakApplicationRolesTest`) | Phân biệt bị từ chối với không liên lạc được; đổi vai của ứng dụng hỏng giữa chừng không để lại hai vai hay không vai nào; danh sách người đọc đủ mọi trang |
| Tìm người (`PeopleControllerTest`) | Tìm theo `model` chỉ trả người giữ vai của mô hình, người không có vai bị từ chối, tìm không kèm `model` chỉ dành cho ADMIN |

Test cần Docker (PostgreSQL thật bằng Testcontainers, áp dụng migration của `engine`):

| Test | Kiểm gì |
|---|---|
| `HistoryChainIntegrationTest` | Chuỗi băm của lịch sử: dòng bị sửa, bị xóa hay chen vào đều bị chỉ đúng chỗ; ghi chú không nằm trong chuỗi; không phụ thuộc múi giờ của phiên |
| `DataServiceIntegrationTest` | Tạo, đọc, sửa, xóa trên bảng sinh từ mô hình: mã, mặc định, ràng buộc, quyền `own`, `all`, `read`, xung đột phiên bản, lọc, sắp xếp, phân trang, tìm không dấu, lịch sử, điều kiện trên tổng của hồ sơ ghi kèm dòng, phiên bản của hồ sơ khi dòng đổi, các lần lưu dòng cùng lúc đều xong mà không khóa chéo nhau (deadlock), hồ sơ vừa đóng giữ nguyên tổng và phiên bản, hồ sơ kèm dòng và lần gọi bị từ chối trong bản chạy thử |
| `ModelRegistryIntegrationTest` | Kho mô hình đọc phiên bản mới nhất, loại mô hình hỏng kèm lý do, giữ mô hình đang áp dụng |
| `WorkflowIntegrationTest` | Hồ sơ đi qua quy trình trên Flowable thật: ai làm được hành động nào ở trạng thái nào, quyền theo dòng và đơn vị, phân công, hạn xử lý (kể cả hạn theo trường lựa chọn và trường ngày giờ), nhắc sắp đến hạn và quá hạn, tự đóng, nhiều bên đồng ý và lượt đồng ý khi hồ sơ đổi |
| `ApplyIntegrationTest` | Kế hoạch và áp dụng tệp mô hình: mức rủi ro, dòng dữ liệu vi phạm, hồ sơ đã đóng được giữ nguyên khi có luật mới, hồ sơ đang mở, trường mà chỉ luật của hồ sơ đã đóng dùng, tiến trình đang chạy, áp dụng dừng giữa chừng rồi chạy tiếp hay bỏ, quay lui, áp dụng lúc khởi động, danh sách mô hình kèm tóm tắt của từng mô hình; công cụ lược đồ và Keycloak là bản thế |
| `ProjectAdministrationTest` | Quản trị viên nền tảng, quản trị viên dự án và người ngoài làm được gì với dự án, tài khoản và ứng dụng ngoài |
| `DeliveryIntegrationTest` | Hàng đợi gửi đi đúng thứ tự và thử lại, tệp đích webhook, kiểm tra trước khi chuyển trạng thái, khóa chống gửi trùng |
| `ScenarioRunnerTest` | Bước của kịch bản kiểm không đạt khi dịch vụ `check` không trả lời, trừ khi điều kiện nêu đúng trường hợp đó |
| `MonitorIntegrationTest` (`dx-monitor`) | Dòng log của gateway thành số liệu của màn giám sát, khóa nhận log, gộp khi một địa chỉ gửi dồn, xóa dữ liệu cũ |

Phần dựa vào chương trình ngoài (áp dụng mô hình qua `pgschema`, quy trình Flowable, Keycloak) do các script `e2e/api/check_*.py` ở mục 4 kiểm.

### Độ phủ

`./mvnw verify` ghi báo cáo JaCoCo của từng module ở `target/site/jacoco/`.
Lệnh `python3 .github/scripts/check_coverage.py backend` (chạy ở thư mục gốc) cộng chúng lại; job `Test the backend` in bảng này vào phần tóm tắt của lượt chạy.
`cd frontend && npm run coverage` in độ phủ của mã web, và job của workflow `Frontend` chạy lệnh đó.

| Phần | Dòng | Nhánh |
|---|---|---|
| `dx-model` | 72,4% | 59,8% |
| `dx-engine` | 71,1% | 64,1% |
| `dx-core` | 52,1% | 46,1% |
| `dx-monitor` | 63,2% | 47,5% |
| Toàn backend | 69,1% | 61,1% |
| Mã web | 29,3% | 22,5% |

Số đo của backend không gồm các script `e2e/api/check_*.py` và kịch bản trình duyệt.

Giao diện web được kiểm theo hai lớp.
Test đơn vị của Vitest chỉ chạy trên phần logic thuần (nhà cung cấp dữ liệu, phiên đăng nhập, luồng sự kiện, ghi đè YAML, chuỗi mô tả), nên số đo của mã web chỉ tính phần này.
Các thành phần React (MUI và react-admin) không có test đơn vị; chúng được kiểm bằng bài Playwright ở mục 5 và các script `e2e/api/check_*.py` trên stack thật, và độ phủ của hai lớp này không nằm trong bảng trên.

## 3. Dựng stack

```bash
deploy/make_env.sh                          # sinh deploy/.env
cd deploy && docker compose up -d --build
docker compose ps                           # mọi service healthy
```

Dựng lại từ đầu: `./reset.sh` trong `deploy/` (xóa `deploy/data`).
Image `dxos-*:local` chỉ mới theo lần `docker compose build` gần nhất, nên build lại sau khi đổi mã.
Cổng 9080 hoặc 5432 bị chiếm thì đổi `APISIX_HOST_PORT`, `POSTGRES_HOST_PORT` trong `deploy/.env`.

Kiểm trên một stack riêng thì không đụng stack chính:

- Dùng tệp env riêng và project Compose riêng, đổi cổng gateway và Postgres trong tệp env đó.
- Đặt đủ `DXOS_ENV_FILE`, `DXOS_BASE_URL` và `DXOS_PROJECT` (tên project Compose) thì lệnh `docker compose` của script chỉ chạm project đó.
- Xóa project, volume và thư mục dữ liệu của nó sau khi kiểm.

Các script gọi Keycloak Admin API qua gateway, mà gateway đóng `/admin` mặc định.
Đặt `KEYCLOAK_ADMIN_CONSOLE=true` trong env của stack kiểm rồi `docker compose up -d apisix-config` và `docker compose restart apisix`.
Chế độ lõi thì đặt `DXOS_MODE=core` và `COMPOSE_PROFILES=av` trong env đó, hoặc dùng `dxos start --core`.

## 4. Kiểm API trên stack

Chạy trên stack mới dựng, cơ sở dữ liệu rỗng, vì script áp dụng mô hình mẫu từ trạng thái rỗng.
Mỗi script phụ thuộc các script đứng trước trong cùng nhóm, nên chạy đúng thứ tự và dừng ở script hỏng đầu tiên:

```bash
(
  set -e
  for c in api recovery case change process booking documents codes demo guards users authoring drafts agent agent_records agent_preparations chat docs conformance cli browser; do
    python3 e2e/api/check_$c.py
  done
)
```

`check_events.py` và `check_bootstrap.py` khởi động lại backend nhiều lần, nên chạy ở một stack rỗng khác, theo thứ tự này:

```bash
python3 e2e/api/check_events.py
python3 e2e/api/check_bootstrap.py
```

| Script | Kiểm gì |
|---|---|
| `check_api.py` | Áp dụng mô hình mẫu vào hệ thống rỗng, lỗi tệp theo dòng và cột, quyền theo vai và theo dòng, chặn ghi `status`, chống SQL qua tên trường, 10.000 dòng có lọc và sắp xếp |
| `check_recovery.py` | Lỗi sau bước quy trình thì hồ sơ và quy trình cùng quay về; áp dụng bị Keycloak làm gián đoạn rồi áp dụng lại |
| `check_case.py` | Trạng thái và hành động, đơn vị, giao việc, hộp việc, lịch sử có giá trị cũ và mới, mã lý do của lỗi 403 và 409 |
| `check_change.py` | Đổi mô hình khi đã có dữ liệu: mức rủi ro, đổi tên giữ dữ liệu, dòng vi phạm, số hồ sơ chờ thiếu trường mà một `require` mới đòi, quay về; tệp mở rộng từ mẫu bằng `extends`, kể cả ví dụ trong `MODEL.md` |
| `check_process.py` | Các họ mẫu, hạn và quá hạn, hành động hoàn tất qua outbox, tệp đính kèm, thống kê và thời gian ở từng trạng thái, danh sách hồ sơ đã gửi của hộp việc (`/inbox/mine`), danh mục dữ liệu, luồng báo thay đổi hộp việc (khung `changed`, tối đa 8 luồng mỗi người), chống ghi đè |
| `check_codes.py` | Mã hồ sơ: mã đầu năm, đếm riêng theo loại hồ sơ, tạo đồng thời, từ chối ghi và sửa mã, tra theo mã, chuyển năm, đổi khuôn, hết số |
| `check_booking.py` | Họ `reservation`, danh mục của bảng điều khiển, mọi mẫu áp dụng được |
| `check_documents.py` | Mẫu in: PDF, tên tệp, trạng thái cho in, quyền đọc hồ sơ, audit, OpenAPI và metadata |
| `check_demo.py` | Tám tiêu chí của kịch bản chạy thử |
| `check_guards.py` | Người giữ vai, vai của nền tảng, xóa loại hồ sơ còn hồ sơ đang chạy, lần áp dụng dừng giữa chừng (tiếp tục và hủy bỏ) |
| `check_users.py` | Quản trị người dùng: gán và gỡ vai và đơn vị, tạo, khóa, đặt lại mật khẩu, audit; quản trị viên dự án chỉ thấy và gán vai trong dự án của mình, 403 ngoài phạm vi, người ở hai dự án, mô hình chưa có dự án |
| `check_authoring.py` | Token của dịch vụ soạn mô hình (đổi từ token của `ADMIN`): chỉ đọc và kiểm được tệp mô hình, mọi đường khác của Core 403 và vào audit, trợ lý cũng từ chối; token web và dòng lệnh không đổi |
| `check_drafts.py` | Bản nháp mô hình: lưu, xem, xem lại (mục bị bỏ, kế hoạch, dữ kiện), áp dụng bằng API và bằng `dxos model draft`, lưu cảnh báo của lượt rà và báo đã cũ khi nháp hoặc bản đang chạy đổi; từ chối tệp lỗi theo dòng và cột, nháp cũ, lần sửa đã khác, nháp đã đóng và người không phải `ADMIN` |
| `check_agent.py` | Agent nối qua MCP: tìm nơi đăng nhập từ lời từ chối, đăng nhập PKCE bằng client `dxos-agent` kèm màn hình đồng ý, giữ phiên offline, lưu bản nháp kèm đường dẫn màn xem lại, ở chế độ lõi kèm lệnh xem; token của Agent bị lõi và API tài khoản từ chối, token đổi không gọi được API tài khoản; client khác, trang khác nguồn và đăng nhập bằng mật khẩu bị từ chối, người không phải `ADMIN` không có công cụ soạn; liệt kê và thu hồi phiên Agent của mình và của người khác, phiên chung trình duyệt, Agent bị thu hồi nhận 401 và không làm mới được token, ghi audit |
| `check_agent_records.py` | Agent của một người đọc hồ sơ: mọi đường của lõi ngoài danh sách đọc và các đường của bản soạn sẵn trả 403, chỉ thấy loại hồ sơ đã mở và đúng những hồ sơ người chủ thấy theo vai và đơn vị, `ADMIN` không vai thì không đọc được; bảy công cụ chạy trên hai mô hình, gồm mô hình áp dụng sau khi đã nối; `AGENT_READ` vào nhật ký không kèm nội dung; giới hạn lượt theo người, và người dùng tự ngắt |
| `check_agent_preparations.py` | Agent của một người soạn sẵn hồ sơ mới, việc sửa và một bước: xét như lần ghi thật (400, 403, 404, 409), nêu trường còn thiếu, không đổi hồ sơ, lịch sử hay số thứ tự; người khác và `ADMIN` nhận 404; bản thành cũ khi hồ sơ hoặc mô hình đổi, bị ẩn khi mô hình thôi mở, bị xóa khi gỡ mô hình; `AGENT_PREPARE` vào nhật ký không kèm nội dung |
| `check_chat.py` | Ô hội thoại của Console: token web mang audience của dịch vụ soạn và vẫn gọi được lõi; hội thoại và lượt rà bản nháp chỉ chạy khi đã cấu hình dịch vụ AI, khóa không lộ, người không phải `ADMIN` bị từ chối; không gọi mô hình nào |
| `check_rules.py` | Đổi quy trình khi còn hồ sơ mở: hồ sơ cũ chạy nốt theo luật cũ, hồ sơ mới theo luật mới, bản ghi và metadata nêu phiên bản, bỏ quy trình bị từ chối |
| `check_trial.py` | Chạy thử bản nháp và kịch bản kiểm: kịch bản đạt và hỏng đúng như viết, kịch bản của mọi mẫu có sẵn đạt, tệp dùng `extends` được kiểm, chạy, lưu và chạy thử như tệp đầy đủ, bản nháp đã đổi so với bản đã đọc không được chạy, bản tạm không để lại dấu vết và không ghi vào lịch sử thật, mỗi vai chỉ có quyền của vai, giới hạn ba bản mở, tài khoản khác không dùng được |
| `check_docs.py` | Mọi endpoint các tài liệu nêu có trong OpenAPI của backend đang chạy, đúng phương thức; `website/static/openapi.json` khớp OpenAPI đang phục vụ |
| `check_conformance.py` | Rào chắn của lõi giữ với mọi mô hình đã áp dụng (hoặc các mô hình nêu tên): không ghi được `status`, không token thì 401, không đọc được dữ liệu mô hình khác |
| `check_cli.py` | Lệnh `dxos`: `lint`, `conformance`, `plan`, `apply --accept`, `model upgrade`, `archive` (kể cả `--store`, `check`, `query`, `list`, `auto`, `schedule install` và `uninstall` với `systemctl` giả), `project` và `--project` của `client add`, lịch sử ghi tài khoản của lệnh, bộ mô phỏng IT/OT gửi lại không thêm hồ sơ; cần Docker và tự áp dụng một mô hình riêng |
| `check_browser.py` | Giao diện trình duyệt ngoài: `dxos client browser add`, `list`, `remove`, CORS, đăng nhập PKCE gọi được API, redirect không an toàn bị từ chối |
| `check_events.py` | Webhook: thứ tự, chữ ký, thử lại, nội dung không lộ, nhắc hạn; chuỗi hash nhiều phiên bản, trường riêng tư ngoài hash, điểm neo và bên nhận so hash |
| `check_bootstrap.py` | Tệp mô hình lúc khởi động: `applied`, `unchanged`, `skipped`, `failed` |
| `check_surface.py` | Không cần tài khoản, chạy ở cả hai chế độ: `/v3/api-docs` trả JSON, `/swagger-ui*` và `/admin*` trả 404 (`/admin` mở khi `KEYCLOAK_ADMIN_CONSOLE=true`), đăng nhập Keycloak phục vụ, chế độ `core` không phục vụ trang nào của Tầng 2 |

Các script tạo client Keycloak `dxos-check` (cho phép đăng nhập bằng mật khẩu, chỉ dùng cho máy dev) và các người dùng thử như `admin1`, `req1`, `keeper1`.
Vai của mô hình được gán ở client `dxos-m-<mô hình>`, vai `ADMIN` ở realm.
Mỗi kiểm in một dòng `PASS` hoặc `FAIL` kèm nhãn, cuối script in `N/M passed`, và script thoát với mã 1 khi có kiểm hỏng.

Điều kiện đặc biệt:

- Tiêu chí 3 của `check_demo.py` (tệp sạch, tệp EICAR bị chặn, tệp bị từ chối khi ClamAV dừng) chỉ chạy khi bật quét; khi tắt quét (`dxos av off`) script in `NOTE` rồi bỏ qua phần này.
- Đặt `DXOS_REQUIRE_SCAN=1` thì stack không quét làm script báo `FAIL`; nhóm chế độ lõi của `Test the API` đặt biến này.
- Với quét bật, đợi `clamav` khỏe (`docker compose up -d --wait clamav`) trước khi chạy script, vì tệp tải lên bị từ chối khi ClamAV chưa nạp xong chữ ký.
- Một số kiểm cần backend chạy với biến gây lỗi có chủ ý (`ENGINE_FAULT_AFTER_DECISION=true`, `ENGINE_FAULT_APPLY_STEP=ENSURE_CLIENT`); các script tự bật rồi tắt bằng cách tạo lại service `backend`.
- Keycloak 26.8 trả 400 thay vì 401 cho mật khẩu sai; các kiểm về mật khẩu nhận cả hai.

## 5. Trình duyệt

Bài Playwright của bảng điều khiển nằm ở `e2e/web/`; cách chạy, biến cấu hình và nơi có ảnh chụp ở [`e2e/README.md`](../../e2e/README.md).
Bài `phone.spec.ts` chạy ở cỡ điện thoại 390 px và kiểm bảng điều khiển cùng hộp việc không rộng hơn màn hình.
Bài `reporting.spec.ts` kiểm bảng theo trạng thái (cột, tổng số, mười thẻ mỗi cột, "Xem cả N hồ sơ", giữ chế độ bảng sau khi tải lại) và thẻ thời gian trung bình ở từng trạng thái của trang Thống kê.
Bài `console-draft.spec.ts` kiểm bảng điều khiển hỏi trước khi bản đang soạn có thay đổi chưa áp dụng bị thay bằng một mẫu: Hủy giữ bản nháp, Thay thế mở mẫu; sang Hộp việc rồi quay lại thì bản đang soạn còn nguyên, tải lại trang thì trình duyệt hỏi trước.
Bài `session-over.spec.ts` kiểm hết phiên đăng nhập không làm mất phần đang soạn: đăng nhập lại ở cửa sổ riêng xong thì làm tiếp được.
CI chạy bài này ở job `Test in a browser` của workflow `Platform`.

## 6. Kiểm tay trước khi phát hành

Những mục dưới chưa có kiểm tự động, hoặc chỉ có một phần; phần đã có kiểm tự động được nêu cạnh mục.
Mỗi mục nêu điều phải thấy; lệnh và biến cấu hình chi tiết ở tài liệu của tính năng đó.

### Giao diện web

Đăng nhập bằng `req1` (`BORROWER`), `keeper1` (`KEEPER`) và `admin1` (`ADMIN`) của script ở mục 4.

1. **Vai và menu:** `BORROWER` thấy menu Thiết bị, Phiếu mượn, Ghi chú phiếu mượn, chỉ phiếu của mình, Thiết bị chỉ đọc; `KEEPER` thấy mọi phiếu và bấm Duyệt thì `Chờ duyệt` thành `Đã duyệt`.
2. **Mã hồ sơ** (mẫu `onestop`, trường "Số hồ sơ"): form không có ô nhập mã; chi tiết nêu mã kèm nút sao chép; danh sách có cột mã đầu tiên và tìm được theo một phần mã; thẻ điện thoại hiện mã.
3. **Chữ và bundle:** bundle web không chứa tên loại hồ sơ hay vai nào của mô hình; mọi chữ trên giao diện là tiếng Việt, kể cả lỗi tệp mô hình theo dòng và cột và nhãn loại thay đổi trong kế hoạch.
4. **Chế độ tối và điện thoại 390 px:** chế độ tối hiện đủ hộp việc, danh sách, chi tiết và bảng điều khiển; ở điện thoại mỗi hồ sơ là một thẻ, không trang nào tràn ngang, tên trang không bị công tắc ngôn ngữ che.
5. **Hộp việc thời gian thực:** số "Việc đang chờ" của cán bộ tăng trong khoảng hai giây khi sinh viên nộp hồ sơ, không tải lại trang; chi tiết đang mở đổi trạng thái khi người khác duyệt và form đang gõ dở không bị làm mới.
   Tab đang ẩn hiện số mới khoảng một giây sau khi được mở lại; mở mười tab trên `http://localhost:9080` thì tab đang xem vẫn tải được.
   Cán bộ mở một hồ sơ, bấm Từ chối và gõ dở lý do, rồi sinh viên thêm một ghi chú hồ sơ: lịch sử của trang đang mở có thêm "Sửa dòng", lý do đang gõ còn nguyên.
   Khởi động lại `backend` thì tab đang mở nhận lại thay đổi sau vài giây.
   Cán bộ đang gõ dở lý do từ chối thì khởi động lại `backend`, chuyển sang tab khác rồi quay lại: trang báo "Chưa đọc lại được hồ sơ", lý do đang gõ còn nguyên, và dòng báo tự mất sau khi `backend` chạy lại.
   Ngắt mạng của máy đang mở Hộp việc, nộp một hồ sơ từ máy khác rồi nối mạng lại: số "Việc đang chờ" tăng sau vài giây, không tải lại trang.
   Hộp việc trống của người nộp có một nút "Tạo <tên loại hồ sơ>" cho mỗi loại hồ sơ có quy trình được ghi, bấm vào mở đúng biểu mẫu tạo; tài khoản chỉ đọc không thấy nút nào.
   Người đã gửi hồ sơ thấy hai tab "Đang chờ tôi" và "Tôi đã gửi" kèm số hồ sơ, và hộp việc mở ở "Tôi đã gửi" khi không có việc đang chờ; người chưa gửi gì không thấy hai tab.
   Bảng của hộp việc nêu người tạo (trừ tab "Tôi đã gửi"), người xử lý, lúc tạo và lúc cập nhật; tên dài cắt ở hai dòng; số "Quá hạn" đếm trên mọi hồ sơ đang chờ, không chỉ trang đang xem.
   `GET /api/v1/inbox/stream` gửi `: ping` mỗi 20 giây và đóng sau 600 giây.
6. **Hàng đợi sự kiện:** bốn danh sách Lỗi, Đã dừng, Chờ gửi, Đã gửi; thông điệp lỗi hiện lỗi gần nhất và nút Thử lại ngay.
7. **Tệp đính kèm:** tải `.html` lên bị từ chối (400); tệp HTML đổi tên thành `.pdf` cũng bị từ chối (400); tải `.pdf` rồi mở link thì trình duyệt lưu thành tệp; gỡ tệp rồi mở link cũ thì 404.
    Trường tệp có `required_when`: chọn giá trị làm điều kiện đúng thì form đánh dấu `*`, lưu thiếu tệp báo "Bắt buộc nhập khi ..." ở ô tệp, form sửa hiện ô tệp khi hồ sơ còn thiếu, và gỡ tệp cuối cùng bị từ chối.
    Điều kiện đọc tổng của dòng và trường tệp của dòng cũng đòi tệp; dòng đã có thì form nhắc tải tệp ở trang của dòng.
8. **Lịch đặt chỗ:** kéo một lượt để đổi giờ, kéo cạnh dưới để đổi giờ kết thúc; lượt trùng giờ quay về chỗ cũ kèm lỗi.
    Ô lịch ghi tên phòng trước; sáu lượt cùng giờ ở sáu phòng gộp thành "+n", bấm vào ra danh sách có tên từng phòng.
    Lượt bị từ chối, đã rút, vắng mặt, đã hoàn tất chỉ hiện khi bật nhãn trạng thái của nó.
    Chọn một phòng rồi kéo chọn giờ thì phiếu mới điền sẵn phòng và giờ; mở một lượt rồi quay lại vẫn ở phòng đó.
    Lượt đã xác nhận chưa tới giờ: trang hồ sơ và thanh thao tác hàng loạt (kể cả khi lượt đó được chọn ở trang khác của danh sách) không có nút Vắng mặt, gọi `no_show` bằng API thì `409` (`NOT_STARTED`) và khung giờ vẫn được giữ; để trang mở tới giờ bắt đầu thì nút tự hiện và bấm được.
    Trên điện thoại, tiêu đề cột của chế độ tuần không chồng lên nhau.
    Dừng backend rồi chuyển tuần: dòng "Không tải được lịch" ở lại trên màn đến khi tải lại được.
    Bỏ một trạng thái tự thêm khỏi mô hình khi còn lượt đang mở ở trạng thái đó: lượt vẫn hiện trên lịch với nhãn cũ.
    Mở lịch rồi đặt một lượt bằng tài khoản khác: lượt mới tự hiện, kể cả khi đang kéo dở một lượt.
    Khai `editable_in: requested` rồi xác nhận một lượt: người đặt không kéo được lượt đó, người quản lý vẫn kéo được.
9. **Lịch sử và ghi đè:** chi tiết hồ sơ hiện `Nhãn: cũ → mới` của từng trường; sửa hoặc duyệt hồ sơ mà người khác vừa đổi, kể cả chỉ đổi một dòng của hồ sơ, thì báo "Hồ sơ vừa được thay đổi, hãy xem lại."
10. **Tài khoản của tôi:** mở Account Console của Keycloak ở tab mới, đã đăng nhập.
11. **Lần chạy đầu trên máy sạch:** `admin` đăng nhập bằng mật khẩu tạm, bị buộc đổi mật khẩu, vào bảng điều khiển, áp dụng mẫu đầu tiên.
    Stack chạy dở: chỉ chạy `docker compose up -d postgres` rồi `dxos start` thì `doctor` ghi cổng PostgreSQL do chính stack giữ, không `FAIL`, và lệnh dựng nốt các dịch vụ còn lại.
    Một chương trình ngoài giữ cổng (ví dụ `nc -l 127.0.0.1 <cổng>` khi stack chưa chạy) thì `dxos start` dừng ở `FAIL` nêu chương trình ngoài giữ cổng và khóa trong `deploy/.env` cần đổi.
    Trên Windows với WSL2 và Docker Desktop, làm riêng cho `APISIX_HOST_PORT` và `POSTGRES_HOST_PORT`; một chương trình Windows giữ cổng bằng PowerShell: `$l = New-Object Net.Sockets.TcpListener([Net.IPAddress]::Loopback, <cổng>); $l.ExclusiveAddressUse = $true; $l.Start()`.
    Giữ cổng khi stack chưa chạy: `dxos doctor` và `dxos start` thoát mã 1 ở `FAIL` nêu đúng khóa của cổng đó, và `dxos start` không dựng container nào.
    Giữ cổng sau khi `docker compose up -d` đã dựng stack: `dxos doctor` và `dxos start` thoát mã 1 nêu đúng khóa; từ Windows, `Invoke-WebRequest http://127.0.0.1:<cổng gateway>/api/v1/system/status` hoặc một kết nối tới cổng PostgreSQL chạm chương trình giữ cổng, không chạm stack.
    Đóng chương trình giữ cổng, hoặc khi không có chương trình nào: `dxos start` và `dxos doctor` thoát mã 0, kể cả khi stack đang chạy, và Windows vào được gateway cùng PostgreSQL của stack.
12. **Hành động theo vai:** người chỉ giữ vai `AGENT` không thấy nút của hành động dành cho `LEAD`; hồ sơ đã giao thì chỉ người được giao thấy nút, "Bỏ giao" trả lại cho vai khác.
    Hành động có `require` khi trường còn trống báo "Bắt buộc nhập trước khi thực hiện" kèm tên trường và giữ nguyên trạng thái.
    Khi hồ sơ còn thiếu trường mà hành động đòi, nút hành động mờ và chú thích nêu nhãn trường còn thiếu; người được sửa thấy thêm nút "Điền trường còn thiếu" mở form sửa; điền đủ thì nút sáng lại, trừ khi hành động còn `when` mà hồ sơ chưa thỏa.
    Hồ sơ có quy trình không có nút Xóa; nút hành động không đặt nhãn hiện mã hành động.
13. **Hành động có `when`:** với `lead_approve` (`amount <= 5000000`), `lead_forward` (`amount > 5000000`) và `lead_reject` không điều kiện: hồ sơ 1.000.000 sáng nút duyệt, 9.000.000 sáng nút chuyển, không có số tiền thì cả hai nút có `when` mờ và nút từ chối vẫn sáng.
    Nút mờ có chú thích "Chỉ thực hiện khi ..."; gọi API của hành động mờ trả 409 `ERR_INVALID_STATE` với `data.reason` là `CONDITION_NOT_MET`; đúng 5.000.000 thì `<=` đạt.
14. **Hành động hàng loạt:** chọn nhiều hồ sơ chờ xử lý, trong đó có ít nhất một hồ sơ còn thiếu trường mà hành động đòi, thanh trên bảng hiện các hành động hợp lệ; hộp xác nhận nêu số hồ sơ, kèm dòng cảnh báo số hồ sơ còn thiếu trường mà hành động đòi (các hồ sơ đó bị từ chối), và bảng kết quả báo từng hồ sơ; hồ sơ đã bị người khác xử lý báo lý do, các hồ sơ còn lại vẫn xong.
    Hành động cần ghi chú bắt buộc nhập ghi chú; chọn hơn 50 hồ sơ thì nút mờ; vai không có quyền xử lý không có ô chọn.
15. **Bảng theo trạng thái:** chuyển sang bảng thì bộ lọc của danh sách được xóa; ở 360 px các cột cuộn bên trong, trang không tràn ngang.
    Ở chế độ danh sách, Thêm bộ lọc có người tạo, người xử lý, trường `user` và trường `reference`; lọc rồi tải lại trang thì bộ lọc và tên đã chọn còn nguyên, và vai không đọc được loại hồ sơ đích không có bộ lọc của trường đó.
16. **Xuất CSV:** tệp `<loại hồ sơ>-<ngày>.csv` có BOM, một dòng tiêu đề, cột người tạo ghi bằng tên và đúng số dòng của danh sách đã lọc; ô bắt đầu bằng `=` hoặc `@` được thêm dấu nháy; vai chỉ thấy hồ sơ của mình chỉ nhận các dòng đó; hồ sơ có bảng dòng chọn được "Kèm …", khi đó mỗi dòng con một hàng và tệp tên `<loại hồ sơ>-<loại dòng>-<ngày>.csv`.
    Khi cổng API trả 429 giữa lúc xuất (ví dụ hạ `limit-count` của route `api` xuống vài lượt mỗi phút), nút hiện "Hệ thống đang giới hạn tốc độ, đang chờ để xuất tiếp", chờ tối đa khoảng một phút rồi hỏi lại và xuất đủ; còn bị từ chối thì báo lỗi.
    Khi chỉ việc tra tên người bị từ chối, tệp vẫn được tạo, cột người ghi mã và thông báo cuối nêu "Một số tên người không tra được nên được ghi bằng mã."
17. **Khối `ui:`:** menu hiện nhóm và biểu tượng khai báo; danh sách mở đúng cột và thứ tự khai báo, nút Cột vẫn hiện đủ cột; biểu mẫu chia nhóm theo `ui.form` với nhóm Khác ở cuối và hiện lời gợi ý; đổi `ui:` khi còn hồ sơ mở vẫn áp dụng được.
18. **Kiểu và quy tắc trên biểu mẫu** (mẫu Sổ tài sản): `boolean`, `date` và nhiều lựa chọn có ô nhập riêng; mã sai mẫu báo "Không đúng định dạng"; giá trị ngoài khoảng bị từ chối; "Bắt buộc nhập khi" hiện đúng với `required_when`.
    Trường nhiều lựa chọn có `default` là danh sách thì hồ sơ tạo không gửi trường đó nhận danh sách ấy; ở chế độ Điền form, ô mặc định chọn từ `options` và YAML ghi danh sách.
19. **Thống kê:** mục "Thống kê" ở menu có ô chọn "Loại hồ sơ", và bấm một con số mở danh sách đã lọc tương ứng.
    Loại hồ sơ khai hạn có ô "Đúng hạn" với phần trăm và `n/N`; loại hồ sơ không khai hạn không có ô này.
    Báo cáo theo trường: "Nhóm theo" lựa chọn, đơn vị, người, hồ sơ được trỏ tới, trạng thái hoặc ngày theo tháng, "Tính" đếm hoặc tổng, trung bình, nhỏ nhất, lớn nhất của trường số; có dòng Tất cả, nhóm rỗng hiện "Chưa có giá trị" và "—".
    Nhóm theo người (trường `user`, Người tạo, Người được giao, Người quyết định) hiện tên, người có nhiều hồ sơ nhất đứng đầu.
    Nhóm theo trường `reference` hiện tên hồ sơ đích, hai hồ sơ trùng tên thì kèm số; người không đọc được hồ sơ đích thấy `#` và số.
    Lọc theo một hoặc nhiều trạng thái và khoảng ngày thì mọi dòng, kể cả Tất cả, chỉ tính hồ sơ khớp; ngày kết thúc trước ngày bắt đầu thì ô báo lỗi.
    Lọc trọn một tháng theo Ngày tạo rồi nhóm theo Ngày tạo, theo tháng chỉ ra một nhóm, kể cả khi trình duyệt đặt múi giờ khác Việt Nam.
    Thời gian trung bình ở từng trạng thái: vai `unit` chỉ thấy số trên hồ sơ của đơn vị mình.
    Vai `own` chỉ nhận số của hồ sơ mình; `report?groupBy=<trường số>` hoặc `metrics=sum(<trường chữ>)` trả 400, vai không có quyền đọc trả 403.
    Hồ sơ đóng sau hạn có dòng `overdue` trước dòng quyết định và tính là muộn (kể cả khi được trả lại rồi duyệt), hồ sơ rút lại sau hạn thì không; `closedOnTime` cộng `closedLate` bằng số hồ sơ đã quyết định và `GET /api/v1/history/verify` báo chuỗi nguyên vẹn.
    Tên hành động dành riêng (như `overdue`, `created`, `escalated`, xem [`MODEL.md`](../02_build/MODEL.md)) bị từ chối ở bước kiểm kèm dòng và cột.
20. **Mẫu in** (`onestop`, Kết quả xử lý hồ sơ chỉ cho hồ sơ Đã duyệt): hồ sơ Chờ xử lý không có nút In; sau khi `OFFICER` duyệt, nút "In: Kết quả xử lý hồ sơ" hiện và trình duyệt lưu `ket-qua-xu-ly-ho-so-<mã>.pdf` có tiêu đề, các trường đã khai báo và chỗ ký.
    Người nộp thấy nút; người không đọc được hồ sơ thì không in được; ở điện thoại nút hiện dạng biểu tượng.

### Bảng điều khiển

21. **Soạn và áp dụng** (trang Mô hình, nút Tự viết hoặc Sửa mô hình): sơ đồ quy trình vẽ lại sau 5 giây không gõ theo `deadline`, `auto_close` và `after`; tệp sai báo lỗi kèm dòng và cột và giữ sơ đồ đúng gần nhất; sơ đồ mở to thành hộp thoại.
    Vai `ADMIN` khai báo trong tệp báo lỗi tiếng Việt kèm dòng và cột và không có nút Áp dụng; vai trùng tên với mô hình khác thì áp dụng được.
    Thẻ ở trang Mô hình ghi các loại hồ sơ theo thứ tự trong tệp, số vai và số đơn vị; rê chuột vào một loại hồ sơ hiện họ quy trình, "Tự khai báo" khi tệp tự khai quy trình, "Không có quy trình" khi không khai.
    Đổi nhãn một loại hồ sơ rồi áp dụng: thẻ và ô tìm nhận nhãn mới mà không tải lại trang.
    Mở trang Mô hình thì tab Network của trình duyệt có đúng một lần `GET /api/v1/models?summary=true` và không đọc tệp của mô hình nào; bấm Sửa mô hình mới đọc tệp của mô hình đó.
22. **Chế độ Điền form:** cây bên trái gồm Thông tin chung, Vai trò, Đơn vị và từng loại hồ sơ với Thông tin chung, Trường dữ liệu, Quyền truy cập, Quy trình (Tổng quan, Trạng thái, Hành động, Thời hạn, Tự động hóa), Giao diện, Mẫu in, Trợ lý và Agent; đường dẫn phía trên nêu chỗ đang sửa.
    Trang Giao diện sửa biểu tượng, nhóm và thứ tự menu, cột và cách sắp xếp của danh sách, nhóm trường trên form và gợi ý của trường; ô chọn trường của một nhóm chỉ còn trường chưa nằm trong nhóm khác, và nhóm chưa có trường thì báo đỏ.
    Trang Mẫu in sửa tên mẫu, nhãn, tên tệp, tiêu đề, trạng thái được in và các khối nội dung, đổi thứ tự được; dòng ký nhận tối đa bốn tiêu đề, và thêm mẫu thứ 11 bị chặn.
    Một khối để trống làm Core từ chối tệp, và lỗi hiện ở đúng trang Giao diện hoặc Mẫu in.
    Chuyển sang Soạn YAML rồi quay lại thì form vẫn ở chỗ cũ; vai trò, trường và loại hồ sơ chọn từ danh sách đã khai báo.
    - Tệp chỉ có `extends: clinic_appointment` và `name: my_clinic`: bảng bên vẽ sơ đồ của mẫu, form không báo lỗi hay cảnh báo, hiện hai vai và hai loại hồ sơ của mẫu, ô tên và nút xóa của hai vai bị khóa.
    - Sửa mô tả vai `PATIENT`, bỏ hành động và trạng thái `no_show`, rồi xem YAML: tệp chỉ có thêm mô tả đó và hai dòng `no_show: null`, chú thích trong tệp còn nguyên; Xem kế hoạch nhận tệp.
    - Tệp mở rộng `asset_register` với `price: null`: form báo hai lỗi ở trang Giao diện của Tài sản, cùng nội dung như Xem kế hoạch.
    - Tệp mở rộng `clinic_appointment` khai `roles` theo thứ tự `AUDITOR`, `PATIENT`, mỗi vai có một dòng chú thích: sửa mô tả `AUDITOR` ở form thì YAML giữ thứ tự và chú thích của từng vai.
    Chặn `GET /api/v1/models/families` trong tab Network rồi mở Điền form: màn hình báo không tải được các mẫu quy trình kèm nút Thử lại và không cho sửa; bỏ chặn rồi bấm Thử lại thì form mở.
    Trường dữ liệu là bảng, có ô tìm khi hơn 5 trường; bấm một dòng mở phần sửa của trường đó, chỉ với các thuộc tính hợp kiểu.
    Mục Vai trò có ma trận vai trò × loại hồ sơ; ô báo đỏ khi vai trò xử lý quy trình mà không xem được hồ sơ.
    Xóa trường, vai trò hay loại hồ sơ đang được dùng thì hộp xác nhận liệt kê các chỗ dùng.
    Đổi tên một vai trò thì quyền, vai xử lý, `role` của hành động và `escalate.to` đổi theo; đổi tên một trường thì mọi chỗ hộp xác nhận liệt kê đều đổi theo, nên Xem kế hoạch không báo lỗi tham chiếu.
    Ở chế độ form, bảng "Viết được gì trong tệp" nằm dưới khung chính và chỉ nêu phần đang sửa (mỗi trang một nhóm khóa; các bước của quy trình chỉ nêu khóa của bước đó); sơ đồ quy trình nằm ở Quy trình → Tổng quan và mở to được.
    Ở chế độ YAML bảng đầy đủ vẫn ở cột phải cùng thẻ sơ đồ.
    Mọi biểu tượng thùng rác trong form màu đỏ.
    Ở Quy trình → Tổng quan, bấm một trạng thái trên sơ đồ mở Trạng thái với dòng đó được chọn, bấm một mũi tên mở hành động đó, bấm mũi tên tự đóng mở Thời hạn.
    Thêm vai trò xử lý chưa có quyền xem hồ sơ thì cây và trang hiện cảnh báo màu cam; cho quyền thì hết.
    Tệp có lỗi kèm dòng và cột thì cây đánh dấu đỏ đúng mục, và bấm lỗi trong danh sách đầu form thì đi tới mục đó.
    Sửa một trường ở trình soạn rồi dùng một mẫu ở trang Mẫu có sẵn (hoặc mở một mô hình ở trang Mô hình): hộp thoại "Thay bản đang soạn?" hiện ra; Hủy giữ nguyên bản đang soạn, Thay thế mở mẫu, "Lưu bản nháp rồi mở" giữ bản đang soạn thành bản nháp; chưa sửa gì thì mở ngay, không hỏi.
    Đang soạn dở mà sang Hộp việc rồi về Mô hình: bấm **Soạn tiếp** thì bản đang soạn còn nguyên; tải lại, đóng tab, đổi ngôn ngữ hoặc đăng xuất thì được hỏi trước.
    Bấm "Lưu bản nháp" rồi sang Hộp việc ngay: vẫn ở Hộp việc, và về Mô hình thì không còn thông báo chưa áp dụng.
    "Lưu bản nháp" ở tệp mới tạo một bản nháp; mở bản nháp trong trình soạn thì nút là "Lưu vào bản nháp".
    Nút "Quay lại" về đúng trang vừa đứng, kể cả sau khi tải lại trang; tìm kiếm, sắp xếp và bộ lọc ở trang Mô hình và Bản nháp còn nguyên khi quay lại.
    Sửa một chữ thì cạnh tên tệp hiện "Có thay đổi chưa áp dụng"; áp dụng xong mở lại thì hiện "Chưa sửa gì".
    Thêm hành động, đổi mã trạng thái, bỏ hoặc khôi phục một hành động của mẫu, chọn "Tự khai báo, không dùng mẫu": sơ đồ vẽ lại và YAML giữ nguyên dòng chú thích.
23. **Hướng dẫn trong trình soạn:** nút "Phạm vi có thể làm" ở mỗi phần của form và bảng "Viết được gì trong tệp" (ở chế độ form chỉ nêu phần đang sửa) nêu hệ thống chấp nhận gì, mở rộng được gì, tự tạo được gì, tên trạng thái và hành động của từng mẫu quy trình; rê chuột lên một khóa trong YAML hiện giải thích tiếng Việt; trình soạn không gạch chân `when`.
24. **Đổi quy trình khi còn hồ sơ đang mở:** áp dụng một mô hình có loại hồ sơ duyệt (`approval`, hạn `48h`) và nộp một hồ sơ.
    Áp dụng bản mới: thêm trạng thái `checked`, hành động `check` (từ `submitted` sang `checked`), `approve` chỉ từ `checked`, hạn `8h`.
    - Kế hoạch ở mức SAFE, nêu số hồ sơ đang xử lý và áp dụng được.
    - Hồ sơ nộp trước vẫn `approve` thẳng được và giữ hạn `48h`.
    - Hồ sơ nộp sau phải `check` rồi mới `approve`, hạn `8h`.
    - Bản ghi có `process_version`; danh sách, trang chi tiết và thao tác hàng loạt hiện nút theo luật của từng hồ sơ.
    - Trạng thái chỉ luật cũ có vẫn hiện đúng tên.
    - Đổi nhãn, `role`, `handler` hay `require` áp dụng ngay cho cả hồ sơ đang mở.
    - Thêm `require` vào một hành động: kế hoạch vẫn `SAFE`, `CHANGE_ACTIONS` nêu hành động và trường, dải cảnh báo nêu số hồ sơ ở trạng thái nguồn còn thiếu trường; hồ sơ đã đủ trường hoặc đã đóng không được đếm, bỏ `require` thì không có dải cảnh báo.
    - Đổi `booking`, hoặc bỏ quy trình khi còn hồ sơ mở, bị từ chối với lý do.
    - Bỏ một trường mà luật cũ của hồ sơ đang mở còn dùng bị từ chối, kèm số hồ sơ.
    - Thêm luật mà hồ sơ đã duyệt không hợp (bỏ một lựa chọn, thêm `max`, `required`, `required_when` trên trường tệp): còn một hồ sơ đang mở vi phạm thì kế hoạch bị từ chối và chỉ đếm hồ sơ đó; sửa xong thì áp dụng được, dải thông tin nêu số hồ sơ đã đóng được giữ nguyên.
      Sau khi áp dụng, hồ sơ đã duyệt vẫn mở xem được với giá trị cũ, hồ sơ mới bị chặn theo luật mới, và áp dụng lại cùng tệp báo không đổi gì.
    - Bỏ một đơn vị và một lựa chọn chỉ còn hồ sơ đã duyệt dùng: danh sách, trang hồ sơ, tệp CSV, Thống kê và mẫu in vẫn ghi nhãn cũ; ô lọc có mục "(đã bỏ)" và lọc ra đúng hồ sơ đó; biểu mẫu tạo không còn mục đó.
      Người không đọc được hồ sơ nào đang giữ mục đó thì ô lọc của họ không có mục "(đã bỏ)".
      Một trường lựa chọn có mục trùng mã với đơn vị vẫn hiện đúng chữ của nó, không hiện nhãn đơn vị.
    - Xóa tay một ràng buộc rồi ghi vào bảng một dòng chưa đóng vi phạm: xem kế hoạch bằng đúng tệp đang chạy thì bị từ chối kèm số dòng; sửa dòng đó thì kế hoạch là `repair` và áp dụng dựng lại ràng buộc đủ.
    - Bỏ `owner_via` khi hồ sơ đã đóng còn giữ dòng không hợp một luật: kế hoạch bị từ chối và nêu số dòng.
    - Thêm `process` vào một loại hồ sơ chưa có dòng nào thì áp dụng được; khi đã có dòng thì kế hoạch bị từ chối.
    - Khởi động lại backend: hồ sơ cũ vẫn chạy nốt theo luật lúc nộp.
25. **Áp dụng dừng dở:** dừng Keycloak (`docker compose stop keycloak`), áp dụng một thay đổi rồi bật lại thì thẻ mô hình hiện "Đang dừng dở" kèm Tiếp tục áp dụng và Hủy bỏ; Tiếp tục thì phiên bản tăng, Hủy bỏ hỏi xác nhận rồi về phiên bản đang chạy.
    Khi còn dừng dở, thẻ ghi các loại hồ sơ của phiên bản đang chạy; Tiếp tục xong thì thẻ đổi theo tệp mới.
    Với lần áp dụng đầu dừng dở (`ENGINE_FAULT_APPLY_STEP=ENSURE_CLIENT`) thẻ hiện "Chưa có phiên bản", không có loại hồ sơ nào, và Hủy bỏ làm thẻ biến mất.
    Mô hình đã lưu vi phạm luật kiểm: thêm vào `engine.model_version` một phiên bản có `auto_close` gọi hành động `needs_note: true` rồi khởi động lại backend; thẻ của mô hình ở trang **Mô hình** có dải cảnh báo, mô hình vẫn chạy, và áp dụng tệp đã sửa (kèm `base`) xóa cảnh báo.
    Một phiên bản không đọc được (thiếu `roles`) làm thẻ có chip "Không chạy" kèm lý do và không có loại hồ sơ nào, yêu cầu dữ liệu của mô hình trả 409 và `dxos_models_left_out` bằng 1; tệp mới vi phạm vẫn bị từ chối ở kế hoạch.
26. **Người dùng:** tìm, gán và gỡ vai và đơn vị, tạo (mật khẩu tạm phải đổi ở lần đăng nhập đầu), khóa, mở, đặt lại mật khẩu; hộp thoại hiện lịch sử thay đổi và không có mật khẩu nào.
    Quản trị theo dự án: ở trang **Dự án** tạo dự án A và B, đưa một mô hình vào mỗi dự án, bấm **Thành viên** ở A rồi thêm tài khoản `x` làm thành viên và `y` làm quản trị viên.
    Đăng nhập bằng `y`: menu quản trị chỉ có **Người dùng** và **Thành viên dự án**; danh sách chỉ có thành viên của A, hộp thoại của `x` chỉ có vai của mô hình A, không có đơn vị, đặt lại mật khẩu và khóa; `y` gán được vai của mô hình A cho `x`.
    `y` không thêm `x` vào B và không nâng ai lên quản trị viên (403); với tài khoản `ADMIN` thì cả hai làm được.
    Đổi dự án của một mô hình ở trang **Mô hình** hiện hộp xác nhận; xóa dự án khi còn mô hình bị từ chối, còn dự án chỉ có thành viên thì xóa được.
27. **Ứng dụng ngoài:** đăng ký một ứng dụng với một vai của một mô hình, mã bí mật hiện một lần kèm nút sao chép; token lấy bằng mã đó đọc được mô hình đã gán, gọi bảng điều khiển hay quản trị người dùng thì 403.
    Đổi mã thì mã cũ bị từ chối; "Đổi vai" giữ mã cũ lấy được token, token mới mang vai mới và token cũ giữ vai cũ đến khi hết hạn; xóa thì không lấy được token và hồ sơ đã tạo vẫn còn.
    Trang **Dự án**: tạo hai dự án, đưa một mô hình vào dự án A và đăng ký một ứng dụng vào dự án B gọi mô hình đó thì dòng ứng dụng có nhãn "Dùng chéo dự án"; bộ lọc dự án ở trang **Mô hình** và **Ứng dụng ngoài** chỉ hiện đúng nhóm, "Chưa phân loại" vẫn hiện những mô hình và ứng dụng chưa gán; xóa dự án còn mô hình hay ứng dụng thì bị từ chối.
28. **OpenAPI của mô hình:** nhập được vào công cụ API hoặc trình sinh thư viện không lỗi; đổi một trường rồi áp dụng và quay về thì tài liệu đổi theo; người không có vai của mô hình nhận 404.
29. **Danh mục dữ liệu** (ADMIN, mô hình có quy trình và tham chiếu): trang liệt kê vai và ứng dụng ngoài đi vào, nơi dữ liệu đi ra, liên kết giữa loại hồ sơ; mỗi loại hồ sơ có số bản ghi, quyền theo vai và danh sách trường; dữ liệu của trang do API trả và đã có kiểm tự động.
    Đăng ký thêm một ứng dụng ngoài rồi tải lại thì nó hiện ở "Dữ liệu đi vào từ".
    Đầu trang có cảnh báo cho loại hồ sơ có vấn đề chất lượng, nút "Xem chất lượng" mở đúng mục; không có vấn đề thì báo chưa thấy vấn đề.
    Mỗi đích dữ liệu có một câu giải thích; "Lưu trữ dài hạn" chỉ hiện khi mô hình có quy trình.
    Bảng trường có cột "Giá trị đến từ" và "Dùng vào việc gì", hiện đúng `default`, `reference`, `required_when`, `require`, `when`.
    Với mẫu Đề nghị mua sắm, trường **Thành tiền** của dòng hàng ghi được cộng vào trường **Tổng dự kiến** của phiếu.
    Với mẫu Sổ tài sản, trường **Mã tài sản** ghi là một cột của danh sách, nằm trong nhóm Nhận dạng của biểu mẫu và có gợi ý khi nhập; với mẫu Một cửa sinh viên, trường **Lý do** ghi in trong mẫu Kết quả xử lý hồ sơ.
    Mục chất lượng: số đo kèm thời điểm; độ điền, thiếu theo điều kiện và vi phạm ràng buộc khác 0 được tô nổi bật; độ mới theo ô "Không cập nhật quá (ngày)" (30, 90, 180, 365; mặc định 90).
    Bỏ một dòng khỏi điều kiện bằng SQL (`update <bảng> set <trường> = null`) thì "thiếu theo điều kiện" tăng 1; đặt `updated_at` lùi 120 ngày thì số bản ghi chưa đổi tăng 1 với `staleDays=90` và về lại với `staleDays=200`.
    `data-catalog` và `data-lineage` bằng vai không phải ADMIN trả 403; `quality` bằng ADMIN có `sampleSize` bằng số dòng của bảng, bằng vai chỉ thấy dòng của mình thì bằng số dòng của họ, `staleDays=0` thì 400.
30. **Ngừng dùng và gỡ mô hình** (trang Mô hình): tạo một mô hình thử có một hồ sơ đang xử lý.
    Bấm Ngừng dùng trên thẻ (thẻ đang chạy không có nút Gỡ hẳn) và xác nhận: thẻ hiện nhãn "Đã ngừng", rê chuột vào nhãn thì hiện chú giải; ở web nghiệp vụ, danh sách và chi tiết hồ sơ của mô hình có dòng báo ngừng dùng, không có nút tạo, sửa hay xử lý; hộp việc không còn hồ sơ của mô hình.
    Ở Console, nút của thẻ là "Xem mô hình": trình soạn có dải báo kèm nút Mở lại, tệp chỉ đọc, không có Xem kế hoạch hay Lưu bản nháp; bản nháp của mô hình có cùng dải báo và không áp dụng được.
    Bấm Mở lại thì nhãn và dòng báo mất, web ghi được trở lại.
    Ngừng dùng lại rồi bấm Gỡ hẳn khi còn hồ sơ đang xử lý: hộp thoại nêu số hồ sơ theo từng loại kèm dòng báo sẽ mất theo mô hình; gõ đúng tên mô hình thì nút bật, gỡ xong thẻ biến mất; áp dụng lại tệp cùng tên thì phiên bản và mã hồ sơ đếm tiếp.
    Mô hình có `auto_close: {after: 1m, ...}` và hồ sơ đã `resolved`: ngừng dùng, chờ quá 1 phút rồi mở lại; hồ sơ vẫn `resolved`, hạn xử lý dời đúng thời gian ngừng, và chỉ tự đóng sau 1 phút kể từ lúc mở lại.
    `dxos model retire|reopen|remove <mô hình>` cho kết quả tương tự; `remove` bắt gõ lại tên, `--yes` bỏ bước hỏi.

### API và tích hợp

31. **Khóa chống chạy lặp:** `POST /api/v1/data/{model}/{entity}` hai lần với cùng `Idempotency-Key` và nội dung thì cùng `id`, lần hai có `Idempotent-Replayed: true` và không thêm hồ sơ; cùng khóa với nội dung hoặc hành động khác thì 409 `IDEMPOTENCY_KEY_REUSED`; khóa sai khuôn thì 400; yêu cầu lỗi không giữ khóa.
32. **Webhook `chat` với Mattermost thật** (dựng riêng): tạo Incoming Webhook, đặt địa chỉ vào đích `format: chat` của `deploy/webhooks/targets.yml`, khai `webhook` trong mô hình có hạn `1m`, đặt `DXOS_DUE_SOON_BEFORE=20s`.
    Tạo một hồ sơ: kênh nhận lần lượt "Việc mới", "Sắp đến hạn xử lý", "Quá hạn xử lý" với đúng mã hồ sơ, mỗi loại một lần, outbox ghi đã giao.
    Tạm dừng Mattermost hơn 5 giây rồi tạo hồ sơ: API vẫn thành công, outbox ghi lỗi, tiếp tục thì outbox tự gửi lại (có thể trùng một tin).
    Địa chỉ hook sai (404) thì outbox ghi lỗi mà hồ sơ vẫn lưu; trả địa chỉ đúng thì thông báo tự được giao.
33. **Số đo Prometheus** (stack có `onestop` và hồ sơ của `dxos demo`): `/actuator/prometheus` trong container `backend` theo [`docs/04_operate/MONITORING.md`](../04_operate/MONITORING.md): không mật khẩu hoặc sai thì 401, đúng `METRICS_PASSWORD` thì 200 có dòng `dxos_*`; qua cổng `9080` không trả số đo; `METRICS_PASSWORD` trống thì mọi lần đọc trả 401.
    `dxos_records{status=...}` cộng lại bằng số hồ sơ ở danh sách, `dxos_records_overdue` bằng số quá hạn ở Thống kê, nộp thêm một hồ sơ thì tăng một sau tối đa `METRICS_REFRESH_MS`.
    Đích webhook sai làm `dxos_outbox_pending` và `dxos_outbox_oldest_age_seconds` tăng, sửa thì về 0; áp dụng tệp mô hình sai làm `dxos_model_applies_total{result="failed"}` tăng một; không có nhãn nào ngoài `model`, `entity`, `status`, `result`.
34. **Thống kê theo vai:** với vai `unit` và `own`, có và không có bộ lọc, `total` và tổng `byStatus` bằng số dòng của danh sách cùng bộ lọc.
35. **Áp dụng khi đang ghi:** áp dụng một mô hình đổi bảng trong lúc có yêu cầu ghi hồ sơ của mô hình đó thì không có 500 và không hồ sơ nào ghi sai cấu trúc.
36. **Sửa chữa khi áp dụng lại:** áp dụng lại tệp không đổi khi bảng thiếu hoặc thừa cột, đổi kiểu cột, hoặc client, vai, nhóm đơn vị bị xóa thì kế hoạch ghi `repair` đúng loại, áp dụng xong về `unchanged`.

### Hướng dẫn và mẫu mô hình

Kiểm bằng đúng các lệnh và thao tác trong tài liệu.

37. **[`docs/03_integrate/REPORTING.md`](../03_integrate/REPORTING.md)** (stack có `onestop` và `equipment`): kết nối bằng `report_ro` thì thấy bảng của `m_onestop` và `m_equipment`; truy vấn nối hai mô hình trả một dòng mỗi người; `UPDATE` bị từ chối với `permission denied for table request` và đọc `engine.outbox` bị từ chối; `ALTER ROLE` đổi mật khẩu thì mật khẩu cũ bị từ chối và áp dụng lại mô hình không đặt lại mật khẩu.
38. **[`docs/03_integrate/EXTENSIONS.md`](../03_integrate/EXTENSIONS.md):**
    - `dxos client add`, lấy token từ tệp secret, tải OpenAPI đúng như lệnh trong tài liệu; mô hình khác và API quản trị trả 403; hai lần tạo cùng `Idempotency-Key` và nội dung trả cùng `id`, khác nội dung trả 409.
    - `deploy/apisix/local.yaml` với upstream và route mẫu: `docker compose run --rm --no-deps apisix-config --check` đạt với mẫu, và từ chối route thiếu token check, trùng id hoặc đường dẫn lõi, plugin hay schema sai, tham chiếu thiếu.
    - Nạp bằng cùng lệnh bỏ `--check`: gateway nhận cấu hình mới khi sửa hoặc bỏ local, cấu hình lỗi giữ nguyên tệp đầu ra; sau khi nạp, không token hoặc token sai trả 401 và token đúng tới được dịch vụ với nguyên đường dẫn.
    - Nâng bản cài từ archive với tệp local có sẵn: nội dung giữ nguyên, không có trong `.dxos-files`, route riêng vẫn được ghép với cấu hình lõi mới.
39. **Mẫu Đặt lịch khám và Đổi trả hàng** (tài khoản thử, dữ liệu giả): ở trang Mẫu có sẵn bấm Dùng mẫu này rồi áp dụng từng mẫu.
    - `clinic`: người đặt chỉ thấy lịch của mình; trùng giờ cùng phòng bị từ chối lúc đặt, phòng khác thì nhận; người tiếp nhận đi qua xác nhận, tiếp nhận khám và hoàn tất.
    - `retail`: số lượng dưới 1 và thiếu lý do bị từ chối; nhân viên trả phiếu về kèm ghi chú, khách nộp lại rồi nhân viên duyệt; khách không tự duyệt và không đọc được phiếu của người khác.
    - `python3 e2e/api/check_conformance.py clinic retail` đạt.

### Lệnh `dxos` ngoài stack kiểm

40. **`dxos history verify`** với chuỗi gồm hash phiên bản 1, 2 và 3: sửa phần bất biến, xóa hoặc chèn một dòng `record_event` bằng SQL thì chỉ ra dòng đầu tiên bị đổi; đổi tên người thực hiện, ghi chú hoặc chi tiết của dòng phiên bản 2 trở đi không làm đổi hash hay điểm neo, còn đổi mã người thực hiện thì chuỗi vỡ ở dòng đó; trả phần bất biến về giá trị cũ thì chuỗi nguyên vẹn.
41. **`dxos reconcile`:** xóa container `backend` thì chạy lại; sau `dxos stop` thì không bật lại; mọi service có chính sách restart `unless-stopped`.
42. **`dxos demo`** (stack có `dxos-cli`): tạo bốn tài khoản `judge_*` và 40 hồ sơ; `judge_student` thấy hồ sơ của mình, mỗi cán bộ chỉ thấy đơn vị mình, `judge_supervisor` thấy mọi hồ sơ và không có nút Tạo mới; chạy lại không nộp thêm hồ sơ và in mật khẩu mới; `dxos demo remove` gỡ bốn tài khoản.
43. **`dxos client add`, `list`, `role`, `rotate`, `remove`:** secret chỉ in ở `add` và `rotate`; `role` đổi vai mà secret cũ vẫn lấy được token và token mới mang vai mới; `rotate` làm secret cũ bị từ chối; `remove` làm client không lấy được token.
    `dxos project add`, `list`, `remove`, `dxos model project`, `dxos client project` và `--project` của `client add` gán và gỡ dự án; dự án còn mô hình hoặc ứng dụng, hoặc không có, thì lệnh trả lỗi; `dxos project member add`, `list`, `remove` thêm, liệt kê và bớt thành viên theo tên đăng nhập, tên không có thì lệnh trả lỗi.
44. **`dxos client browser add`:** tạo public client chỉ dùng Authorization Code với PKCE S256, có mapper audience và nhóm, lưu origin chính xác vào `CORS_ALLOWED_ORIGINS`; preflight từ origin đó được nhận, đăng nhập PKCE gọi được API; HTTP ngoài loopback và wildcard bị từ chối trước khi tạo client.
45. **Lưu trữ theo lịch:** `dxos archive schedule install` rồi `systemctl --user start dxos-archive.service`: `deploy/archive.log` ghi lượt chạy, `dxos archive list` thấy lần chạy mới khi có hồ sơ đã đóng quá `ARCHIVE_AFTER_DAYS`, chạy lần nữa không ghi lại các hồ sơ đó.
    Hai tệp unit, lệnh gọi `systemctl` và việc gỡ có kiểm tự động với `systemctl` giả; bộ hẹn giờ của systemd thật không chạy được trên máy CI nên phần này kiểm tay.
    `dxos archive check --store` khớp manifest; khóa S3 sai thì `list` và `auto` thoát mã 1 và không in khóa; `schedule uninstall` gỡ hai tệp đơn vị.
46. **`dxos gitops`, nguồn mô hình** (stack có `dxos-cli`, kho git cục bộ có một tệp mô hình mới):
    - `report`: `sync` ghi `drift`, `status` thoát mã 2 và chưa có schema `m_<mô hình>`; `approve` bị từ chối.
    - `approve`: `sync` ghi `pending`, `approve` với commit khác bị từ chối, đúng commit thì `applied` và `status` thoát mã 0.
    - `auto`: trường mới tùy chọn được áp dụng, xóa trường nằm chờ ở `pending`, `git revert` rồi `sync` thì về `in-sync`.
    - Tệp hỏng không chặn tệp khác: `failed` cho tệp hỏng, `sync` thoát mã 1, các tệp còn lại vẫn được xét.
47. **`dxos gitops`, nguồn hạ tầng** (bản cài thử đã chạy `install.sh`, `COMPOSE_PROJECT_NAME` riêng, kho DX-OS cục bộ):
    - Cùng nội dung thì `in-sync`; commit sửa, thêm và bỏ một tệp thì `drift` với đúng ba con số `changed`, `added`, `removed`.
    - `approve`: `pending`, commit sai bị từ chối, đúng commit thì `applied`, tệp trong bản cài khớp kho và `apisix/local.yaml` giữ nguyên.
    - `GITOPS_INFRA_MODE=auto` thiếu `GITOPS_REQUIRE_SIGNED=true` bị từ chối; commit không ký bị từ chối (mã 1, không đổi gì), commit ký đúng khóa được áp dụng.
    - `GITOPS_INFRA_REF` là tag `vX.Y.Z` thì `DXOS_IMAGE_TAG` đổi theo sau khi áp dụng; là nhánh thì giữ nguyên.
    - `update.sh` lỗi thì lượt áp dụng báo `failed` và thoát mã 1, các lượt sau chạy lại cho đến khi thành công rồi mới `in-sync`; `approve infra` với `--accept` khác `SAFE` bị từ chối.
48. **`dxos gitops`, chung hai nguồn:**
    - Nhánh không tồn tại thì `sync` thoát mã 1, `status` nêu nguyên nhân và giữ các mục của lượt tốt trước; `GITOPS_*` sai bị `sync` và `doctor` từ chối với cùng thông báo.
    - Địa chỉ SSH với host lạ, khóa sai hoặc khóa có quyền rộng bị từ chối, mỗi lỗi ghi nguyên nhân riêng.
    - API tắt thì nguồn mô hình ghi `error` và thoát mã 1.
    - `dxos gitops install` tạo timer và `uninstall` gỡ; `history.log` ghi mỗi lần commit hoặc kết quả đổi.
49. **Kế hoạch khi đổi quyền truy cập:** áp dụng một mẫu (ví dụ `equipment`), sửa `access` của một loại hồ sơ rồi chạy `dxos plan <tệp>` (bản chữ ghi "Widen access", "Narrow access"...; `dxos plan --json <tệp>` ghi các mã dưới đây) hoặc bấm Xem kế hoạch ở trình soạn:
    - `own` sang `all` ra `WIDEN_ACCESS` với `BORROWER: own → all`; `all` sang `read` ra `NARROW_ACCESS`.
    - Thêm một vai vào `access` ra `GRANT_ACCESS` (`AUDITOR: none → read`); bỏ một vai ra `REVOKE_ACCESS` (`BORROWER: own → none`).
    - `own` sang `assigned`, hoặc `read` sang `own`, ra `CHANGE_ACCESS`.
    - `GRANT_ACCESS` và `WIDEN_ACCESS` ở mức `MIGRATION` kèm câu hỏi `role BORROWER gets wider access to ...`: `dxos apply` không có `--accept MIGRATION` thoát mã 1 và không đổi gì, khung Kế hoạch đòi tick "mở rộng quyền của vai", và `dxos gitops` ở chế độ `auto` để kế hoạch đó chờ duyệt.
    - `NARROW_ACCESS`, `REVOKE_ACCESS` và `CHANGE_ACCESS` ở mức `SAFE`, `dxos apply` không cần `--accept`; chỉ đổi nhãn thì không có dòng quyền nào, và tệp giống mô hình đang chạy thì `dxos plan --check` thoát mã 0.
    - Thêm `ai: {agents: read}` vào một loại hồ sơ có dòng con ra `OPEN_AGENTS` cho cả loại đó và dòng con, mức `MIGRATION`, kèm câu hỏi nêu nơi nội dung sẽ tới; bỏ đi ra `CLOSE_AGENTS` ở mức `SAFE`.
    - Khung Kế hoạch ghi nhãn đúng ở tiếng Việt và tiếng Anh, dòng `vai: cũ → mới` hiện dưới nhãn.
50. **Lịch làm việc:** áp dụng một mô hình có `calendars` (ngày làm thứ Hai đến thứ Sáu, giờ `['08:00-12:00', '13:00-17:00']`) và hai loại hồ sơ có quy trình, một có `calendar: office` và `deadline: 4h`, một có `deadline: 1d` cùng lịch, một không có lịch:
    - Hồ sơ tạo 15:00 thứ Hai ở loại hồ sơ `4h` có `handle_by` 10:00 thứ Ba; loại hồ sơ `1d` có `handle_by` 15:00 thứ Ba; hồ sơ tạo chiều thứ Sáu hoặc ngày nghỉ tính từ lần mở cửa kế tiếp; loại hồ sơ không có lịch có `handle_by` đúng bằng lúc tạo cộng hạn.
    - Hành động đưa hồ sơ vào trạng thái chờ xử lý (như `start`) đặt lại `handle_by` theo lịch.
    - `dxos lint` và Xem kế hoạch báo lỗi theo dòng và cột cho lịch không khai, giờ chồng nhau, giờ kết thúc trước giờ bắt đầu, `days` rỗng, ngày nghỉ sai dạng hoặc trùng, và `calendar` không có `deadline`.
    - Đổi giờ của lịch đang dùng, hoặc bỏ `calendar` khỏi quy trình, ra `CHANGE_CALENDAR` ở mức `SAFE` và áp dụng được khi loại hồ sơ còn hồ sơ đang xử lý (hồ sơ mở giữ lịch cũ); một lịch không quy trình nào dùng mà đổi vẫn ra một dòng `CHANGE_CALENDAR`.
    - Một tệp `extends` khai lại `office` chỉ với `hours` giữ `days` của mẫu và thêm lịch mới theo tên.
    - Form quy trình (bước Thời hạn) ở trình soạn có ô Lịch làm việc với các lịch đã khai, báo đỏ khi tên lịch chưa khai, và đủ ở tiếng Việt và tiếng Anh.
51. **Điều kiện nối nhiều phép:** áp dụng một mô hình có loại hồ sơ `loan` với `amount` (number), `kind` (choice `book`, `pen`, `Phần mềm`) và `note` (text), một hành động có `when: "amount > 100 and (kind == book or kind == pen)"` và `note` có `required_when: "amount > 100 and not kind == \"Phần mềm\""`:
    - Hồ sơ `amount` 500, `kind` book: hành động làm được, và `note` để trống bị API từ chối với `is required when amount > 100 and not kind == "Phần mềm"`.
    - Hồ sơ `amount` 500, `kind` Phần mềm: hành động bị 409 `CONDITION_NOT_MET`, và `note` để trống được chấp nhận.
    - Hồ sơ `amount` 50, `kind` book: hành động bị 409.
    - Điều kiện cũ một phép (`kind == Phần mềm`, không nháy) vẫn đọc được; `when: "amount > 1 and"` và ngoặc không đóng bị `dxos lint` từ chối kèm dòng, cột và chỗ sai; chín phép so sánh hoặc ngoặc lồng bốn cấp bị từ chối.
    - Áp dụng `required_when` nối nhiều phép vào loại hồ sơ còn hồ sơ chưa đóng vi phạm thì kế hoạch bị từ chối và nêu số dòng vi phạm, đếm đúng theo điều kiện nối.
    - `GET /api/v1/meta/models/<tên>/entities/<loại hồ sơ>` và `x-dxos-required-when` của OpenAPI trả điều kiện nối dạng `{op: "and", conditions: [...]}`, điều kiện một phép vẫn `{field, op, value}`.
    - Ở web: nút hành động của hồ sơ không đạt điều kiện bị mờ kèm gợi ý "Chỉ thực hiện khi ... và (... hoặc ...)", ô `note` báo đỏ đúng lúc, và trình soạn hiện điều kiện nối ở bảng hành động.
52. **`dxos connect`** (stack có `dxos-cli`, đã áp dụng `examples/order_approval/dxos.yaml`, `PUBLIC_HOST` còn `localhost`):
    - Trong thư mục `examples/order_approval` không có `.env`: `dxos connect order_approval --role REQUESTER --role APPROVER` ghi `.env` quyền `600` có `DXOS_BASE_URL=http://host.docker.internal:<cổng>` và bốn biến client, không in secret, và `dxos client test` đạt.
    - `docker compose run --rm app` in `filed order 1, status submitted` và `approved order 1, status approved`.
    - Chạy lại không đổi tệp (`Nothing new to write`).
    - Xóa dòng `DXOS_APPROVER_CLIENT_SECRET`: chạy lại bị từ chối và nói dùng `--rotate`; với `--rotate` thì có secret mới và `dxos client test` đạt.
    - Vai không có trong mô hình bị API từ chối và không ghi secret nào; `--app` quá dài bị từ chối; `--prefix DXOS_RETAIL --app shop` ghi `DXOS_RETAIL_<VAI>_CLIENT_*` và tệp thiếu dòng cuối vẫn được nối đúng dòng.
53. **Webhook tới ứng dụng cùng máy** (stack đầy đủ, một máy chủ nhận tạm nghe trên `0.0.0.0:<cổng>`, mô hình có `webhook: <tên>`):
    - Trong `deploy/webhooks/targets.yml` khai `<tên>` với `url: http://host.docker.internal:<cổng>/hook` và `secret`.
    - Một thay đổi hồ sơ làm máy chủ nhận được `POST` JSON kèm chữ ký.
    - `docker compose exec backend grep host.docker.internal /etc/hosts` trả một dòng địa chỉ.
54. **Ví dụ `appliance-store`** (stack đầy đủ, làm theo `examples/appliance-store/README.md` trên một thư mục chỉ có ứng dụng):
    - Chưa nối DX-OS: ứng dụng chạy, chi tiết đơn không có biểu mẫu Đổi trả và Bảo hành, `/claims` trả 404.
    - Sau khi áp dụng hai mô hình, đăng ký hai tài khoản máy, ghi `.env` và thêm `env_file`, `extra_hosts`: biểu mẫu hiện ra, phiếu đổi trả và bảo hành gửi được, quản lý duyệt thì mở lại trang ứng dụng thấy "Đã duyệt", phiếu bảo hành quá hạn 2 phút hiện "Quá hạn".
    - Sản phẩm chưa có ở DX-OS: ứng dụng báo "nhờ quản lý thêm vào mục Sản phẩm" và không tạo phiếu.
    - `./reset.sh --keep-dxos` xóa container, ảnh, dữ liệu và `.env` của ứng dụng, đưa `docker-compose.yml` về như cũ và gỡ hai tài khoản máy; `./reset.sh` còn gỡ DX-OS cùng dữ liệu.
    - Ba phép thử của mục "Vì sao không tự viết vòng duyệt": 403 khi tài khoản máy gọi `approve`, `dxos history verify` báo dòng bị sửa rồi nguyên vẹn sau khi khôi phục, `LOSS` cần `--accept LOSS` và đổi hạn bị từ chối khi còn phiếu mở.

55. **Người xử lý theo trường và nhiều bên đồng ý** (stack đầy đủ, mô hình dùng họ mẫu `approval` có vai ACCOUNTANT và MANAGER, và trường `manager` kiểu `user`):

    ```yaml
    approve: {approvals: [ACCOUNTANT, "field:manager"]}
    reject: {by_field: manager, needs_note: true}
    ```

    - Hồ sơ có `manager` là người A; giao diện ẩn nút `approve` và nút Từ chối với một người khác giữ vai MANAGER.
      Gọi API bằng token của họ: `POST .../actions/approve` trả `403` (`NOT_A_PARTY`), `POST .../actions/reject` trả `403` (`NOT_DESIGNATED`).
    - ACCOUNTANT bấm `approve` được một lần; hồ sơ chưa chuyển, trang hồ sơ nêu A còn chờ ở mục **Các bên cần đồng ý**, và trang A đang mở sẵn tự ghi ACCOUNTANT đã đồng ý.
    - Một ACCOUNTANT khác đang mở sẵn hồ sơ thì nút `approve` của họ tự mất.
    - Giao diện ẩn nút `approve` với ACCOUNTANT đã đồng ý, nên gọi lại API `POST .../actions/approve` bằng token của họ: `409` (`ALREADY_APPROVED`).
    - Hộp việc của ACCOUNTANT không còn hồ sơ khi mọi hành động khác của trạng thái chỉ dành cho A; Hộp việc của A vẫn còn.
      Mẫu `approval` có thêm hành động `return` cho vai xử lý, nên đặt `role` của `return` về vai không phải ACCOUNTANT trước khi kiểm.
    - A bấm `approve` thì hồ sơ chuyển và lịch sử có hai dòng `approval`.
    - Làm lại với hồ sơ khác: sau một lượt `approve`, A bấm `reject` thì hồ sơ bị từ chối và lượt đồng ý bị xóa.
    - Khóa tài khoản A trong Keycloak rồi tải lại trang của người giữ vai MANAGER kia: nút `approve` và nút Từ chối hiện và bấm được.
      Mở khóa A và tạo một hồ sơ mới đang chờ trước các phép thử tiếp theo, vì các hồ sơ trước đã đổi trạng thái.
    - Sau một lượt `approve` của A, đổi `manager` sang người B: mục **Các bên cần đồng ý** báo bên `manager` chưa đồng ý, B đồng ý được.
    - Sau một lượt `approve` của ACCOUNTANT, người nộp sửa một trường của hồ sơ: trang A đang mở tự báo bên ACCOUNTANT đang chờ, và A bấm `approve` thì hồ sơ chưa chuyển.
      ACCOUNTANT bấm `approve` lần nữa thì hồ sơ chuyển.
    - A vừa là `manager` vừa giữ vai ACCOUNTANT bấm `approve` thì đồng ý cho bên `manager`; một ACCOUNTANT khác bấm `approve` thì hồ sơ chuyển.

### Trợ lý

56. **Giá trị điền sẵn, khóa ghép và tham chiếu nhiều hồ sơ** (stack đầy đủ, một mô hình có loại hồ sơ `course` và loại `signup`):

    ```yaml
    signup:
      fields:
        course: {type: reference, to: course, required: true}
        person: {type: user, default: me}
        day: {type: date, default: today}
        at: {type: datetime, default: now}
        friends: {type: reference, to: course, multiple: true}
      unique: [[course, person]]
    ```

    - Tạo một `signup` chỉ gửi `course`: `person` là người gọi, `day` là hôm nay, `at` là lúc gọi; gửi `person: null` thì trường để trống.
    - Form tạo `signup` hiện sẵn người đang đăng nhập ở `person` và hôm nay ở `day`; ô `at` trống kèm ghi chú lấy lúc tạo hồ sơ; xóa `person` rồi lưu thì hồ sơ để trống trường đó, mở form sửa cũng trống.
    - Tạo lần hai cùng `course` và cùng người: `400`, lỗi ở `course` (`already exists with the same person`); đổi sang `course` khác thì được.
    - Gửi `friends` là mảng id của hai `course`: lưu và trả đúng mảng; gửi một id không có thật thì `400` (`refers to a record that does not exist`); gửi một chuỗi thay cho mảng thì `400`.
    - `GET .../signup?filter.friends.contains=<id>` chỉ trả các `signup` có id đó; xóa một `course` còn nằm trong `friends` thì `409` (`STILL_REFERENCED`).
    - Form tạo `signup` có ô chọn nhiều hồ sơ cho `friends`, danh sách hiện các chip tên, xuất CSV ghi tên cách nhau bằng dấu chấm phẩy.
    - Trình soạn mô hình: mục Thông tin chung của loại hồ sơ có "Không trùng khi ghép nhiều trường" thêm và xóa khóa; trường `reference` có ô "Chọn nhiều hồ sơ"; trường `datetime` và `user` có ô điền sẵn; trường `date` nhận `today`.
    - Mô hình đã có hai `signup` cùng `course` và người, thêm `unique: [[course, person]]` rồi xem kế hoạch: mức `MIGRATION`, nêu `UNIQUE_KEY` với số dòng, áp dụng bị từ chối cho đến khi sửa dữ liệu.
    - Thêm trường `date` bắt buộc có `default: today` khi còn hồ sơ chưa đóng: kế hoạch nêu `NEW_REQUIRED` với số dòng.
    - Hai khóa mà tên trường nối vào nhau, như `[a_b, c]` và `[a, b_c]` cùng một loại hồ sơ, cùng áp dụng được; một trường `a_b_c` có `unique: true` đi cùng cũng được.
    - Loại hồ sơ và trường `reference` nhiều hồ sơ đều dài 40 ký tự vẫn áp dụng được.
    - Loại hồ sơ con (`owner_via`) có trường `reference` nhiều hồ sơ nhưng không có trường `text`: tạo, sửa và xóa dòng đều không lỗi.
    - Tạo một `signup` nêu `friends` có `course` X trong lúc xóa chính `course` X: một trong hai bị từ chối (`400` hoặc `409`), không để lại id không có thật trong `friends`.
    - Mô hình đã có hai dòng cùng `a`, thêm trường `b` có `default: Y` cùng `unique: [[a, b]]`: kế hoạch nêu `UNIQUE_KEY` với số dòng trùng.
    - Mô hình của một `date` có `min` ở tương lai và `default: today`: tạo hồ sơ không gửi ngày bị `400` ở trường đó.
    - OpenAPI của mô hình ghi `maxItems: 200` cho trường `reference` nhiều hồ sơ; một danh sách dài hơn 200 id bị `400`.
    - Danh sách có hơn 200 id khác nhau ở cột nhiều hồ sơ vẫn hiện đủ chip.
    - Trình soạn: đổi tên một trường nằm trong khóa ghép thì khóa đổi theo; xóa trường đó thì hộp xác nhận nêu "Khóa không trùng nhiều trường".

57. **Chạy thử bản nháp** (trang Bản nháp): bấm vào một dòng bản nháp có quy trình, mở tab Chạy thử và bấm Chạy thử.
    Làm theo các bước gợi ý: tạo hồ sơ với vai người nộp, rồi bấm hành động với vai xử lý; câu trả lời nêu trạng thái mới, vai không có quyền thì bị từ chối, và để trống trường bắt buộc thì nêu tên trường kèm mã `400`.
    Với mô hình có vai `own` hoặc `unit`, chọn người thứ hai (`VAI#2`) hoặc người của đơn vị khác (`VAI@ĐƠN_VỊ`): hồ sơ của người kia không hiện trong danh sách và gọi vào thì trả `404`.
    Với vai vừa tạo vừa xử lý hồ sơ mà không được tự quyết định, người tạo duyệt thì bị `403`, còn `VAI#2` duyệt được.
    Ở tab Kịch bản, dán kịch bản vào mục tệp kịch bản: nút thành "Lưu và chạy"; sửa một điều kiện cho sai thì bước đó hiện ✗ cùng câu nêu mong đợi và thực tế, còn "Chi tiết" nêu điều kiện không đúng và câu trả lời, theo ngôn ngữ của giao diện.
    Ở danh sách bước, ô Kết quả mong đợi có "Bị từ chối: dữ liệu chưa hợp lệ" cho bước đòi `400`, và bước đòi một mã khác, như `503`, hiện "Trả mã 503".
    Với bản nháp từ mẫu Đề nghị mua sắm, kịch bản tạo phiếu kèm hai dòng hàng chạy đúng và Áp dụng không bị chặn.
    Ô "Chạy kịch bản kiểm trước khi áp dụng" đang chọn: kịch bản sai thì Áp dụng báo lỗi và chưa áp dụng gì; bỏ chọn thì áp dụng bình thường.
    Mở cùng một bản nháp ở hai tab, sửa và lưu ở tab thứ nhất: Chạy kịch bản, Chạy thử hoặc Áp dụng ở tab thứ hai báo "Bản nháp vừa được sửa, hãy xem lại bản mới".
    Đã mở ba bản tạm thì mở thêm vẫn được và bản cũ nhất của cùng người đóng lại.
    Sau khi kết thúc chạy thử, lịch sử và hàng đợi sự kiện của mô hình thật không có dòng mới và `GET /api/v1/history/verify` vẫn đạt; khởi động lại backend thì bản tạm biến mất.
    `dxos model test <tệp mô hình> <tệp kịch bản>` in từng bước và thoát `0`; kịch bản sai thì thoát `1`, `dxos apply --scenario` không áp dụng gì.

58. **Trợ lý nghiệp vụ:** theo [`assistant/README.md`](../../assistant/README.md), chạy stack ở chế độ full, áp dụng một mẫu có nhiệm vụ phân loại, rồi liên kết tài khoản cán bộ.
    Bấm "Rà loại hồ sơ" ở Hộp việc (nút chỉ có khi có hồ sơ đang chờ) và kiểm hồ sơ cần rà lên đầu, có màu nổi bật.
    Kiểm mỗi hồ sơ cần rà có độ tự tin theo phần trăm, và tài khoản chưa liên kết bấm rà thì được nhắc liên kết.
    Bấm "Cần rà" để mở hồ sơ, xem "Căn cứ trong hồ sơ" và xác nhận lưu đề xuất.
    Rà lại và kiểm số hồ sơ cần rà giảm.
    Kiểm ghi chú phòng khám chỉ nêu triệu chứng không có đề xuất.
    Kiểm hai chủ không đọc/ghi chéo, giá trị trùng không tạo lịch sử sửa và tắt trợ lý không cản nghiệp vụ, và chế độ core không có trợ lý.
    Kiểm "Hủy liên kết" làm trợ lý không đọc được hồ sơ nữa và xóa phiên của Keycloak; `dist/rotate.js` giữ nguyên liên kết sau khi thay master key.
    Kiểm nâng cấp giữ liên kết SSO và lịch sử, không thực thi lại đề xuất cũ; sau khôi phục từ sao lưu, người dùng liên kết lại tài khoản.

59. **Cô lập của trợ lý:** kiểm container `assistant-control` không ra được Internet, và tắt trợ lý bằng bước 4 của `assistant/README.md` không để lại container hay route.

60. **Hồ sơ có dòng, trường tính và điều kiện so hai trường** (stack đầy đủ, một mô hình có loại hồ sơ `item`, `claim` và `claim_line`):

    ```yaml
    item:
      fields:
        unit_price: {type: number}
    claim:
      fields:
        title: {type: text, required: true}
        starts: {type: date}
        ends: {type: date, valid_when: "ends >= starts"}
        days: {type: number, formula: "ends - starts"}
        total: {type: number, rollup: "sum(claim_line.amount)"}
        parts: {type: number, rollup: "count(claim_line)"}
        note: {type: text, required_when: "total > 100"}
    claim_line:
      owner_via: claim
      fields:
        claim: {type: reference, to: claim, required: true}
        item: {type: reference, to: item}
        price: {type: number, copy: "item.unit_price"}
        amount: {type: number}
    ```

    - Tạo `claim` có `ends` trước `starts`: `400`, lỗi ở `ends` (`must satisfy ends >= starts`); sửa `ends` thành bốn ngày sau `starts` thì được và `days` là 4.
    - Tạo `claim` kèm `_lines` có hai dòng `amount` 10 và 5: `total` là 15, `parts` là 2; thêm một dòng có `amount` 1 thì `total` là 16, `parts` là 3.
    - Tạo `claim` kèm hai dòng `amount` 60 và 60 mà không có `note`: `400`, lỗi ở `note`.
      Form tạo `claim` cộng `total` theo các dòng đang nhập và đánh dấu `note` bắt buộc khi tổng vượt 100.
    - Gửi `total` khi tạo `claim`: `400`, lỗi `is calculated by the system`.
    - Đọc `claim`, sửa `amount` của một dòng, rồi sửa `claim` kèm `version` đã đọc: `409` (`ERR_CONCURRENT_MODIFICATION`); không kèm `version` thì được.
    - Một dòng chọn `item` có `unit_price` 7: `price` của dòng là 7; đổi `unit_price` của `item` thành 9 thì `price` của dòng vẫn là 7.
    - Form tạo `claim` có bảng nhập dòng; trang `claim` liệt kê dòng, mục lịch sử có `lines_changed` nêu dòng thêm, đổi và xóa.
    - Xuất CSV danh sách `claim`, chọn kèm `claim_line`: mỗi dòng con một hàng, cột của `claim` lặp lại.
61. **Chỗ bị đụng khi sửa quy trình:** áp dụng `backend/dx-engine/src/test/resources/effects/refund.yaml`, sửa bản sao của tệp rồi chạy `dxos plan <tệp>`.
    - Đổi `amount <= 5000000` thành `amount <= 3000000`: `To read again` chỉ có `action request.lead_forward`, `Good to know` có `role LEAD`, `Not seen` có việc làm ngoài DX-OS; mức `SAFE`.
    - Bỏ vai `AUDITOR`: kế hoạch có dòng `Drop role: AUDITOR`, khung Kế hoạch trên web ghi **Bỏ vai**.
    - `dxos plan --json <tệp>` có `affected` và `unseen`; chỉ đổi nhãn thì `affected` rỗng.



## 7. Hồi quy

- Đăng nhập SSO qua Keycloak ở web hoạt động.
- `docker compose up -d --build` từ clone sạch lên đủ tám service healthy: `postgres`, `keycloak`, `seaweedfs`, `backend`, `frontend`, `portal`, `monitor`, `apisix`.
- Màn hình giám sát `/monitor/` mở được với tài khoản ADMIN.
- Không còn từ khóa của ứng dụng cũ:

```bash
grep -rIlw -i -E 'farm|lab|farmer|DXOS_APP|dx-host|app-farm|app-lab|dx-core-api' \
  --exclude-dir=node_modules --exclude-dir=target --exclude-dir=.git --exclude-dir=docs \
  --exclude-dir=dist .
```

## 8. Sự cố thường gặp

| Hiện tượng | Cách xử lý |
|---|---|
| `release version 21 not supported` | Đặt `JAVA_HOME` về JDK 21 |
| Flyway báo "more than one migration with version 1" khi test | Chạy `./mvnw clean verify` |
| Keycloak không có vai `keycloak_app` | Thư mục dữ liệu Postgres đã có từ trước; dựng lại bằng `./reset.sh` để `deploy/postgres/init` chạy |
| `check_api.py` lỗi ở bước đầu | Cơ sở dữ liệu đã có mô hình; dựng lại stack rỗng |
| Script in `waiting: too many requests in this minute` | Giới hạn tốc độ của gateway; script tự chờ hết phút rồi gọi lại |
| Áp dụng mô hình trả 502 `ERR_ACCOUNT_SERVICE_DENIED` | Tài khoản dịch vụ `dxos-backend-admin` thiếu quyền hoặc scope `kc-admin-api`; xem [`sso/README.md`](../../sso/README.md) |
| Kết quả không khớp mã vừa sửa | Image `dxos-backend:local` cũ hơn mã; chạy `docker compose build` rồi tạo lại service |
| Cổng 9080 hoặc 5432 bị chương trình ngoài stack chiếm (`dxos doctor` báo `FAIL`) | Đổi `APISIX_HOST_PORT`, `POSTGRES_HOST_PORT` trong `deploy/.env` hoặc dừng chương trình đó; cổng do container của stack giữ thì không phải lỗi |
