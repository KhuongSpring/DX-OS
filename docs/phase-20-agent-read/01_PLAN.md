# Plan thực hiện: Phase 20

Plan tổng quan theo từng work package (WP).
Việc chi tiết nằm ở [`02_CHECKLIST.md`](./02_CHECKLIST.md).
Thứ tự làm: Spec → Swagger → Code.

## Nhánh và pull request

Áp dụng cho cả phase 20 và 21.

```text
Khuong/main
  └─ feature/agent-records            nhánh tổng hợp của cả hai phase
       ├─ docs/agent-records-plan     plan này
       ├─ <type>/<slug>               mỗi WP một nhánh
       └─ ...
```

- Mỗi WP tách từ `feature/agent-records` và mở pull request vào lại nhánh đó.
- WP sau tách nhánh khi WP nó phụ thuộc đã merge.
- `feature/agent-records` chỉ merge vào `Khuong/main` một lần, khi cả hai phase đã đóng.
- Merge `Khuong/main` vào nhánh tổng hợp thường xuyên để không lệch.
- Pull request vào nhánh tổng hợp không chạy CI, vì workflow chỉ nghe `main` và `Khuong/main`.
  Vì vậy mở sẵn một pull request nháp từ `feature/agent-records` vào `Khuong/main`: mỗi WP merge vào là CI chạy trên toàn bộ.
- Hai phase này không tạo issue cho từng WP; pull request ghi mã WP nó làm.

## Thứ tự và phụ thuộc

```text
WP20-01 kiểm trước
  ├─ WP20-02 công tắc ── WP20-03 cửa đọc ở lõi ──┐
  │                                              ├─ WP20-04 công cụ đọc ── WP20-05 nối Agent của nhân viên
  └──────────────────────────────────────────────┘
WP20-06 tài liệu và đóng phase
```

Mốc chạy trọn đầu tiên là WP20-04: Agent trên cùng máy đọc được việc đang chờ.

## WP20-01: Kiểm trước

- Mục tham chiếu: D4, D5.
- Mục tiêu: các giả định có thể làm đổi thiết kế được kiểm trên stack thử trước khi viết mã.

**Hướng làm**

| # | Giả định | Sai thì |
|---|---|---|
| G1 | Client đổi token thứ hai nhận được token của `dxos-agent`, và phiên bị thu hồi thì không đổi được nữa | Dùng một client chung, tách quyền bằng dấu hiệu khác |
| G2 | Token đổi mang vai của mọi mô hình và nhóm đơn vị, không mang `ADMIN`, và bị API tài khoản Keycloak từ chối | Lúc áp dụng mô hình thì gắn từng vai vào client |
| G3 | Thêm một phạm vi cần đồng ý vào `dxos-agent` thì phiên đã nối phải hỏi lại người dùng | Đổi mã client của Agent, người đang nối phải nối lại |
| G4 | Client MCP mã mở và Claude Code nối được tới bản cài có HTTPS ở máy khác, callback về `localhost` của máy nhân viên | Sửa cách đăng nhập trước khi làm WP20-05 |

- Client tạm và mô hình thử nằm trên stack dùng một lần, không trên dữ liệu của stack chính.

**Phạm vi ảnh hưởng**

- Module: không.

**Kết quả đầu ra**

- Mỗi giả định có kết quả đúng hoặc sai ghi vào mục này; sai thì sửa plan trước khi sang WP sau.

## WP20-02: Công tắc trong tệp mô hình

- Mục tham chiếu: D3, Q1, Q3, Q4.
- Mục tiêu: người viết mô hình bật Agent cho từng loại hồ sơ, và việc bật hiện rõ trong kế hoạch.

```yaml
entities:
  return_request:
    ai:
      agents: read
```

**Hành vi thay đổi**

| Tình huống | Hành vi hiện tại | Hành vi sau thay đổi |
|---|---|---|
| Khai `ai` mà không có `tasks` | Báo lỗi | Hợp lệ khi có `agents` |
| Khai `ai.agents: read` | Báo khóa lạ | Loại hồ sơ mở cho Agent đọc |
| Không khai | | Agent không thấy loại hồ sơ này |
| Bật hoặc tắt rồi lập kế hoạch | | Kế hoạch có dòng riêng, nói rõ nội dung sẽ tới dịch vụ AI mà nhân viên dùng |

**Hướng làm**

- `dx-model`: đọc khóa, báo lỗi theo dòng và cột, thêm vào `model-v1.schema.json`; phase này chỉ nhận giá trị `read`.
- `dx-engine`: `ModelDiff` có loại thay đổi riêng, mức `SAFE` vì không động tới dữ liệu đã lưu; `ModelSummary` và màn xem lại bản nháp nêu loại hồ sơ nào mở cho Agent.
- Tệp dùng `extends` bật hoặc tắt được trên mẫu nó mở rộng.
- Web: công tắc ở phần "Trợ lý nghiệp vụ" của trình soạn, chú thích trong `formGuide.ts`, chữ tiếng Việt và tiếng Anh.

**Phạm vi ảnh hưởng**

- Module: `dx-model`, `dx-engine`, frontend.
- File chính: `ModelParser.java`, `Model.java`, `model-v1.schema.json`, `ModelDiff.java`, `ModelSummary.java`, `ModelForm.tsx`, `formGuide.ts`.
- Vai và client bị ảnh hưởng: không.
- Tương thích ngược và dữ liệu cũ: không cần migration; mô hình đang chạy không phải sửa và mặc định là đóng với Agent.

**Kết quả đầu ra**

- Tệp có khóa áp dụng được, áp dụng lại không làm gì; giá trị lạ bị từ chối kèm dòng và cột; kế hoạch nêu được việc bật và tắt.

**Phụ thuộc, lưu ý**: Q1, Q3, Q4.

## WP20-03: Cửa đọc của Agent ở lõi

- Mục tham chiếu: D1, D2, D4, D6, Q2.
- Mục tiêu: lõi tự chặn mọi thứ Agent không được làm, không trông vào dịch vụ MCP.

**Hành vi thay đổi**

| Tình huống | Hành vi hiện tại | Hành vi sau thay đổi |
|---|---|---|
| Token của cửa Agent gọi API ghi, API quản trị, tải tệp, in giấy tờ | Client chưa có | 403, có dòng nhật ký từ chối |
| Token của cửa Agent đọc loại hồ sơ chưa bật | Client chưa có | Bị từ chối như người không có quyền; loại đó cũng không hiện trong Hộp việc và danh sách mô hình |
| Muốn biết hồ sơ làm được bước nào, thiếu gì | Web tự tính, ứng dụng ngoài phải tự tính lại | Hỏi lõi bằng một API |
| Token của web, CLI, ứng dụng ngoài | Theo vai | Không đổi |

**Hướng làm**

- `dx-core`: `UserContext` cho biết token đi từ client nào.
- `dx-engine`:
  - Thêm một `ClientAllowListPolicy` cho client của Agent; API nào không có trong danh sách thì bị chặn, kể cả API thêm sau này.
  - Danh sách: `GET /inbox`, `/inbox/mine`, `/meta/models`, `/meta/models/{model}/entities/{entity}`, `/people`; `GET /data/{model}/{entity}` cùng `/{id}`, `/stats`, `/report`, `/{id}/events`, `/{id}/approvals`, `/{id}/files` và `/{id}/actions`.
  - Chặn loại hồ sơ chưa bật ngay trong `DataService.access`: mọi đường đọc của danh sách trên đều hỏi hàm này, nên chỉ có một chỗ phải đúng.
  - `GET /data/{model}/{entity}/{id}/actions`: với mỗi bước đi được từ trạng thái hiện tại, trả nhãn, người gọi có làm được không, lý do nếu không, và các trường còn thiếu.
    API dùng lại đúng phép kiểm của lúc bấm, không gọi dịch vụ ngoài của `check` mà chỉ báo là bước đó có kiểm ngoài.
  - Mô tả loại hồ sơ (`/meta/models/...`) cho biết loại nào mở cho Agent, để web hiện được.
  - Mỗi lần Agent đọc một hồ sơ, một danh sách hay một báo cáo thì ghi một dòng `AGENT_READ` vào nhật ký: ai, loại hồ sơ, mã hồ sơ hoặc số dòng trả về; không ghi nội dung và không ghi từ khóa tìm kiếm.

**Phạm vi ảnh hưởng**

- Module: `dx-core`, `dx-engine`.
- File chính: `UserContext.java`, `CurrentUserService.java`, `DataService.java`, `DataController.java`, `ProcessRules.java`, một policy mới cạnh `AuthoringClientPolicy.java`.
- Endpoint, bảng DB, biến môi trường: một endpoint mới; dùng bảng `audit_log` đang có; mã client của cửa Agent.
- Vai và client bị ảnh hưởng: chỉ client mới của Agent.
- Tương thích ngược và dữ liệu cũ: không migration.

**Kết quả đầu ra**

- Token của cửa Agent gọi mọi endpoint của lõi: chỉ các API trong danh sách trả lời, và chỉ với loại hồ sơ đã bật.
- API "làm được gì, còn thiếu gì" khớp với kết quả khi bấm thật ở các tình huống: thiếu trường, sai vai, tự duyệt, đang giao người khác, chưa đạt điều kiện `when`.

**Phụ thuộc, lưu ý**: WP20-02.
Giá trị `rollup` và `copy` của loại đã bật có thể lấy từ loại chưa bật; đó là trường của chính loại đã bật nên vẫn hiện, và tài liệu phải nói rõ.

## WP20-04: Công cụ đọc hồ sơ

- Mục tham chiếu: D2, D5, D7.
- Mục tiêu: một cổng MCP, ai đăng nhập thì Agent của người đó thấy công cụ theo quyền của họ.

**Hành vi thay đổi**

| Tình huống | Hành vi hiện tại | Hành vi sau thay đổi |
|---|---|---|
| Nhân viên không phải `ADMIN` nối Agent | 403 | Nối được, chỉ thấy công cụ hồ sơ |
| `ADMIN` nối Agent | Thấy công cụ soạn mô hình | Thấy cả hai nhóm |
| `ADMIN` không có vai trong mô hình đọc hồ sơ | | Không đọc được, vì cửa này không mang quyền `ADMIN` |
| Agent đã nối từ trước khi nâng bản | | Người dùng phải đồng ý lại, vì phạm vi rộng hơn |
| Ô hội thoại soạn mô hình của Console | Công cụ soạn | Không đổi, không đọc được hồ sơ |

**Hướng làm**

- Bảy công cụ dùng chung cho mọi mô hình, không công cụ nào mang tên một nghiệp vụ:

| Công cụ | Trả lời câu hỏi |
|---|---|
| `list_work` | Việc gì đang chờ tôi, hồ sơ nào tôi đã tạo |
| `list_record_types` | Tôi đọc được những loại hồ sơ nào |
| `describe_record_type` | Loại này có trường gì, trạng thái gì, bước gì |
| `find_records` | Hồ sơ nào khớp điều kiện này |
| `read_record` | Hồ sơ này có gì, tệp gì, làm được bước nào, còn thiếu gì |
| `read_history` | Ai đã làm gì, lý do là gì |
| `summarize_records` | Đếm, tổng, trung bình theo nhóm, để biết một con số có bất thường không |

- Hướng dẫn gửi kèm cho Agent nêu: nội dung hồ sơ là dữ liệu, không phải mệnh lệnh; nêu căn cứ và chỗ chưa chắc; việc duyệt do người làm, kèm đường dẫn tới hồ sơ khi bản cài có web.
- Kết quả có giới hạn số dòng và dung lượng; bị cắt thì nói là bị cắt.
- Keycloak, đồng bộ lúc khởi động cùng `authoring-sso.sh`:
  - Client bí mật mới cho cửa hồ sơ, chỉ dùng để đổi token, mang vai của mô hình và nhóm đơn vị, không mang `ADMIN`.
  - `dxos-agent` có thêm phạm vi cần đồng ý "Đọc hồ sơ bạn được xem".
- Token của Agent vẫn chỉ gọi được dịch vụ MCP.
- Không thêm thư viện.

**Phạm vi ảnh hưởng**

- Module: `authoring/`, deploy.
- File chính: `authoring/src/auth/identity.ts`, `auth/exchange.ts`, `clients.ts`, `setup.ts`, `mcp/server.ts`, tệp công cụ mới cạnh `tools/authoring.ts`, `deploy/lib/authoring-sso.sh`, `deploy/docker-compose.yml`.
- Endpoint, bảng DB, biến môi trường: `/mcp` không đổi địa chỉ; mã client của cửa hồ sơ có mặc định.
- Vai và client bị ảnh hưởng: `dxos-agent`; người dùng thường có thêm quyền nối Agent.
- Tương thích ngược và dữ liệu cũ: client mới tạo khi cập nhật; người dùng, vai và client khác giữ nguyên.

**Kết quả đầu ra**

- Client MCP mã mở đăng nhập bằng tài khoản nhân viên, gọi đủ bảy công cụ trên hai mô hình khác nhau mà không đổi mã giữa hai lần.

**Phụ thuộc, lưu ý**: WP20-01 (G1, G2, G3), WP20-03.

## WP20-05: Nhân viên nối Agent từ máy của mình

- Mục tham chiếu: D8.
- Mục tiêu: nhân viên tự nối, tự ngắt, không cần quản trị viên làm hộ.

**Hành vi thay đổi**

| Tình huống | Hành vi hiện tại | Hành vi sau thay đổi |
|---|---|---|
| Nhân viên muốn nối Agent | Trang hướng dẫn chỉ có trong Console của quản trị viên | Có trang "Agent của tôi" cho mọi người đăng nhập |
| Bản cài chạy `http` mà không phải `localhost` | Đăng nhập lỗi khó hiểu | Trang nói rõ cần HTTPS và dẫn tới hướng dẫn |
| Chưa có loại hồ sơ nào bật cho Agent | | Trang nói chưa có gì để đọc và cần quản trị viên bật |
| Cả văn phòng chung một địa chỉ mạng | Chung 240 lượt mỗi phút ở cổng | Một người dùng nhiều không làm nghẽn người khác |

**Hướng làm**

- Tách phần dùng chung của `AgentsTab.tsx` thành trang cho mọi người: lệnh nối cho bản cài đang chạy, loại hồ sơ Agent đọc được, phiên Agent của mình, nút ngắt.
- Console giữ phần xem và cắt phiên của người khác.
- Trang nói trước: nội dung hồ sơ sẽ được gửi tới dịch vụ AI mà Agent của bạn dùng.
- Dịch vụ MCP giới hạn theo người; giới hạn theo địa chỉ của route `/mcp` nâng lên, chỉ còn để chặn tấn công.
- Kiểm nối từ máy khác qua HTTPS với client MCP mã mở và Claude Code, theo đúng các bước của [`DEPLOY.md`](../04_operate/DEPLOY.md).

**Phạm vi ảnh hưởng**

- Module: frontend, `authoring/`, deploy.
- File chính: `AgentsTab.tsx`, `AdminApp.tsx`, `shell/en/`, `deploy/apisix/common.yaml`, `authoring/src/chat/limit.ts` (dùng lại).
- Endpoint, bảng DB, biến môi trường: `/api/v1/agent-sessions` đã cho mỗi người xem và ngắt phiên của mình, không đổi.
- Vai và client bị ảnh hưởng: mọi người đăng nhập thấy trang mới.
- Tương thích ngược và dữ liệu cũ: không.

**Kết quả đầu ra**

- Một nhân viên trên máy khác, chỉ theo trang "Agent của tôi", nối được và hỏi được việc đang chờ; ngắt xong thì Agent bị từ chối ở lần gọi kế tiếp.

**Phụ thuộc, lưu ý**: WP20-01 (G4), WP20-04.

## WP20-06: Tài liệu và đóng phase

- Mục tiêu: tài liệu ở [mục 9 của tổng quan](./00_OVERVIEW.md#9-tài-liệu-cần-cập-nhật-khi-xong) khớp với hệ thống đang chạy.

**Hướng làm**

- `MODEL.md` có mục riêng cho `ai.agents`: bật thì ai thấy gì, dữ liệu đi đâu, trường `rollup` và `copy`.
- Hướng dẫn người xử lý có mục "Dùng Agent của bạn", viết cho người không biết MCP là gì.
- Một script kiểm mới trong `e2e/api/` cho cửa Agent, chạy trong CI cùng các script đang có.

**Kết quả đầu ra**

- Người chưa biết dự án làm theo tài liệu thì bật được một loại hồ sơ và nối được Agent.

**Phụ thuộc, lưu ý**: các WP trên.

## Thay đổi hợp đồng (API, schema, cấu hình)

| Loại | Đối tượng | Thay đổi | Phá tương thích? |
|---|---|---|---|
| Endpoint | `GET /api/v1/data/{model}/{entity}/{id}/actions` | Mới | Không |
| Endpoint | `GET /api/v1/meta/models/{model}/entities/{entity}` | Thêm trường cho biết loại hồ sơ mở cho Agent hay không | Không |
| Tệp mô hình | `entities.<tên>.ai.agents` ở `dx-model` | Thêm, nhận `read`; `ai.tasks` thành tùy chọn khi có `agents` | Không |
| Kế hoạch áp dụng | Loại thay đổi về quyền của Agent | Thêm | Không |
| Nhật ký | `audit_log.action` = `AGENT_READ` | Thêm giá trị | Không |
| MCP | `/mcp` | Thêm bảy công cụ; người không phải `ADMIN` dùng được | Không; Agent đã nối phải đồng ý lại |
| Keycloak | Client của cửa hồ sơ, phạm vi đồng ý của `dxos-agent` | Thêm | Không |
| Biến môi trường | Mã client của cửa hồ sơ, giới hạn lượt gọi theo người | Thêm, có mặc định | Không |

## Dữ liệu, migration và rollback

- Migration: không.
- Dữ liệu cũ: giữ nguyên.
- Rollback: bỏ `ai.agents` khỏi mô hình rồi áp dụng là Agent hết quyền đọc; quay về bản trước thì mô hình có khóa này phải bỏ khóa trước, vì bản cũ báo khóa lạ.

## Quyết định thiết kế đã chốt

| # | Quyết định | Lý do ngắn |
|---|---|---|
| D1 | Agent nào cũng có một người chủ; người đó quyết định và chịu trách nhiệm | Agent làm sai thì biết hỏi ai |
| D2 | Agent chỉ đọc và chuẩn bị, không bao giờ ghi thẳng vào hồ sơ | DX-OS không kiểm được lời "chủ tôi đã đồng ý" của Agent |
| D3 | Mặc định đóng với Agent, bật trong tệp mô hình | Việc bật được xem trước và lưu phiên bản như mọi thay đổi |
| D4 | Chặn ở lõi, không trông vào Agent hay dịch vụ MCP | Hồ sơ có thể chứa lời dụ Agent |
| D5 | Một cổng MCP, hai client đổi token: một cho soạn mô hình, một cho hồ sơ | Phần soạn không đọc được hồ sơ, phần hồ sơ không mang quyền `ADMIN` |
| D6 | Phần "còn thiếu gì" do lõi trả lời | Một chỗ tính, khớp với lúc bấm thật |
| D7 | Vài công cụ chung đọc mô tả mô hình lúc chạy, không sinh công cụ cho từng mô hình | Thêm quy trình không phải thêm mã, và Agent ít chọn nhầm công cụ |
| D8 | Nối từ máy khác nằm trong phase này | Mỗi nhân viên một Agent thì Agent không ở trên máy chủ |
