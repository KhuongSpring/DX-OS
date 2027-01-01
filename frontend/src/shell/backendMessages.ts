// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { getLocale } from "./locale";

// The backend answers in English with a stable errorCode. What the user reads is decided here, so the
// text can follow the language of the interface. A message that no rule matches is shown as the backend sent it.
type Rule = [RegExp, string];

const escapeRegExp = (text: string) => text.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
// A message that never changes, and one with parts that are kept (written as regular expression groups).
const fixed = (english: string, vietnamese: string): Rule => [new RegExp(`^${escapeRegExp(english)}$`), vietnamese];
const pattern = (english: string, vietnamese: string): Rule => [new RegExp(`^${english}$`), vietnamese];

const NAME = "\\[a-z\\]\\[a-z0-9_\\]\\*";

// Most specific first: the general "... is required" comes last.
const VI: Rule[] = [
  fixed("task name must match [a-z][a-z0-9_]* and be at most 40 characters", "Tên nhiệm vụ phải khớp [a-z][a-z0-9_]* và dài tối đa 40 ký tự"),
  fixed("ai must be a mapping with tasks or agents", "ai phải là một mapping chứa tasks hoặc agents"),
  fixed("ai.agents is read or prepare", "ai.agents chỉ nhận giá trị read hoặc prepare"),
  pattern("ai.agents of (.+) follows the record it belongs to; declare it on (.+)", "ai.agents của $1 đi theo hồ sơ cha; hãy khai ở $2"),
  fixed("ai.tasks must contain between 1 and 8 tasks", "ai.tasks cần từ 1 đến 8 nhiệm vụ"),
  fixed("a task must be a mapping", "Mỗi nhiệm vụ phải là một mapping"),
  fixed("classifier is required", "Nhiệm vụ cần khai classifier"),
  fixed("classifier must be a name in a string", "Tên bộ phân loại phải là chuỗi"),
  fixed("classifier must match [a-z][a-z0-9_]* and be at most 40 characters", "Tên bộ phân loại phải khớp [a-z][a-z0-9_]* và dài tối đa 40 ký tự"),
  fixed("classifier input_fields must name text fields of this entity", "input_fields của bộ phân loại phải chỉ đến các trường text của loại hồ sơ này"),
  fixed("classifier output_field must name a single choice field", "output_field của bộ phân loại phải là trường choice đơn trị"),
  fixed("output_field must not supply a membership group", "Không được đề xuất trường dùng để cấp nhóm quyền"),
  fixed("a task needs a label up to 200 characters", "Nhiệm vụ cần nhãn tối đa 200 ký tự"),

  fixed("The model changed; read it again", "Mô hình đã thay đổi; hãy tải lại trước khi thực hiện"),
  pattern("must be a whole number at least (.+)", "Phải là số nguyên không nhỏ hơn $1"),
  pattern("The record does not meet the condition of this action: (.+)", "Hồ sơ chưa đạt điều kiện của hành động này: $1"),
  fixed("input_fields must contain between 1 and 12 names", "input_fields cần từ 1 đến 12 tên"),
  fixed("input_fields requires unique valid names", "input_fields cần các tên hợp lệ, không trùng nhau"),
  pattern("task (.+) is declared twice", "Nhiệm vụ $1 bị khai báo hai lần"),
  // A model file (the checker of the model format).
  fixed("The model file has problems", "Tệp mô hình có lỗi"),
  // Working calendars. Captured values must not cross the "; " separator between problems.
  fixed("calendars is a mapping of a calendar name to its days, hours and holidays", "calendars là một mapping từ tên lịch làm việc đến days, hours và holidays của lịch đó"),
  fixed("a calendar is a mapping with days, hours and holidays", "Mỗi lịch làm việc là một mapping gồm days, hours và holidays"),
  fixed("days is a list such as [mon, tue, wed, thu, fri]", "days là danh sách, ví dụ [mon, tue, wed, thu, fri]"),
  fixed("a day is one of mon, tue, wed, thu, fri, sat, sun", "Mỗi ngày phải là một trong mon, tue, wed, thu, fri, sat, sun"),
  pattern("day ((?:(?!; ).)+) is listed twice", "Ngày $1 được ghi hai lần"),
  fixed("hours is a list of spans such as ['08:00-12:00', '13:30-17:30']", "hours là danh sách các khung giờ, ví dụ ['08:00-12:00', '13:30-17:30']"),
  fixed("a span of hours is written 08:00-17:00", "Khung giờ được viết theo dạng 08:00-17:00"),
  fixed("an hour is 00 to 23 and a minute 00 to 59 (24:00 ends a day)", "Giờ nằm trong khoảng 00 đến 23, phút từ 00 đến 59 (24:00 là cuối ngày)"),
  fixed("a span of hours must end after it starts", "Giờ kết thúc của một khung giờ phải sau giờ bắt đầu"),
  fixed("the spans of hours must be in time order and not touch or overlap", "Các khung giờ phải theo thứ tự thời gian, không liền nhau hoặc chồng lấn"),
  fixed("holidays is a list of dates such as [2026-12-25]", "holidays là danh sách ngày nghỉ, ví dụ [2026-12-25]"),
  pattern("holidays has at most (\\d+) dates", "holidays có tối đa $1 ngày nghỉ"),
  pattern("holiday ((?:(?!; ).)+) is listed twice", "Ngày nghỉ $1 được ghi hai lần"),
  fixed("a holiday is a date written 2026-12-25", "Ngày nghỉ được viết theo dạng 2026-12-25"),
  fixed("calendar counts the deadline, so the process needs a deadline", "calendar dùng để tính thời hạn, nên quy trình cần khai deadline"),
  pattern("unknown calendar, declared in calendars: ((?:(?!; ).)*)", "Lịch làm việc không có, các lịch khai trong calendars: $1"),
  // Formulas.
  fixed("formula is empty", "formula không được để trống"),
  pattern("formula is longer than (\\d+) characters", "formula dài quá $1 ký tự"),
  pattern("formula nests parentheses more than (\\d+) deep", "formula lồng dấu ngoặc sâu quá $1 cấp"),
  fixed("formula ends where a value or field is expected", "formula kết thúc ở vị trí cần một giá trị hoặc trường"),
  pattern("formula: unexpected '([^']+)'", "formula: Gặp '$1' ở vị trí không hợp lệ"),
  pattern("formula: '(.)' is not allowed", "formula: Không được dùng '$1'"),
  pattern("formula: expected '([^']+)' at the end", "formula: Thiếu '$1' ở cuối"),
  pattern("formula: expected '([^']+)' before '([^']+)'", "formula: Cần có '$1' trước '$2'"),
  pattern("formula: '([^']+)' is not a number or date field of this entity", "formula: '$1' không phải trường kiểu number hoặc date của loại hồ sơ này"),
  fixed("formula: round needs a number", "formula: round cần một số"),
  fixed("formula: round(x, n) takes n from 0 to 9", "formula: round(x, n) nhận n từ 0 đến 9"),
  fixed("formula: a date field cannot be negated", "formula: Không thể đổi dấu của trường kiểu date"),
  fixed("formula: a date field only works in ends - starts, between two date fields", "formula: Trường kiểu date chỉ dùng trong phép trừ giữa hai trường kiểu date, dạng ends - starts"),
  fixed("formula gives a date; subtract two date fields to get a number of days", "formula cho kết quả kiểu date; hãy trừ hai trường kiểu date để tính số ngày"),
  fixed("formula cannot read its own field", "formula không được đọc chính trường của nó"),
  pattern("formula reads ((?:(?!; ).)+), a calculated field declared after it", "formula đọc $1, một trường tính toán được khai sau nó"),
  fixed("formula only applies to a number field", "formula chỉ dùng cho trường kiểu number"),
  fixed("a field has one of formula, rollup and copy", "Mỗi trường chỉ được khai một trong formula, rollup và copy"),
  // The ui block of an entity.
  fixed("ui is a mapping with icon, menu, list, form or hints", "ui là một mapping gồm icon, menu, list, form hoặc hints"),
  pattern("unknown icon (.+), use (.+)", "Biểu tượng $1 không có, được dùng: $2"),
  fixed("menu is a mapping with group and order", "menu là một mapping gồm group và order"),
  fixed("the menu group is text of 1 to 40 characters", "Nhóm menu là chữ dài từ 1 đến 40 ký tự"),
  fixed("the menu order is a whole number from 0 to 9999", "Thứ tự menu là số nguyên từ 0 đến 9999"),
  fixed("list is a mapping with columns and sort", "list là một mapping gồm columns và sort"),
  fixed("columns is a non-empty list of field names", "columns là một danh sách tên trường, không để trống"),
  pattern("column (.+) is not a field of this entity, use: (.+)", "Cột $1 không phải trường của loại hồ sơ này, được dùng: $2"),
  pattern("column (.+) is listed twice", "Cột $1 được ghi hai lần"),
  pattern("sort is a column name, with a leading minus for descending, use: (.+)", "sort là tên một cột, thêm dấu - ở đầu để sắp giảm dần, được dùng: $1"),
  fixed("form is a mapping with groups", "form là một mapping gồm groups"),
  fixed("groups is a non-empty list of groups with a label and fields", "groups là danh sách nhóm có label và fields, không để trống"),
  fixed("a group is a mapping with label and fields", "Mỗi nhóm là một mapping gồm label và fields"),
  fixed("a group has a label of 1 to 60 characters", "Nhóm cần nhãn dài từ 1 đến 60 ký tự"),
  fixed("a group has a non-empty list of field names", "Nhóm cần một danh sách tên trường, không để trống"),
  pattern("field (.+) is not a field of this entity", "$1 không phải trường của loại hồ sơ này"),
  pattern("field (.+) is a code the system assigns, so it has no input", "Trường $1 là mã do hệ thống cấp nên không có ô nhập"),
  pattern("field (.+) is in two groups", "Trường $1 nằm trong hai nhóm"),
  fixed("hints maps a field name to a line of help", "hints gán một dòng gợi ý cho tên một trường"),
  fixed("a hint is text of 1 to 200 characters", "Gợi ý là chữ dài từ 1 đến 200 ký tự"),
  // The print templates of an entity.
  fixed("documents is a mapping of document names to templates", "documents là một mapping từ tên mẫu tới nội dung mẫu"),
  pattern("an entity has at most (\\d+) documents", "Mỗi loại hồ sơ có tối đa $1 mẫu in"),
  fixed("document name must match [a-z][a-z0-9_]* and be at most 40 characters", "Tên mẫu in phải khớp [a-z][a-z0-9_]* và dài tối đa 40 ký tự"),
  pattern("document (.+) is declared twice", "Mẫu in $1 bị khai báo hai lần"),
  fixed("a document is a mapping with label, file, when, title and body", "Mỗi mẫu in là một mapping gồm label, file, when, title và body"),
  fixed("label holds no placeholders", "label không có chỗ trống {{tên}}"),
  fixed("file may hold letters, digits, dot, dash, underscore and placeholders only", "file chỉ gồm chữ, số, dấu chấm, gạch ngang, gạch dưới và chỗ trống"),
  pattern("file is at most (\\d+) characters", "file dài tối đa $1 ký tự"),
  fixed("when names states, and this entity has no process", "when chỉ trạng thái, mà loại hồ sơ này không có quy trình"),
  pattern("when names the state (.+) that the process does not have, use (.+)", "when chỉ trạng thái $1 mà quy trình không có, được dùng: $2"),
  pattern("document (.+) needs a body", "Mẫu in $1 cần body"),
  fixed("body is a list of blocks: heading, text, fields, lines or signatures", "body là danh sách khối: heading, text, fields, lines hoặc signatures"),
  pattern("body has at most (\\d+) blocks", "body có tối đa $1 khối"),
  fixed("a block is a mapping with one key: heading, text, fields, lines or signatures", "Mỗi khối là một mapping có đúng một khóa: heading, text, fields, lines hoặc signatures"),
  pattern("signatures is a list of 1 to (\\d+) captions", "signatures là danh sách từ 1 đến $1 tiêu đề ký"),
  pattern("unknown block (.+), use heading, text, fields, lines or signatures", "Khối $1 không có, được dùng: heading, text, fields, lines hoặc signatures"),
  fixed("lines is a mapping with entity and fields", "lines là một mapping gồm entity và fields"),
  pattern("lines is a mapping with entity and 1 to (\\d+) fields", "lines là một mapping gồm entity và từ 1 đến $1 fields"),
  pattern("lines names an entity without a process whose owner_via leads to (.+)", "lines phải chỉ một loại hồ sơ không có quy trình, có owner_via trỏ về $1"),
  pattern("lines names (.+), which is not a field of (.+)", "lines chỉ $1, mà đó không phải trường của $2"),
  fixed("total is a list of columns to add up", "total là danh sách các cột cần cộng"),
  pattern("total names (.+), which is not a number column after the first one", "total chỉ $1, mà đó không phải cột số đứng sau cột đầu"),
  pattern("placeholder \\{\\{(.+)\\}\\} writes a number as words, and this is not a number field", "Chỗ trống {{$1}} đọc số thành chữ, mà đây không phải trường số"),
  pattern("(.+) is a list of field names", "$1 là một danh sách tên trường"),
  pattern("(.+) names (.+), which is not a field of this entity", "$1 chỉ $2, mà đó không phải trường của loại hồ sơ này"),
  fixed("this is a text", "Đây phải là chữ"),
  pattern("a text is at most (\\d+) characters", "Văn bản dài tối đa $1 ký tự"),
  fixed("a text holds no control characters other than line breaks", "Văn bản không có ký tự điều khiển ngoài dấu xuống dòng"),
  pattern("placeholder \\{\\{(.+)\\}\\} is not a field of this entity or one of its columns", "Chỗ trống {{$1}} không phải trường hay cột của loại hồ sơ này"),
  fixed("a placeholder is written {{field_name}}", "Chỗ trống viết là {{tên_trường}}"),
  pattern("invalid YAML: (.*)", "YAML không hợp lệ: $1"),
  fixed("the file must be a mapping with format, name, roles and entities", "Tệp phải là một mapping gồm format, name, roles và entities"),
  fixed("entities must be a mapping with at least one entity", "entities phải là một mapping có ít nhất một loại hồ sơ"),
  fixed("units must be a list with at least one unit", "units phải là một danh sách có ít nhất một đơn vị"),
  fixed("a unit is a mapping with name and label", "Mỗi đơn vị là một mapping gồm name và label"),
  fixed("unit name must match [A-Z][A-Z0-9_]* and be at most 40 characters", "Tên đơn vị phải khớp [A-Z][A-Z0-9_]* và dài tối đa 40 ký tự"),
  pattern("unit (.+) is declared twice", "Đơn vị $1 bị khai báo hai lần"),
  pattern("owner_via of (.+) leads back to (.+)", "owner_via của $1 quay lại chính $2"),
  pattern("entity (.+) has more than one unit field", "Loại hồ sơ $1 có hơn một trường kiểu unit"),
  pattern("access unit of (.+) needs a unit field on (.+)", "Quyền unit của $1 cần một trường kiểu unit ở $2"),
  pattern("access assigned of (.+) needs a process on (.+)", "Quyền assigned của $1 cần có quy trình ở $2"),
  pattern("unsupported format, this version reads format (.+)", "Định dạng không được hỗ trợ, phiên bản này đọc định dạng $1"),
  pattern("unsupported format (\\d+), latest is (\\d+)", "format $1 không được hỗ trợ, format mới nhất là $2"),
  fixed("format must be a non-negative integer", "Tệp phải có format là một số nguyên không âm, ví dụ format: 1"),
  fixed("the file must be a mapping with a format", "Tệp phải là một mapping có format"),
  // A file that starts from a template (extends).
  fixed("extends must be resolved first: POST /api/v1/models/merge or dxos model merge", "Tệp có extends phải được ghép với mẫu trước: POST /api/v1/models/merge hoặc dxos model merge"),
  fixed("extends names a template: a text such as notes", "extends là tên một mẫu, ví dụ notes"),
  fixed("name is required in a file that extends a template", "Tệp có extends cần khai name"),
  pattern("unknown template (.+), available: (.+)", "Không có mẫu $1, các mẫu có sẵn: $2"),
  pattern("format (.+) differs from the template's (.+)", "format $1 khác format $2 của mẫu"),
  pattern("key (.+) is written twice", "Khóa $1 được ghi hai lần"),
  pattern(`(.+) must match ${NAME} and be at most 40 characters`, "$1 phải khớp [a-z][a-z0-9_]* và dài tối đa 40 ký tự"),
  fixed("roles must be a list with at least one role", "roles phải là một danh sách có ít nhất một vai"),
  fixed("a role is a mapping with name, description and staff", "Mỗi vai là một mapping gồm name, description và staff"),
  fixed("role name must match [A-Z][A-Z0-9_]* and be at most 40 characters", "Tên vai phải khớp [A-Z][A-Z0-9_]* và dài tối đa 40 ký tự"),
  pattern("role (.+) is declared twice", "Vai $1 bị khai báo hai lần"),
  pattern("role (.+) is reserved for the platform", "Vai $1 được nền tảng dành riêng, hãy đặt tên khác"),
  fixed("staff must be true or false", "staff phải là true hoặc false"),
  fixed("entity name must match [a-z][a-z0-9_]* and be at most 40 characters", "Tên loại hồ sơ phải khớp [a-z][a-z0-9_]* và dài tối đa 40 ký tự"),
  fixed("an entity is a mapping with fields and access", "Mỗi loại hồ sơ là một mapping gồm fields và access"),
  pattern("owner_via must name a reference field of (.+) with one record", "owner_via phải là một trường kiểu reference của $1 chọn một hồ sơ"),
  fixed("multiple only applies to a choice or reference field", "multiple chỉ dùng cho trường kiểu choice hoặc reference"),
  fixed("a field with several values cannot be unique", "Trường nhiều giá trị không thể unique"),
  fixed("a reference field has no default", "Trường reference không có default"),
  fixed("the default of a user field is me, the person who creates the record", "default của trường kiểu user là me, người tạo hồ sơ"),
  fixed("the default of a datetime field is now, the moment the record is created", "default của trường kiểu datetime là now, lúc tạo hồ sơ"),
  fixed("the default of a date field must be a date like 2026-01-31, or today for the day the record is created", "default của trường kiểu date phải là một ngày như 2026-01-31, hoặc today cho ngày tạo hồ sơ"),
  fixed("unique is a list of keys, each a list of two or more fields", "unique là danh sách các khóa, mỗi khóa là danh sách từ hai trường trở lên"),
  fixed("a key of several fields lists two or more fields", "Mỗi khóa ghép liệt kê từ hai trường trở lên"),
  pattern("a key has at most (\\d+) fields", "Một khóa có tối đa $1 trường"),
  pattern("an entity has at most (\\d+) keys of several fields", "Một loại hồ sơ có tối đa $1 khóa ghép nhiều trường"),
  pattern("unique names (.+), which is not a field of the entity", "unique chỉ $1, mà đó không phải trường của loại hồ sơ"),
  pattern("field (.+) is listed twice in a key", "Trường $1 xuất hiện hai lần trong một khóa"),
  fixed("this key is listed twice", "Khóa này được khai hai lần"),
  fixed("must be a list of record ids", "Phải là danh sách mã hồ sơ"),
  pattern("must list at most (\\d+) records", "Chỉ được nêu tối đa $1 hồ sơ"),
  pattern("already exists with the same (.+)", "Đã tồn tại hồ sơ có cùng $1"),
  pattern("owner_via must name a reference field of (.+)", "owner_via phải là một trường kiểu reference của $1"),
  fixed("after_close is add", "after_close chỉ nhận add"),
  fixed("after_close needs owner_via on an entity without a process", "after_close cần owner_via, ở loại hồ sơ không có quy trình"),
  pattern("field (.+) is renamed from (.+), which still exists", "Trường $1 được đổi tên từ $2, nhưng tên cũ vẫn còn"),
  fixed("fields must be a mapping with at least one field", "fields phải là một mapping có ít nhất một trường"),
  fixed("field name must match [a-z][a-z0-9_]* and be at most 40 characters", "Tên trường phải khớp [a-z][a-z0-9_]* và dài tối đa 40 ký tự"),
  pattern("field name (.+) is reserved", "Tên trường $1 được hệ thống dành riêng"),
  fixed("a field is a mapping with at least a type", "Mỗi trường là một mapping có ít nhất type"),
  pattern("field (.+) has no type", "Trường $1 chưa có type"),
  pattern("unknown type (.+), use (.+) or (.+)", "Kiểu $1 không có, hãy dùng $2 hoặc $3"),
  fixed("options only applies to a choice field", "options chỉ dùng cho trường kiểu choice"),
  fixed("a unit field needs units declared in the model", "Trường kiểu unit cần mô hình khai báo units"),
  fixed("a reference field needs `to` naming an entity of this model", "Trường kiểu reference cần `to` chỉ một loại hồ sơ của mô hình này"),
  fixed("to only applies to a reference field", "to chỉ dùng cho trường kiểu reference"),
  fixed("a file field is filled by uploading, so it cannot be required or unique", "Trường kiểu file được điền bằng cách tải tệp lên nên không thể required hay unique"),
  pattern("renamed_from must be the earlier name of field (.+)", "renamed_from phải là tên cũ của trường $1"),
  fixed("a unique field cannot have a default", "Trường unique không được có default"),
  fixed("the default of a number field must be a number", "default của trường kiểu number phải là một số"),
  fixed("the default must be one of the options", "default phải là một trong các options"),
  fixed("only text, number, choice and unit fields can have a default", "Chỉ trường kiểu text, number, choice và unit mới có default"),
  fixed("a choice field needs options, a non-empty list", "Trường kiểu choice cần options, một danh sách không rỗng"),
  fixed("an option is text of 1 to 60 characters", "Mỗi lựa chọn là văn bản dài từ 1 đến 60 ký tự"),
  pattern("option (.+) is listed twice", "Lựa chọn $1 bị liệt kê hai lần"),
  fixed("access maps at least one role to all, own, read, unit or assigned", "access phải gán ít nhất một vai với all, own, read, unit hoặc assigned"),
  pattern("role (.+) is not declared in roles", "Vai $1 chưa được khai báo trong roles"),
  pattern("access of (.+) must be all, own, read, unit or assigned", "Quyền của $1 phải là all, own, read, unit hoặc assigned"),
  fixed("process is a mapping with family and handler", "process là một mapping gồm family và handler"),
  pattern("unknown process family, available: (.+)", "Họ quy trình không có, hiện có: $1"),
  fixed("handler must be a role declared in roles", "handler phải là một vai đã khai báo trong roles"),
  pattern("the handler role (.+) must have access all, read, unit or assigned", "Vai xử lý $1 phải có quyền all, read, unit hoặc assigned"),
  pattern("the escalation role (.+) must have access all, read, unit or assigned", "Vai nhận báo leo thang $1 phải có quyền all, read, unit hoặc assigned"),
  pattern("the (.+) must have access all, read, unit or assigned", "$1 phải có quyền all, read, unit hoặc assigned"),
  fixed("process is a mapping with handler and a family or states and actions", "process là một mapping gồm handler, cùng với family hoặc với states và actions"),
  pattern("(.+) must be a role declared in roles", "$1 phải là một vai đã khai báo trong roles"),
  pattern("(.+) needs at least one role", "$1 cần ít nhất một vai"),
  pattern("(.+) is one role or a list like \\[MANAGER, SELLER\\], got '(.*)'", "$1 là một vai hoặc một danh sách như [MANAGER, SELLER], không phải '$2'"),
  pattern("(.+) is one role or a list of roles", "$1 là một vai hoặc một danh sách vai"),
  pattern("role (.+) in (.+) is not declared in roles, declared: (.+)", "Vai $1 trong $2 chưa khai báo ở roles, hiện có: $3"),
  pattern("role (.+) is listed twice", "Vai $1 bị liệt kê hai lần"),
  fixed("a process without a family needs states", "Quy trình không có family phải tự khai báo states"),
  fixed("a process without a family needs actions", "Quy trình không có family phải tự khai báo actions"),
  fixed("states is a mapping from a state name to its label and whether it is final", "states là một mapping từ tên trạng thái tới label và terminal"),
  fixed("actions is a mapping from an action name to what it does", "actions là một mapping từ tên hành động tới nội dung hành động"),
  pattern("state name must match " + NAME + " and be at most 40 characters", "Tên trạng thái phải khớp [a-z][a-z0-9_]* và dài tối đa 40 ký tự"),
  pattern("action name must match " + NAME + " and be at most 40 characters", "Tên hành động phải khớp [a-z][a-z0-9_]* và dài tối đa 40 ký tự"),
  pattern("state (.+) is added by the platform for the action withdraw", "Trạng thái $1 do nền tảng tự thêm cho hành động withdraw, không cần khai báo"),
  pattern("there is no state (.+) to remove", "Khung không có trạng thái $1 để bỏ"),
  pattern("there is no action (.+) to remove", "Khung không có hành động $1 để bỏ"),
  fixed("a state is a mapping with label and terminal, or null to remove it", "Trạng thái là một mapping gồm label và terminal, hoặc null để bỏ trạng thái của khung"),
  fixed("an action is a mapping with from and to, or null to remove it", "Hành động là một mapping gồm from và to, hoặc null để bỏ hành động của khung"),
  pattern("withdraw is always taken by the owner and ends in (.+)", "withdraw luôn do người nộp thực hiện và kết thúc ở $1, chỉ khai from"),
  fixed("by is handler or owner", "by là handler hoặc owner"),
  fixed("role only applies to an action of the handler", "role chỉ dùng cho hành động của vai xử lý"),
  pattern("action (.+) needs (from and to|from)", "Hành động $1 cần khai $2"),
  pattern("(.+) is a state name or a list of state names", "$1 là tên một trạng thái hoặc danh sách tên trạng thái"),
  pattern("(.+) needs at least one state", "$1 cần ít nhất một trạng thái"),
  pattern("require must name fields of this entity that are not files, fields: (.+)", "require phải là trường của loại hồ sơ này và không phải trường tệp, hiện có: $1"),
  fixed("a process needs at least one state", "Quy trình cần ít nhất một trạng thái"),
  pattern("initial must be one of the states: (.+)", "initial phải là một trong các trạng thái: $1"),
  fixed("the initial state cannot be final", "Trạng thái ban đầu không được là trạng thái cuối"),
  fixed("a process needs at least one final state, with terminal: true", "Quy trình cần ít nhất một trạng thái cuối, khai terminal: true"),
  pattern("action (.+) leaves (.+), which is not a state, states: (.+)", "Hành động $1 đi ra từ $2, không phải trạng thái; các trạng thái: $3"),
  pattern("action (.+) leaves the final state (.+)", "Hành động $1 đi ra từ trạng thái cuối $2; trạng thái cuối không có hành động đi ra"),
  pattern("action (.+) ends in (.+), which is not a state, states: (.+)", "Hành động $1 kết thúc ở $2, không phải trạng thái; các trạng thái: $3"),
  pattern("action (.+) is taken by the owner, so it takes no role", "Hành động $1 do người nộp thực hiện nên không có role"),
  pattern("state (.+) has no action leaving it, so a record would stay there", "Trạng thái $1 không có hành động nào đi ra, hồ sơ sẽ kẹt ở đó"),
  pattern("state (.+) can never be reached from (.+)", "Không có đường đi từ trạng thái ban đầu $2 tới trạng thái $1"),
  pattern("(.+) is not a final state of the process", "$1 không phải trạng thái cuối của quy trình"),
  pattern("editable_in names (.+), which is not a state of the process", "editable_in nêu $1, không phải trạng thái của quy trình"),
  pattern("editable_in names (.+), a final state, where no record changes", "editable_in nêu $1, một trạng thái cuối nơi hồ sơ không đổi được nữa"),
  fixed("editable_in needs at least one state", "editable_in cần ít nhất một trạng thái"),
  fixed("auto_close needs after, the time to wait", "auto_close cần after, thời gian chờ"),
  fixed("auto_close needs action, an action of the owner", "auto_close cần action, một hành động của người nộp"),
  fixed("auto_close needs an action here, as auto_close: {after: 7d, action: <action>}", "Quy trình này cần chỉ rõ hành động: auto_close: {after: 7d, action: <hành động>}"),
  fixed("the action of auto_close must be an action of the owner other than withdraw", "action của auto_close phải là hành động của người nộp, không phải withdraw"),
  fixed("the reservation family needs a booking block", "Họ reservation cần khối booking"),
  fixed("booking only applies to the reservation family", "booking chỉ dùng cho họ reservation"),
  fixed("booking is a mapping with resource, starts, ends and capacity", "booking là một mapping gồm resource, starts, ends và capacity"),
  fixed("starts and ends must be different fields", "starts và ends phải là hai trường khác nhau"),
  fixed("capacity is a positive whole number", "capacity là một số nguyên dương"),
  pattern("(.+) must name a (.+) field of this entity", "$1 phải là một trường kiểu $2 của loại hồ sơ này"),
  fixed("after maps a final state to a list of actions", "after gán một trạng thái cuối với một danh sách hành động"),
  pattern("(.+) is not a final state of the family (.+)", "$1 không phải trạng thái cuối của họ $2"),
  fixed("a list of actions is required", "Cần một danh sách hành động"),
  fixed("an action is a mapping with do, user and group or group_from", "Mỗi hành động là một mapping gồm do, user và group hoặc group_from"),
  pattern("unknown action, available: (.+)", "Hành động không có, hiện có: $1"),
  fixed("user must be created_by or a user field", "user phải là created_by hoặc một trường kiểu user"),
  fixed("give either group or group_from", "Chỉ cho group hoặc group_from, không cho cả hai"),
  fixed("group_from must be a choice or text field", "group_from phải là trường kiểu choice hoặc text"),
  fixed("deadline is a positive number followed by m, h or d, such as 72h", "deadline là một số dương kèm m, h hoặc d, ví dụ 72h"),
  fixed("auto_close is a positive number followed by m, h or d, such as 7d", "auto_close là một số dương kèm m, h hoặc d, ví dụ 7d"),
  fixed("auto_close only applies to the work_item family", "auto_close chỉ dùng cho họ work_item"),
  fixed("escalate is a list of {after: 24h, to: MANAGER}", "escalate là một danh sách các cấp {after: 24h, to: MANAGER}"),
  fixed("a level of escalate is {after: 24h, to: MANAGER}", "Mỗi cấp của escalate là {after: 24h, to: MANAGER}"),
  fixed("escalate counts from the deadline, so the process needs a deadline or due_at", "escalate tính từ hạn xử lý, nên quy trình cần có deadline hoặc due_at"),
  fixed("deadline.by names a choice field with one value", "deadline.by phải là tên một trường lựa chọn một giá trị"),
  pattern("deadline.values gives a time to options of (.+)", "deadline.values ghi hạn cho các lựa chọn của trường $1"),
  fixed("deadline.otherwise is the time for a record with none of the listed values", "Cần deadline.otherwise: hạn cho hồ sơ không thuộc giá trị nào đã liệt kê"),
  pattern("deadline\\.values\\.(.+) is a positive number followed by m, h or d, such as 72h", "Hạn của giá trị $1 là một số dương kèm m, h hoặc d, ví dụ 72h"),
  fixed("deadline.otherwise is a positive number followed by m, h or d, such as 72h", "deadline.otherwise là một số dương kèm m, h hoặc d, ví dụ 72h"),
  fixed("due_at is a mapping of a waiting state to a datetime field", "due_at ghi mỗi trạng thái chờ xử lý với một trường datetime"),
  pattern("due_at names (.+), which is not a state that waits for the handler", "due_at ghi $1, không phải trạng thái chờ vai xử lý"),
  pattern("due_at\\.(.+) names a datetime field", "due_at.$1 phải là tên một trường datetime"),
  pattern("escalate has at most (\\d+) levels", "escalate có tối đa $1 cấp"),
  fixed("an escalation level needs after, the time past the deadline", "Mỗi cấp cần after, thời gian sau khi quá hạn"),
  fixed("after is a positive number followed by m, h or d, such as 24h", "after là một số dương kèm m, h hoặc d, ví dụ 24h"),
  fixed("every is a positive number followed by m, h or d, such as 12h", "every là một số dương kèm m, h hoặc d, ví dụ 12h"),
  fixed("repeat is {every: 12h, times: 3}", "repeat là {every: 12h, times: 3}"),
  fixed("repeat needs every, the time between two notices", "repeat cần every, khoảng cách giữa hai lần báo"),
  fixed("repeat needs times, how many notices a level sends", "repeat cần times, số lần báo của cấp"),
  pattern("times is a whole number from 1 to (\\d+)", "times là số nguyên từ 1 đến $1"),
  pattern("(.+) must be true or false", "$1 phải là true hoặc false"),
  pattern("unknown key (.+), allowed: (.+); a text with a comma inside \\{ \\} must be quoted", "Khóa $1 không có, được dùng: $2. Chuỗi có dấu phẩy nằm trong { } phải đặt trong dấu nháy"),
  pattern("unknown key (.+), allowed: (.+)", "Khóa $1 không có, được dùng: $2"),

  // Applying and changing a model.
  pattern("The plan is out of date: model (.+) runs version (.+); make a plan and pass its fromVersion as base", "Kế hoạch đã cũ: mô hình $1 đang chạy phiên bản $2; hãy lập kế hoạch lại và truyền fromVersion của nó làm base"),
  pattern("This change is at level (.+); read the plan and pass accept=(.+)", "Thay đổi này ở mức $1; hãy đọc kế hoạch và truyền accept=$2"),
  pattern("(\\d+) rules are broken by existing rows, first (.+) with (\\d+) rows; see the plan", "$1 quy tắc bị dữ liệu hiện có vi phạm, đầu tiên là $2 với $3 dòng; hãy xem kế hoạch"),
  pattern("role (.+) is declared again and (\\d+) users still hold it; applying gives them its access back", "Vai $1 được khai báo lại và còn $2 người đang giữ; áp dụng sẽ trả lại quyền của vai cho họ"),
  pattern("role (.+) gets wider access to (.+) \\((.+)\\); applying gives it at once to everyone who holds the role", "Vai $1 được mở rộng quyền trên $2 ($3); áp dụng sẽ cấp ngay cho mọi người đang giữ vai"),
  pattern("the agents of the people who read (.+) can read them too; what they read goes to the AI service each person uses", "Agent của những người xem được $1 cũng đọc được; nội dung Agent đọc sẽ tới dịch vụ AI mà mỗi người dùng"),
  pattern("the agents of the people who read (.+) can prepare new records, changes and steps; each waits until that person submits it", "Agent của những người xem được $1 soạn sẵn được hồ sơ mới, việc sửa và các bước; mỗi việc chờ chính người đó bấm"),
  pattern("(.+) points to (.+), which agents do not read; they see only its id", "$1 trỏ tới $2, loại này chưa mở cho Agent nên Agent chỉ thấy mã số"),
  pattern("Model (.+) is being applied right now","Mô hình $1 đang được áp dụng"),
  pattern("Model (.+) is busy; try again", "Mô hình $1 đang có yêu cầu chưa xong; hãy thử lại sau ít giây"),
  pattern("Model (.+) has no earlier version", "Mô hình $1 chưa có phiên bản trước"),
  pattern("Model (.+) has no apply that stopped", "Mô hình $1 không có lần áp dụng nào đang dừng dở"),
  pattern("The apply of model (.+) that stopped kept no file; apply the file again", "Lần áp dụng dở của mô hình $1 không còn lưu tệp; hãy áp dụng lại tệp"),
  pattern("An earlier apply of model (.+) stopped after renaming fields; apply that file again to finish it", "Lần áp dụng trước của mô hình $1 dừng sau khi đổi tên trường; hãy áp dụng lại đúng tệp đó để hoàn tất"),
  pattern("The schema tool would remove (.+), which the model does not ask for", "Bước đổi cấu trúc dữ liệu sẽ xóa $1, mà mô hình không yêu cầu"),
  pattern("Cannot use a temporary file: (.*)", "Không dùng được tệp tạm: $1"),
  fixed("The schema tool did not finish in time", "Bước đổi cấu trúc dữ liệu không xong trong thời gian cho phép"),
  pattern("The schema tool failed: (.*)", "Bước đổi cấu trúc dữ liệu báo lỗi: $1"),
  fixed("An entity cannot be renamed; its table, rows and attached files are removed", "Loại hồ sơ không đổi mã được; mọi dữ liệu và tệp đính kèm của nó sẽ bị xóa"),
  pattern("Renamed from (.+); rows are kept, callers of the old name break", "Đổi tên từ $1; dữ liệu được giữ, nơi nào còn gọi tên cũ sẽ lỗi"),
  fixed("every open state", "mọi trạng thái chưa kết thúc"),
  fixed("Existing records receive a code", "Hồ sơ hiện có được cấp mã"),
  fixed("The column and its values are removed", "Trường này và mọi giá trị đã nhập sẽ bị xóa"),
  pattern("Is (.+) a rename of (.+)\\? Then declare renamed_from: (.+) to keep the values", "Có phải $1 là tên mới của $2? Nếu đúng, hãy khai báo renamed_from: $3 để giữ các giá trị"),
  pattern("Field (.+) changes its type from (.+) to (.+), which is not supported; add a new field instead", "Trường $1 đổi kiểu từ $2 sang $3, điều này chưa được hỗ trợ; hãy thêm một trường mới"),
  pattern("Field (.+) refers to another entity, which is not supported; add a new field instead", "Trường $1 tham chiếu sang loại hồ sơ khác, điều này chưa được hỗ trợ; hãy thêm một trường mới"),
  fixed("Only for an entity without rows", "Chỉ làm được với loại hồ sơ chưa có dữ liệu"),
  pattern("Entity (.+) changes its process family, which is not supported yet", "Loại hồ sơ $1 đổi họ quy trình, điều này chưa được hỗ trợ"),
  pattern("Entity ([a-z][a-z0-9_]*): (.+)", "Quy trình của loại hồ sơ $1 không dựng được: $2"),
  pattern("Cannot change CHANGE_FLOW for ([^;]+) while (\\d+) records are still open", "Không đổi được trạng thái hoặc hành động của $1 khi còn $2 hồ sơ đang xử lý"),
  pattern("Cannot change CHANGE_SELF_DECISION for ([^;]+) while (\\d+) records are still open", "Không đổi được quyền tự quyết định của $1 khi còn $2 hồ sơ đang xử lý"),
  pattern("Cannot change CHANGE_COMPLETION for ([^;]+) while (\\d+) records are still open", "Không đổi được hành động hoàn tất của $1 khi còn $2 hồ sơ đang xử lý"),
  pattern("Cannot change CHANGE_BOOKING for ([^;]+) while (\\d+) records are still open", "Không đổi được khối đặt chỗ của $1 khi còn $2 hồ sơ đang xử lý"),
  pattern("Cannot change CHANGE_DEADLINE for ([^;]+) while (\\d+) records are still open", "Không đổi được hạn xử lý của $1 khi còn $2 hồ sơ đang xử lý"),
  pattern("Cannot change ([A-Z_]+) for ([^;]+) while (\\d+) records are still open", "Không đổi được quy tắc quy trình của $2 khi còn $3 hồ sơ đang xử lý"),
  pattern("Cannot remove ([^;]+) while (\\d+) records of ([^;]+) are still open", "Không gỡ được $1 khi còn $2 hồ sơ của $3 đang xử lý; hãy hoàn tất hoặc rút các hồ sơ đó trước"),
  pattern("confirm must be the name of the model: (.+)", "Phải gõ đúng tên mô hình: $1"),
  pattern("At most (.+) trial runs can be open; close one first", "Chỉ mở được tối đa $1 bản chạy thử; hãy kết thúc một bản trước"),
  pattern("Trial run (.+) not found", "Không tìm thấy bản chạy thử $1"),
  pattern("Trial run (.+) ended", "Bản chạy thử $1 đã kết thúc"),
  fixed("The draft has no scenario", "Bản nháp chưa có kịch bản kiểm"),
  pattern("Model (.+) is retired; reopen it to write", "Mô hình đã ngừng dùng, liên hệ quản trị viên để mở lại."),
  pattern("Model (.+) is retired; reopen it to apply", "Mô hình $1 đã ngừng dùng; mở lại thì mới áp dụng được"),
  pattern("Model (.+) is retired; reopen it before applying", "Mô hình $1 đã ngừng dùng; hãy mở lại trước khi áp dụng"),
  pattern("The removal of model (.+) cannot be given up; finish it with resume", "Không hủy bỏ được việc gỡ mô hình $1; hãy tiếp tục để hoàn tất"),
  pattern("Cannot drop ([^;]+) while it has (\\d+) process instances running", "Không xóa được loại hồ sơ $1 khi còn $2 hồ sơ đang chạy quy trình; hãy hoàn tất hoặc rút các hồ sơ đó trước"),
  pattern("Model (.+) is being applied or needs reconciliation", "Mô hình $1 đang được áp dụng hoặc đã dừng dở, cần áp dụng lại đúng tệp đó để hoàn tất"),

  // Not found.
  pattern("Model (.+) is not applied", "Mô hình $1 chưa được áp dụng"),
  pattern("Model (.+) not found", "Không tìm thấy mô hình $1"),
  pattern("Model (.+) has no version (.+)", "Mô hình $1 không có phiên bản $2"),
  pattern("Cannot read (.+)", "Không đọc được $1"),
  pattern("Entity (.+) not found", "Không tìm thấy loại hồ sơ $1"),
  pattern("User (.+) not found", "Không tìm thấy người dùng $1"),
  pattern("Unit (.+) not found", "Không tìm thấy đơn vị $1"),
  pattern("Model (.+) has no role (.+)", "Mô hình $1 không có vai $2"),
  pattern("Role (.+) of (.+) not found", "Không tìm thấy vai $1 của $2"),
  pattern("Action (.+) not found", "Không tìm thấy hành động $1"),
  pattern("File (.+) not found", "Không tìm thấy tệp $1"),
  pattern("Message (.+) not found", "Không tìm thấy thông điệp $1"),
  pattern("Preparation (\\d+) not found", "Không tìm thấy bản Agent soạn sẵn số $1"),
  pattern("(.+) (\\d+) not found", "Không tìm thấy $1 $2"),

  // Records, rows and who may do what.
  fixed("The record is closed", "Hồ sơ đã đóng, không thay đổi được"),
  fixed("The record can no longer be edited", "Hồ sơ đã qua bước cho sửa, người nộp không sửa được nữa"),
  fixed("A record with a process is kept; its owner withdraws it instead", "Hồ sơ có quy trình được giữ lại; người nộp rút lại thay vì xóa"),
  fixed("Other records still refer to this record", "Vẫn còn hồ sơ khác tham chiếu tới hồ sơ này"),
  pattern("(.+) has no process", "$1 không có quy trình"),
  fixed("Your roles cannot assign this record", "Vai của bạn không được giao hồ sơ này"),
  fixed("Your roles cannot create this record", "Vai của bạn không được tạo hồ sơ này"),
  fixed("Your roles cannot reach this entity", "Vai của bạn không truy cập được loại hồ sơ này"),
  fixed("Your roles can only read this entity", "Vai của bạn chỉ được xem loại hồ sơ này"),
  fixed("The unit is out of your reach", "Đơn vị nằm ngoài phạm vi của bạn"),
  pattern("The (.+) is out of your reach", "$1 nằm ngoài phạm vi của bạn"),
  fixed("The status is changed by the process only", "Trạng thái chỉ đổi qua quy trình"),
  fixed("This account may not use this client", "Tài khoản này không được dùng ứng dụng này"),
  pattern("Only the owner of the record can (.+)", "Chỉ người nộp hồ sơ mới được thực hiện thao tác $1"),
  pattern("Only (.+) can fill (.+)", "Chỉ vai $1 mới được điền trường $2"),
  pattern("Only (.+) can do this", "Chỉ vai $1 mới được thực hiện thao tác này"),
  pattern("The record cannot take this action in state (.+)", "Hồ sơ không thực hiện được thao tác này ở trạng thái $1"),
  fixed("The record cannot take this action now", "Hồ sơ không thực hiện được thao tác này lúc này"),
  fixed("The creator of a record cannot handle it", "Người tạo hồ sơ không được tự xử lý hồ sơ của mình"),
  fixed("The record is assigned to someone else", "Hồ sơ đang được giao cho người khác"),
  fixed("The resource is already booked for this time", "Tài nguyên đã có người đặt trong khung giờ này"),
  pattern("The booking has not started, so it cannot take (.+) yet", "Lượt đặt chưa tới giờ bắt đầu nên chưa thực hiện được $1"),
  fixed("Only the user who added a file can remove it", "Chỉ người đã thêm tệp mới gỡ được tệp"),
  pattern("(.+) is not a file field of (.+)", "$1 không phải trường tệp của $2"),
  pattern("The field (.+) is required: add another file before removing this one", "Trường $1 bắt buộc có tệp: hãy tải tệp khác lên trước khi gỡ tệp này"),
  fixed("is not a file field of what is written", "Không phải trường tệp của hồ sơ đang ghi"),
  pattern("is not a line of (.+)", "Không phải dòng của $1"),
  fixed("is not a line of this record", "Không phải dòng của hồ sơ này"),
  fixed("is set by the record", "Do hồ sơ cha đặt"),
  fixed("The file is empty", "Tệp rỗng"),
  fixed("The file has no name", "Tệp chưa có tên"),
  fixed("Files of this type are not accepted", "Không nhận loại tệp này"),
  fixed("The content of the file does not match its type", "Nội dung tệp không khớp với loại tệp"),
  fixed("The file was rejected because the virus scan found malware in it", "Tệp bị từ chối vì quét virus phát hiện mã độc"),
  fixed("The virus scanner cannot be reached", "Chưa quét virus được nên tệp chưa được lưu; thử lại sau ít phút"),
  pattern("The virus scanner gave no verdict: (.*)", "Chưa quét virus được nên tệp chưa được lưu; thử lại sau ít phút ($1)"),
  fixed("The message was delivered already", "Thông điệp đã được gửi"),

  // The message of one field, shown under its input.
  fixed("cannot handle this record", "Không xử lý được hồ sơ này"),
  fixed("no field to update", "Không có trường nào để cập nhật"),
  fixed("like applies to text fields", "like chỉ dùng cho trường văn bản"),
  fixed("in needs at least one value", "in cần ít nhất một giá trị"),
  pattern("unknown operator (.+)", "Toán tử $1 không có"),
  fixed("unknown field", "Trường không có trong mô hình"),
  fixed("cannot be set", "Không được gán trực tiếp"),
  fixed("must be text", "Phải là văn bản"),
  pattern("must be one of (.+)", "Phải là một trong $1"),
  fixed("must be a number", "Phải là một số"),
  pattern("must have at most (\\d+) digits", "Tối đa $1 chữ số"),
  fixed("must be the id of an existing user", "Phải là một người dùng có thật"),
  fixed("is set by uploading a file", "Được điền bằng cách tải tệp lên"),
  fixed("must be an ISO-8601 date and time with an offset", "Phải là ngày giờ ISO-8601 kèm múi giờ"),
  fixed("must be the id of a record", "Phải là mã của một hồ sơ"),
  fixed("already exists", "Đã tồn tại"),
  fixed("refers to a record that does not exist", "Tham chiếu tới hồ sơ không tồn tại"),
  fixed("has a value that is not allowed", "Có giá trị không được phép"),
  fixed("breaks a rule of the model", "Vi phạm một quy tắc của mô hình"),
  pattern("must be after (.+)", "Phải sau $1"),
  pattern("a record holds at most (\\d+) files", "Mỗi hồ sơ chỉ giữ tối đa $1 tệp"),
  fixed("cannot be read", "Không đọc được tệp"),
  fixed("must be failed, stopped, pending or delivered", "Phải là failed, stopped, pending hoặc delivered"),
  fixed("must not be negative", "Không được là số âm"),
  pattern("must be at most (\\d+) characters", "Tối đa $1 ký tự"),
  pattern("is required before (.+)", "Bắt buộc nhập trước khi thực hiện $1"),
  pattern("is required when (.+)", "Bắt buộc nhập khi $1"),
  pattern("must satisfy (.+)", "Phải thỏa: $1"),
  fixed("is required", "Bắt buộc nhập"),

  // Outgoing messages and the accounts service.
  pattern("No handler for (.+)", "Chưa có bộ xử lý cho chủ đề $1"),
  pattern("Unknown operation (.+)", "Thao tác $1 không có"),
  fixed("The accounts could not be asked whether you can take this action", "Chưa hỏi được dịch vụ đăng nhập xem bạn có làm được thao tác này không"),
  fixed("Keycloak is unreachable", "Không kết nối được dịch vụ đăng nhập"),
  pattern("Keycloak has no group (.+)", "Dịch vụ đăng nhập chưa có nhóm $1"),
  fixed("Keycloak returned no access token", "Dịch vụ đăng nhập không trả mã truy cập"),
  fixed("Keycloak did not return the new user location", "Dịch vụ đăng nhập không trả địa chỉ của người dùng mới"),
  pattern("Username or email already exists: (.+)", "Tên đăng nhập hoặc email đã tồn tại: $1"),
  fixed("contains characters that are not allowed", "Có ký tự không được phép"),
  fixed("is not a valid email address", "Không phải địa chỉ email hợp lệ"),
  fixed("is not accepted", "Không được chấp nhận"),
  pattern("must have between (\\d+) and (\\d+) characters", "Phải có từ $1 đến $2 ký tự"),
  pattern("must have at most (\\d+) characters", "Tối đa $1 ký tự"),
  pattern("must have at least (\\d+) characters", "Tối thiểu $1 ký tự"),
  pattern("does not meet the password policy: (.+)", "Không đạt chính sách mật khẩu: $1"),
  pattern("Keycloak refused a role lookup: HTTP (\\d+)", "Dịch vụ đăng nhập từ chối tra cứu vai: HTTP $1"),
  pattern("Keycloak refused to change a role: HTTP (\\d+)", "Dịch vụ đăng nhập từ chối đổi vai: HTTP $1"),
  pattern("Keycloak refused to change a user: HTTP (\\d+)", "Dịch vụ đăng nhập từ chối đổi người dùng: HTTP $1"),
  pattern("Keycloak refused to reset a password: HTTP (\\d+)", "Dịch vụ đăng nhập từ chối đặt lại mật khẩu: HTTP $1"),
  fixed("You cannot lock your own account", "Bạn không thể khóa chính tài khoản của mình"),
  pattern("Keycloak refused to create a client: HTTP (\\d+)", "Dịch vụ đăng nhập từ chối chuẩn bị đăng nhập cho mô hình: HTTP $1"),
  pattern("Keycloak has no client (.+)", "Dịch vụ đăng nhập chưa có ứng dụng $1"),
  pattern("Keycloak refused to create a role: HTTP (\\d+)", "Dịch vụ đăng nhập từ chối tạo vai: HTTP $1"),
  pattern("Keycloak refused to create a group: HTTP (\\d+)", "Dịch vụ đăng nhập từ chối tạo nhóm: HTTP $1"),
  pattern("Keycloak refused to add a user to a group: HTTP (\\d+)", "Dịch vụ đăng nhập từ chối thêm người dùng vào nhóm: HTTP $1"),
  pattern("Keycloak refused to remove a user from a group: HTTP (\\d+)", "Dịch vụ đăng nhập từ chối gỡ người dùng khỏi nhóm: HTTP $1"),
  pattern("Keycloak refused a lookup: HTTP (\\d+)", "Dịch vụ đăng nhập từ chối tra cứu: HTTP $1"),
  pattern("Keycloak refused to delete a user: HTTP (\\d+)", "Dịch vụ đăng nhập từ chối xóa người dùng: HTTP $1"),
  pattern("Keycloak refused a user lookup: HTTP (\\d+)", "Dịch vụ đăng nhập từ chối tra cứu người dùng: HTTP $1"),
  pattern("Keycloak refused the admin client credentials: HTTP (\\d+)", "Dịch vụ đăng nhập từ chối thông tin đăng nhập quản trị: HTTP $1"),
  pattern("Keycloak refused to create a user: HTTP (\\d+)", "Dịch vụ đăng nhập từ chối tạo người dùng: HTTP $1"),
  pattern("Keycloak refused to assign the (.+) role: HTTP (\\d+)", "Dịch vụ đăng nhập từ chối gán vai $1: HTTP $2"),
  fixed("Account service is unavailable, please try again later", "Dịch vụ tài khoản chưa dùng được, vui lòng thử lại sau"),
  fixed("Account service refused the request, check the roles of the service account", "Dịch vụ tài khoản từ chối yêu cầu; hãy nhờ quản trị hệ thống kiểm tra quyền của tài khoản dịch vụ, thử lại sẽ không hết lỗi"),
  pattern("(?:[Tt]he )?webhook target (.+) is not configured", "Hệ thống ngoài $1 chưa được cấu hình ở máy chủ"),
  pattern("The webhook answered (\\d+)", "Hệ thống ngoài trả mã lỗi $1"),
  pattern("The webhook could not be reached \\((.*)\\)", "Không kết nối được tới hệ thống ngoài ($1)"),
  fixed("The webhook could not be posted", "Không gửi được nội dung tới hệ thống ngoài"),
  fixed("Interrupted while posting to the webhook", "Việc gửi tới hệ thống ngoài bị ngắt giữa chừng"),
  fixed("Could not sign the webhook body", "Không ký được nội dung gửi tới hệ thống ngoài"),
  pattern("Failed to (?:store|read|delete|presign) object (.+)", "Kho tệp không xử lý được tệp $1"),
  fixed("Object storage is unreachable", "Không kết nối được kho tệp"),
  pattern("No file processor registered for: (.+)", "Chưa có bộ xử lý tệp cho mục đích $1"),
  pattern("Keycloak refused to delete a client: HTTP (\\d+)", "Dịch vụ đăng nhập từ chối gỡ đăng nhập của mô hình: HTTP $1"),
  pattern("No authenticated Jwt principal found: (.*)", "Không xác định được người dùng đang đăng nhập"),
  fixed("Interrupted while running the schema tool", "Bước đổi cấu trúc dữ liệu bị ngắt giữa chừng"),
  pattern("Not a safe identifier: (.+)", "Tên $1 không dùng được làm tên trong cơ sở dữ liệu"),
  fixed("Files cannot be checked right now, please try again later", "Chưa kiểm tra được tệp lúc này, vui lòng thử lại sau"),
  fixed("The action was refused by its check", "Dịch vụ kiểm tra không chấp nhận thao tác này"),
  fixed("The record was modified by someone else, reload and try again", "Hồ sơ vừa được thay đổi, hãy xem lại"),
  pattern("Invalid value for (.+)", "Giá trị không hợp lệ cho $1"),
  pattern("Missing parameter (.+)", "Thiếu tham số $1"),
  fixed("Invalid value", "Giá trị không hợp lệ"),
  fixed("Internal server error", "Hệ thống gặp lỗi, vui lòng thử lại sau"),

  // A step of a scenario.
  fixed("the server failed to run this step, see the backend log", "Máy chủ gặp lỗi khi chạy bước này, xem nhật ký backend"),
  fixed(
    "the service of the check did not answer, so this step proves nothing; to test that case expect $statusCode == 503",
    "Dịch vụ kiểm tra không trả lời nên bước này chưa kết luận được gì; muốn kiểm trường hợp đó thì mong đợi $statusCode == 503",
  ),
  pattern("The check of (.+) could not be asked", "Chưa hỏi được dịch vụ kiểm tra của hành động $1"),
  pattern("Operation (.+) is not run in a trial", "Bản chạy thử không gọi được thao tác $1"),
  fixed("The parameter id is a record id", "Tham số id phải là số của một hồ sơ"),

  // Last: a message like "entities is required" names what is missing.
  pattern("(.+) is required", "$1 là bắt buộc"),
];

// "line 3, column 5: ..." in front of a problem of a model file.
const POSITION = /^line (\d+), column (\d+): (.*)$/s;

// The note behind a problem of a file that extends a template.
const MERGED = /^(.*) \(line numbers are those of the file merged with template (\S+), shown by POST \/api\/v1\/models\/merge\)$/s;

// The problem alone, for a place that shows it without its line.
export const withoutMergeNote = (text: string): string => MERGED.exec(text)?.[1] ?? text;

// Why a step of a scenario failed, with the message of the call it made behind the status.
const STEP = /^(?:answered|criterion (.+) is false, the answer was) (\d+)(?:: (.*))?$/s;

const TABLES: Record<string, Rule[]> = { vi: VI };

function translateOne(text: string, table: Rule[]): string | null {
  for (const [regex, replacement] of table) {
    if (regex.test(text)) return text.replace(regex, replacement);
  }
  return null;
}

// The text in the language of the interface. A message of several parts joined by "; " is taken part by part.
export function translateBackend(text: string, locale = getLocale()): string {
  const table = TABLES[locale];
  if (!table || !text) return text;
  const position = POSITION.exec(text);
  if (position) return `dòng ${position[1]}, cột ${position[2]}: ${translateBackend(position[3], locale)}`;
  const merged = MERGED.exec(text);
  if (merged) {
    return `${translateBackend(merged[1], locale)} (số dòng tính theo tệp đã ghép với mẫu ${merged[2]}, xem bằng POST /api/v1/models/merge)`;
  }
  const step = STEP.exec(text);
  if (step) {
    const [, criterion, status, message] = step;
    const answer = message ? `${status}: ${translateBackend(message, locale)}` : status;
    return criterion ? `Điều kiện ${criterion} không đúng, câu trả lời là ${answer}` : `Câu trả lời là ${answer}`;
  }
  const whole = translateOne(text, table);
  if (whole !== null) return whole;
  // A problem of one field arrives as "field: reason".
  const field = /^([A-Za-z0-9_.]+): (.+)$/.exec(text);
  // A known message such as "formula: unexpected ')'" is not a field prefix.
  // If it starts a joined message, let the part-by-part rules handle it, unless
  // the field reason is itself known (a generic rule can also match the prefix).
  const firstPart = (message: string) => message.split("; ", 1)[0];
  if (field && (firstPart(text) === text || translateOne(firstPart(text), table) === null
      || translateOne(firstPart(field[2]), table) !== null)) {
    const reason = translateBackend(field[2], locale);
    if (reason !== field[2]) return `${field[1]}: ${reason}`;
  }
  const parts = text.split("; ");
  if (parts.length === 1) return text;
  // Some messages hold a "; " themselves, so the longest run of parts that is one known message wins.
  const out: string[] = [];
  for (let start = 0; start < parts.length; ) {
    let end = parts.length;
    let translated: string | null = null;
    for (; end > start; end--) {
      translated = translateOne(parts.slice(start, end).join("; "), table);
      if (translated !== null) break;
    }
    if (translated === null) {
      out.push(parts[start]);
      start += 1;
    } else {
      out.push(translated);
      start = end;
    }
  }
  return out.join("; ");
}

// The data of an error: a list of problems of a model file, or the messages of the fields of a form.
export function translateData<T>(data: T): T {
  if (Array.isArray(data)) return data.map((item) => (typeof item === "string" ? translateBackend(item) : item)) as T;
  if (data && typeof data === "object") {
    return Object.fromEntries(
      Object.entries(data).map(([key, value]) => [key, typeof value === "string" ? translateBackend(value) : value]),
    ) as T;
  }
  return data;
}
