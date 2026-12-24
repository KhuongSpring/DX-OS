// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import YAML from "yaml";
import { t } from "../shell/t";

// The names the backend uses for what a plan changes, what a step does and how a run ended, in the language of the interface.
export const FAMILY_LABEL: Record<string, string> = {
  approval: t("Chuỗi duyệt"),
  work_item: t("Công việc cần xử lý"),
  reservation: t("Chiếm dụng theo thời gian"),
  custom: t("Tự khai báo"),
  none: t("Không có quy trình"),
};

export const CHANGE_KIND: Record<string, string> = {
  ADD_ROLE: t("Thêm vai"),
  ADD_UNIT: t("Thêm đơn vị"),
  SHARE_UNIT: t("Dùng chung đơn vị đã có ở mô hình khác"),
  UNIT_LABEL_KEPT: t("Giữ nhãn đơn vị đã có"),
  ADD_ENTITY: t("Thêm loại hồ sơ"),
  DROP_ENTITY: t("Xóa loại hồ sơ"),
  ADD_FIELD: t("Thêm trường"),
  DROP_FIELD: t("Xóa trường"),
  RENAME_FIELD: t("Đổi tên trường"),
  ADD_REQUIRED: t("Đặt bắt buộc nhập"),
  DROP_REQUIRED: t("Bỏ bắt buộc nhập"),
  ADD_UNIQUE: t("Đặt không trùng"),
  ADD_UNIQUE_KEY: t("Đặt khóa không trùng ghép nhiều trường"),
  DROP_UNIQUE_KEY: t("Bỏ khóa không trùng ghép nhiều trường"),
  DROP_UNIQUE: t("Bỏ không trùng"),
  CHANGE_OPTIONS: t("Đổi danh sách lựa chọn"),
  CHANGE_LABEL: t("Đổi nhãn hiển thị"),
  CHANGE_AI_TASKS: t("Đổi nhiệm vụ trợ lý nghiệp vụ"),
  CHANGE_DEFAULT: t("Đổi giá trị mặc định"),
  CHANGE_FORMAT: t("Đổi định dạng mã"),
  CHANGE_MIN: t("Đổi giá trị nhỏ nhất"),
  DROP_MIN: t("Bỏ giá trị nhỏ nhất"),
  CHANGE_MAX: t("Đổi giá trị lớn nhất"),
  DROP_MAX: t("Bỏ giá trị lớn nhất"),
  CHANGE_PATTERN: t("Đổi mẫu chuỗi"),
  DROP_PATTERN: t("Bỏ mẫu chuỗi"),
  CHANGE_REQUIRED_WHEN: t("Đổi điều kiện bắt buộc nhập"),
  DROP_REQUIRED_WHEN: t("Bỏ điều kiện bắt buộc nhập"),
  CHANGE_VALID_WHEN: t("Đổi điều kiện hợp lệ"),
  DROP_VALID_WHEN: t("Bỏ điều kiện hợp lệ"),
  CHANGE_FORMULA: t("Đổi công thức tự tính"),
  DROP_FORMULA: t("Bỏ công thức tự tính"),
  CHANGE_ROLLUP: t("Đổi cách tự cộng từ các dòng"),
  DROP_ROLLUP: t("Bỏ cách tự cộng từ các dòng"),
  CHANGE_COPY: t("Đổi nguồn chép giá trị"),
  DROP_COPY: t("Bỏ nguồn chép giá trị"),
  CHANGE_FILLED_BY: t("Đổi vai điền trường"),
  DROP_FILLED_BY: t("Mở trường cho mọi vai điền"),
  CHANGE_FROM_MY_UNITS: t("Trường đơn vị chỉ nhận đơn vị của người nộp"),
  DROP_FROM_MY_UNITS: t("Trường đơn vị nhận mọi đơn vị trở lại"),
  CHANGE_UI: t("Đổi cách hiển thị của loại hồ sơ"),
  CHANGE_DOCUMENTS: t("Đổi tài liệu in"),
  GRANT_ACCESS: t("Cấp quyền truy cập cho vai"),
  REVOKE_ACCESS: t("Thu hồi quyền truy cập của vai"),
  WIDEN_ACCESS: t("Mở rộng quyền truy cập"),
  NARROW_ACCESS: t("Thu hẹp quyền truy cập"),
  CHANGE_ACCESS: t("Đổi quyền truy cập"),
  CHANGE_OWNER_VIA: t("Đổi chủ sở hữu theo bản ghi cha"),
  CHANGE_AFTER_CLOSE: t("Đổi việc thêm hồ sơ con sau khi hồ sơ cha đóng"),
  ADD_PROCESS: t("Thêm quy trình"),
  DROP_PROCESS: t("Bỏ quy trình"),
  CHANGE_HANDLER: t("Đổi vai xử lý"),
  CHANGE_EDITABLE_IN: t("Đổi các trạng thái người nộp được sửa hồ sơ"),
  CHANGE_FLOW: t("Đổi trạng thái hoặc hành động của quy trình"),
  CHANGE_ACTIONS: t("Đổi nhãn, vai hoặc trường bắt buộc của hành động"),
  CHANGE_SELF_DECISION: t("Đổi quyền tự quyết định"),
  CHANGE_COMPLETION: t("Đổi hành động hoàn tất"),
  CHANGE_BOOKING: t("Đổi khối đặt chỗ"),
  CHANGE_DEADLINE: t("Đổi hạn xử lý"),
  CHANGE_CALENDAR: t("Đổi lịch làm việc của quy trình"),
  CHANGE_ESCALATION: t("Đổi các cấp báo leo thang khi quá hạn"),
  CHANGE_AUTO_CLOSE: t("Đổi thời gian tự đóng hồ sơ"),
  REPAIR_SCHEMA: t("Sửa lại nơi lưu dữ liệu cho khớp tệp"),
  REPAIR_CLIENT: t("Khôi phục phần đăng nhập của mô hình"),
  REPAIR_ROLE: t("Tạo lại vai còn thiếu"),
  REPAIR_UNIT: t("Tạo lại nhóm đơn vị còn thiếu"),
};

export const RULE: Record<string, string> = {
  REQUIRED: t("bắt buộc nhập"),
  NEW_REQUIRED: t("trường mới bắt buộc nhập"),
  UNIQUE: t("không được trùng"),
  UNIQUE_KEY: t("không được trùng khi ghép các trường"),
  OPTIONS: t("chỉ nhận các lựa chọn mới"),
  REQUIRED_WHEN: t("bắt buộc nhập có điều kiện"),
  VALID_WHEN: t("không thỏa điều kiện hợp lệ"),
  ELEMENTS: t("chỉ nhận các lựa chọn mới"),
  MIN: t("giá trị nhỏ nhất"),
  MAX: t("giá trị lớn nhất"),
  PATTERN: t("mẫu chuỗi"),
};

export const STEP_KIND: Record<string, string> = {
  CHANGE_SCHEMA: t("Đổi cấu trúc lưu dữ liệu"),
  ENSURE_CLIENT: t("Chuẩn bị phần đăng nhập cho mô hình"),
  ENSURE_ROLE: t("Tạo vai của mô hình"),
  DROP_FILES: t("Xóa tệp đính kèm của loại hồ sơ"),
  ENSURE_UNIT: t("Tạo nhóm đơn vị"),
  DEPLOY_PROCESS: t("Nạp quy trình riêng của mô hình"),
  UNDEPLOY_PROCESS: t("Gỡ quy trình riêng của mô hình"),
  SAVE_VERSION: t("Lưu phiên bản mô hình"),
  RENAME_FIELD: t("Đổi tên trường, giữ nguyên dữ liệu"),
  DROP_SCHEMA: t("Xóa vĩnh viễn toàn bộ dữ liệu của mô hình"),
  DROP_CLIENT: t("Xóa các vai của mô hình, người đang giữ vai mất quyền"),
  RECORD_FLOORS: t("Ghi nhớ số hồ sơ và phiên bản đã dùng"),
  DELETE_APP_CLIENTS: t("Xóa các ứng dụng ngoài của mô hình"),
  ARCHIVE_VERSIONS: t("Chuyển các phiên bản đã lưu vào kho lưu trữ"),
  CLOSE_BOOKKEEPING: t("Đóng bản nháp và bỏ liên kết dự án của mô hình"),
  RESTORE_IDS: t("Đặt số hồ sơ tiếp theo sau số đã dùng"),
};

export const RUN_STATUS: Record<string, string> = {
  running: t("Đang chạy"),
  done: t("Xong"),
  failed: t("Lỗi"),
  applied: t("Đã áp dụng"),
  unchanged: t("Không đổi"),
  retired: t("Đã ngừng"),
  reopened: t("Đã mở lại"),
  removed: t("Đã gỡ"),
};

export const label = (map: Record<string, string>, key: string) => map[key] ?? key;

export interface ModelSummary {
  entities: { name: string; label: string; family: string }[];
  roles: number;
  units: number;
}

// Reads what a model file declares, to show it on a card; a file that does not parse has no summary.
export function summarize(content: string): ModelSummary | null {
  try {
    const value = YAML.parse(content) as {
      roles?: unknown[];
      units?: unknown[];
      entities?: Record<string, { label?: string; process?: { family?: string } }>;
    };
    return {
      entities: Object.entries(value.entities ?? {}).map(([name, entity]) => ({
        name,
        label: entity?.label ?? name,
        family: entity?.process?.family ?? "none",
      })),
      roles: value.roles?.length ?? 0,
      units: value.units?.length ?? 0,
    };
  } catch {
    return null;
  }
}
