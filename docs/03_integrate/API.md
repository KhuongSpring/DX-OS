# API

Trang này liệt kê các đường dẫn chính dưới `/api/v1` và `/assistant-api/v1`, gom theo nhóm việc.

- Đặc tả đầy đủ ở OpenAPI (`/v3/api-docs`) của backend đang chạy.
- Xem tham số và gửi thử ở trang [Thử gọi API](https://khuongspring.github.io/DX-OS/developers/api), hoặc đưa đặc tả vào công cụ của bạn (Postman, Insomnia hay trình sinh mã).
- Mọi phản hồi bọc trong `ApiResponse`, và lỗi có `errorCode` ổn định ([Mã lỗi và giới hạn tốc độ](./ERRORS.md)).

> [!NOTE]
> Script `e2e/api/check_docs.py` kiểm các đường dẫn của Core trong trang này có trong OpenAPI.

## Gọi thử trên trang tài liệu

Trang [Thử gọi API](https://khuongspring.github.io/DX-OS/developers/api) đọc đặc tả của lõi và gửi request thẳng từ trình duyệt của bạn tới bản cài bạn nhập.

1. Thêm `https://khuongspring.github.io` vào `CORS_ALLOWED_ORIGINS` trong `deploy/.env`, giữ các origin đang có, rồi chạy `dxos start`.
2. Mở trang, nhập địa chỉ bản cài (mặc định `http://localhost:9080`).
3. Lấy token như ở [Xác thực](./AUTH.md), dán vào mục Authentication rồi gửi thử.

> [!WARNING]
> Request gửi đi là request thật: ghi, sửa, xóa đều có hiệu lực.
> Dùng bản chạy thử, và gỡ origin khỏi `CORS_ALLOWED_ORIGINS` khi không cần nữa.

## Token của dịch vụ soạn mô hình

Token cấp cho client của dịch vụ soạn mô hình (`dxos-authoring`) chỉ gọi được các đường sau; mọi đường khác của Core và mọi đường cần token của trợ lý trả 403.

- `GET /api/v1/models`, `/models/schema`, `/families`, `/templates`, `/{model}/versions`, `/{model}/versions/{version}`.
- `POST /api/v1/models/plan`, `/merge`, `/diagram`.
- Các API bản nháp `/api/v1/model-drafts`, trừ áp dụng và bỏ, gồm chạy kịch bản của nháp; vẫn theo vai của người dùng.

## Token của Agent đọc hồ sơ

Khi Agent của một người đọc hồ sơ, token đi vào Core thuộc client `dxos-agent-records` và chỉ gọi được các đường sau; mọi đường khác trả 403.

Đọc, chỉ bằng `GET`:

- `/api/v1/inbox`, `/inbox/mine`, `/people`.
- `/api/v1/meta/models`, `/meta/models/{model}/entities/{entity}`.
- `/api/v1/data/{model}/{entity}`, kèm `/stats`, `/report`, `/{id}`, `/{id}/actions`, `/{id}/approvals`, `/{id}/events`, `/{id}/files`.

Soạn sẵn: năm đường của [bản soạn sẵn](#bản-soạn-sẵn-của-agent), không ghi vào hồ sơ nào.

Các đường này trả lời theo vai và đơn vị của người đó, và chỉ với loại hồ sơ mà mô hình mở bằng [`ai.agents`](../02_build/MODEL.md#cho-agent-đọc-hồ-sơ).
Token không mang vai `ADMIN`, kể cả khi người đó là quản trị viên.

## Mô hình

| Đường dẫn | Việc | Quyền |
|---|---|---|
| `POST /api/v1/models/plan`, `/apply` | Xem trước và áp dụng tệp mô hình | ADMIN |
| `POST /api/v1/models/merge` | Ghép tệp có `extends` với mẫu của thư viện và trả tệp đầy đủ để xem trước, không lưu; `plan`, `apply`, `diagram`, bản nháp, chạy thử và kịch bản ghép theo cùng cách, còn `upgrade` từ chối tệp có `extends` | ADMIN |
| `POST /api/v1/models/upgrade` | Chạy tuần tự các migration đến format hiện hành và trả nội dung để xem trước, không lưu tệp | ADMIN |
| `POST /api/v1/models/{model}/rollback/plan`, `/rollback` | Xem trước và quay về phiên bản trước | ADMIN |
| `PUT /api/v1/models/{model}/scenario` | Lưu kịch bản kiểm của phiên bản đang chạy, thân là tệp Arazzo; thân rỗng thì bỏ; không tăng phiên bản. Một phiên bản và thư viện mẫu trả kèm `scenario` | ADMIN |
| `POST /api/v1/models/{model}/resume`, `/abandon` | Hoàn tất hoặc hủy bỏ lần áp dụng đã dừng giữa chừng | ADMIN |
| `POST /api/v1/models/{model}/retire`, `/reopen` | Ngừng dùng một mô hình (đọc được, không ghi được, không nhận phiên bản mới) hoặc mở lại; lặp lại thì trả `unchanged` | ADMIN |
| `POST /api/v1/models/{model}/remove/plan`, `/remove?confirm={model}` | Xem trước và gỡ hẳn một mô hình; `confirm` phải đúng tên mô hình; mô hình đang chạy còn hồ sơ đang xử lý thì `/remove/plan` vẫn trả kế hoạch kèm `rejections` còn `/remove` trả `409`; mô hình đã ngừng dùng thì gỡ được | ADMIN |
| `GET /api/v1/models`, `/models/{model}/runs` | Mô hình đã áp dụng và lịch sử từng bước | ADMIN |
| `GET /api/v1/models/schema`, `/families`, `/templates`, `/{model}/versions` | Đặc tả tệp mô hình, họ mẫu kèm trạng thái và hành động, thư viện mẫu và các phiên bản đã áp dụng, cho bảng điều khiển | ADMIN |
| `POST /api/v1/models/diagram` | Sơ đồ quy trình của một tệp mô hình; tệp có `extends` thì lỗi tìm thấy sau khi ghép có số dòng của tệp đã ghép và thông báo nói rõ điều này, còn lỗi làm tệp không ghép được có số dòng của tệp gửi lên; thêm `?merged=true` để nhận tệp đã ghép trong `merged`, không có khóa này khi chưa ghép được | ADMIN |
| `GET /api/v1/models/{model}/data-lineage` | Phả hệ của từng trường | ADMIN |
| `GET /api/v1/models/{model}/data-catalog` | Danh mục dữ liệu của một mô hình đang chạy | ADMIN |

**Kế hoạch (`plan`)**

- `violations` là các dòng vi phạm quy tắc của mô hình và làm kế hoạch bị từ chối; `closedRows` cùng dạng, là hồ sơ đã đóng chưa hợp quy tắc đó, được giữ nguyên và không chặn.
- Kế hoạch bị từ chối không có `statements`.
- Có mục `impacts`: mỗi hành động mới đòi thêm trường bằng `require` kèm số hồ sơ đang ở trạng thái nguồn còn thiếu trường đó.
- `CHANGE_ACTIONS` nêu hành động đã đổi.
- `affected` nêu chỗ mà thay đổi kéo tới theo [bảng luật lan](../dynamic-core/mang-tri-thuc/BANG_LUAT_LAN.md); `level` là `REVIEW` (vẫn chạy nhưng quyết định hoặc quyền đã khác), `NOTICE` (chỉ cần biết) hoặc `UNRATED` (loại thay đổi chưa có luật).
  `target` là loại chỗ (`field`, `action`, `role`, `unit`, `screen`, `document`, `assistant`, `deadline`, `booking`, `completion`, `process`, `submitter`, `lines`, `unique`, `owner`, `change`), kèm `entity`, `name`; `change`, `source` và `via` cho biết vì sao.
- `unseen` nêu chỗ lõi không nhìn thấy: `webhook`, dịch vụ `check`, ứng dụng ngoài `app`, đơn vị dùng chung `unit` và việc làm ngoài DX-OS `outside`.
  `apps` nghĩa là không đọc được danh sách ứng dụng ngoài; `affected` vẫn đủ.
  `failed` nghĩa là không tính được ảnh hưởng; kế hoạch vẫn dùng được.
- `affected` và `unseen` chỉ để tham khảo, không đổi mức, câu hỏi hay điều kiện áp dụng; mô hình mới, hoặc kế hoạch có `action` là `unchanged`, thì `affected` rỗng còn `unseen` vẫn có.
  Hồ sơ phải sửa không lặp lại ở đây: chúng nằm ở `violations` và `impacts`.

**Danh sách mô hình (`GET /api/v1/models`)**

- `?summary=true` thêm `summary` vào mỗi mô hình: những gì phiên bản ở `version` khai, gồm `entities` (`name`, `label` và họ quy trình `family` của từng loại hồ sơ, theo thứ tự trong tệp), số vai `roles` và số đơn vị `units`.
  - `family` là `custom` khi tệp tự khai quy trình, `null` khi loại hồ sơ không có quy trình.
  - `summary` là `null` khi mô hình có `leftOut` hoặc chưa có phiên bản nào.
- `leftOut`: true khi phiên bản đã lưu không qua bộ kiểm của bản này nên mô hình không chạy.
- `problems`: lý do.
- `warnings`: phần mô hình chạy khi đã bỏ vì một luật siết thêm.

**Sơ đồ (`diagram`)**

- Trả trạng thái, hành động (kèm vai riêng và trường bắt buộc), vai xử lý, hạn, các mức leo thang, hành động tự đóng và hành động `after`.
- Tệp sai thì `valid: false` kèm dòng và cột.

**Phả hệ (`data-lineage`)**

- Dựng lúc gọi từ chính mô hình, kèm phiên bản đang chạy.
- `origins`: vai được ghi, mặc định, thực thể tham chiếu, đơn vị, tệp, mã sinh khi tạo hồ sơ, tên cũ.
- `uses`: mọi chỗ trong mô hình gọi tên trường, và phạm vi đơn vị mà trường quyết định.

| Nhóm | `kind` |
|---|---|
| Trường khác | `required_when`, `valid_when`, `formula`, `rollup`, `copy` |
| Loại hồ sơ | `owner`, `unique`, `unit_scope` |
| Quy trình | `require`, `when`, `by_field`, `approvals`, `booking`, `deadline`, `due_at`, `after` |
| Trợ lý, giao diện, mẫu in | `ai_task`, `list_column`, `list_sort`, `form_group`, `hint`, `document` |

- `name` cho biết trường được gọi tên ở đâu: trường, hành động, trạng thái, nhóm trên form, nhiệm vụ trợ lý hay mẫu in gọi nó, các trường của khóa không trùng, phần của đặt chỗ, còn lại là chính loại hồ sơ; thuộc loại hồ sơ khác thì viết `loại_hồ_sơ.tên`.
  Riêng `owner` ghi loại hồ sơ mà trường trỏ tới và `unit_scope` ghi vai.
- `destinations`: lịch sử, dòng sự kiện, webhook, lưu trữ.
- Không có bước biến đổi vì lõi giữ nguyên giá trị.

**Danh mục dữ liệu (`data-catalog`)**

- Nơi dữ liệu đi vào: vai và ứng dụng ngoài đã đăng ký.
- Nơi đi ra: webhook, hành động hoàn tất, dòng sự kiện, lưu trữ.
- Liên kết tham chiếu và chủ sở hữu giữa các thực thể.
- Mỗi thực thể có số bản ghi, quyền theo vai và danh sách trường.

## Bản nháp mô hình

| Đường dẫn | Việc | Quyền |
|---|---|---|
| `GET /api/v1/model-drafts`, `POST /api/v1/model-drafts` | Danh sách và lưu bản nháp | ADMIN |
| `GET /api/v1/model-drafts/{id}`, `PUT /api/v1/model-drafts/{id}`, `DELETE /api/v1/model-drafts/{id}` | Xem, sửa và bỏ một nháp | ADMIN |
| `POST /api/v1/model-drafts/{id}/trials`, `GET`, `DELETE /api/v1/model-trials/{trialId}` | Dựng, xem và kết thúc bản chạy thử của một bản nháp; mở bản thứ tư thì bản cũ nhất của người gọi đóng lại, `409` (`TRIAL_LIMIT`) khi cả ba bản là của người khác; thêm `?revision=` đã đọc thì nháp đã đổi trả `409` (`DRAFT_CHANGED`) | ADMIN |
| `POST /api/v1/model-trials/{trialId}/calls` | Gọi một thao tác của bản nháp với một vai hoặc một người của vai (`role`: `REQUESTER`, `REQUESTER#2` hay `OFFICER@SCIENCE`; danh sách ở `people` của bản chạy thử), kèm `operationId`, `parameters`, `body`; mã trạng thái của lệnh gọi, kể cả khi bị từ chối, nằm trong `data.status` | ADMIN |
| `POST /api/v1/models/scenario/check`, `/scenario/run`, `POST /api/v1/model-drafts/{id}/scenario/run` | Kiểm hoặc chạy một kịch bản Arazzo trên một tệp mô hình hoặc trên bản nháp; chạy xong thì bản tạm bị xóa; chạy trên bản nháp nhận `?revision=` như mở bản chạy thử | ADMIN |
| `GET /api/v1/model-drafts/{id}/review` | Những gì cần xem trước khi áp dụng | ADMIN |
| `PUT /api/v1/model-drafts/{id}/ai-review` | Lưu cảnh báo mà một mô hình AI đưa ra cho nháp đang mở | ADMIN |
| `POST /api/v1/model-drafts/{id}/apply` | Áp dụng nháp như `/models/apply` | ADMIN |
| `GET /api/v1/agent-sessions` | Phiên Agent của người gọi | Người đăng nhập; `all=true` cần ADMIN |
| `DELETE /api/v1/agent-sessions/{id}`, `DELETE /api/v1/agent-sessions` | Thu hồi một phiên Agent, hoặc mọi phiên của một người | Người đăng nhập; của người khác cần ADMIN |

**Danh sách và lưu nháp**

- Danh sách: mới nhất trước, lọc `status` (`open`, `applied`, `discarded`), `model` và `search` (số bản nháp hoặc một phần tên mô hình), phân trang `page`, `size`, không kèm nội dung.
- Lưu nháp nhận `content`, `source` (`console` mặc định hoặc `agent`), `request` (lời yêu cầu, tối đa 4000 ký tự) và `base` (phiên bản mà tệp được viết trên đó, bỏ trống là phiên bản đang chạy).
- Tệp lỗi trả 400 theo dòng và cột và không lưu.
- `stale` là nháp đang mở viết trên phiên bản khác phiên bản đang chạy.

**Xem, sửa và bỏ**

- Sửa nháp đang mở nhận `content`, `revision` đã đọc, `request`, `base`.
- Bỏ nháp thì bản ghi được giữ ở `discarded`.
- 409 với `data.reason` là `DRAFT_CLOSED`, `DRAFT_CHANGED` hoặc `DRAFT_BUSY`.

**Xem trước khi áp dụng (`review`)**

- Nội dung đã gộp mẫu, `facts` (vai, đơn vị, thực thể, trường, quyền) và `processes` (các bước, người làm, hạn).
- `previous` là bản đem so, cùng dạng: bản đang chạy với nháp đang mở, bản mà nháp được viết trên đó với nháp đã đóng.
- `removed` là những gì bản đó khai mà nháp bỏ.
- Nháp đang mở thêm `plan`, và `problems` khi không lập được kế hoạch.
- `aiReview` là cảnh báo của mô hình AI đã lưu, `null` khi chưa có; `current` sai khi tệp, lời yêu cầu hoặc bản đem so đã khác.
- Không đổi gì của mô hình.

**Cảnh báo của AI (`ai-review`)**

- Nhận `revision` đã đọc, `comparedWith` (phiên bản mô hình đem so, 0 khi chưa chạy), `reviewer` (tên mô hình AI).
- `findings` tối đa 30 mục, mỗi mục gồm `kind` (`removed`, `access`, `process`, `request`, `other`), `message` và `entity` tùy chọn.
- Lõi không gọi mô hình nào, nháp không đổi và việc áp dụng không phụ thuộc cảnh báo.
- 409 như khi sửa nháp.

**Áp dụng nháp (`apply`)**

- Nhận `revision` đã đọc, `base` là phiên bản gốc của nháp và `accept` là mức của kế hoạch.
- Nháp cũ trả 409 `data.reason=DRAFT_STALE`.
- Lần áp dụng bị từ chối thì nháp vẫn mở.

**Phiên Agent**

- `GET`: mới dùng trước; `all=true` lấy của mọi người; `more` đúng khi quá 500 phiên và có thể thiếu người.
- Mỗi phiên có `id`, `userId`, `username`, `connectedAt`, `lastUsedAt`, `sharesBrowser` (trình duyệt đã nối còn đăng nhập trên cùng phiên) và `current` (đó là trình duyệt của người gọi).
- `DELETE`: `user` là chủ phiên, bỏ trống là người gọi.
- Thu hồi một phiên `sharesBrowser` đăng xuất luôn trình duyệt đó; thu hồi mọi phiên thì không, và lần nối sau phải cấp quyền lại.
- 404 khi người đó không có phiên Agent này.

## Bản soạn sẵn của Agent

Agent của một người soạn sẵn việc cho người đó bấm, ở loại hồ sơ mà mô hình mở bằng [`ai.agents: prepare`](../02_build/MODEL.md#cho-agent-đọc-hồ-sơ).

| Đường dẫn | Việc | Quyền |
|---|---|---|
| `GET /api/v1/preparations` | Các bản đang chờ người gọi, mới nhất trước; lọc `model`, `entity`, `recordId` | Người đăng nhập, chỉ bản của mình |
| `GET /api/v1/preparations/{id}` | Một bản | Chủ của bản |
| `POST /api/v1/preparations` | Lưu một bản | Chỉ Agent |
| `PUT /api/v1/preparations/{id}` | Thay nội dung một bản đang chờ | Chỉ Agent |
| `DELETE /api/v1/preparations/{id}` | Bỏ một bản đang chờ | Chủ của bản, hoặc Agent của họ |

**Lưu một bản**

| `kind` | Kèm theo |
|---|---|
| `create` | `fields`, có thể kèm `_lines.<loại dòng>.create` |
| `change` | `recordId`, `fields` |
| `action` | `recordId`, `action`, `note` nếu bước đó cần |

- Mọi bản cần `model`, `entity` và `grounds` (căn cứ); `unsure` (điều Agent chưa chắc) tùy chọn; mỗi mục tối đa 2000 ký tự.
- Core xét bản như lần ghi thật, theo vai và đơn vị của người đó: 400 nêu lỗi từng trường, 403 và 409 kèm `data.reason`.
- Trường bắt buộc còn trống không bị từ chối mà nằm trong `missing`.
- Chỉ được xét khi người bấm: tổng của dòng con, giá trị duy nhất, dịch vụ ngoài mà một bước hỏi, và điều kiện đọc trường chép từ loại hồ sơ Agent không đọc được.
- `version`, khi có, phải đúng phiên bản của hồ sơ; lệch thì 409 `ERR_CONCURRENT_MODIFICATION`.

**Vòng đời**

- `webUrl` là trang để người đó xem và bấm; không có khi chạy `dxos start --core`.
- `outdated` đúng khi hồ sơ hoặc mô hình đã đổi sau lúc soạn.
- Bản không hiện khi người đó không còn xem được hồ sơ, hoặc mô hình thôi mở `prepare`; đọc trực tiếp trả 404.
- Người khác, kể cả `ADMIN`, nhận 404.
- Mỗi người có tối đa 50 bản đang chờ; quá thì 409 `TOO_MANY_PREPARATIONS`.
- Bản không ai đổi trong 30 ngày bị xóa; đổi số ngày bằng [`AGENT_PREPARATION_DAYS`](../04_operate/OPERATIONS.md#cho-nhân-viên-dùng-agent-đọc-hồ-sơ).

## Metadata và OpenAPI của mô hình

| Đường dẫn | Việc | Quyền |
|---|---|---|
| `GET /api/v1/meta/models` | Metadata mà người gọi được xem | Người đăng nhập |
| `GET /api/v1/meta/models/{model}/entities/{entity}` | Metadata của một loại hồ sơ | Người đọc được loại hồ sơ đó, hoặc `ADMIN` |
| `GET /api/v1/meta/models/{model}/openapi` | Tài liệu OpenAPI của một mô hình đang chạy | Người đăng nhập |

**Metadata**

- Kèm `modelVersion` và `aiTasks` của thực thể khi có khai báo.
- Mỗi thực thể có `agents`: `read` khi Agent của người dùng đọc được loại hồ sơ này, `prepare` khi còn soạn sẵn được, `none` khi chưa mở.
- Mô hình đang bị giữ hiện với `held`, `modelVersion=null` và không có thực thể.
- Mỗi trường có thêm `multiple`, `min`, `max`, `pattern`, `requiredWhen` và `validWhen` (`{field, op, value}`, với `value` là `{field}` khi so với một trường khác; điều kiện nối bằng `and` hoặc `or` là `{op, conditions}`), `formula`, `rollup` và `copy` (văn bản khai báo) khi tệp mô hình khai báo; trường có `formula`, `rollup` hoặc `copy` chỉ đọc.
- Mỗi trường có `defaultValue`: giá trị khai ở `default` theo kiểu của trường, hoặc `today`, `now`, `me`; `null` khi không khai.
  Số được trả ở dạng chữ như `min` và `max`, để client không làm tròn số có nhiều chữ số.
- `required=true` là phải gửi trường khi tạo hồ sơ; `mandatory=true` là không lần ghi nào được để trống trường, kể cả khi `default` điền giúp lúc tạo.
  Hồ sơ đã đóng trước khi trường thành bắt buộc vẫn có thể không có giá trị (`null`).
- Mỗi trường có `formerOptions` (`{name, label}`): lựa chọn hay đơn vị mà mô hình đã bỏ nhưng hồ sơ đã đóng còn giữ, để hiện nhãn và lọc; không lần ghi nào nhận chúng.
  Danh sách này chỉ tính các hồ sơ người gọi đọc được.
- Mỗi thực thể có `ui` (`icon`, `menu`, `list`, `form`, `hints`) khi khai báo.
- Mỗi thực thể có `uniques`: danh sách các khóa không trùng ghép nhiều trường, mỗi khóa là mảng tên trường; rỗng khi không khai.
- Mỗi thực thể có quy trình trả `processVersion`, là phiên bản luật hiện tại cho hồ sơ mới, kèm luật ở `process`.
- `processVersions` chỉ chứa luật của các phiên bản cũ hơn mà còn hồ sơ tham chiếu, kể cả hồ sơ đã đóng.
- Hồ sơ có `process_version` bằng `processVersion` dùng luật ở `process`; hồ sơ khác tra luật của nó trong `processVersions`.
- `process.afterStart` là tên các hành động chỉ làm được từ giờ bắt đầu của lượt đặt chỗ; rỗng ở quy trình khác.
- `process.escalations[].toLabels` là mô tả của các vai ở `to`, theo cùng thứ tự; vai không có mô tả thì là tên vai.
- `process.effects.asynchronous=true` nghĩa là tác động được đưa vào outbox, chưa xác nhận hoàn tất bên ngoài.

**OpenAPI của mô hình**

- Sinh lúc gọi từ chính mô hình nên đổi theo mỗi lần áp dụng và quay về.
- Có các đường của API dữ liệu cho từng thực thể mà người gọi chạm tới (ADMIN thấy hết), trường kèm kiểu, bắt buộc và lựa chọn, hành động của quy trình, mã lỗi.
- Trả chính tài liệu, không bọc khung `ApiResponse`, để trình sinh client hoặc công cụ API đọc được từ địa chỉ này.
- 404 khi mô hình không có hoặc người gọi không chạm tới thực thể nào.

## Dữ liệu và quy trình

| Đường dẫn | Việc | Quyền |
|---|---|---|
| `/api/v1/data/{model}/{entity}` | Danh sách, tạo, xem, sửa, xóa hồ sơ và hành động của quy trình | Theo vai |
| `GET /api/v1/data/{model}/{entity}/stats` | Đếm trên các dòng người gọi được xem | Theo vai |
| `GET /api/v1/data/{model}/{entity}/report` | Nhóm các dòng theo một trường rồi tính số liệu | Theo vai |
| `GET /api/v1/data/{model}/{entity}/quality` | Số đo chất lượng của các dòng | Theo vai |
| `POST /api/v1/data/{model}/{entity}/{id}/actions/{action}` | Hành động của quy trình | Theo vai |
| `POST .../{id}/assign`, `GET .../{id}/handlers` | Giao việc; danh sách người giao được | Theo vai |
| `GET .../{id}/approvals` | Các bên một hành động của trạng thái hiện tại còn chờ, bên nào đã đồng ý (lượt đồng ý trước khi người khác đổi hồ sơ không còn được tính); `awaitsCaller` là `false` khi hành động sẽ từ chối lượt đồng ý của người gọi, `true` thì điều kiện và trường bắt buộc của hành động vẫn chưa xét, và đó cũng là câu trả lời khi cần hỏi Keycloak mà chưa hỏi được | Theo vai |
| `GET .../{id}/actions` | Với mỗi hành động của trạng thái hiện tại, người gọi (với Agent là người chủ của nó) làm được không, vì sao không, và còn thiếu trường nào | Theo vai |
| `GET .../{id}/designation` | Với mỗi hành động của trạng thái hiện tại có `by_field`, người gọi có đúng là người được chỉ định không (chỉ điều kiện `by_field`, quyền và điều kiện khác của hành động vẫn phải kiểm) | Theo vai |
| `GET .../{id}/events` | Dòng lịch sử của bản ghi | Theo vai |
| `.../{id}/files` | Tải lên, liệt kê, lấy link tải có hạn (`/{fileId}/link`) và gỡ tệp đính kèm | Theo vai |
| `GET .../{id}/documents`, `GET .../{id}/documents/{tên}` | Mẫu in của hồ sơ; tệp PDF của một mẫu | Người đọc được hồ sơ |

Lọc, tìm, sắp xếp, phân trang, sửa có kiểm phiên bản và khóa chống gửi trùng ở [API dữ liệu](./DATA.md).
Mã lỗi ở [Mã lỗi và giới hạn tốc độ](./ERRORS.md).

**Thống kê (`stats`)**

- Nhận cùng bộ lọc `filter.*` và `q` như danh sách; trả `total`.
- Thực thể có quy trình thêm `byStatus` (số hồ sơ mỗi trạng thái) và `overdue` (hồ sơ có hạn xử lý trước `computedAt`).
- `avgDecisionSeconds` là giây trung bình từ lúc tạo đến trạng thái cuối.
- `avgOpenAgeSeconds` và `oldestOpenAgeSeconds` là tuổi trung bình và lớn nhất của hồ sơ chưa vào trạng thái cuối, tính đến `computedAt`; ba số này là `null` khi không có hồ sơ nào để tính.
- `timeInStatus` là mảng gồm `status`, `visits`, `avgSeconds`, `maxSeconds`, sắp theo trung bình giảm dần rồi theo mã trạng thái tăng dần, rỗng khi không có lượt.
  - Mỗi lần vào lại tính riêng.
  - Lượt đang mở tính đến `computedAt`; bỏ lượt cuối của hồ sơ đã đóng.
- Thực thể khai hạn xử lý thêm `closedOnTime` và `closedLate`: số hồ sơ đã đóng (không tính hồ sơ rút lại) chưa từng quá hạn và đã từng quá hạn, đếm từ các dòng lịch sử `overdue`.
  Một hồ sơ từng quá hạn rồi xong đúng hạn ở hạn mới vẫn tính là đã từng quá hạn.
- Thực thể có trường `unit` thêm `byUnit`.
- Truy vấn bị cắt sau 10 giây.

**Làm được gì, còn thiếu gì (`actions`)**

- Mỗi hành động có `name`, `label`, `to` (trạng thái sẽ tới) và `by` (bên được làm).
- `allowed` là kết quả mà chính người gọi sẽ gặp nếu làm ngay; `reason` và `message` là lý do bị từ chối.
- `missing` là các trường hành động đòi mà hồ sơ chưa có giá trị.
- `needsNote` đúng khi hành động nhận ghi chú.
- `checkedOutside` đúng khi lúc làm còn hỏi một dịch vụ ngoài; ở đây chưa hỏi, nên dịch vụ đó vẫn có thể từ chối.
- Rỗng với loại hồ sơ không có quy trình và hồ sơ đã ở trạng thái cuối.

**Báo cáo (`report`)**

- Nhận cùng bộ lọc `filter.*` và `q` như danh sách.
- `groupBy` là một trong:
  - trường lựa chọn, đơn vị, đúng/sai, người hoặc `reference` (không phải trường nhiều giá trị);
  - `created_by`, người tạo hồ sơ;
  - `status`, `assignee` và `decided_by`, với thực thể có quy trình;
  - trường ngày hoặc `created_at` theo tháng, dạng `trường:month` (tháng của một thời điểm tính theo giờ Việt Nam).
- `metrics` là danh sách ngăn bởi dấu phẩy, tối đa 6: `count` (mặc định), `sum(trường)`, `avg(trường)`, `min(trường)`, `max(trường)` trên trường số.
- `limit` là số nhóm, mặc định 50 và tối đa 200.
- Mỗi nhóm có `key` (null cho các dòng không có giá trị) và một giá trị cho mỗi phép tính, xếp theo `key`.
- Nhóm theo người thì `key` là id tài khoản, `name` là tên hiển thị và nhóm nhiều dòng nhất đứng trước.
  `name` là null khi không tài khoản nào có id đó, Keycloak không trả lời, hoặc việc tra tên của một báo cáo đã quá 5 giây.
- Nhóm theo trường `reference` thì `key` là id của hồ sơ đích, `name` là tên của nó và nhóm nhiều dòng nhất đứng trước.
  `name` là null khi người gọi không đọc được hồ sơ đích hoặc loại hồ sơ đó không có trường `text`.
- `assignee` chỉ có giá trị khi hồ sơ được giao hoặc có người nhận.
  `decided_by` là người đưa hồ sơ tới trạng thái cuối, kể cả người nộp rút lại, và là `system` khi hệ thống tự đóng.
- `totals` là cùng các phép tính trên mọi dòng; `truncated` là true khi còn nhóm chưa trả.
- `sum`, `avg`, `min`, `max` bỏ qua giá trị rỗng và là null khi nhóm không có giá trị nào; `count` đếm dòng; `avg` làm tròn bốn chữ số thập phân.
- Không có `groupBy` thì chỉ có `totals`.
- Trường hoặc phép tính mô hình không cho phép là 400, và không phần nào của yêu cầu thành SQL.
- Truy vấn bị cắt sau 10 giây.

**Chất lượng (`quality`)**

- ADMIN: mọi dòng của thực thể, và chỉ nhận số đếm.
- Nhận cùng bộ lọc `filter.*` và `q` như danh sách, và `staleDays` (1 đến 3650, mặc định 90).
- Trả `measuredAt`, `sampleSize` và `metrics`:
  - `completeness`: mỗi trường có số bản ghi có giá trị (`filled`), `missing` và `rate`; chuỗi rỗng và danh sách rỗng tính là thiếu, và `rate` là `null` khi `sampleSize` là 0.
  - `requiredWhen`: mỗi trường khai `required_when` có số bản ghi thỏa điều kiện (`applicable`) và số bản ghi trong đó còn trống (`missing`).
  - `constraints`: mỗi trường có lựa chọn, `min`, `max` hoặc `pattern` có số giá trị đang lưu vi phạm (`violating`), gồm cả hồ sơ đã đóng từ trước khi có luật.
  - `freshness`: thời điểm đổi cũ nhất và mới nhất, và số bản ghi không đổi quá `staleDays` ngày, không tính hồ sơ đã vào trạng thái cuối.
- Vai không chạm thực thể và không phải ADMIN thì 403.
- Truy vấn bị cắt sau 10 giây.

**Hành động (`actions/{action}`)**

- Nhận `version` và `modelVersion` tùy chọn; bỏ qua thì giữ hành vi client cũ.
- Sai phiên bản trả 409; đổi mô hình có `data.reason=MODEL_VERSION_CHANGED`.
- `version` của hồ sơ tăng cả khi dòng của nó đổi ([Ghi hồ sơ cùng dòng và tệp](../02_build/MODEL.md#ghi-hồ-sơ-cùng-dòng-và-tệp)), nên quyết định trên nội dung cũ của dòng cũng trả 409.
- Metadata liệt kê:
  - các vai xử lý (`handlers`);
  - hành động kèm `roles`, `require` và `when` (`{field, op, value}`: `op` là `==`, `!=`, `<`, `<=`, `>` hoặc `>=`, `value` là số với trường `number`, và `null` khi không có điều kiện);
  - trạng thái đầu và người được làm.
- Metadata của thực thể có `handlerActions`: tên các hành động mà vai của người gọi được thực hiện, để client chỉ hiện nút hợp lệ.

**Giao việc, lịch sử, tệp và mẫu in**

- `assign` nhận điều kiện `version` và `modelVersion` và trả lỗi phiên bản như action.
- `events`: `detail` của dòng `updated` là JSON `{"trường": ["cũ", "mới"]}` với giá trị dạng chuỗi hoặc `null`, cắt ở 200 ký tự.
- `events`: `detail` của dòng `lines_changed` là JSON `{"loại dòng": {"added": [...], "changed": [...], "removed": [...]}}`.
  Mỗi phần tử có `id`, `name` khi gọi tên được, và với dòng đổi thì `changes` cùng dạng như trên.
  Loại dòng người gọi không đọc được bị bỏ khỏi `detail`.
- `files`: tệp lớn hơn giới hạn (mặc định 10 MB) trả 413 `ERR_PAYLOAD_TOO_LARGE`.
- `documents`: nêu việc in được ở trạng thái hiện tại; 409 `DOCUMENT_NOT_AVAILABLE` khi trạng thái không cho in.

## Hộp việc

| Đường dẫn | Việc | Quyền |
|---|---|---|
| `GET /api/v1/inbox` | Hồ sơ đang chờ người gọi, trên mọi mô hình | Người đăng nhập |
| `GET /api/v1/inbox/mine` | Hồ sơ người gọi đã tạo và còn đọc được | Người đăng nhập |
| `GET /api/v1/inbox/stream` | Kênh sự kiện `text/event-stream` để client biết khi nào đọc lại hộp việc | Người đăng nhập |

**Hộp việc (`inbox`)**

- Hồ sơ quá hạn trước, rồi hồ sơ thay đổi gần nhất (`updatedAt`) trước; nên hồ sơ vừa tạo, nộp lại hoặc mở lại nằm ở đầu.
- Hồ sơ chờ người xử lý chỉ được liệt kê khi còn một hành động người gọi làm được đạt điều kiện `when`, hoặc điều kiện đọc một trường vai của họ điền (`filled_by`); hồ sơ đã leo thang theo dòng dưới.
- Hồ sơ đã leo thang tới một vai của người gọi nằm trong hộp việc của họ đến khi hồ sơ có hạn mới hoặc được quyết định.
- Không gồm hồ sơ của mô hình đã ngừng dùng.
- Mỗi dòng có `createdBy` và `assignee` là mã tài khoản; đổi ra tên bằng `GET /api/v1/people?ids=`.
- Phân trang `page`, `size`.
- `overdue` đếm mọi hồ sơ đang chờ đã quá hạn, không riêng trang đang đọc.

**Hồ sơ của tôi (`inbox/mine`)**

- Ở mọi trạng thái, của mọi thực thể có quy trình trên mọi mô hình; thay đổi gần nhất trước.
- Mỗi dòng có cùng các trường với dòng của hộp việc.
- Phân trang `page`, `size`.

**Kênh sự kiện (`inbox/stream`)**

- Sau khi một dòng lịch sử hồ sơ ghi xong ở bất kỳ mô hình nào, kênh gửi khung `event: changed` với dữ liệu `{}`, không kèm nội dung và giống nhau với mọi người.
- Dòng chú thích `: ping` mỗi 20 giây.
- Server đóng kênh sau 10 phút nên client nối lại với token mới.
- Thay đổi xảy ra lúc không có kênh không được gửi lại, nên sau khi nối lại client đọc lại dữ liệu một lần.
- Một người giữ tối đa 8 kênh; mở thêm thì kênh cũ nhất bị đóng, nên kênh nào bị đóng ngay sau khi mở thì client chờ lâu dần trước khi nối lại.
- Trang web nên đóng kênh khi tab bị ẩn: không có HTTP/2 thì trình duyệt chỉ mở sáu kết nối tới một địa chỉ.
- 503 khi server đã giữ hết số kênh phục vụ được.
- Kênh nằm trong bộ giới hạn 300 lượt mở mỗi phút mỗi người.

## Sự kiện và thông điệp gửi đi

| Đường dẫn | Việc | Quyền |
|---|---|---|
| `GET /api/v1/events` | Dòng lịch sử theo đúng dạng của webhook, từ sau một `eventId` (`after`, `size`, `model`) | ADMIN |
| `GET /api/v1/events/admin` | Việc áp dụng, quay về, tiếp tục, hủy bỏ mô hình và thay đổi tài khoản theo đúng dạng thông điệp `admin.event`, từ sau một `eventId` (`after`, `size`, `model`) | ADMIN |
| `GET /api/v1/outbox`, `POST /api/v1/outbox/{id}/retry` | Thông điệp gửi đi theo trạng thái (lỗi, chờ gửi, đã gửi) và thử lại thông điệp chưa gửi | ADMIN |

- `eventId` của `/events/admin` đếm riêng, không cùng dãy với `/events`.
- Dòng của `/events/admin` được ghi dù có đích webhook hay không.

## Người dùng, ứng dụng ngoài và dự án

| Đường dẫn | Việc | Quyền |
|---|---|---|
| `GET /api/v1/people` | Tìm người cho trường `user` (`q`) hoặc đổi mã tài khoản ra tên (`ids`, tối đa 50 mã); chỉ trả id và tên hiển thị | Người đăng nhập; `q` kèm `model` cần vai của mô hình hoặc ADMIN; `q` không kèm `model` cần ADMIN hoặc quản trị viên dự án |
| `GET /api/v1/users`, `/users/options`, `/users/{id}` | Tìm và xem người dùng, vai theo từng mô hình và đơn vị; vai và đơn vị có thể gán | ADMIN |
| `PUT`, `DELETE /api/v1/users/{id}/roles/{model}/{role}`, `/units/{unit}` | Gán và gỡ vai của một mô hình, và đơn vị | ADMIN |
| `POST /api/v1/users`, `PUT /{id}/enabled`, `POST /{id}/password` | Tạo người dùng với mật khẩu tạm, khóa và mở, đặt lại mật khẩu | ADMIN |
| `GET /api/v1/clients`, `POST /api/v1/clients`, `PUT /api/v1/clients/{name}`, `POST /api/v1/clients/{name}/secret`, `DELETE /api/v1/clients/{name}` | Ứng dụng ngoài: danh sách, đăng ký, đổi vai, cấp mã bí mật mới và xóa | ADMIN |
| `GET /api/v1/projects`, `POST /api/v1/projects`, `PUT /api/v1/projects/{name}`, `DELETE /api/v1/projects/{name}` | Dự án gom mô hình và ứng dụng ngoài | ADMIN |
| `PUT /api/v1/models/{model}/project`, `PUT /api/v1/clients/{name}/project` | Đưa một mô hình hoặc một ứng dụng ngoài vào dự án | ADMIN |
| `GET /api/v1/projects/mine` | Dự án tài khoản đang đăng nhập là thành viên | Người đăng nhập |
| `GET`, `PUT`, `DELETE /api/v1/projects/{name}/members/{userId}` | Thành viên của một dự án | ADMIN, hoặc quản trị viên của dự án đó |
| `GET /api/v1/audit-logs` | Nhật ký lần truy cập bị từ chối, lỗi, thay đổi về tài khoản và việc áp dụng mô hình | ADMIN |

**Tìm người (`people`)**

- `q` tìm tối đa 20 tài khoản theo tên, tên đăng nhập hoặc email; ít hơn 2 ký tự thì trả danh sách rỗng.
- `model` thu hẹp `q` vào các tài khoản đang mở có một vai của mô hình đó; người gọi phải có vai của mô hình (hoặc là ADMIN), nếu không trả 403.
- `q` không kèm `model` chỉ dành cho ADMIN và quản trị viên dự án.
- `ids` là tối đa 50 id cách nhau bởi dấu phẩy và trả những tài khoản có thật.

**Người dùng**

- `/users/options` cho mỗi vai biết `unitScoped` (chỉ thấy hồ sơ của đơn vị mình) và cho mỗi mô hình biết các đơn vị nó khai (`units`).
- Quản trị viên của một dự án chỉ thấy thành viên các dự án mình, vai của mô hình trong dự án đó và không có đơn vị; 403 khi không có phạm vi nào.
- Quản trị viên của dự án gán và gỡ vai của mô hình thuộc dự án mình cho thành viên của dự án đó.
- Đơn vị và mô hình chưa phân loại chỉ ADMIN; ngoài phạm vi trả 403.
- Tạo người dùng, khóa, mở và đặt lại mật khẩu chỉ ADMIN; đầu vào sai khuôn (tên đăng nhập, email, họ tên, mật khẩu tạm) trả 400 nêu trường và lý do.

**Ứng dụng ngoài (`clients`)**

- Đăng ký nhận `name`, `model`, `role` và tạo client `dxos-app-{name}` giữ đúng một vai của một mô hình.
- `PUT` đổi sang vai khác của cùng mô hình (`role`), giữ nguyên mã bí mật.
- Mã bí mật chỉ nằm trong câu trả lời của đăng ký và đổi mã, kèm `Cache-Control: no-store`.
- `POST /clients` nhận `project` tùy chọn; `GET /clients` trả `project`, `null` khi chưa phân loại.

**Dự án (`projects`)**

- Dự án gom mô hình và ứng dụng ngoài để lọc và xem phạm vi ảnh hưởng; không cấp quyền và không cô lập.
- Danh sách kèm `models` và `clients` của từng dự án; tạo nhận `name`, `label`, `description`; có thể đổi nhãn và mô tả.
- Xóa dự án còn mô hình hoặc ứng dụng trả 409.
- Đưa vào dự án bằng thân `{"project": "tên"}`; `null` đưa ra khỏi dự án; 404 khi dự án, mô hình hoặc ứng dụng không có.
- `GET /models` trả `project`, `null` khi chưa phân loại.
- `projects/mine` kèm cấp `MEMBER` hay `ADMIN`, và `global` là true khi là ADMIN toàn hệ thống.
- Thành viên: thêm hoặc đổi cấp bằng thân `{"level": "MEMBER"|"ADMIN"}`, hoặc bỏ ra.
  - Quản trị viên dự án chỉ thêm và bỏ cấp `MEMBER`; nâng hoặc hạ quản trị viên là việc của ADMIN, trái lại 403.
  - Bỏ thành viên không gỡ vai đã gán.

**Nhật ký (`audit-logs`)**

- Lọc theo `actor`, `action`, `targetType`, `targetId`, `outcome`, `from`, `to`.
- `exceptAction` bỏ một loại hành động ra khỏi kết quả, ví dụ `AGENT_READ`.

## Trợ lý

Các đường dưới `/assistant-api/v1`; cần đăng nhập, trừ `features`.

| Đường dẫn | Việc |
|---|---|
| `GET /assistant-api/v1/features` | Trạng thái bật dịch vụ, không cần đăng nhập |
| `GET /assistant-api/v1/openapi.json` | OpenAPI của trợ lý |
| `GET /assistant-api/v1/me` | Người gọi đã liên kết Core chưa (`linked`), có phải ADMIN không (`admin`) và các bộ phân loại đã nạp (`model.classifiers`) |
| `POST /assistant-api/v1/me/core/link`, `GET /assistant-api/v1/oauth/callback` | Liên kết với Core bằng SSO |
| `DELETE /assistant-api/v1/me/core/link` | Hủy liên kết |
| `POST /assistant-api/v1/me/reviews` | Rà từ 1 đến 25 hồ sơ, chỉ đọc |
| `POST /assistant-api/v1/me/proposals` | Tạo đề xuất cho một hồ sơ |
| `GET /assistant-api/v1/me/proposals`, `/me/proposals/{id}` | Lịch sử và chi tiết đề xuất |
| `POST /assistant-api/v1/me/proposals/{id}/revise` | Sửa giá trị của đề xuất |
| `POST /assistant-api/v1/me/proposals/{id}/confirm`, `/cancel` | Xác nhận hoặc hủy |

**Liên kết với Core**

- `POST .../me/core/link` trả `data.url` để chuyển trình duyệt đi.
- `callback` nhận `code` và `state` rồi chuyển về trang `/assistant`.
- `DELETE` thu hồi refresh token ở Keycloak, xóa token đã lưu và hủy các đề xuất đang chờ; `revoked` cho biết Keycloak có xác nhận không.

**Rà soát (`reviews`)**

- Thân `{"items": [{"model", "entity", "id"}]}`; chỉ đọc và không tạo đề xuất.
- `data.items` có một kết quả cho mỗi nhiệm vụ đủ điều kiện: `model`, `entity`, `id`, `task`, `field`, `current`, `suggested`, `evidence` (tối đa 3 cụm chữ), `mismatch`, và `confidence` khi có gợi ý.
- Bộ phân loại từ chối thì `suggested` là `null` và `mismatch` là `false`.
- `data.skipped` đếm hồ sơ gặp lỗi riêng: không có quyền, không tồn tại, bị giới hạn tốc độ, quá thời gian chờ.
- Lỗi phiên (chưa liên kết, liên kết hết hạn) làm cả lượt trả lỗi.

**Đề xuất (`proposals`)**

- Tạo: thân `{"model", "entity", "id", "task"}`.
  - `data.proposal.snapshot` có `field`, `previousValue`, `value`, `evidence` và `confidence`.
  - Bộ phân loại từ chối thì `data.insufficient` là `true` và `proposal` là `null`.
  - 409 `ERR_CLASSIFIER_UNAVAILABLE` khi thiếu trọng số của nhiệm vụ; 409 `ERR_CLASSIFIER_LABELS` khi lựa chọn của trường đầu ra khác tập nhãn.
- Lịch sử: phân trang `page` và `size` tối đa 5; chi tiết đề xuất của chính người gọi, khi người gọi còn quyền đọc hồ sơ.
- `revise`: thân `{"value": "..."}`; tạo đề xuất mới và vô hiệu đề xuất cũ.
- `confirm` và `cancel`: thân `{}`; đề xuất hết hạn sau 120 giây.
  - Xác nhận đọc lại hồ sơ và gửi `PATCH` một trường kèm `version` và `modelVersion` tới Core.
  - Hồ sơ, mô hình, nhiệm vụ hoặc trọng số đã đổi thì 409 `ERR_PROPOSAL_STALE`; giá trị trùng hồ sơ thì 409 `ERR_PROPOSAL_NO_CHANGE`.
  - Thành công trả `coreCommitted`, `changed` và `record`.
