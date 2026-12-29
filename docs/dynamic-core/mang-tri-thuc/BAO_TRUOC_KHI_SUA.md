# Báo trước khi sửa quy trình

Cách triển khai phần 1 của [mạng tri thức](../MANG_TRI_THUC.md).
Phần này nằm ở lõi, chỉ xét trong một tệp mô hình, và chỉ trả lời "sửa chỗ này của quy trình thì kéo theo chỗ nào".

## Ví dụ

Kế toán hạ mức hoàn tiền phải duyệt từ 5 triệu xuống 3 triệu.

| Trả lời | Ai, cái gì |
|---|---|
| Phải xem lại | Hành động duyệt của kế toán, vì rẽ nhánh theo cùng mức tiền với hành động duyệt của trưởng cửa hàng (câu A3) |
| Chỉ cần biết | Trưởng cửa hàng, vì phiếu mới từ 3 đến 5 triệu sẽ về tay họ |
| Dừng ở đây | Kho, vì chỉ dựa vào "phiếu đã duyệt", điều này không đổi |
| Chưa nhìn thấy | Ứng dụng bán hàng đang nhận tin từ quy trình này, vì chưa biết nó dùng trường nào |

## Lõi đang thiếu gì

- **Không có nguồn duy nhất cho "ai dựa vào cái gì":** có 24 kiểu chỗ nhắc tên một trường; phả hệ của lõi thấy 8, cảnh báo xóa trên web thấy 20 ([bảng cuối trang](#24-kiểu-chỗ-nhắc-tên-một-trường)).
- **Thêm khóa mới thì phải nhớ sửa từng danh sách**, nên các khóa thêm sau hay bị sót.
- **Thay đổi hợp lệ nhưng đổi nghĩa thì đi qua im lặng:** nhắc một tên không còn tồn tại thì tệp bị từ chối, còn đổi công thức thì kế hoạch không nêu chỗ nào đang đọc nó.

Có sẵn để dựa vào: web, `dxos`, GitOps và Agent đều sửa mô hình qua cùng một kế hoạch, và kế hoạch đã phân loại thay đổi thành 58 loại.

## Kiến trúc: một danh sách, một bảng luật, một chỗ trả lời

```text
Tệp mô hình ──► Danh sách đường nối ──┐
                                      ├──► Bảng luật lan ──► Phần "Ảnh hưởng" trong kế hoạch
Khác biệt giữa bản cũ và bản mới ─────┘                                │
                                                      web · dxos · GitOps · Agent
```

| Phần | Làm gì |
|---|---|
| Danh sách đường nối | Một hàm đọc tệp mô hình, trả về các dòng "A dựa vào B, vì khóa nào"; tính lại mỗi lần, không lưu nên không bao giờ cũ |
| Khác biệt giữa hai bản | Nêu đúng phần tử và thuộc tính đã đổi, ví dụ `when` của hành động `approve`; danh sách thay đổi của kế hoạch chưa đủ, vì đổi `when` chỉ ra `CHANGE_FLOW` mà không nêu hành động nào |
| Bài kiểm đủ | Mỗi khóa của định dạng mô hình phải được xếp là "có nhắc tên" hoặc "không nhắc tên"; khóa mới chưa xếp thì bản dựng hỏng |
| Bảng luật lan | Bảng bên dưới, viết thành dữ liệu; mỗi kết quả kèm lý do |
| Phần "Ảnh hưởng" | Gồm hai phần **biết chắc** và **chưa nhìn thấy**; thêm vào kết quả kế hoạch, chỉ để tham khảo, không chặn áp dụng; tính lỗi thì kế hoạch vẫn chạy |

## Bảng luật lan

| Đổi gì | Lan tới | Dừng ở |
|---|---|---|
| Nhãn, gợi ý, cách trình bày | Không lan | Ngay tại chỗ |
| Cách tính hay giá trị của một trường | Trường tính từ nó, điều kiện và hạn đọc nó, mẫu in có nó | Hành động hoặc mẫu in |
| Điều kiện `when` hoặc đường đi của một hành động | Vai làm hành động đó, chỉ với hồ sơ nộp sau khi đổi vì hồ sơ đang mở giữ luật cũ | Trạng thái đến |
| Vai, trường bắt buộc của một hành động | Vai bị đổi và hồ sơ đang mở, vì các mục này áp dụng ngay | Trạng thái đến |
| Xóa hoặc đổi tên | Mọi chỗ nhắc tên | Chỗ nhắc tên |

**Ba mức kết quả**

- **Phải sửa:** để nguyên là sai.
- **Phải xem lại:** vẫn chạy được nhưng nghĩa đã đổi.
- **Chỉ cần biết:** không phải làm gì.

Chỗ chưa có luật thì hiện "chưa xét", không được bỏ qua.

**Nhiều lớp:** mỗi điểm mang nhãn lớp của nó (mô hình, loại hồ sơ, trường, bước, vai); xem ở lớp lớn thì gom lại, ví dụ "đụng 2 vai, 1 mẫu in".

## Đã thử trên bản nháp

Mới thử trên mười mẫu có sẵn và một mô hình hoàn tiền tự viết, chưa phải bằng chứng cho mọi mô hình.

| Phép thử | Kết quả |
|---|---|
| Mười mẫu có sẵn | Nhiều nhất 30 đường nối một mẫu |
| Mô hình hoàn tiền | 45 điểm, 53 đường nối |
| 50 mô hình cỡ đó | 2.650 đường nối, dựng và duyệt trong khoảng 1 ms |
| Đổi cách tính số tiền của một dòng | 7 chỗ khi có luật dừng, 17 chỗ khi lan hết |

**Học từ:** [Pact](https://docs.pact.io/can_i_deploy) (bên dùng khai mình cần gì, hỏi trước khi phát hành), [dbt](https://docs.getdbt.com/docs/build/exposures) (bên trong tự sinh, bên ngoài khai thêm), [Backstage](https://backstage.io/docs/features/software-catalog/well-known-relations) (khai một chiều, đọc hai chiều), [hệ thống dựng phần mềm](https://www.microsoft.com/en-us/research/publication/build-systems-la-carte) (kết quả không đổi thì không lan tiếp).

## Ba việc

Làm theo thứ tự; mỗi việc gộp riêng được.

### Việc 1. Một danh sách đường nối cho mô hình

- **Vấn đề:** phả hệ của lõi chỉ thấy 8 trên 24 kiểu chỗ nhắc tên một trường, và khóa mới dễ bị quên.
- **Làm:**
  - Một hàm trong `dx-model` trả về mọi đường nối của một mô hình: tới trường, vai, trạng thái, loại hồ sơ và lịch.
  - Bài kiểm đủ, đối chiếu với lược đồ của tệp mô hình.
  - Phả hệ trường đọc từ hàm này.
- **Xong khi:** phả hệ thấy đủ 24 kiểu, và thêm một khóa chưa xếp loại thì bản dựng hỏng.
- **Đáng làm kể cả khi dừng ở đây**, vì vá được phần đang sót.

### Việc 2. Phần "Ảnh hưởng" trong kế hoạch

- **Vấn đề:** thay đổi hợp lệ nhưng đổi nghĩa đi qua mà không ai được báo.
- **Làm:**
  - So hai bản mô hình để biết hành động nào, thuộc tính nào đã đổi, vì `CHANGE_FLOW` gộp mọi thay đổi của đường đi vào một dòng.
  - Xếp 58 loại thay đổi của `ModelDiff` vào bảng luật lan; bốn loại `REPAIR_*` chỉ dựng lại phần hạ tầng bị thiếu nên không lan.
  - Kế hoạch trả thêm danh sách chỗ bị ảnh hưởng: mức, chỗ nào, vì đường nối nào.
  - Kèm phần "chưa nhìn thấy": ứng dụng ngoài và đích webhook của mô hình mà lõi đã biết tên, nhưng chưa biết họ dựa vào gì.
  - Đặt tên khác với `impacts` đang có trong kế hoạch; mục đó chỉ đếm hồ sơ sẽ bị một hành động từ chối.
  - `dxos plan` in phần này; Agent soạn mô hình nhận được vì lệnh kiểm mô hình trả nguyên kế hoạch.
- **Xong khi:** năm dòng của bảng luật đều có ca kiểm, loại thay đổi chưa có luật hiện "chưa xét", phần "chưa nhìn thấy" luôn có mặt, và kế hoạch cũ không đổi kết quả.

### Việc 3. Ảnh hưởng trên web

- **Vấn đề:** quản trị viên không đọc tệp; web xóa ngay một trường đang được loại hồ sơ khác chép mà không cảnh báo, đến khi lõi từ chối tệp.
- **Làm:**
  - Màn xem kế hoạch hiện ảnh hưởng, gom theo lớp, bấm vào mới xuống chi tiết.
  - Cảnh báo xóa dùng chung danh sách của lõi.
- **Xong khi:** xóa trường nằm trong bất kỳ kiểu nào của 24 kiểu đều có cảnh báo, và đã xem trên web thật bằng tài khoản quản trị.

**Chỗ trong mã**

| Phần | Nơi |
|---|---|
| Cấu trúc và lược đồ mô hình | `backend/dx-model`: `Model`, `ProcessFamily`, `model-v1.schema.json` |
| Phả hệ | `dx-engine`, gói `catalog`: `LineageService` |
| Kế hoạch và loại thay đổi | `dx-engine`, gói `apply`: `ApplyService.Plan`, `ModelDiff` |
| Web | `frontend/src/console`: `modelRefs.ts`, `FieldsEditor.tsx`, `PlanPanel.tsx`, `FieldLineagePanel.tsx` |
| Dòng lệnh và Agent | `deploy/lib/model.sh`, `authoring/src/tools/authoring.ts` |

## Còn phải bàn

Cột cuối là hướng đang nghiêng về, chưa phải quyết định.

| # | Câu hỏi | Nghiêng về |
|---|---|---|
| A1 | Ai duyệt bảng xếp 58 loại thay đổi vào luật lan? | Soạn bảng ở đầu việc 2, duyệt xong mới viết mã |
| A2 | Cảnh báo xóa trên web chạy ngay trong trình duyệt, trên tệp chưa lưu; dùng danh sách của lõi thì phải hỏi máy chủ | Hỏi lúc bấm xóa; máy chủ lỗi thì vẫn cho xóa, vì lõi còn chặn lúc áp dụng |
| A3 | Hai hành động rẽ nhánh theo cùng một trường, đổi ngưỡng một bên mà quên bên kia thì hở hoặc chồng nhau | Nêu các hành động khác cùng trạng thái và cùng đọc trường đó, mức "phải xem lại" |
| A4 | Có đếm số hồ sơ bị ảnh hưởng không? | Chỉ đếm hồ sơ đang mở, và chỉ với thay đổi áp dụng ngay |
| A5 | Thế nào là phần này đạt? | Người viết danh sách chỗ bị đụng trước khi xem kết quả máy; đạt khi không sót chỗ "phải sửa" và "phải xem lại" nào; bộ thử gồm bốn mô hình của đợt mô phỏng, bản đầu so với bản cuối, thêm vài lần đổi ngưỡng, công thức và vai |

## 24 kiểu chỗ nhắc tên một trường

"Có" là danh sách đó đang nhận ra.

| Nhóm | Khóa | Phả hệ của lõi | Cảnh báo xóa trên web |
|---|---|---|---|
| Trường | `required_when` | Có | Có |
| | `valid_when` | Có | Có |
| | `formula` | Có | Có |
| | `rollup` | Không | Không |
| | `copy`, trường tham chiếu | Không | Có |
| | `copy`, trường được chép | Không | Không |
| Loại hồ sơ | `owner_via` | Có | Có |
| | `unique` nhiều trường | Không | Có |
| Quy trình | `booking` | Không | Có |
| | `deadline.by` | Không | Không |
| | `due_at` | Không | Không |
| | `after` | Không | Có |
| Hành động | `require` | Có | Có |
| | `when` | Có | Có |
| | `by_field` | Có | Có |
| | `approvals` | Có | Có |
| Trợ lý | `ai.tasks` | Không | Có |
| Giao diện | `ui.list.columns` | Không | Có |
| | `ui.list.sort` | Không | Có |
| | `ui.form.groups` | Không | Có |
| | `ui.hints` | Không | Có |
| Mẫu in | `{{trường}}` trong chữ | Không | Có |
| | `fields` | Không | Có |
| | `lines` | Không | Có |

Danh sách đường nối còn phải gồm các chỗ nhắc tên:

- **Vai:** `access`, `handler`, `role`, `approvals`, `filled_by`, `escalate`.
- **Trạng thái:** `from`, `to`, `editable_in`, `due_at`, `after`, `when` của mẫu in.
- **Loại hồ sơ:** `to` của trường tham chiếu, `rollup`, `lines`.
- **Lịch:** `calendar`.
