// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { getLocale } from "../shell/locale";
import { t } from "../shell/t";

// What the model form tells the person writing a model: for every part of the file, what the system
// accepts, what it lets them change in what exists, and what they can create from nothing.
export interface Guide {
  summary: string;
  accepts: string[];
  extends: string[];
  creates: string[];
}

export type Section = "general" | "roles" | "units" | "entities" | "fields" | "access" | "process" | "ui" | "documents";

export const GUIDE: Record<Section, Guide> = {
  general: {
    summary: t("Tên, nhãn của mô hình và kết nối nhận lịch sử hồ sơ."),
    accepts: [
      t("Tên mô hình gồm chữ thường, số và dấu gạch dưới, bắt đầu bằng chữ, dài tối đa 40 ký tự."),
      t("Nhãn là chữ bất kỳ, hiện trên menu và thống kê thay cho tên; đổi nhãn không đụng tới dữ liệu."),
      t("Kết nối gửi sự kiện là tên một kết nối đã cấu hình ở máy chủ, không phải địa chỉ web."),
    ],
    extends: [t("Để trống kết nối thì lịch sử đi theo kết nối mặc định của hệ thống.")],
    creates: [t("Mỗi tên mới là một mô hình mới, có dữ liệu và vai riêng.")],
  },
  roles: {
    summary: t("Vai là nhóm người có cùng quyền trong mô hình này."),
    accepts: [
      t("Tên vai viết hoa, gồm chữ, số và dấu gạch dưới, bắt đầu bằng chữ. Tên ADMIN dành riêng cho nền tảng."),
      t("Cần ít nhất một vai."),
    ],
    extends: [
      t("Thêm vai trò bất cứ lúc nào; vai trò mới dùng được ngay ở mục Quyền truy cập và làm vai trò xử lý của quy trình."),
      t("Đổi tên vai ở đây thì quyền, vai xử lý, vai của hành động và vai nhận thông báo quá hạn đang trỏ tới vai đó đổi theo."),
    ],
    creates: [
      t("Vai có thể đặt tên theo nghiệp vụ của bạn, ví dụ TRUONG_KHOA hay KE_TOAN."),
      t("Vai đánh dấu nhân viên đăng nhập thêm mã xác thực một lần."),
    ],
  },
  units: {
    summary: t("Đơn vị là nhóm tổ chức như khoa, phòng; hồ sơ thuộc về một đơn vị."),
    accepts: [t("Tên đơn vị viết hoa như tên vai; nhãn là chữ hiển thị cho người dùng.")],
    extends: [t("Thêm đơn vị khi tổ chức có thêm bộ phận; người dùng được xếp vào đơn vị ở tab Người dùng.")],
    creates: [
      t("Thêm một trường kiểu Đơn vị vào loại hồ sơ, rồi cho một vai quyền Của đơn vị mình để mỗi đơn vị chỉ thấy hồ sơ của mình."),
    ],
  },
  entities: {
    summary: t("Mỗi loại hồ sơ là một thứ nghiệp vụ cần lưu, ví dụ Yêu cầu hỗ trợ."),
    accepts: [
      t("Trong tệp mô hình, loại hồ sơ nằm ở khóa entities; mã gồm chữ thường, số và dấu gạch dưới, bắt đầu bằng chữ."),
      t("Mỗi loại hồ sơ cần ít nhất một trường và một dòng quyền."),
    ],
    extends: [
      t("Thêm trường vào loại hồ sơ đã có dữ liệu; trường bắt buộc mới cần giá trị mặc định để điền vào hồ sơ cũ."),
      t("Dòng cha con: loại hồ sơ con có thể thừa quyền sở hữu của loại hồ sơ cha qua một trường tham chiếu."),
    ],
    creates: [t("Tạo loại hồ sơ mới cho bất cứ nghiệp vụ nào; mỗi loại có danh sách, biểu mẫu nhập và quyền riêng.")],
  },
  fields: {
    summary: t("Trường là một thông tin của hồ sơ."),
    accepts: [
      t("Kiểu: văn bản, số, ngày giờ, lựa chọn, tham chiếu, người dùng, đơn vị, tệp đính kèm."),
      t("Kiểu lựa chọn cần danh sách lựa chọn; kiểu tham chiếu cần chọn loại hồ sơ được tham chiếu."),
      t("Lựa chọn và tham chiếu có thể chọn nhiều giá trị; ngày, ngày giờ và người dùng có thể tự điền ngày, lúc tạo hoặc người đang đăng nhập."),
    ],
    extends: [
      t("Đổi tên trường ở đây thì điều kiện, hành động, giao diện, mẫu in và nhiệm vụ trợ lý đang dùng tên đó đổi theo."),
      t("Đổi tên trường mà giữ dữ liệu: điền tên cũ vào Nâng cao."),
      t("Đặt bắt buộc, không trùng hoặc giá trị mặc định ở từng trường."),
      t("Ở mức loại hồ sơ, khai khóa không trùng ghép từ hai trường trở lên, ví dụ một người chỉ đăng ký một lần cho mỗi đợt."),
    ],
    creates: [t("Tạo trường mới cho bất cứ thông tin nào nghiệp vụ cần; không giới hạn số trường.")],
  },
  access: {
    summary: t("Mỗi vai được xem và sửa hồ sơ của loại này đến đâu."),
    accepts: [
      t("Chỉ vai trò đã khai báo ở mục Vai trò. Mức quyền: tất cả, của mình, chỉ đọc, của đơn vị mình, được giao cho mình."),
      t("Vai không có dòng nào ở đây thì không thấy loại hồ sơ này."),
    ],
    extends: [t("Đổi mức quyền của một vai bất cứ lúc nào; áp dụng lại mô hình thì quyền mới có hiệu lực.")],
    creates: [t("Kết hợp tự do: mỗi vai một mức khác nhau trên từng loại hồ sơ.")],
  },
  process: {
    summary: t("Quy trình cho biết hồ sơ đi qua những bước nào và ai xử lý ở mỗi bước."),
    accepts: [
      t("Chọn một mẫu quy trình có sẵn rồi giữ nguyên, hoặc bỏ mẫu và tự khai báo đủ trạng thái (states) và hành động (actions)."),
      t("Vai trò xử lý là một vai trò hoặc một danh sách vai trò, đều phải đã khai báo ở mục Vai trò và có quyền xem hồ sơ (tất cả, chỉ đọc, đơn vị hoặc được giao)."),
      t("Tên trạng thái và hành động gồm chữ thường, số, gạch dưới. Mỗi trạng thái không cuối phải có hành động đi ra, trạng thái cuối thì không."),
    ],
    extends: [
      t("Thêm trạng thái hoặc hành động vào mẫu quy trình đã chọn; đổi nhãn, đổi trạng thái đích; bỏ hành động của mẫu bằng null."),
      t("Giao một hành động cho riêng một vai (duyệt nhiều cấp) và bắt buộc điền trường trước khi thực hiện hành động."),
      t("Đặt hạn xử lý, tự đóng hồ sơ bằng một hành động của người nộp, cho phép người tạo tự quyết định, thêm hành động hoàn tất."),
      t("Gắn lịch làm việc đã khai ở đầu tệp (calendars) để hạn xử lý chỉ đếm trong giờ làm và bỏ qua ngày nghỉ; báo leo thang và nhắc sắp đến hạn vẫn tính theo giờ thường."),
      t("Báo thêm vai khác khi hồ sơ quá hạn mà chưa ai xử lý: tối đa 5 cấp, mỗi cấp nhắc lại được; chỉ ghi lịch sử và gửi thông báo, không đổi trạng thái hay người giữ hồ sơ."),
      t("Đổi trạng thái, hành động, hạn hoặc lịch làm việc: hồ sơ đang xử lý chạy nốt theo luật cũ, hồ sơ mới theo luật mới; đổi nhãn, vai, trường bắt buộc, các cấp báo leo thang thì áp dụng ngay cho mọi hồ sơ."),
    ],
    creates: [
      t("Quy trình hoàn toàn mới, không dựa mẫu nào: tự khai báo states, actions và trạng thái ban đầu (initial)."),
      t("Mẫu Chiếm dụng theo thời gian kèm khối đặt chỗ tạo ra nghiệp vụ đặt phòng, mượn thiết bị."),
      t("Bỏ quy trình thì loại hồ sơ chỉ là danh mục để nhập và xem."),
    ],
  },
  ui: {
    summary: t("Giao diện chọn cách loại hồ sơ hiện trên màn hình: biểu tượng, chỗ trong menu, cột của danh sách, nhóm trường trên form và dòng gợi ý."),
    accepts: [
      t("Biểu tượng chọn trong danh sách có sẵn; nhóm menu dài tối đa 40 ký tự và thứ tự là số từ 0 đến 9999."),
      t("Cột của danh sách là trường của loại hồ sơ, hoặc ngày tạo và ngày sửa; loại hồ sơ có quy trình thêm trạng thái và người xử lý."),
      t("Nhãn nhóm trường dài 1 đến 60 ký tự, mỗi trường nằm trong một nhóm; trường mã do hệ thống cấp không có ô nhập; gợi ý dài 1 đến 200 ký tự."),
    ],
    extends: [
      t("Không khai gì thì giao diện dựng theo thứ tự các trường."),
      t("Trường không nằm trong nhóm nào xếp vào nhóm cuối."),
      t("Đổi giao diện không đụng dữ liệu hay quyền và áp dụng được cả khi còn hồ sơ đang xử lý."),
    ],
    creates: [t("Gom các loại hồ sơ vào một nhóm của menu và đặt thứ tự; chia form dài thành các nhóm có nhãn.")],
  },
  documents: {
    summary: t("Mẫu in biến một hồ sơ thành một tệp PDF."),
    accepts: [
      t("Mỗi loại hồ sơ có tối đa 10 mẫu; tên mẫu gồm chữ thường, số và dấu gạch dưới, bắt đầu bằng chữ."),
      t("Nội dung là danh sách khối: tiêu đề, văn bản, bảng trường, bảng dòng hoặc dòng ký; tối đa 60 khối, mỗi văn bản tối đa 2000 ký tự."),
      t("Số in có dấu phân cách như 1.500.000; chỗ trống {{tên|words}} của trường số đọc số thành chữ tiếng Việt, đơn vị do mẫu tự viết."),
      t("Chỗ trống {{tên}} lấy giá trị của một trường, hoặc id, created_by (người tạo), created_at, updated_at; loại hồ sơ có quy trình thêm status và decided_at."),
    ],
    extends: [
      t("Chọn các trạng thái mà hồ sơ phải đang ở thì mới in được; bỏ trống thì in ở mọi trạng thái."),
      t("Dòng ký có từ một đến bốn tiêu đề đặt cạnh nhau trên một khoảng trống để ký."),
      t("Bảng dòng in các hồ sơ con không có quy trình trỏ về bằng owner_via, tối đa tám cột; chọn cột số để có dòng Cộng."),
    ],
    creates: [t("Thêm mẫu cho bất cứ giấy tờ nào nghiệp vụ cần, như giấy xác nhận hay biên bản; mẫu chỉ đọc hồ sơ đang in, không có điều kiện hay vòng lặp.")],
  },
};

export const FIELD_TYPE_LABEL: Record<string, string> = {
  text: t("Văn bản"),
  number: t("Số"),
  boolean: t("Đúng hoặc sai"),
  date: t("Chỉ ngày"),
  datetime: t("Ngày giờ"),
  choice: t("Lựa chọn"),
  reference: t("Tham chiếu"),
  user: getLocale() === "en" ? "User" : t("Người dùng"),
  unit: getLocale() === "en" ? "Unit" : t("Đơn vị"),
  file: t("Tệp đính kèm"),
  code: t("Mã tự sinh"),
};

export const SCOPE_LABEL: Record<string, string> = {
  all: t("Tất cả, đọc và ghi"),
  own: t("Của mình"),
  read: t("Tất cả, chỉ đọc"),
  unit: t("Của đơn vị mình"),
  assigned: t("Được giao cho mình"),
};

// What each level of access lets a person do, in plain words.
export const SCOPE_HELP: Record<string, string> = {
  all: t("Xem và sửa mọi hồ sơ của loại này."),
  own: t("Chỉ xem và sửa hồ sơ của chính mình."),
  read: t("Xem mọi hồ sơ nhưng không sửa được."),
  unit: t("Chỉ xem và sửa hồ sơ thuộc đơn vị của mình."),
  assigned: t("Chỉ xem và sửa hồ sơ được giao cho mình xử lý."),
};

export const COMPLETION_LABEL: Record<string, string> = {
  add_to_group: t("Thêm vào nhóm"),
  remove_from_group: t("Bỏ khỏi nhóm"),
};

export const PARAM_HELP: Record<string, string> = {
  allow_self_decision: t("Người tạo hồ sơ được tự quyết định hồ sơ của mình"),
  deadline: t("Thời gian một vai xử lý có để xử lý hồ sơ, quá hạn thì được đánh dấu"),
  calendar: t("Lịch làm việc: hạn xử lý chỉ đếm trong giờ làm và bỏ qua ngày nghỉ; bỏ trống thì đếm liên tục cả ngày đêm"),
  due_at: t("Trường datetime làm hạn ở một trạng thái chờ xử lý"),
  escalate: t("Quá hạn mà chưa ai xử lý thì báo thêm vai khác (khai trong tệp YAML)"),
  editable_in: t("Các trạng thái người nộp được sửa hồ sơ và dòng của hồ sơ (khai trong tệp YAML)"),
  auto_close: t("Hồ sơ đã xử lý xong mà người nộp không xác nhận sau thời gian này thì hệ thống tự đóng"),
};

// The words the YAML editor shows when the pointer rests on a key. They are attached to the schema of
// the model file by the path of the key, so the structure stays where the model format is defined.
export const SCHEMA_HELP: Record<string, string> = {
  format: t("Phiên bản định dạng của tệp mô hình, hiện là 1."),
  extends: t("Dựa trên một mẫu của thư viện: chỉ viết phần khác với mẫu, lõi ghép thành tệp hoàn chỉnh trước khi kiểm, chạy thử và áp dụng. Khóa name vẫn phải có."),
  name: t("Tên mô hình: chữ thường, số, gạch dưới, bắt đầu bằng chữ, tối đa 40 ký tự. Tên mới là một mô hình mới, không mang theo dữ liệu cũ."),
  label: t("Nhãn mô hình người dùng đọc, hiện trên menu và thống kê. Bỏ trống thì dùng nhãn của mẫu đang mở rộng, không có thì dùng tên."),
  webhook: t("Tên kết nối nhận lịch sử hồ sơ, đã cấu hình ở máy chủ (không phải địa chỉ web). Bỏ trống thì dùng kết nối mặc định."),
  roles: t("Danh sách vai: nhóm người có cùng quyền. Cần ít nhất một vai. Vai khai ở đây dùng được ở access, handler và role của hành động."),
  "roles.name": t("Tên vai viết hoa: chữ, số, gạch dưới, bắt đầu bằng chữ. ADMIN dành riêng cho nền tảng."),
  "roles.description": t("Mô tả vai, hiện ở màn hình quản lý người dùng."),
  "roles.staff": t("true nếu người giữ vai này đăng nhập thêm bằng mã xác thực một lần."),
  units: t("Đơn vị tổ chức như khoa, phòng. Mỗi đơn vị là một nhóm; dùng cùng trường kiểu unit và quyền unit để mỗi đơn vị chỉ thấy hồ sơ của mình."),
  "units.name": t("Tên đơn vị viết hoa như tên vai."),
  "units.label": t("Tên hiển thị của đơn vị."),
  entities: t("Các loại hồ sơ của mô hình. Khóa là mã loại hồ sơ (chữ thường, số, gạch dưới). Mỗi loại hồ sơ cần fields và access."),
  "entities.label": t("Tên hiển thị của loại hồ sơ."),
  "entities.owner_via": t("Dành cho loại hồ sơ con: tên một trường reference; chủ sở hữu hồ sơ con là chủ sở hữu của hồ sơ cha."),
  "entities.after_close": t("Hồ sơ con không có quy trình bị khóa khi hồ sơ cha đã đóng. Khai add thì vẫn thêm mới được, nhưng không sửa hay xóa."),
  "entities.unique": t("Các khóa không trùng ghép nhiều trường: danh sách các nhóm từ hai đến năm tên trường, ví dụ [[nguoi, dot]]; hai hồ sơ không được có cùng giá trị ở cả nhóm. Hồ sơ chưa có giá trị (null) ở một trường của nhóm thì không bị so; chuỗi rỗng vẫn là một giá trị."),
  "entities.fields": t("Các trường của hồ sơ. Khóa là mã trường. Cần ít nhất một trường."),
  "entities.fields.type": t("Kiểu trường: text, number, datetime, choice (cần options), reference (cần to), user, unit, file."),
  "entities.fields.label": t("Tên hiển thị của trường."),
  "entities.fields.required": t("true nếu bắt buộc nhập; trường file bắt buộc thì phải gửi tệp cùng lúc tạo hồ sơ. Thêm trường bắt buộc khi còn hồ sơ chưa đóng thì cần default, trừ trường file."),
  "entities.fields.from_my_units": t("true để trường đơn vị chỉ nhận đơn vị người gọi thuộc về; người chỉ thuộc một đơn vị thì được tự điền, người có quyền ghi all không bị giới hạn."),
  "entities.fields.unique": t("true nếu giá trị không được trùng giữa các hồ sơ."),
  "entities.fields.filled_by": t("Một vai hoặc danh sách vai được điền trường; vai khác chỉ đọc và biểu mẫu của họ không có ô nhập. Không đi cùng required hay required_when; muốn buộc điền ở bước xử lý thì dùng require của hành động."),
  "entities.fields.options": t("Danh sách lựa chọn của trường kiểu choice."),
  "entities.fields.to": t("Mã loại hồ sơ mà trường kiểu reference trỏ tới."),
  "entities.fields.renamed_from": t("Tên cũ của trường, khai khi đổi tên trường mà muốn giữ dữ liệu."),
  "entities.fields.default": t("Giá trị điền sẵn cho hồ sơ mới và cho hồ sơ cũ khi thêm trường bắt buộc; trường nhiều lựa chọn chọn từ danh sách các lựa chọn. Trường date nhận today (ngày tạo hồ sơ), datetime nhận now (lúc tạo), user nhận me (người đang đăng nhập); các giá trị này chỉ điền cho hồ sơ mới."),
  "entities.fields.multiple": t("true để trường choice hoặc reference giữ nhiều giá trị; reference nhiều hồ sơ không có default, không đặt unique và không dùng làm owner_via."),
  "entities.access": t("Quyền của từng vai: all (đọc và ghi tất cả), own (của mình), read (tất cả, chỉ đọc), unit (của đơn vị mình), assigned (được giao cho mình). Vai không có dòng thì không thấy loại hồ sơ."),
  "entities.ai": t("Phần AI của loại hồ sơ: tasks để người dùng nhờ trợ lý đề xuất giá trị cho một trường, agents để Agent của người dùng đọc hoặc soạn sẵn hồ sơ. Khai ít nhất một trong hai."),
  "entities.ai.agents": t("read để Agent của mỗi người đọc được những hồ sơ mà người đó xem được; prepare để Agent đọc và soạn sẵn hồ sơ mới, việc sửa hoặc một bước cho người đó bấm. Không khai thì Agent không thấy loại hồ sơ này, trừ khi nó là dòng con: dòng con theo hồ sơ cha và không khai khóa này."),
  "entities.ai.tasks": t("Từ một đến tám nhiệm vụ, khóa là mã nhiệm vụ. Mỗi nhiệm vụ cần classifier, input_fields và output_field."),
  "entities.ai.tasks.classifier": t("Tên bộ phân loại đã nạp, bắt buộc."),
  "entities.ai.tasks.input_fields": t("Bộ phân loại chỉ đọc trường text theo thứ tự khai báo."),
  "entities.ai.tasks.output_field": t("Trường choice đơn trị có tập lựa chọn khớp với tập nhãn của bộ phân loại. Không dùng trường cấp nhóm thành viên."),
  "entities.process": t("Quy trình của hồ sơ. Chọn family có sẵn rồi mở rộng, hoặc bỏ family và tự khai states và actions. Bỏ cả khối nếu loại hồ sơ chỉ là danh mục."),
  "entities.process.family": t("Mẫu quy trình có sẵn để bắt đầu: approval (duyệt), work_item (công việc xử lý), reservation (đặt chỗ). Bỏ trống thì phải tự khai states và actions."),
  "entities.process.handler": t("Vai xử lý: một vai (handler: AGENT) hoặc danh sách ([AGENT, LEAD]). Phải là vai đã khai ở roles và có quyền xem hồ sơ ở access."),
  "entities.process.initial": t("Trạng thái đầu tiên của hồ sơ. Mặc định là trạng thái khai đầu tiên, hoặc trạng thái đầu của mẫu quy trình."),
  "entities.process.states": t("Trạng thái của hồ sơ. Khai tên mới để thêm, khai tên của mẫu quy trình để đổi nhãn, đặt null để bỏ trạng thái của mẫu quy trình."),
  "entities.process.states.label": t("Tên hiển thị của trạng thái."),
  "entities.process.states.terminal": t("true nếu là trạng thái cuối: hồ sơ vào đó thì không đổi được nữa."),
  "entities.process.actions": t("Hành động chuyển hồ sơ giữa các trạng thái. Khai tên mới để thêm, khai tên của mẫu quy trình để ghi đè, đặt null để bỏ hành động của mẫu quy trình. withdraw là hành động rút lại của người nộp, chỉ cần khai from."),
  "entities.process.actions.label": t("Tên hiển thị của nút hành động; bỏ trống thì nút hiện mã hành động."),
  "entities.process.actions.from": t("Trạng thái xuất phát: một trạng thái hoặc danh sách trạng thái."),
  "entities.process.actions.to": t("Trạng thái đích."),
  "entities.process.actions.by": t("handler: vai xử lý thực hiện. owner: người nộp hồ sơ thực hiện."),
  "entities.process.actions.role": t("Giới hạn hành động cho một vai hoặc danh sách vai (chỉ với by: handler); không khai và không có approvals thì mọi vai ở handler đều làm được, kể cả hành động mặc định như từ chối và trả lại."),
  "entities.process.actions.needs_note": t("true nếu người thực hiện phải ghi lý do."),
  "entities.process.actions.when": t("Điều kiện để thực hiện hành động: một phép so sánh dạng trường toán_tử giá_trị, ví dụ amount > 5000000, hoặc nhiều phép nối bằng and, or, not và ngoặc, ví dụ amount > 5000000 and (kind == book or kind == pen). Toán tử: ==, !=, <, <=, >, >=; thứ tự chỉ cho trường number. Chỉ dùng cho hành động của người xử lý; mỗi trạng thái không cuối cần ít nhất một hành động ra không có điều kiện."),
  "entities.process.actions.by_field": t("Tên một trường kiểu user của hồ sơ: chỉ người ghi trong trường thực hiện hành động, và vẫn phải giữ vai trò của hành động. Trường trống, hoặc người đó không còn giữ vai trò, thì mọi người giữ vai trò thực hiện được. Chỉ dùng cho hành động của người xử lý; không đi cùng approvals."),
  "entities.process.actions.approvals": t("Các bên phải cùng đồng ý trước khi hồ sơ chuyển trạng thái: từ hai mục, mỗi mục là một vai trò hoặc field:tên_trường (trường kiểu user), ví dụ [ACCOUNTANT, field:manager]. Mỗi bên đồng ý bằng chính hành động này, một người chỉ đồng ý một lần; đủ các bên thì hồ sơ chuyển. Hành động khác của cùng trạng thái, như từ chối, có hiệu lực ngay và xóa các lượt đồng ý. Người khác đổi hồ sơ hoặc dòng của nó thì lượt đồng ý trước đó bị xóa và phải đồng ý lại."),
  "entities.process.actions.require": t("Trường bắt buộc điền trước khi thực hiện hành động: một trường hoặc danh sách trường; với trường file là phải đã đính tệp."),
  "entities.process.allow_self_decision": t("true nếu người tạo hồ sơ được tự xử lý hồ sơ của mình."),
  "entities.process.deadline": t("Thời gian vai xử lý có để xử lý, quá hạn thì bị đánh dấu. Số kèm m (phút), h (giờ) hoặc d (ngày), ví dụ 90m, 72h, 3d. Khi quy trình có calendar, m và h đếm giờ làm còn d là số ngày làm. Muốn hạn khác nhau theo mức thì ghi {by: trường lựa chọn, values: {giá trị: hạn}, otherwise: hạn cho phần còn lại}."),
  "entities.process.due_at": t("Trường datetime làm hạn ở một trạng thái chờ xử lý, dạng {in_use: ends_at}. Trường trống thì đếm theo deadline."),
  "entities.process.calendar": t("Tên một lịch đã khai ở calendars. Hạn xử lý chỉ đếm trong giờ làm của lịch và bỏ qua ngày nghỉ; không khai thì đếm liên tục. Hồ sơ đang xử lý giữ lịch cũ."),
  "entities.ui": t("Cách loại hồ sơ hiện trên màn hình: icon, menu, list, form và hints. Không khai thì giao diện dựng theo thứ tự các trường. Chỉ chọn trong những gì giao diện đã có, không đổi quyền."),
  "entities.ui.icon": t("Biểu tượng của loại hồ sơ trong menu, chọn trong danh sách có sẵn."),
  "entities.ui.menu": t("Chỗ của loại hồ sơ trong menu: group gom loại hồ sơ thành một nhóm, order là thứ tự."),
  "entities.ui.menu.group": t("Tên nhóm menu, dài 1 đến 40 ký tự."),
  "entities.ui.menu.order": t("Thứ tự trong menu, số nguyên từ 0 đến 9999."),
  "entities.ui.list": t("Danh sách hồ sơ: columns là các cột, sort là cột sắp xếp."),
  "entities.ui.list.columns": t("Các cột của danh sách, không trùng nhau: trường của loại hồ sơ, hoặc created_by (người tạo), created_at, updated_at; loại hồ sơ có quy trình thêm status và assignee."),
  "entities.ui.list.sort": t("Tên một cột, thêm dấu - ở đầu để sắp giảm dần. Không khai thì danh sách mở theo -id, hoặc -updated_at khi loại hồ sơ có quy trình."),
  "entities.ui.form": t("Form nhập hồ sơ: groups chia form thành nhóm có nhãn."),
  "entities.ui.form.groups": t("Các nhóm trường của form, theo thứ tự. Trường không nằm trong nhóm nào xếp vào nhóm cuối."),
  "entities.ui.form.groups.label": t("Nhãn của nhóm, dài 1 đến 60 ký tự."),
  "entities.ui.form.groups.fields": t("Các trường của nhóm; mỗi trường chỉ nằm trong một nhóm, và trường mã do hệ thống cấp không có ô nhập."),
  "entities.ui.hints": t("Dòng gợi ý dưới ô nhập của một trường: khóa là tên trường, giá trị là câu gợi ý dài 1 đến 200 ký tự."),
  "entities.documents": t("Các mẫu in của loại hồ sơ, tối đa 10; khóa là tên mẫu. Mỗi mẫu biến một hồ sơ thành một tệp PDF."),
  "entities.documents.label": t("Tên mẫu ở màn hình hồ sơ; không có chỗ trống {{tên}}."),
  "entities.documents.file": t("Tên tệp tải về, không kèm .pdf, tối đa 80 ký tự; có thể dùng chỗ trống {{tên}}."),
  "entities.documents.when": t("Một trạng thái hoặc danh sách trạng thái của quy trình mà hồ sơ phải đang ở thì mới in được; bỏ đi thì in ở mọi trạng thái."),
  "entities.documents.title": t("Dòng tiêu đề ở giữa đầu trang đầu; có thể dùng chỗ trống {{tên}}."),
  "entities.documents.body": t("Nội dung của mẫu: danh sách từ một đến 60 khối, mỗi khối có đúng một khóa trong heading, text, fields, lines, signatures."),
  "entities.documents.body.heading": t("Dòng tiêu đề đậm."),
  "entities.documents.body.text": t("Văn bản; mỗi dòng xuống dòng là một dòng của trang, dòng trống là một khoảng cách. Tối đa 2000 ký tự."),
  "entities.documents.body.fields": t("Bảng nhãn và giá trị cho từng trường được kể tên; giá trị rỗng in —."),
  "entities.documents.body.lines": t("Bảng các dòng của hồ sơ: hồ sơ con không có quy trình trỏ về loại này bằng owner_via."),
  "entities.documents.body.lines.entity": t("Mã loại hồ sơ con."),
  "entities.documents.body.lines.fields": t("Các trường của hồ sơ con làm cột, từ một đến tám."),
  "entities.documents.body.lines.total": t("Các cột số được cộng ở dòng Cộng cuối bảng; không tính cột đầu."),
  "entities.documents.body.signatures": t("Từ một đến bốn tiêu đề ký, đặt cạnh nhau trên một khoảng trống để ký."),
  calendars: t("Lịch làm việc, mỗi lịch một tên viết thường (chữ, số, gạch dưới). Quy trình gắn lịch bằng calendar."),
  "calendars.days": t("Các ngày làm trong tuần: mon, tue, wed, thu, fri, sat, sun. Cần ít nhất một ngày."),
  "calendars.hours": t("Giờ làm trong một ngày làm: danh sách khoảng HH:MM-HH:MM, ví dụ ['08:00-12:00', '13:30-17:30'] để có nghỉ trưa. Các khoảng không chồng nhau."),
  "calendars.holidays": t("Ngày nghỉ cố định theo dạng YYYY-MM-DD, ví dụ 2026-12-25; ngày đó không tính giờ làm dù rơi vào ngày làm."),
  "entities.process.editable_in": t("Các trạng thái người nộp được sửa hồ sơ và dòng của hồ sơ: một trạng thái hoặc danh sách, không phải trạng thái cuối. Ngoài đó người chỉ có quyền own của loại hồ sơ này bị từ chối, và người tạo hồ sơ cũng bị từ chối dù có quyền all, unit hoặc assigned, trừ khi quy trình khai allow_self_decision: true; người khác có các quyền đó vẫn sửa được. Bỏ khóa này thì người nộp sửa được đến khi hồ sơ đóng."),
  "entities.process.escalate": t("Báo thêm vai khác khi hồ sơ quá hạn mà chưa ai xử lý: danh sách các cấp {after: 24h, to: MANAGER, repeat: {every: 12h, times: 3}}, tối đa 5 cấp. Cần có deadline hoặc due_at."),
  "entities.process.escalate.after": t("Thời gian sau khi quá hạn thì cấp này báo lần đầu, ví dụ 24h."),
  "entities.process.escalate.to": t("Vai nhận báo: một vai hoặc danh sách vai, đã khai ở roles và có quyền all, read, unit hoặc assigned."),
  "entities.process.escalate.repeat": t("Nhắc lại: {every: 12h, times: 3}. Bỏ khóa này thì cấp chỉ báo một lần."),
  "entities.process.escalate.repeat.every": t("Khoảng cách giữa hai lần báo của cấp, ví dụ 12h."),
  "entities.process.escalate.repeat.times": t("Số lần báo của cấp, từ 1 đến 20, lần đầu tính vào."),
  "entities.process.auto_close": t("Tự đóng hồ sơ chờ người nộp: 7d (mẫu work_item) hoặc {after: 7d, action: <hành động của người nộp>}."),
  "entities.process.auto_close.after": t("Thời gian chờ, ví dụ 7d."),
  "entities.process.auto_close.action": t("Hành động của người nộp mà hệ thống thực hiện thay họ khi hết thời gian chờ."),
  "entities.process.booking": t("Chỉ với mẫu reservation: trường tài nguyên, thời gian bắt đầu, kết thúc và sức chứa. Lượt đặt vượt sức chứa bị từ chối; Vắng mặt chỉ bấm được từ giờ bắt đầu của lượt. Danh sách của loại hồ sơ này có thêm nút Lịch, ghi tên tài nguyên ở mỗi lượt."),
  "entities.process.booking.resource": t("Tên trường reference chỉ tài nguyên được đặt."),
  "entities.process.booking.starts": t("Tên trường datetime chỉ giờ bắt đầu."),
  "entities.process.booking.ends": t("Tên trường datetime chỉ giờ kết thúc."),
  "entities.process.booking.capacity": t("Số lượt được chạy cùng lúc trên một tài nguyên, mặc định 1."),
  "entities.process.after": t("Hành động hoàn tất: khóa là trạng thái cuối, giá trị là danh sách thao tác chạy khi hồ sơ đến đó."),
};

type Node = Record<string, unknown>;

// The schema with the help of each key as its description, so the editor shows it on hover and in
// the suggestions.
export function describeSchema(schema: Node): Node {
  const walk = (node: unknown, path: string): unknown => {
    if (node === null || typeof node !== "object" || Array.isArray(node)) return node;
    const copy: Node = { ...(node as Node) };
    const properties = copy.properties;
    if (properties && typeof properties === "object") {
      const next: Node = {};
      Object.entries(properties as Node).forEach(([key, child]) => {
        const childPath = path ? `${path}.${key}` : key;
        const walked = walk(child, childPath) as Node;
        const help = SCHEMA_HELP[childPath];
        next[key] = help && walked && typeof walked === "object" ? { ...walked, description: help } : walked;
      });
      copy.properties = next;
    }
    for (const key of ["items", "additionalProperties"] as const) {
      if (copy[key] && typeof copy[key] === "object") copy[key] = walk(copy[key], path);
    }
    for (const key of ["oneOf", "anyOf"] as const) {
      if (Array.isArray(copy[key])) copy[key] = (copy[key] as unknown[]).map((item) => walk(item, path));
    }
    return copy;
  };
  return walk(schema, "") as Node;
}
