# Tệp mô hình

Một tệp YAML khai báo một nghiệp vụ:

- Mỗi loại hồ sơ, còn gọi là thực thể, nằm dưới khóa `entities`.
- Mỗi loại hồ sơ có trường, vai, quyền và quy trình.
- Lõi dựng bảng dữ liệu, vai Keycloak, API và giao diện từ tệp này, nên đổi nghiệp vụ là đổi tệp, không đổi mã.

Tài liệu liên quan:

- Để AI soạn tệp thành bản nháp: [`authoring/README.md`](../../authoring/README.md) và mục "Kết nối Agent soạn mô hình" của [`OPERATIONS.md`](../04_operate/OPERATIONS.md#kết-nối-agent-soạn-mô-hình).
- Đặc tả cho trình soạn thảo: [`model-v1.schema.json`](../../backend/dx-model/src/main/resources/schema/model-v1.schema.json).
- Tệp sai mẫu dùng cho kiểm tự động: [`e2e/fixtures/invalid-models/`](../../e2e/fixtures/invalid-models).

## Ví dụ

Rút gọn từ [`equipment.yaml`](../../backend/dx-engine/src/main/resources/templates/equipment.yaml):

```yaml
format: 1
name: equipment
label: Mượn thiết bị
roles:
  - {name: BORROWER}
  - {name: KEEPER, staff: true}
entities:
  device:
    fields:
      code: {type: text, required: true, unique: true}
      name: {type: text, required: true}
    access: {BORROWER: read, KEEPER: all}
  loan:
    fields:
      device: {type: reference, to: device, required: true}
      reason: {type: text, required: true}
      from_at: {type: datetime, required: true}
    access: {BORROWER: own, KEEPER: all}
    process: {family: approval, handler: KEEPER}
```

`label` ở đầu tệp là tên người dùng đọc trên menu, Hộp việc, thống kê, danh sách mô hình và màn gán vai; không khai thì các nơi đó ghi theo `name`, gạch dưới thành dấu cách và viết hoa chữ đầu.
Hai mô hình trùng tiêu đề thì hiện kèm `name` để phân biệt.
`label` phải là chữ: số, `true` hay `null` viết không có dấu ngoặc kép bị từ chối.

Các mẫu dùng được nằm ở [`templates/`](../../backend/dx-engine/src/main/resources/templates) và hiện ở trang Mẫu có sẵn của bảng điều khiển.

## Nâng định dạng

Format hiện hành là `1`.

- Lõi vẫn đọc format `0`: chạy migration `0 → 1` trong bộ nhớ trước khi kiểm tệp.
- Format mới hơn bản lõi bị từ chối.

**Nâng một tệp**

1. `dxos model upgrade <tệp>` in unified diff, không ghi tệp.
2. Đọc diff, rồi `dxos model upgrade --write <tệp>` thay tệp bằng kết quả hoàn chỉnh qua một lần rename nguyên tử.
3. Chạy lại trên format hiện hành không đổi nội dung.

**Cần biết**

- Hệ thống nhận ra tệp đổi theo nội dung chữ, nên lần áp dụng đầu của tệp đã nâng tạo thêm một phiên bản không đổi bảng hay quyền nào, và `dxos plan --check` trả 2 cho đến lúc đó.
- Tệp tạm nằm cùng thư mục với tệp gốc và giữ quyền, chủ sở hữu, nhóm của tệp.
- Lỗi ở bước migration hay ghi tệp tạm: tệp gốc giữ nguyên.
- Tiến trình dừng trước rename: xóa tệp `.dxos-model-upgrade.*` còn sót rồi chạy lại.
- Muốn quay lại sau rename: dùng lịch sử Git hoặc bản sao lưu.

## Mở rộng từ mẫu

Khóa `extends` ở mức đầu cho một tệp bắt đầu từ mẫu của thư viện; tệp chỉ ghi phần khác mẫu:

```yaml
extends: asset_register
name: school_assets
roles:
  - name: AUDITOR
    description: Kiểm kê
entities:
  asset:
    fields:
      price: null
      serial: {type: text, label: Số seri, unique: true}
    access: {CUSTODIAN: all, AUDITOR: read}
    ui:
      list: {columns: [code, kind, serial, in_use]}
      form:
        groups:
          - {label: Nhận dạng, fields: [code, kind, serial]}
          - {label: Chi tiết, fields: [bought_on, in_use, tags]}
```

Mẫu dùng `price` trong danh sách và trong biểu mẫu, nên tệp xóa `price` thì phải ghi lại hai chỗ đó.

**Quy tắc ghép**

- `name` luôn ghi trong tệp; `format` bỏ trống được, nếu ghi thì phải bằng format của mẫu.
- `label` của mẫu đi theo sang tệp mở rộng; ghi `label` trong tệp để đặt tên khác.
- Mapping ghép từng khóa; khóa đặt `null` xóa khóa của mẫu.
- Trạng thái hay hành động đặt `null` thì bị tắt, kể cả khi nó có sẵn trong họ quy trình (`family`) mà mẫu không nhắc tới.
  Tên không có trong mẫu lẫn họ quy trình thì tệp bị từ chối.
- `roles` và `units` ghép theo `name`:
  - Mục cùng tên ghép từng khóa.
  - Mục mới nối sau mục của mẫu.
  - Vai hay đơn vị của mẫu không xóa được.
- Mọi danh sách khác (`options`, `columns`, `groups`, trạng thái, hành động) được thay nguyên bằng danh sách của tệp.
- Kết quả ghép được kiểm như một tệp đầy đủ.
  Xóa một trường mà chỗ khác còn nhắc tới thì báo lỗi, kèm số dòng của tệp đã ghép.

**Lệnh**

- `dxos plan`, `dxos apply` và `dxos model test` ghép lúc chạy.
- `dxos model merge <tệp>` in tệp đầy đủ để đối chiếu.
- `dxos lint` chỉ kiểm phần của tệp ngắn (YAML, `extends` là chữ, có `name`) và báo `ok (extends <mẫu>)`; phần ghép do `dxos plan` kiểm.
- Tên mẫu không có trong thư viện bị từ chối.
- Tệp đã ghép lưu kèm tên và hash của mẫu.

**Ở Bảng điều khiển**

- Xem kế hoạch, sơ đồ quy trình, bản nháp, chạy thử và kịch bản kiểm đều đọc tệp đã ghép.
- Chế độ Điền form hiện cả phần lấy từ mẫu, và chỉ ghi vào tệp phần khác mẫu.
  Vai và đơn vị của mẫu bị khóa ô tên và nút xóa.

## Kiểm tệp trước khi áp dụng

`dxos lint <tệp>...` đọc tệp bằng đúng bộ đọc của backend; không cần hệ thống đang chạy, không mở mạng và không đổi tệp nào.

| Mã thoát | Nghĩa |
|---|---|
| `0` | Mọi tệp hợp lệ |
| `1` | Có lỗi |
| `2` | Không đọc được tệp |

- Mỗi lỗi in một dòng `tệp:dòng:cột: nội dung`, hoặc `tệp: nội dung` khi lỗi không có một vị trí.
- Tệp hợp lệ nhưng dễ hiểu nhầm có thêm dòng `tệp: warning: nội dung` và vẫn thoát `0`; ví dụ loại hồ sơ có nhiều vai `handler`, một số hành động khai `role` còn những hành động khác thì không, nên mọi vai `handler` làm được các hành động đó (trừ hành động có `approvals` hoặc `by_field`).
- Trên bản cài, lệnh chạy trong image backend đã cài.
- Trên máy không có DX-OS: tải `dxos-lint.jar` ở trang Release rồi chạy `java -jar dxos-lint.jar <tệp>...` với Java 21; đặt `DXOS_LINT_JAR` thì `dxos lint` dùng tệp này thay cho image.
- Ví dụ workflow CI cho kho mô hình ở [`examples/model-repo`](../../examples/model-repo).

**Khóa viết hai lần**

- Một khóa viết hai lần trong cùng một khối bị từ chối, kèm dòng và cột của lần viết thứ hai (`key BORROWER is written twice`), để một dòng quyền hay một trường không biến mất lặng lẽ.
- Mô hình đã lưu từ trước có khóa trùng vẫn chạy, khóa sau được dùng và hiện cảnh báo trên trang Mô hình; sửa tệp rồi áp dụng lại để hết cảnh báo.

**Lint và plan**

- Lint chỉ kiểm tệp; `dxos plan` còn so tệp với mô hình đang chạy, đích webhook và dữ liệu hiện có.
- Lint hợp lệ chưa chắc `apply` thành công.
- Lint có lỗi thì `plan` cũng từ chối đúng những lỗi đó.

`dxos conformance <mô hình>` chạy trên hệ thống đang chạy và kiểm các rào chắn của lõi cho mô hình đã áp dụng; cách chạy và điều kiện ở [`OPERATIONS.md`](../04_operate/OPERATIONS.md#kiểm-tệp-mô-hình-và-rào-chắn-của-lõi).

## Trường và đơn vị

| Kiểu | Giữ gì |
|---|---|
| `text` | Chuỗi, tối đa 10.000 ký tự |
| `number` | Số |
| `date` | Một ngày dạng `YYYY-MM-DD` |
| `datetime` | Một thời điểm kèm múi giờ |
| `boolean` | `true` hoặc `false` |
| `choice` | Một hoặc nhiều giá trị trong `options` |
| `reference` | Một hồ sơ của loại khác cùng mô hình |
| `user` | Id của một tài khoản |
| `unit` | Đơn vị mà hồ sơ thuộc về |
| `code` | Mã hồ sơ đọc được ([mục dưới](#mã-hồ-sơ-đọc-được)) |

**`boolean`**

- Không đặt `required` hay `unique`.
- Muốn có giá trị ban đầu thì đặt `default`.

**`choice` kèm `multiple: true`** (nhiều lựa chọn)

- API nhận và trả một mảng: mỗi lựa chọn một lần, theo thứ tự của `options`.
- Lọc bằng `filter.<tên>.contains=<lựa chọn>`.
- `default` là danh sách lựa chọn của `options`, không trùng nhau, không rỗng, ví dụ `default: [Mới, Đã sửa]`; bản ghi tạo mà không gửi trường này nhận danh sách đó.
- Không đi cùng `unique`.

**`reference`**

- Trỏ tới một loại hồ sơ cùng mô hình.
- Kèm `multiple: true` thì một hồ sơ nêu nhiều hồ sơ đích (ví dụ người cùng tham gia):
  - API nhận và trả một mảng id, mỗi id một lần, theo thứ tự gửi; tối đa 200 id.
  - Mọi id phải là hồ sơ có thật, nếu không bị từ chối với `refers to a record that does not exist`.
  - Một hồ sơ đích còn được liệt kê thì không xóa được (`STILL_REFERENCED`).
  - Lọc bằng `filter.<tên>.contains=<id>`.
  - Không đi cùng `unique` hay `default`, và không dùng làm `owner_via`, `copy` hay trường của khối đặt chỗ.
  - Trên bảng đã có dữ liệu không đổi được giữa một và nhiều hồ sơ; thêm một trường mới thay vì đổi.
- Ô chọn bản ghi ở giao diện tìm bằng `filter.<trường>.like` trên trường `text` đặt tên cho bản ghi đích:
  - Thứ tự chọn trường: `name`, `title`, `code`; nếu không có thì trường `text` đầu tiên.
  - Không phân biệt hoa thường nhưng phải đúng dấu.
  - Loại đích không có trường `text` thì ô tìm theo số `id`.

**Giá trị điền sẵn `default`**

| Kiểu | Giá trị | Điền |
|---|---|---|
| `date` | `today` | Ngày tạo hồ sơ |
| `datetime` | `now` | Lúc tạo hồ sơ |
| `user` | `me` | Người đang đăng nhập khi tạo hồ sơ |

- Chỉ điền cho hồ sơ mới mà người nộp không gửi trường này; gửi giá trị rỗng (`null`) thì trường để trống.
- Hồ sơ đã có không được điền; thêm trường bắt buộc có `default` là `today`, `now` hoặc `me` khi còn hồ sơ chưa đóng thì kế hoạch bị từ chối và nêu số dòng.
- Muốn thêm trường `date` bắt buộc vào bảng đã có dòng, khai một ngày cố định làm `default`; hồ sơ cũ nhận ngày đó.
- Trường kiểu khác vẫn nhận giá trị cố định như `default: 0` hay `default: Mới`.
- Biểu mẫu tạo hồ sơ và dòng mới hiện sẵn giá trị này để người nộp sửa hoặc xóa; xóa ô của trường bắt buộc thì không lưu được.
- Trường có `default: now` hiện ô trống kèm ghi chú: để trống thì lấy lúc tạo hồ sơ.
  Trường `number` có mặc định nhiều chữ số hơn mức trình duyệt giữ được cũng hiện ô trống, kèm số sẽ lấy.

**`user`**

- Giao diện cho chọn theo tên.
- API từ chối id không có thật.

**`unit` và `units`**

- Đơn vị khai báo ở `units`; mỗi đơn vị là một nhóm Keycloak.
- Trường kiểu `unit` cho biết hồ sơ thuộc đơn vị nào.
- Đơn vị dùng chung cho cả hệ thống: hai mô hình khai cùng tên đơn vị thì dùng chung một nhóm và giữ nhãn của mô hình khai trước.
  Kế hoạch ghi "Dùng chung đơn vị" và "Giữ nhãn đơn vị đã có" thay cho "Thêm đơn vị".
- Đơn vị chỉ giới hạn dòng mà một vai thấy, không cấp quyền vào mô hình: người dùng vẫn cần vai của chính mô hình đó.
- Khóa `from_my_units: true` ở trường `unit` chỉ nhận đơn vị mà người gọi thuộc về:

```yaml
fields:
  dept: {type: unit, label: Bộ môn, required: true, from_my_units: true}
```

- Đơn vị ngoài nhóm của người gọi bị từ chối `403` (`UNIT_OUT_OF_REACH`), khi tạo hồ sơ hoặc khi đổi giá trị đang lưu.
- Người gọi chỉ thuộc một đơn vị của mô hình mà không gửi giá trị thì máy chủ tự điền đơn vị đó khi tạo hồ sơ.
- Người gọi thuộc đúng một đơn vị của mô hình được tự điền đơn vị đó kể cả khi có quyền ghi `all`; quyền `all` chỉ miễn giới hạn giá trị được chọn.
- Biểu mẫu chỉ liệt kê đơn vị của người gọi và tự chọn khi chỉ có một; bộ lọc danh sách vẫn liệt kê mọi đơn vị.
- Khóa này không đi cùng `default`, vì đơn vị mặc định có thể nằm ngoài nhóm của người gọi.
- Người có quyền ghi `all` trên loại hồ sơ không bị giới hạn.
- Thêm khóa này áp dụng ngay; bỏ khóa cần xác nhận `MIGRATION`.
- Ví dụ đầy đủ ở [`onestop.yaml`](../../backend/dx-engine/src/main/resources/templates/onestop.yaml).

## Mã hồ sơ đọc được

Trường `type: code` cho mỗi hồ sơ một mã ngắn để đọc, in và tra, ví dụ `HS-2026-00007`.

```yaml
fields:
  ma_ho_so: {type: code, format: "HS-{year}-{seq:5}"}
```

**Khuôn `format`** gồm:

- Chữ cố định: chữ, số và `.` `_` `/` `-`.
- `{year}`: năm hồ sơ được tạo, 4 chữ số, giờ Việt Nam.
- Đúng một `{seq:N}`: số thứ tự viết đủ `N` chữ số (từ 1 đến 9), thêm số 0 ở đầu.

**Quy tắc**

- Mỗi loại hồ sơ có tối đa một trường `code`.
- Trường này luôn duy nhất; không đi cùng `required`, `unique`, `default`, `renamed_from` hay các ràng buộc giá trị.
- Hệ thống gán mã một lần khi tạo hồ sơ; ghi hay sửa mã qua API bị từ chối (400), và sửa hồ sơ không đổi mã.
- Hết số (ví dụ `{seq:3}` đã đến 999): hồ sơ mới bị từ chối với 422 `ERR_CODE_EXHAUSTED`; tăng `N` trong khuôn.
- Tra theo mã: `filter.<trường>=<mã>` hoặc `filter.<trường>.like=<một phần của mã>`.
- Metadata ghi `type: code` kèm `format`; OpenAPI của mô hình đánh dấu trường chỉ đọc.

**Số thứ tự**

- Đếm riêng cho từng mô hình, loại hồ sơ và trường.
- Khuôn có `{year}` thì mỗi năm đếm lại từ 1; không có thì đếm tiếp mãi.
- Hai hồ sơ tạo cùng lúc không bao giờ trùng mã; hồ sơ tạo không thành không làm mất số.

**Đổi mô hình có trường `code`**

| Thay đổi | Mức | Kết quả |
|---|---|---|
| Thêm trường `code` vào loại hồ sơ đã có hồ sơ | `MIGRATION` | Hồ sơ cũ nhận mã theo thứ tự `id`, đếm theo năm hồ sơ được tạo; hồ sơ mới nối tiếp |
| Đổi `format` | `SAFE` | Chỉ hồ sơ mới theo khuôn mới; số vẫn nối tiếp, mã cũ giữ nguyên |
| Bỏ trường `code` rồi thêm lại (hoặc thêm trường khác cùng tên) | | Số vẫn nối tiếp từ số cuối đã dùng, vì bộ đếm gắn với mô hình, loại hồ sơ và tên trường |

## Ràng buộc giá trị

| Khóa | Dùng cho | Ý nghĩa |
|---|---|---|
| `min`, `max` | `number`, `date` | Giới hạn giá trị; cả hai đầu đều nhận: `qty: {type: number, min: 1, max: 100}` |
| `pattern` | `text` | Biểu thức chính quy phải khớp toàn bộ giá trị: `code: {type: text, pattern: "[A-Z]{3}-[0-9]+"}` |

**Biểu thức của `pattern`**

- Chỉ gồm ký tự, dấu chấm, lớp ký tự `[...]`, nhóm `(...)`, `|` và các lượng từ `*`, `+`, `?`, `{n}`, `{n,m}` với số lặp tối đa 255.
- Không có `^`, `$`, `\d`, `(?` hay lượng từ lười.
- Một nhóm có lượng từ bên trong không được lặp bằng `*`, `+` hay `{n,m}`, như `([a-z]+)*`, vì kiểu viết đó có thể làm phép khớp chạy rất lâu.
- Giá trị kiểm bằng `pattern` dài tối đa 1000 ký tự; phép khớp chỉ được đọc một số ký tự nhất định, quá số đó thì giá trị bị từ chối với `is too complex to check against the pattern`.

**Giới hạn khác**

- Một trường `text` nhận tối đa 10.000 ký tự, kể cả khi không có `pattern`; dài hơn bị từ chối với `must be at most 10000 characters`, và form nhập ngăn trước khi gửi.
- Giá trị vi phạm bị API từ chối kèm tên trường.
- Bảng có ràng buộc `CHECK`, nên ghi thẳng vào cơ sở dữ liệu cũng bị chặn.

**Không trùng ghép nhiều trường**

`unique` ở mức loại hồ sơ khai các khóa, mỗi khóa là danh sách từ hai đến năm trường:

```yaml
signup:
  fields:
    person: {type: user}
    round: {type: reference, to: round}
  unique: [[person, round]]
```

- Hai hồ sơ không được có cùng giá trị ở mọi trường của một khóa; hồ sơ chưa có giá trị (`null`) ở một trường của khóa thì không bị so, còn chuỗi rỗng vẫn là một giá trị.
- Vi phạm bị từ chối với lỗi ở trường đầu của khóa: `already exists with the same <các trường còn lại>`.
- Khóa chỉ gồm trường một giá trị do người nộp nhập: không dùng trường nhiều giá trị, trường tính (`formula`, `rollup`, `copy`), `file` hay `boolean`.
- Mỗi loại hồ sơ có tối đa 10 khóa.
- `unique: true` trên một trường vẫn dành cho khóa một trường.

**Đổi ràng buộc trên bảng đã có dữ liệu**

- Thêm hoặc siết một luật (`required`, danh sách lựa chọn, `min`, `max`, `pattern`, `required_when`, `valid_when`) khi còn hồ sơ chưa đóng vi phạm: kế hoạch bị từ chối và nêu số dòng vi phạm.
  Riêng `required` trên trường tệp không xét hồ sơ đã có.
- Hồ sơ đã đóng không chặn luật mới, vì không ai sửa được nữa: chúng giữ nguyên giá trị, và kế hoạch nêu số dòng ở `closedRows`.
  Hồ sơ đã đóng khi ở trạng thái cuối theo luật quy trình mà chính nó chạy; dòng của một hồ sơ đã đóng cũng là đã đóng.
- Lựa chọn hay đơn vị đã bỏ mà hồ sơ đã đóng còn giữ vẫn hiện nhãn cũ trên web và mẫu in, và ô lọc của danh sách ghi thêm "(đã bỏ)".
- Loại hồ sơ không có quy trình và không thuộc hồ sơ nào có quy trình thì mọi dòng đều bị xét.
- Đổi hoặc bỏ `owner_via` thì mọi dòng của loại hồ sơ đó bị xét lại, vì dòng của hồ sơ đã đóng có thể sửa được sau thay đổi này.
- Khi có hồ sơ được giữ nguyên, ràng buộc trong cơ sở dữ liệu bỏ qua các dòng có `id` nhỏ hơn hoặc bằng dòng vi phạm sau cùng; API vẫn kiểm mọi lần ghi.
- Thêm hoặc đổi `required_when`, `valid_when` đọc một trường công thức hay tổng mà chính lượt đó mới tính, khi còn hồ sơ chưa đóng: kế hoạch bị từ chối; áp dụng phần tính trước rồi mới thêm luật.
- Nới hoặc bỏ ràng buộc: kế hoạch ở mức `SAFE`.
- Thêm `unique` hay một khóa ghép khi đã có hai dòng cùng giá trị, kể cả dòng của hồ sơ đã đóng: kế hoạch bị từ chối (`UNIQUE`, `UNIQUE_KEY`) kèm số dòng.

## Bắt buộc có điều kiện

`required_when` làm một trường chỉ bắt buộc khi một trường khác của loại hồ sơ có giá trị nhất định:

```yaml
note: {type: text, required_when: "kind == Phần mềm"}
```

**Điều kiện**

- Viết như `when` của hành động: một phép so sánh, hoặc nhiều phép nối bằng `and`, `or`, `not` và ngoặc.
- `==` và `!=` cho mọi kiểu; `<`, `<=`, `>`, `>=` chỉ cho số và ngày.
- Trường được so sánh là `number`, `date`, `text`, `choice` một lựa chọn hoặc `boolean` (`foreign == true`) của cùng loại hồ sơ.
- Giá trị `date` viết như `YYYY-MM-DD`, ví dụ `due >= 2026-01-31`; ngày không có thật bị từ chối khi đọc mô hình.
- Vế phải có thể là một trường `number` hoặc `date` khác cùng kiểu của loại hồ sơ: `ends >= starts`, `paid <= total`.

**Kiểm và giới hạn**

- API kiểm khi tạo và khi sửa, trên hồ sơ sau khi gộp giá trị mới; trường còn trống báo `is required when kind == Phần mềm`.
- Chỉ kiểm ở API; cơ sở dữ liệu không có ràng buộc này.
- Không đi cùng `required`.
- Không đặt trên trường `boolean`.
- Không so sánh trường với chính nó, kể cả trong một điều kiện nối nhiều phép.

**Trên trường `file`**

Điều kiện đúng thì trường phải giữ ít nhất một tệp:

- Tạo hồ sơ thì gửi tệp cùng lúc ([mục dưới](#ghi-hồ-sơ-cùng-dòng-và-tệp)).
- Sửa cho điều kiện thành đúng thì đã đính tệp trước, hoặc gửi tệp trong cùng lượt sửa.
  Dòng đã có mà sửa qua hồ sơ cha (`_lines.update`) thì không gửi kèm tệp được: đính tệp trước, hoặc sửa thẳng dòng đó.
- Không gỡ được tệp cuối cùng.
- Trên web, form sửa hiện ô tệp khi hồ sơ còn thiếu; dòng đã có thì tải tệp ở trang của dòng.
- Điều kiện đọc trường chép, hoặc dùng `not` trên ô còn trống, thì form không đánh dấu `*` mà để API kiểm khi lưu.

## Kiểm chéo giữa các trường

`valid_when` chỉ nhận giá trị của một trường khi hồ sơ thỏa điều kiện, thường là so với một trường khác:

```yaml
starts: {type: date}
ends: {type: date, valid_when: "ends >= starts"}
```

- Điều kiện viết như `required_when`, kể cả vế phải là một trường khác.
- API kiểm khi tạo và khi sửa, trên hồ sơ sau khi gộp giá trị mới; vi phạm báo `must satisfy ends >= starts`.
- Hồ sơ mà một trường điều kiện đọc còn trống thì chưa bị xét; muốn bắt buộc trường đó, khai `required` cho nó.
- Chỉ kiểm ở API; cơ sở dữ liệu không có ràng buộc này.
- Không đặt trên trường `boolean`, `file` hay `code`.
- Thêm hoặc đổi `valid_when` khi còn hồ sơ chưa đóng vi phạm thì kế hoạch bị từ chối và nêu số dòng.

## Trường chỉ một số vai điền

`filled_by` nêu một vai hoặc danh sách vai được ghi một trường; vai khác chỉ đọc.

```yaml
fields:
  paid_on: {type: date, label: Ngày chi, filled_by: CASHIER}
```

- Mỗi vai phải khai trong `roles` và có quyền ghi loại hồ sơ.
- Vai khác gửi giá trị khi tạo, hoặc đổi giá trị đang lưu khi sửa, bị từ chối `403` (`FIELD_ROLE_ONLY`); gửi lại đúng giá trị đang lưu không sao.
- Áp cho cả dòng của hồ sơ và tệp của trường `file`; mọi vai điền trường đó đều gỡ được tệp của nó, không chỉ người đã thêm.
- Biểu mẫu tạo và sửa của vai khác không có ô nhập; trang chi tiết vẫn hiện giá trị.
- Meta của loại hồ sơ nêu `filledBy` và `writable` cho từng trường.
- Không đi cùng `required`, `required_when`, `formula`, `rollup`, `copy` hay trường `code`; muốn buộc điền ở bước xử lý thì dùng `require` của hành động.
- Giá trị do hệ thống đặt (mặc định, công thức, hiệu ứng của quy trình) không bị chặn.
- Khóa `owner_via` của dòng do hồ sơ cha đặt, nên trường đó không khai `filled_by`.
- Áp dụng ngay cho cả hồ sơ đang mở; thêm vai hoặc bỏ khóa này cần xác nhận `MIGRATION`, thu hẹp thì không.

## Trường hệ thống điền

Ba khóa làm một trường do máy chủ điền; nó chỉ đọc qua API, người nộp không gửi giá trị (gửi thì bị từ chối với `is calculated by the system`) và form chỉ hiện giá trị.
Một trường chỉ có một trong ba khóa, và không đi cùng `required`, `unique`, `default`, `min`, `max`, `pattern`, `required_when`, `valid_when` hay `multiple`.

| Khóa | Dùng cho | Ý nghĩa |
|---|---|---|
| `formula` | `number` | Tính từ các trường khác của cùng hồ sơ: `total: {type: number, formula: "round(qty * price, 0)"}` |
| `rollup` | `number` | Cộng hoặc đếm các hồ sơ con của loại hồ sơ khác: `sum(claim_line.amount)` hoặc `count(claim_line)` |
| `copy` | `text`, `number`, `date`, `datetime`, `boolean` | Chép một lần từ hồ sơ mà một trường `reference` trỏ tới: `price: {type: number, copy: "item.unit_price"}` |

Biểu mẫu ghi cách một ô được tính bằng nhãn của trường và loại hồ sơ.

**Công thức `formula`**

- Phép `+`, `-`, `*`, `/`, ngoặc, số và tên trường `number` hoặc `date`, dài tối đa 200 ký tự.
- `round(x, n)` làm tròn đến `n` chữ số thập phân, `n` từ 0 đến 9.
- `ends - starts` giữa hai trường `date` cho số ngày; trường `date` không dùng ở chỗ nào khác.
- Một công thức đọc được trường `formula` khác nếu trường đó khai báo trước nó; không đọc chính nó.
- Hồ sơ thiếu một giá trị mà công thức đọc, hoặc chia cho 0, thì kết quả để trống.
- Kết quả lấy tối đa 6 chữ số thập phân.
- Máy chủ tính lại mỗi lần tạo hoặc sửa hồ sơ, rồi lưu vào cột; giá trị lưu dùng được trong `when`, `required_when`, báo cáo và xuất CSV như trường thường.

**Tổng hợp `rollup`**

- Loại hồ sơ con khai `owner_via` trỏ về loại hồ sơ này; `sum` cộng một trường `number` của con, `count` đếm số con.
- Hồ sơ cha tự cập nhật khi thêm, sửa, xóa hoặc chuyển một dòng con; hồ sơ không có dòng thì `sum` và `count` là 0.
- Công thức của hồ sơ cha đọc được số tổng này.
- Hồ sơ cha đã ở trạng thái cuối, hoặc thuộc một hồ sơ có quy trình đã ở trạng thái cuối, giữ nguyên số đã có.

**Chép `copy`**

- Giá trị được chép khi hồ sơ tạo và mỗi khi trường `reference` đổi sang hồ sơ khác; sau đó giữ nguyên dù hồ sơ nguồn đổi.
- Trường nguồn cùng kiểu với trường chép và không nhiều lựa chọn.
- Người ghi phải đọc được hồ sơ nguồn, nếu không thì bị từ chối với lỗi ở trường `reference`.
- Hồ sơ có sẵn trước khi thêm `copy` không được chép giá trị.

**Đổi trên bảng đã có dữ liệu**

- Thêm hoặc đổi `formula` hay `rollup`: các hồ sơ chưa đóng và hồ sơ chưa có số được tính lại khi áp dụng; hồ sơ đã đóng giữ số cũ.
- Bỏ khóa thì số đã lưu ở lại như dữ liệu thường.
- Đổi tên một trường mà công thức hay `copy` đọc thì sửa cả công thức và `copy`; trang soạn mô hình làm việc này khi đổi tên.

## Giao diện `ui`

Khối `ui` của một loại hồ sơ chọn cách nó hiện trên màn hình; không có thì giao diện dựng theo thứ tự các trường:

```yaml
ui:
  icon: inventory
  menu: {group: Kho, order: 1}
  list: {columns: [code, kind, price], sort: -created_at}
  form:
    groups:
      - {label: Nhận dạng, fields: [code, kind]}
      - {label: Chi tiết, fields: [price, bought_on]}
  hints: {code: "Ba chữ in hoa, dấu gạch ngang, bốn chữ số"}
```

| Khóa | Làm gì |
|---|---|
| `icon` | Biểu tượng, một trong: `description`, `folder`, `inbox`, `person`, `group`, `school`, `assignment`, `event`, `room`, `computer`, `build`, `inventory`, `payments`, `support`, `shield`, `settings`, `list`, `calendar`, `chat`, `local_shipping` |
| `menu.group`, `menu.order` | Gom các loại hồ sơ thành một nhóm trong menu và đặt thứ tự |
| `list.columns` | Các cột của danh sách, hiện theo thứ tự khai: trường của loại hồ sơ, hoặc `created_by` (người tạo, hiện bằng tên), `created_at`, `updated_at`; thêm `status`, `assignee` khi có quy trình |
| `list.sort` | Tên cột; thêm `-` ở đầu để sắp giảm dần |
| `form.groups` | Chia form thành nhóm có nhãn; trường không nằm trong nhóm nào xếp vào nhóm cuối |
| `hints` | Dòng gợi ý dưới ô nhập của một trường |

**Mặc định**

- Không khai `list.sort`: danh sách mở theo `-id`.
- Loại hồ sơ có quy trình: mở theo `-updated_at` và hiện cột `updated_at`; họ `work_item` hiện thêm cột `assignee`.
- Cột người dùng chọn bằng nút Cột được giữ trong trình duyệt và đè lên cột mặc định của `ui`; người chưa chọn thì thấy cột theo phiên bản mô hình đang chạy.

**Giới hạn**

- `ui` chỉ chọn trong những gì giao diện đã có và không đổi quyền.
- Sai tên trường, cột hay biểu tượng: tệp bị từ chối kèm dòng và cột.
- Đổi `ui` là thay đổi `SAFE`, không đụng dữ liệu, và áp dụng được cả khi loại hồ sơ còn hồ sơ đang xử lý.

Ví dụ đầy đủ ở [`asset_register.yaml`](../../backend/dx-engine/src/main/resources/templates/asset_register.yaml).

## Quyền theo vai

`access` gán cho mỗi vai một mức:

| Mức | Ý nghĩa |
|---|---|
| `all` | Mọi dòng, đọc và ghi |
| `own` | Dòng của mình |
| `read` | Mọi dòng, chỉ đọc |
| `unit` | Dòng của đơn vị mình |
| `assigned` | Dòng được giao cho mình |

`owner_via` cho loại hồ sơ con theo chủ sở hữu của loại hồ sơ cha, qua nhiều cấp.

Hồ sơ con không có quy trình còn bị khóa theo hồ sơ cha:

- Hồ sơ cha đã ở trạng thái cuối thì không thêm, sửa, xóa hồ sơ con và tệp đính kèm của nó, cũng không chuyển hồ sơ con vào hay ra (`409`, `RECORD_CLOSED`).
- Qua nhiều cấp, hồ sơ có quy trình gần nhất phía trên quyết định.
- `after_close: add` cho vẫn thêm mới, ví dụ ghi chú sau quyết định; sửa, xóa, chuyển hồ sơ và đính tệp vẫn bị khóa.
- Hồ sơ con có quy trình riêng đi theo trạng thái của chính nó.

```yaml
request_note:
  owner_via: request
  after_close: add
```

**Đổi `access`**

- Không chạm dữ liệu.
- Kế hoạch ghi mỗi vai có mức đổi thành một dòng `vai: cũ → mới`.
- Mỗi dòng thuộc một trong năm loại:

| Loại | Nghĩa | Mức |
|---|---|---|
| `GRANT_ACCESS` | Cấp thêm cho một vai chưa có | `MIGRATION` |
| `WIDEN_ACCESS` | Mở rộng | `MIGRATION` |
| `REVOKE_ACCESS` | Thu hồi | `SAFE` |
| `NARROW_ACCESS` | Thu hẹp | `SAFE` |
| `CHANGE_ACCESS` | Đổi | `SAFE` |

- Hai loại ở mức `MIGRATION` kèm một câu hỏi nêu vai và loại hồ sơ, vì người đang giữ vai có quyền mới ngay khi áp dụng; cần `--accept MIGRATION` hoặc xác nhận ở khung Kế hoạch.
- Mở rộng hay thu hẹp so theo hai điều:
  - Số dòng vai chạm tới: `own` và `assigned`, rồi `unit`, rồi `all` và `read`.
  - Quyền ghi: `read` không ghi.
- Một lần đổi vừa tăng vừa giảm (như `own` sang `read`), hoặc không tăng không giảm (như `own` sang `assigned`), được ghi là đổi.

## Quy trình

Khối `process` của một loại hồ sơ khai báo cách hồ sơ được xử lý.

| Khóa | Làm gì |
|---|---|
| `handler` | Vai xử lý, hoặc danh sách vai như `[MANAGER, SELLER]`; ai giữ một trong các vai đó thì xử lý được |
| `editable_in` | Trạng thái (một hoặc danh sách) mà người nộp được sửa hồ sơ và dòng của hồ sơ; chi tiết ở mục `editable_in` bên dưới |
| `family` | Họ mẫu để bắt đầu: `approval`, `work_item` hoặc `reservation`; bỏ trống thì tự khai báo đủ `states` và `actions` |
| `deadline` | Hạn xử lý tùy chọn: một số kèm `m` (phút), `h` (giờ) hoặc `d` (ngày), ví dụ `72h`; thêm `calendar` để đếm theo [lịch làm việc](#lịch-làm-việc); có thể [khác nhau giữa các hồ sơ](#hạn-theo-giá-trị-và-theo-giờ) |
| `due_at` | Trường `datetime` làm hạn ở một trạng thái chờ xử lý, ví dụ `{in_use: ends_at}` |
| `escalate` | Danh sách tối đa 5 mức leo thang, tính từ lúc hồ sơ quá `deadline` (nên quy trình phải khai `deadline` hoặc `due_at`) |
| `states`, `actions` | Các trạng thái và hành động tự khai hoặc ghi đè lên họ mẫu; người nộp rút lại hồ sơ bằng hành động `withdraw: {from: [...]}` |
| `allow_self_decision` | `true` để người tạo hồ sơ được tự quyết định, và sửa hồ sơ ngoài `editable_in` khi có quyền `all`, `unit` hoặc `assigned` |

**Quy tắc chung**

- Họ mẫu bắt buộc có lý do khi từ chối và trả lại; quy trình tự khai báo đặt `needs_note: true` cho từng hành động cần lý do.
- Hồ sơ có quy trình không xóa được.
- Hồ sơ đã được quyết định không sửa được.
- Hồ sơ đã giao thì chỉ người được giao xử lý được.
- Hành động `start` của họ `work_item` giao hồ sơ chưa ai nhận cho người bấm, khi người đó nhận được hồ sơ và làm được mọi bước xử lý còn lại; còn một bước khai `by_field` thì hồ sơ vẫn để trống người nhận.
- Người tạo hồ sơ không tự quyết định được, trừ khi khai `allow_self_decision: true`.

**`editable_in`**

- Khai một trạng thái hoặc danh sách trạng thái; không dùng trạng thái cuối.
- Ngoài các trạng thái đó, người nộp ghi vào hồ sơ hoặc dòng của hồ sơ bị từ chối `409` (`RECORD_LOCKED`).
- Áp cho người mà quyền ghi trên loại hồ sơ chỉ là `own`, và cho người tạo hồ sơ khi quy trình không khai `allow_self_decision: true`, kể cả khi họ có quyền `all`, `unit` hoặc `assigned`.
- Người khác có quyền `all`, `unit` hoặc `assigned` vẫn sửa được; dòng theo người tạo hồ sơ chứa nó.
- Không khai thì người nộp sửa được đến khi hồ sơ đóng.
- Dòng tạo cùng lần tạo hồ sơ không bị khóa; dòng thêm sau đó theo khóa, kể cả dòng khai `after_close: add` khi hồ sơ chưa đóng.
- Người nộp vẫn rút lại được hồ sơ.
- Hành động của người nộp đòi một trường bằng `require` ở trạng thái ngoài `editable_in` thì trường đó phải được điền từ trước hoặc do người khác điền; `dxos lint` cảnh báo trường hợp này.
- Đổi khóa này áp dụng ngay cho cả hồ sơ đang mở.

```yaml
process: {family: approval, handler: ACCOUNTANT, editable_in: [returned]}
```

**`escalate`**

- Mỗi mức khai `after` (thời gian sau hạn) và `to` (một vai hoặc danh sách vai, mỗi vai phải đọc được hồ sơ).
- Muốn nhắc lại thì thêm `repeat: {every: 12h, times: 3}`; bỏ `repeat` thì mỗi mức gửi một lần.
- Ví dụ: `escalate: [{after: 24h, to: MANAGER}, {after: 72h, to: [DIRECTOR], repeat: {every: 12h, times: 3}}]`.
- Leo thang ghi dòng lịch sử `escalated`, gửi thông báo qua webhook của mô hình và đưa hồ sơ vào Hộp việc của vai nhận đến khi hồ sơ có hạn mới hoặc được quyết định; không đổi trạng thái, người giữ hồ sơ hay quyền của ai.
- Dịch vụ tắt rồi chạy lại: chỉ gửi thông báo mới nhất đã đến hạn.
- Hồ sơ vào hạn mới thì tính lại từ đầu.

### Tự khai báo hoặc mở rộng quy trình

**Trạng thái**

- `states` là bản đồ từ tên trạng thái sang `{label, terminal}`.
- `initial` là trạng thái hồ sơ mới vào; mặc định là trạng thái khai báo đầu tiên.

**Hành động**

`actions` là bản đồ từ tên hành động sang `{label, from, to, by, role, needs_note, require, when, check, by_field, approvals}`:

| Khóa | Làm gì |
|---|---|
| `label` | Nhãn nút; để trống thì giao diện hiện mã hành động |
| `from`, `to` | Trạng thái đi và đến; `from` là một trạng thái hoặc một danh sách |
| `by` | `handler` (mặc định) hoặc `owner` |
| `role` | Giới hạn hành động của người xử lý cho một vai riêng thay vì cả `handler`; vai này không cần có trong `handler`. Hành động không khai `role` và không có `approvals`, kể cả hành động của họ mẫu như từ chối và trả lại, mọi vai trong `handler` đều làm được (có `by_field` thì chỉ người ghi trong trường làm được) |
| `needs_note` | `true` bắt buộc có lý do |
| `require` | Danh sách trường phải có giá trị trước khi hành động được thực hiện; web làm mờ nút và nêu trường còn thiếu |
| `when` | Điều kiện trên các trường của hồ sơ (mục dưới) |
| `check` | Cho một dịch vụ riêng quyết định hành động (mục dưới) |
| `by_field` | Tên một trường `user` của hồ sơ; chỉ người ghi trong trường thực hiện hành động (mục dưới) |
| `approvals` | Từ hai bên cùng đồng ý trước khi hồ sơ chuyển: vai hoặc `field:tên_trường` (mục dưới) |

**Mở rộng họ mẫu**

- Khi có `family`, mục khai báo ghi đè từng khóa của mẫu quy trình.
- Viết `null` để bỏ một trạng thái hoặc hành động của mẫu.

**Tên dành riêng**

- `withdraw` và trạng thái `withdrawn`: khai `withdraw: {from: [...]}` thì nền tảng tự thêm trạng thái `withdrawn`, và hành động này luôn do người nộp thực hiện.
- Tên hành động `created`, `updated`, `deleted`, `assigned`, `file_added`, `file_removed`, `lines_changed`, `completion_skipped`, `auto_closed`, `overdue`, `due_soon`, `escalated`, `approval`, `check_denied`, `check_unavailable` và `check_skipped`, vì lịch sử hồ sơ dùng chúng cho các dòng do nền tảng ghi; tệp đã lưu từ trước có hành động tên `approval` vẫn chạy, tệp mới bị từ chối.

**Điều kiện hợp lệ của đồ thị trạng thái**

- Mỗi trạng thái không phải cuối có hành động đi ra, và ít nhất một hành động đi ra không có `when`, để hồ sơ luôn có lối đi.
- Mọi trạng thái tới được từ `initial`.
- Trạng thái cuối không có hành động đi ra.
- Có ít nhất một trạng thái cuối.

**`auto_close`**

- Là thời gian chờ người nộp trước khi hệ thống thay họ làm một hành động.
- Họ `work_item` nhận dạng ngắn `auto_close: 7d` (hành động `confirm`).
- Các trường hợp khác viết `auto_close: {after: 7d, action: <hành động của người nộp>}`.
- Hành động của `auto_close` không được đặt `needs_note: true`, vì hệ thống không viết ghi chú.
  Tệp vi phạm bị từ chối khi kiểm; phiên bản đã lưu vi phạm chạy với `auto_close` bị bỏ và có cảnh báo (xem [`OPERATIONS.md`](../04_operate/OPERATIONS.md#mô-hình-đã-lưu-không-còn-qua-bộ-kiểm)).

**Ví dụ**

```yaml
process:
  handler: [MANAGER, SELLER]
  states:
    todo: {label: Mới}
    review: {label: Đang xem}
    done: {label: Xong, terminal: true}
  actions:
    take: {from: todo, to: review, role: SELLER}
    finish: {from: review, to: done, role: MANAGER, require: [amount]}
    withdraw: {from: todo}
```

### Điều kiện `when`

- Một phép so sánh một trường với một giá trị, viết thành chuỗi `trường toán_tử giá trị`, ví dụ `when: "amount > 5000000"`.
- Hoặc nhiều phép nối bằng `and`, `or`, `not` và ngoặc: `when: "amount > 5000000 and (kind == book or kind == pen)"`.
- Toán tử: `==`, `!=`, `<`, `<=`, `>`, `>=`; bốn toán tử `<`, `<=`, `>`, `>=` chỉ dùng cho trường `number` và `date`.
- Trường là `number`, `date`, `choice`, `text` hoặc `boolean` của loại hồ sơ.
- Giá trị của `number` là số, của `date` là ngày `YYYY-MM-DD`, của `choice` là một trong `options`.
- Hành động chỉ thực hiện được khi điều kiện đúng với hồ sơ ở lúc thực hiện.
- Trường chưa có giá trị thì không đạt phép so sánh nào, nên `not` của phép đó là đúng.
- Thứ tự tính: `not` trước `and`, `and` trước `or`; ngoặc đổi thứ tự.
- Khi nối nhiều phép, giá trị có khoảng trắng, ngoặc hoặc là `and`, `or`, `not` đặt trong nháy, ví dụ `kind == "Phần mềm"`; phép đơn không cần nháy.
- Tối đa 8 phép so sánh và ngoặc lồng tối đa 3 cấp; cú pháp sai bị từ chối kèm dòng, cột và chỗ sai.
- `when` chỉ dùng cho hành động của người xử lý, nên không dùng được với `withdraw` và hành động của `auto_close`.
- `when: null` bỏ điều kiện của một hành động trong họ mẫu.
- Hành động không đạt điều kiện trả 409 `ERR_INVALID_STATE` với `data.reason` là `CONDITION_NOT_MET`.
- Hộp việc không liệt kê hồ sơ mà điều kiện chặn mọi hành động của người xem, trừ khi điều kiện đọc một trường mà vai của họ được khai ở `filled_by` hoặc hồ sơ đã leo thang tới vai của họ.

Hai hành động có `when` loại trừ nhau chia hồ sơ theo giá trị một trường; hành động không có `when` luôn là lối thoát:

```yaml
states:
  lead_approved: {label: Chờ giám đốc}
actions:
  lead_approve: {from: submitted, to: approved, role: LEAD, when: "amount <= 5000000"}
  lead_forward: {from: submitted, to: lead_approved, role: LEAD, when: "amount > 5000000"}
  lead_reject: {from: submitted, to: rejected, role: LEAD, needs_note: true}
  approve: {from: lead_approved, to: approved, role: DIRECTOR}
```

### Kiểm bằng dịch vụ ngoài `check`

- `check: <tên đích>` cho một dịch vụ riêng quyết định hành động trước khi hồ sơ chuyển trạng thái.
- Tên đích khai trong `deploy/webhooks/targets.yml` như đích của `webhook`; tên chưa có trong tệp thì mô hình bị từ chối.
- Dịch vụ được hỏi sau khi mọi quy tắc của quy trình đã đạt và trước khi trạng thái đổi.
- Bị từ chối: 403 `ERR_ACTION_NOT_ALLOWED` với `data.reason` là `CHECK_DENIED` và `data.code` là mã dịch vụ trả về.
- Dịch vụ không trả lời hoặc trả lời sai: `on_error` của đích quyết định; cách khai và giao thức ở [`INTEGRATIONS.md`](../03_integrate/INTEGRATIONS.md#kiểm-tra-trước-khi-chuyển-trạng-thái).
- Hành động tự đóng của `auto_close` không hỏi dịch vụ.

### Người xử lý theo trường: `by_field`

- Chỉ dùng cho hành động của người xử lý, và vẫn cần vai của hành động; trường chỉ chọn người trong số người giữ vai.
- Người ghi trong trường thực hiện được; người khác cùng vai bị từ chối `403` (`NOT_DESIGNATED`); hồ sơ chỉ hiện ở Hộp việc của họ khi trạng thái đó còn hành động khác họ thực hiện được.
- Trường trống, hoặc người đó đã bị khóa hay không còn giữ vai, thì mọi người giữ vai thực hiện được, nên hồ sơ không kẹt; muốn bắt buộc có người thì đặt `required: true` cho trường.

### Nhiều bên đồng ý: `approvals`

```yaml
approve: {approvals: [ACCOUNTANT, "field:manager"]}
reject: {by_field: manager, needs_note: true}
```

- Mỗi mục là một vai hoặc `field:` kèm tên trường `user`; cần ít nhất hai mục khác nhau, và không đi cùng `by_field`.
- Mỗi bên đồng ý bằng chính hành động này; hồ sơ chuyển sang `to` khi đủ các bên, mỗi lượt đồng ý ghi một dòng lịch sử `approval`.
- Một người đồng ý một lần (`409`, `ALREADY_APPROVED`); người không thuộc bên nào còn chờ bị từ chối `403` (`NOT_A_PARTY`).
- Bên `field:` là người ghi trong trường; trường trống hoặc người đó không còn giữ vai thì người giữ vai của hành động thay được.
- Đổi người trong trường của một bên `field:` thì lượt đồng ý của bên đó bị xóa; bên mới đồng ý lại.
- Hồ sơ đổi (trường, tệp, dòng, hoặc con số `rollup`) thì lượt đồng ý của những người khác bị xóa và họ đồng ý lại; người đổi giữ lượt của chính mình.
  Lưu mà không đổi gì, và giao việc, không xóa lượt nào.
- Người hợp với nhiều bên thì đồng ý cho bên theo trường trước, để các bên còn lại vẫn có người khác đảm nhận.
- Hành động khác của cùng trạng thái, như từ chối, có hiệu lực ngay và xóa các lượt đã đồng ý; hồ sơ rời trạng thái thì các lượt cũng bị xóa.
- Trang hồ sơ có mục **Các bên cần đồng ý** (`GET .../{id}/approvals`), và nút của hành động chỉ hiện với người còn được chờ, trừ lúc chưa hỏi được Keycloak người ghi trong trường còn giữ vai hay không.
- Người đã đồng ý không có hồ sơ này trong Hộp việc vì hành động đó.
- Hạn xử lý và leo thang tính theo vai.

### Đổi quy trình khi đã có hồ sơ

- Quy trình khác mẫu gốc chạy trên BPMN riêng, sinh từ các trạng thái và hành động khai báo khi áp dụng mô hình.

| Thay đổi | Kết quả |
|---|---|
| Trạng thái, hành động (`from`, `to`, `by`, `when`), `deadline`, `calendar`, `allow_self_decision`, hành động hoàn tất | An toàn; hồ sơ đang mở giữ luật cũ |
| Bỏ trường, vai hay đơn vị mà luật cũ của hồ sơ đang mở còn dùng | Bị từ chối, kèm số hồ sơ |
| Nhãn, `role`, `by_field`, `approvals`, `require`, `needs_note`, `check`, `handler`, `editable_in`, `escalate`, `auto_close` | An toàn; áp dụng ngay cho cả hồ sơ đang mở |
| `booking`, hoặc bỏ cả quy trình của thực thể | Bị từ chối khi còn hồ sơ đang mở |
| Thêm `require` cho một hành động | An toàn, nhưng hồ sơ đang chờ ở trạng thái nguồn mà còn thiếu trường đó (trống hoặc chỉ có khoảng trắng cũng là thiếu) bị hành động từ chối cho đến khi bổ sung; kế hoạch nêu hành động, trường và số hồ sơ như vậy ở `impacts` |

**Hồ sơ đang mở chạy nốt theo luật cũ**

- Mỗi hồ sơ có trường `process_version`: phiên bản mô hình mà luật quy trình đổi lần cuối trước khi hồ sơ được nộp.
- Hồ sơ đang mở chạy nốt theo luật của phiên bản đó.
- Hồ sơ nộp sau khi đổi theo luật mới.
- Nhãn, vai, `require` và các mục áp dụng ngay lấy từ phiên bản mới nhất, nên mọi hồ sơ đều thấy.
- Trạng thái chỉ luật cũ có vẫn hiện đúng tên, và hồ sơ ở đó vẫn xử lý được.
- Metadata của thực thể (`GET /api/v1/meta/models/{model}/entities/{entity}`) trả `processVersion` cho hồ sơ mới, luật hiện tại ở `process`, và `processVersions` cho luật của các phiên bản cũ hơn còn hồ sơ tham chiếu.

### Hạn theo giá trị và theo giờ

`deadline` nhận thêm dạng theo một trường lựa chọn:

```yaml
process:
  family: work_item
  handler: TECH
  deadline: {by: priority, values: {high: 4h, low: 3d}, otherwise: 1d}
```

| Khóa | Nghĩa |
|---|---|
| `by` | Trường `choice` một giá trị của loại hồ sơ |
| `values` | Hạn cho từng lựa chọn của trường đó |
| `otherwise` | Bắt buộc; dùng khi trường trống hoặc giá trị không có trong `values` |

`due_at` nêu cho một trạng thái chờ xử lý trường `datetime` làm hạn, thay `deadline` ở trạng thái đó:

```yaml
process:
  family: reservation
  handler: MANAGER
  deadline: 1d
  due_at: {in_use: ends_at}
  booking: {resource: room, starts: starts_at, ends: ends_at}
```

- Trường `due_at` trống thì trạng thái đó đếm theo `deadline`; không khai `deadline` thì không có hạn.
- Giờ lấy từ trường giữ nguyên, lịch làm việc chỉ đếm cho khoảng thời gian.
- Sửa trường quyết định hạn khi hồ sơ đang chờ thì hạn tính lại, đếm từ lúc hồ sơ vào trạng thái.
- Bật lại mô hình đã ngừng dùng không dời hạn lấy từ trường.
- Còn hồ sơ mở chạy quy tắc cũ thì trường quyết định hạn của quy tắc đó chưa xóa hay đổi tên được.
- Quá hạn, sắp đến hạn và leo thang dùng hạn này; `escalate` chỉ cần một trong `deadline` hoặc `due_at`.

### Lịch làm việc

`calendars` ở đầu tệp khai các lịch làm việc; một quy trình có `deadline` chọn một lịch bằng `calendar: <tên>`.
Quy trình không khai `calendar` thì đếm hạn liên tục cả ngày lẫn đêm.

```yaml
calendars:
  office:
    days: [mon, tue, wed, thu, fri]
    hours: ['08:00-12:00', '13:30-17:30']
    holidays: [2026-12-25]
entities:
  leave_request:
    process: {family: approval, handler: MANAGER, deadline: 2d, calendar: office}
```

| Khóa | Nghĩa |
|---|---|
| `days` | Các ngày làm trong tuần (`mon` đến `sun`); bắt buộc có ít nhất một ngày |
| `hours` | Danh sách khoảng giờ `HH:MM-HH:MM` theo thứ tự thời gian, không chạm hay chồng nhau; `24:00` chỉ dùng làm giờ kết thúc; bỏ `hours` thì cả ngày là giờ làm |
| `holidays` | Danh sách ngày nghỉ (`2026-12-25`), tối đa 1000 ngày |

**Cách tính hạn**

- Giờ tính theo múi giờ `Asia/Ho_Chi_Minh`.
- `deadline` tính bằng `m` hoặc `h` chỉ đếm qua giờ làm.
- `deadline` tính bằng `d` là chừng đó ngày làm, rơi đúng giờ trong ngày của lúc bắt đầu.
- Hồ sơ bắt đầu chờ ngoài giờ làm thì tính từ lần mở cửa kế tiếp: chiều thứ Sáu 16:00 với hạn `1d` kết thúc 16:00 thứ Hai.
- Hạn của hồ sơ (`handle_by`) tính lúc hồ sơ vào trạng thái chờ xử lý, và chỉ tính lại khi trường quyết định hạn đổi, nên đổi lịch không dời hạn của hồ sơ đã có.
- `due_soon` và `escalate` vẫn tính theo giờ thường từ hạn đó, nên một thông báo có thể rơi vào ngày nghỉ.

**Đổi lịch**

- Đổi lịch của quy trình, hoặc đổi giờ, ngày làm, ngày nghỉ của một lịch, là thay đổi `SAFE` (`CHANGE_CALENDAR`) và áp dụng được khi còn hồ sơ mở, như đổi `deadline`: hồ sơ mở giữ lịch của luật cũ.
- Một lịch không quy trình nào dùng vẫn được lưu.
- `extends` ghép `calendars` theo tên lịch.

### Đặt chỗ

`family: reservation` (mở rộng được như trên) kèm `booking: {resource, starts, ends, capacity}`.

- Lượt đặt làm số lượt chạy cùng lúc vượt sức chứa thì bị từ chối.
- Lượt ở trạng thái cuối (hoàn tất, từ chối, vắng mặt, đã rút) không giữ chỗ nữa.
- Hành động đưa lượt tới trạng thái `no_show` chỉ làm được từ giờ bắt đầu của lượt.
  Trước giờ đó nút không hiện, API trả `409` với `data.reason` là `NOT_STARTED`, và lượt vẫn giữ chỗ.
  Người chỉ làm được hành động này chỉ thấy lượt ở Hộp việc từ giờ bắt đầu, trừ khi lượt đã leo thang tới vai của họ.

Ứng dụng có chế độ xem lịch:

- Mỗi ô ghi tên đối tượng của `resource`, tên lượt đặt và trạng thái.
  Tên lấy từ trường `text` có tên `name`, `title` hoặc `code`, không có thì lấy trường `text` đầu tiên; đối tượng không có trường `text` nào, hoặc người xem không có quyền đọc nó, thì ghi `#` kèm số hồ sơ.
- Lịch mở ra chỉ có lượt còn giữ chỗ; bấm nhãn trạng thái phía trên lịch để hiện hoặc ẩn từng trạng thái.
  Trạng thái là cuối ở luật mới nhưng còn mở ở luật cũ thì lịch chỉ hiện lượt còn giữ chỗ; tắt rồi bật lại nhãn để thấy cả lượt đã đóng.
- Lượt người khác vừa đặt tự hiện trên lịch đang mở.
- Kéo một lượt để đổi giờ; lượt mà người xem không được sửa (đã đóng, ngoài `editable_in`, hoặc của người khác khi vai chỉ ghi được hồ sơ của mình) thì không kéo được.
- Ô chọn đối tượng xem lịch của riêng một phòng hay thiết bị; kéo chọn giờ lúc đó thì phiếu mới điền sẵn đối tượng.
- Người xem chỉ thấy lượt mà vai của mình đọc được: vai `own` chỉ thấy lượt của mình, muốn thấy phòng nào đã có người thì cấp thêm một vai `read` trên loại hồ sơ đặt chỗ.
- Lịch tải các lượt trong khoảng đang xem theo từng trang 200 lượt, tối đa 5000 lượt.
- Khoảng nhiều hơn: lịch báo số lượt đang hiện trên tổng số và dặn chuyển sang khoảng ngắn hơn.

Ví dụ ở [`room_booking.yaml`](../../backend/dx-engine/src/main/resources/templates/room_booking.yaml).

### Hành động hoàn tất

`after` gán danh sách thao tác cho một trạng thái cuối, ví dụ `after: {approved: [{do: add_to_group, user: created_by, group_from: nhom}]}`.

- Thao tác chạy sau khi giao dịch xong và được thử lại nếu lỗi.
- Thao tác có sẵn: `add_to_group` và `remove_from_group`.
- Nhóm Keycloak phải có sẵn; thiếu thì thông điệp xem được ở trang Hàng đợi sự kiện.
- Trường người dùng hoặc nhóm để trống: thao tác bị bỏ qua và hồ sơ có thêm dòng lịch sử `completion_skipped` kèm lý do.

Ví dụ ở [`itaccess.yaml`](../../backend/dx-engine/src/main/resources/templates/itaccess.yaml).

## Tài liệu in

Khóa `documents` của một loại hồ sơ khai báo các mẫu in; mỗi mẫu biến một hồ sơ thành một tệp PDF.

```yaml
documents:
  confirmation:
    label: Giấy xác nhận
    file: giay-xac-nhan-{{id}}
    when: approved
    title: GIẤY XÁC NHẬN
    body:
      - heading: Thông tin chung
      - text: "Xác nhận {{full_name}} đã nộp hồ sơ số {{id}}."
      - fields: [full_name, created_at]
      - signatures: [Người nộp, Cán bộ phụ trách]
```

**Khóa của một mẫu**

| Khóa | Nghĩa |
|---|---|
| tên mẫu | `[a-z][a-z0-9_]*` |
| `label` | Tên mẫu ở màn hình hồ sơ; không có chỗ trống |
| `file` | Tên tệp tải về không kèm `.pdf`; chữ có dấu thành chữ không dấu, ký tự ngoài chữ, số, `.`, `-`, `_` thành `_` |
| `when` | Một trạng thái hoặc danh sách trạng thái mà hồ sơ phải ở trong đó mới in được; bỏ đi thì in ở mọi trạng thái; loại hồ sơ không có quy trình thì không dùng `when` |
| `title` | In ở giữa đầu trang đầu |
| `body` | Danh sách các khối, mỗi khối có đúng một khóa (bảng dưới) |

**Khối của `body`**

| Khối | In gì |
|---|---|
| `heading` | Dòng tiêu đề đậm |
| `text` | Văn bản; mỗi dòng xuống dòng là một dòng của trang, dòng trống là một khoảng cách |
| `fields` | Bảng nhãn và giá trị cho từng trường được kể tên; giá trị rỗng in `—` |
| `lines` | Bảng các dòng của hồ sơ: `{entity: <hồ sơ con>, fields: [...], total: [...]}`, từ một đến tám cột |
| `signatures` | Từ một đến bốn tiêu đề ký, đặt cạnh nhau trên một khoảng trống để ký |

**Chỗ trống `{{tên}}`**

- Dùng được trong `file`, `title`, `heading`, `text` và `signatures`, và được thay bằng giá trị của hồ sơ.
- Trường `number` viết `{{tên|words}}` thì đọc thành chữ tiếng Việt, chữ đầu viết hoa; đơn vị do mẫu tự viết, như `Bằng chữ: {{total|words}} đồng.`
- Tên là một trường của loại hồ sơ, hoặc một cột mọi hồ sơ có: `id`, `created_by`, `created_at`, `updated_at`; với loại hồ sơ có quy trình thêm `status` và `decided_at`.
- `{{created_by}}` in tên người tạo hồ sơ; tài khoản không còn thì in mã tài khoản.
- Mẫu không có điều kiện hay biểu thức, và chỉ đọc hồ sơ đang in cùng các dòng của nó.

**Khối `lines`**

- `entity` là hồ sơ con không có quy trình, có `owner_via` trỏ về loại đang in.
- Dòng in theo thứ tự ghi; người in phải đọc được hồ sơ con.
- `total` kể các cột `number` đứng sau cột đầu; dòng `Cộng` cuối bảng cộng các dòng đã in.
- Các cột rộng bằng nhau, cột có từ dài như số tiền được nới ra.
- Các từ dài không vừa trang thì chỉ cột chứa chúng bị thu lại và ngắt từ.
- Bảng in tối đa 2000 dòng; nhiều hơn thì các dòng sau không in và không có dòng `Cộng`.

```yaml
- lines: {entity: request_line, fields: [item, quantity, price], total: [price]}
```

**Cách in giá trị**

- Số: dấu chấm phân nhóm, dấu phẩy thập phân, giữ đủ phần thập phân, như `2.100.000,5`; tên tệp tải về giữ số như đã lưu.
- Ngày: `dd/MM/yyyy`.
- Thời điểm: `dd/MM/yyyy HH:mm` theo múi giờ của máy chủ.
- `boolean`: `Có` hoặc `Không`.
- Trạng thái: bằng nhãn của nó; đơn vị: bằng nhãn đơn vị.
- Trường nhiều lựa chọn: cách nhau bằng dấu phẩy.
- Trường tham chiếu: tên bản ghi như màn hình hiện; trường người dùng: họ tên.
  Bản ghi người in không đọc được thì in id.
- Nhãn của cột `id`, `status`, `created_by`, `created_at`, `updated_at` và `decided_at` trong bảng là `Mã`, `Trạng thái`, `Người tạo`, `Ngày tạo`, `Cập nhật lần cuối` và `Ngày quyết định`.

**Giới hạn**

- Mỗi loại hồ sơ tối đa 10 mẫu; mỗi mẫu tối đa 60 khối; mỗi văn bản tối đa 2000 ký tự; mỗi tài liệu tối đa 50 trang.
- `plan` và `apply` từ chối mẫu có chỗ trống không phải trường, trạng thái không có trong quy trình, khối lạ hay quá giới hạn, kèm dòng và cột.
- Một mẫu đổi là thay đổi mức `SAFE` (`CHANGE_DOCUMENTS`).

**API**

- `GET /api/v1/data/{model}/{entity}/{id}/documents` liệt kê các mẫu của hồ sơ, tên tệp và việc hồ sơ in được ở trạng thái hiện tại hay không.
- `GET /api/v1/data/{model}/{entity}/{id}/documents/{tên}` trả tệp PDF dạng đính kèm.
- Cả hai chỉ cho người đọc được hồ sơ, như màn hình hồ sơ.
- Mẫu ngoài trạng thái cho phép trả 409 với lý do `DOCUMENT_NOT_AVAILABLE`.
- Mỗi lần in được ghi vào `audit_log` (`DOCUMENT_PRINTED`).

## Tệp đính kèm

Trường `type: file`.

- `required: true` buộc gửi tệp cùng lúc tạo hồ sơ ([mục dưới](#ghi-hồ-sơ-cùng-dòng-và-tệp)), và không gỡ được tệp cuối cùng của trường.
- `required_when` đòi tệp theo điều kiện ([Bắt buộc có điều kiện](#bắt-buộc-có-điều-kiện)).
- `require` của hành động nêu được trường tệp: phải đã đính tệp mới thực hiện được.
- `dxos import` và cầu nối MQTT không gửi tệp, nên không tạo được hồ sơ đang bị đòi tệp, dù bởi `required` hay `required_when`.
- Tải lên bằng `POST /api/v1/data/{model}/{entity}/{id}/files`, quyền theo quyền của bản ghi.
- Loại tệp nhận được đặt bằng `engine.files.allowed-extensions`; tệp luôn tải về dạng đính kèm.
- Tệp RAR luôn bị từ chối, kể cả khi đổi đuôi hay khi danh sách loại tệp để trống, vì ClamAV của dự án không mở được RAR.
- Mỗi hồ sơ giữ tối đa 20 tệp, đặt bằng `engine.files.max-per-record`.

## Ghi hồ sơ cùng dòng và tệp

**Dòng** của một hồ sơ là các hồ sơ con không có quy trình, có `owner_via` trỏ về nó.
Form tạo và sửa trên web có bảng nhập dòng, trang hồ sơ liệt kê dòng.
Loại dòng không có mục riêng trên menu; người không đọc được loại cha thì vẫn thấy mục đó.

API tạo và sửa nhận dòng ở `_lines`:

```json
{
  "title": "Mua văn phòng phẩm",
  "_lines": {
    "request_line": {
      "create": [{"item": "Bút", "quantity": 10}],
      "update": [{"id": 7, "quantity": 2}],
      "delete": [8]
    }
  }
}
```

- Tất cả ghi trong một giao dịch: một dòng sai thì không ghi gì, lỗi nêu vị trí như `_lines.request_line.create.1.item`.
- Tổng `rollup` của hồ sơ cha được cộng một lần sau dòng cuối.
- `required_when` và `valid_when` đọc tổng, kể cả qua `formula`, được xét trên tổng đó, và lỗi nêu tên trường của hồ sơ cha.
- Biểu mẫu tạo và sửa hiện tổng tạm theo các dòng đang nhập; tổng cộng từ trường `copy` chỉ cập nhật sau khi lưu.
- Quy trình bắt đầu sau khi đã ghi đủ dòng và tệp.
- Mỗi dòng theo quyền, ràng buộc và luật khóa của loại hồ sơ con.
- `update` và `delete` chỉ dùng khi sửa; dòng không nêu thì giữ nguyên.
- Một cấp dòng, tối đa 200 dòng một lần gửi.

**Phiên bản của hồ sơ khi dòng đổi**

- Mỗi lần lưu làm dòng đổi tăng `version` của hồ sơ cha một lần: thêm, sửa, xóa, chuyển dòng, đính hay gỡ tệp của dòng, kể cả khi làm từ trang riêng của dòng.
- Người duyệt hoặc biểu mẫu sửa đã mở hồ sơ từ trước lúc đó nhận `409` và phải xem lại hồ sơ.
- Dòng nhiều tầng tăng `version` của mọi hồ sơ phía trên, tới hồ sơ có quy trình gần nhất.
- Hồ sơ con có quy trình riêng chỉ tăng `version` của hồ sơ cha khi làm đổi một con số `rollup` của nó.
- Hồ sơ tạo kèm dòng bắt đầu ở `version` 0.
- Hồ sơ đã đóng giữ nguyên `version` khi nhận thêm dòng (`after_close: add`).

**Lịch sử và xuất tệp**

- Mỗi lần lưu làm dòng đổi ghi một mục `lines_changed` vào lịch sử của hồ sơ cha: dòng thêm, đổi (giá trị cũ và mới) và xóa, kể cả khi sửa từ trang riêng của dòng.
- Người không đọc được loại dòng thì mục đó không kèm nội dung.
- Tạo hồ sơ không ghi thêm mục cho các dòng đi cùng.
- **Xuất CSV** của danh sách hồ sơ cha cho chọn kèm một loại dòng: mỗi dòng con một hàng, các cột của hồ sơ lặp lại.

**Gửi kèm tệp** bằng `multipart/form-data` vào cùng địa chỉ:

- `record` là chuỗi JSON như trên.
- Tệp của hồ sơ đặt tên phần là tên trường; tệp của dòng mới là `<hồ sơ con>.<vị trí trong create>.<trường>`.
- Mỗi tệp tối đa 10 MB, cả yêu cầu tối đa 50 MB.

## Webhook

`webhook: <tên đích>` ở đầu tệp chọn nơi nhận lịch sử hồ sơ của mô hình.

- Địa chỉ và bí mật của đích nằm trong `deploy/webhooks/targets.yml`, ngoài git; mẫu ở `deploy/webhooks/targets.example.yml`.
- Mô hình không khai báo thì dùng `DXOS_WEBHOOK_URL`.
- Tên đích chưa có trong tệp thì mô hình không áp dụng được.
- Mỗi đích có `format: json` (mặc định) hoặc `format: chat`.
- Tin của dòng `escalated` có thêm `level` (mức, từ 1) và `round` (lần nhắc, từ 0); tin chat nêu vai nhận.

## Đổi mô hình khi đã có dữ liệu

| Việc | Cách làm |
|---|---|
| Đổi tên trường mà giữ dữ liệu | Khai `renamed_from` với tên cũ |
| Thêm trường bắt buộc vào bảng đã có dòng | Đặt `default` để điền giá trị; trường nhiều lựa chọn nhận một danh sách; khi mọi hồ sơ đã đóng thì không cần `default`, và trường ở các hồ sơ đó để trống |
| Thêm hoặc siết một luật, bỏ một lựa chọn | Sửa các hồ sơ chưa đóng cho hợp luật rồi áp dụng; hồ sơ đã đóng giữ nguyên ([Ràng buộc giá trị](#ràng-buộc-giá-trị)) |
| Đổi kiểu của một trường đang có (kể cả từ một sang nhiều lựa chọn hay nhiều hồ sơ) | Bị từ chối; thêm một trường mới thay vì đổi kiểu |
| Thêm khóa không trùng ghép nhiều trường | Kế hoạch ở mức `MIGRATION`; bị từ chối khi đã có dòng trùng, kèm số dòng |
| Đổi tên một trường có `min`, `max` hay `pattern` | Giữ nguyên dữ liệu và đổi tên cả các ràng buộc của nó |

Kế hoạch còn nêu hành động, vai, màn hình và mẫu in mà thay đổi kéo tới, để đọc trước khi áp dụng ([Đổi mô hình bằng dòng lệnh](../04_operate/OPERATIONS.md#đổi-mô-hình-bằng-dòng-lệnh)).

Xem trước, áp dụng, quay về và các lệnh liên quan ở [`OPERATIONS.md`](../04_operate/OPERATIONS.md#cài-đặt-và-lệnh-dxos) và [`API.md`](../03_integrate/API.md).

## Ngừng dùng và gỡ mô hình

Hai bước, đều do quản trị viên làm ở tab Mô hình của Console, qua API hoặc bằng `dxos`.

| Việc | Kết quả |
|---|---|
| Ngừng dùng (`retire`) | Vẫn đọc được; ghi và phiên bản mới bị từ chối `409` (`MODEL_RETIRED`); tác vụ nền bỏ qua mô hình; hồ sơ không nằm trong việc đang chờ ở Hộp việc; Console mở tệp ở chế độ chỉ đọc |
| Mở lại (`reopen`) | Ghi được trở lại; thời gian ngừng không tính vào hạn xử lý, leo thang và `auto_close` của hồ sơ đang xử lý; hồ sơ được dời hạn tăng `version`, nên biểu mẫu mở từ trước nhận `409`; hồ sơ đã quá hạn trước khi ngừng vẫn có thể nhận thông báo quá hạn khi hạn mới qua |
| Gỡ hẳn (`remove`) | Xóa dữ liệu, quy trình, tệp đính kèm, client, vai, ứng dụng ngoài và bản nháp đang mở |

Gỡ hẳn:

- Làm được từ mô hình đang chạy hoặc đã ngừng dùng; phải gõ đúng tên mô hình.
- Trên Console, nút Gỡ hẳn chỉ có ở thẻ của mô hình đã ngừng dùng.
- Mô hình đang chạy còn hồ sơ đang xử lý thì bị từ chối; kết quả đếm theo từng loại hồ sơ.
- Mô hình đã ngừng dùng gỡ được cả khi còn hồ sơ đang xử lý; hộp thoại báo số hồ sơ sẽ mất theo.
- Giữ lịch sử thay đổi của hồ sơ, nhật ký audit và các phiên bản đã lưu.
- Bước lỗi làm lần gỡ dừng, rồi `resume` để hoàn tất; không `abandon` được.
- Áp dụng lại tệp cùng tên thì phiên bản, mã hồ sơ và id đếm tiếp.
- Thông điệp `MODEL_REMOVED` đi tới đích webhook mặc định.

> [!WARNING]
> Gỡ hẳn không hoàn tác được; xuất dữ liệu cần giữ bằng `dxos archive` trước.

```bash
dxos model retire <mô hình>
dxos model reopen <mô hình>
dxos model remove <mô hình>
```

## Chạy thử và kịch bản kiểm

Chạy thử dựng một bản nháp thành bản tạm để gọi các thao tác của nó với một vai trước khi áp dụng.

| Việc | Kết quả |
|---|---|
| Chạy thử | Dựng bản tạm không có tài khoản, vai Keycloak hay webhook; tự xóa sau 30 phút không dùng, khi kết thúc hoặc khi backend khởi động lại |
| Thử như một vai | Chọn vai, tạo hồ sơ bằng biểu mẫu và bấm hành động; các bước gợi ý lấy từ kịch bản, chưa có thì từ quy trình; gọi bằng JSON ở mục nâng cao |
| Chạy kịch bản | Chạy các bước của kịch bản rồi xóa bản tạm; báo từng bước đạt, hoặc bước hỏng cùng kết quả mong đợi và thực tế |

- Một vai đóng như người giữ vai đó ở mọi đơn vị.
  Vai có hàng theo người tạo hoặc người nhận (`own`, `assigned`), hoặc vừa tạo vừa xử lý hồ sơ mà không được tự quyết định, có thêm người thứ hai `VAI#2`.
  Vai có hàng theo đơn vị (`unit`) có thêm một người mỗi đơn vị `VAI@ĐƠN_VỊ` khi mô hình có từ hai đơn vị.
  Mỗi người có định danh giả lập riêng trong bản tạm (không phải tài khoản đăng nhập), nên kiểm được người này không thấy hồ sơ của người kia và việc giao nhận giữa hai người.
- Chỉ quản trị viên chạy thử; tối đa ba bản tạm mở cùng lúc.
- Mở thêm khi đã đủ thì bản cũ nhất của cùng người đóng lại.
- Hồ sơ, lịch sử, hàng đợi sự kiện, webhook và audit thật không bị chạm tới; riêng hành động có `check` vẫn hỏi dịch vụ thật, với tên mô hình là tên của bản tạm.
- Trường tệp của hồ sơ và dòng tạo trong bản tạm được coi là đã có tệp.
- Lần gọi bị từ chối trong bản tạm trả mã như API thật: `400` khi dữ liệu sai, `403` khi không có quyền, `404` khi không thấy hồ sơ, `409` khi sai trạng thái hoặc `version` cũ, `503` khi dịch vụ của `check` không trả lời.
- Tạo được hồ sơ trong bản tạm thì trả `201`.
- Tên mô hình bắt đầu bằng `dxtrial_` bị từ chối.

### Kịch bản kiểm

Kịch bản là tệp [Arazzo](https://spec.openapis.org/arazzo/v1.0.1.html) 1.0 (Apache-2.0) tên `<mô hình>.arazzo.yaml`.
Lưu cùng bản nháp ở Console hoặc API, hoặc chạy từ tệp bằng `dxos model test`.
Kịch bản được giữ theo từng phiên bản của mô hình:

| Việc | Kịch bản |
|---|---|
| Áp dụng bản nháp | Đi vào phiên bản mới; xóa trống kịch bản trong bản nháp thì phiên bản mới không có |
| Áp dụng tệp bằng CLI hoặc API | Giữ của phiên bản đang chạy; `--scenario` thay bằng tệp khác |
| Chỉ đổi kịch bản | Ghi vào phiên bản đang chạy, không tăng phiên bản |
| Soạn bản nháp mới của mô hình đang chạy | Lấy sẵn của phiên bản đang chạy |
| Quay về phiên bản trước | Lấy lại kịch bản của phiên bản đó |
| Dùng một mẫu | Đi theo vào bản nháp |

Console có ba cách soạn, không cần viết Arazzo:

| Cách | Kết quả |
|---|---|
| **Tạo kịch bản từ quy trình** | Luồng đi đến cùng, các luồng qua mọi hành động còn lại (cả rút lại, nộp lại) và một vai bị từ chối, người thứ hai của vai tạo hồ sơ và cán bộ đơn vị khác bị từ chối khi hàng thuộc về người hoặc đơn vị; chỗ không tự điền được thì được nêu tên |
| Danh sách bước | Chọn vai, việc làm, kết quả mong đợi và trạng thái sau đó |
| **Lưu lần thử này thành kịch bản** | Các thao tác đã bấm khi chạy thử, gồm cả lần bị từ chối vì không có quyền, không thấy hồ sơ hoặc sai trạng thái |

Bản nháp có kịch bản thì Console chạy kịch bản trước khi áp dụng và dừng nếu hỏng (bỏ chọn được).
Các mẫu có quy trình kèm một kịch bản ở thư mục `scenarios` của thư viện mẫu.

```yaml
arazzo: 1.0.1
info: {title: Luồng yêu cầu, version: 1.0.0}
sourceDescriptions:
  - {name: api, url: ./openapi.json, type: openapi}
workflows:
  - workflowId: duoc-xu-ly
    steps:
      - stepId: nop
        operationId: createTicket
        x-dxos-role: REQUESTER
        requestBody: {payload: {title: Máy in kẹt giấy}}
        successCriteria:
          - condition: $statusCode == 201
        outputs: {id: $response.body#/data/id}
      - stepId: nhan
        operationId: actionTicketStart
        x-dxos-role: AGENT
        parameters:
          - {name: id, in: path, value: $steps.nop.outputs.id}
        successCriteria:
          - condition: $response.body#/data/status == 'in_progress'
```

| Dùng được | Ghi chú |
|---|---|
| `operationId` | Mã thao tác của API do mô hình sinh ra (xem `/api/v1/meta/models/{model}/openapi`) |
| `x-dxos-role` | Vai hoặc người (`REQUESTER`, `REQUESTER#2`, `OFFICER@SCIENCE`) đóng ở bước hoặc cả luồng; bắt buộc |
| `parameters` | `in: path` cho `id`, `in: query` cho bộ lọc của danh sách |
| `requestBody.payload` | JSON, giá trị có thể là biểu thức |
| `successCriteria` | `type: simple`: so sánh với `==`, `!=`, `<`, `<=`, `>`, `>=`, nối bằng `&&` và `\|\|`; bước không khai thì cần mã `2xx` |
| `outputs` | Giá trị lấy từ câu trả lời để các bước sau dùng |
| Biểu thức | `$inputs.<tên>`, `$steps.<bước>.outputs.<tên>`, `$statusCode`, `$response.body#/<con trỏ JSON>` |

> [!NOTE]
> Khai báo ngoài bảng (`operationPath`, `onSuccess`, `onFailure`, `workflowId` trong bước, `jsonpath`, `regex`, nguồn `asyncapi`) bị từ chối kèm dòng và cột, không bị bỏ qua.

> [!WARNING]
> Dịch vụ của `check` không trả lời thì bước chưa kết luận được gì, nên bước không đạt dù điều kiện rộng như `$statusCode != 200` vẫn đúng.
> Muốn kiểm chính trường hợp mất dịch vụ thì nêu rõ `$statusCode == 503`.

```bash
dxos model test <tệp mô hình> <tệp kịch bản>
dxos apply <tệp mô hình> --scenario <tệp kịch bản>
dxos model export <mô hình> --out <thư mục>
```

`dxos model export` ghi `<mô hình>.yaml` và `<mô hình>.arazzo.yaml` của phiên bản đang chạy.


## Cho Agent đọc hồ sơ

Khóa `ai.agents` cho Agent của mỗi người đọc hồ sơ của một loại; không khai thì Agent không thấy loại đó, trừ dòng con của một loại đã mở.

```yaml
entities:
  return_request:
    ai:
      agents: read
```

- Agent đọc đúng những hồ sơ mà người chủ của nó xem được, không hơn.
- Nội dung Agent đọc được gửi tới dịch vụ AI mà mỗi người dùng; DX-OS không kiểm soát được phần sau đó.
  Loại hồ sơ có trường nhạy cảm thì không khai khóa này.
- Dòng con (`owner_via`) theo hồ sơ cha ở mọi cấp; khai khóa này ở dòng con bị từ chối.
- Trường trỏ tới loại chưa mở chỉ cho Agent thấy mã số.
- Trường `rollup` và `copy` là trường của chính hồ sơ đang mở, nên Agent đọc được cả khi giá trị lấy từ loại chưa mở.
- `ai` cần ít nhất một trong hai khóa `agents` và `tasks`.
  Tắt khóa duy nhất thì bỏ cả `ai`; tệp dùng `extends` thì ghi `ai: null`.

**Cho Agent soạn sẵn**

Giá trị `prepare` gồm cả `read`, và cho Agent soạn sẵn việc để người chủ của nó bấm.

```yaml
entities:
  return_request:
    ai:
      agents: prepare
```

- Agent soạn sẵn được ba việc: một hồ sơ mới kèm dòng con, việc sửa các trường, và một bước của quy trình kèm ghi chú.
- Việc soạn sẵn chỉ vào hồ sơ khi chính người đó xem và bấm.
- Agent chỉ soạn sẵn được việc mà người đó tự làm được, theo đúng vai, đơn vị và quy tắc của mô hình.
- Mỗi việc kèm căn cứ, là các trường hoặc hồ sơ mà đề xuất dựa vào.

**Trong kế hoạch**

| Loại | Nghĩa | Mức |
|---|---|---|
| `OPEN_AGENTS` | Mở cho Agent, hoặc từ `read` lên `prepare` | `MIGRATION`; `SAFE` với loại hồ sơ mới thêm |
| `CLOSE_AGENTS` | Thôi mở, hoặc từ `prepare` về `read` | `SAFE` |

- Mỗi loại hồ sơ có một dòng, kể cả dòng con đổi theo hồ sơ cha.
- Mở thêm thì kế hoạch kèm câu hỏi nêu các loại hồ sơ và nơi nội dung sẽ tới, và nhắc loại nào được trỏ tới mà chưa mở.
  Mở `prepare` thì có thêm câu hỏi về việc Agent soạn sẵn.
- Mức `MIGRATION` cần `--accept MIGRATION` hoặc xác nhận ở khung Kế hoạch, vì có hiệu lực ngay khi áp dụng.

## Nhiệm vụ trợ lý nghiệp vụ

Mỗi loại hồ sơ khai báo từ một đến tám nhiệm vụ dưới `ai.tasks`; khóa là tên nhiệm vụ.

```yaml
ai:
  tasks:
    classify_kind:
      label: Gợi ý loại hồ sơ
      classifier: onestop
      input_fields: [reason]
      output_field: kind
```

| Khóa | Nghĩa |
|---|---|
| `classifier` | Bắt buộc; khớp `^[a-z][a-z0-9_]{0,39}$`; là tên tệp trọng số mà trợ lý đã nạp |
| `input_fields` | Bắt buộc; chỉ gồm các trường `text`, theo thứ tự dùng khi huấn luyện |
| `output_field` | Bắt buộc; một trường `choice` đơn trị có tập lựa chọn trùng với tập nhãn nghiệp vụ của bộ phân loại |
| `label` | Mặc định là tên nhiệm vụ |

- Trợ lý có sẵn `onestop`, `support` và `clinic`; nghiệp vụ khác làm theo [hướng dẫn thêm bộ phân loại](../../tools/classifier/README.md#thêm-bộ-phân-loại-cho-nghiệp-vụ-mới).
- Trường đầu ra của nhiệm vụ không được dùng để cấp nhóm thành viên.
- Khai báo nhiệm vụ không cấp thêm quyền; người xác nhận vẫn phải có quyền sửa hồ sơ.
- Thêm, sửa hoặc bỏ nhiệm vụ hiện trong kế hoạch với loại `CHANGE_AI_TASKS`.

**Rà loại hồ sơ ở Hộp việc**

- Khi trợ lý đã nạp trọng số cho nhiệm vụ, nút **Rà loại hồ sơ** rà tối đa 25 hồ sơ đủ điều kiện trên trang mỗi lượt, qua `POST /assistant-api/v1/me/reviews`.
- Hồ sơ có giá trị khác gợi ý được đánh dấu **Cần rà**, kèm giá trị đề xuất và cụm chữ căn cứ.
- Bấm dấu **Cần rà** mở khối trợ lý trên trang chi tiết và tạo đề xuất cho nhiệm vụ tương ứng để người dùng kiểm tra và xác nhận.
- Dịch vụ trợ lý chạy ở chế độ full, xem [`assistant/README.md`](../../assistant/README.md).
