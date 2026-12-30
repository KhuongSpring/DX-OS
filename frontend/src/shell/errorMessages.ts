// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { translateBackend } from "./backendMessages";
import { t } from "./t";

// Vietnamese text per backend errorCode. Codes without an entry show the backend message.
const ERROR_MESSAGES: Record<string, string> = {
  ERR_CONCURRENT_MODIFICATION: t("Hồ sơ vừa được thay đổi, hãy xem lại."),
  ERR_BAD_CREDENTIALS: t("Sai tên đăng nhập hoặc mật khẩu."),
  ERR_UNAUTHENTICATED: t("Phiên đăng nhập đã hết hạn, hãy đăng nhập lại."),
  ERR_FORBIDDEN: t("Bạn không đủ quyền thực hiện thao tác này."),
  ERR_TOO_MANY_REQUESTS: t("Bạn thao tác quá nhanh, vui lòng thử lại sau ít phút."),
  ERR_INTERNAL: t("Hệ thống gặp lỗi, vui lòng thử lại sau."),
  ERR_PAYLOAD_TOO_LARGE: t("Tệp vượt quá dung lượng cho phép, hãy chọn tệp nhỏ hơn."),
};

// Generic codes keep the backend detail after the Vietnamese summary.
const DETAILED_ERROR_MESSAGES: Record<string, string> = {
  ERR_VALIDATION: t("Dữ liệu gửi lên chưa hợp lệ."),
  ERR_NOT_FOUND: t("Không tìm thấy dữ liệu yêu cầu."),
  ERR_INVALID_STATE: t("Thao tác không phù hợp với trạng thái hiện tại của bản ghi."),
  ERR_BAD_REQUEST: t("Yêu cầu không hợp lệ."),
};

// Vietnamese text per data.reason, the stable code of a refused action (403 and 409), so the text does
// not depend on how the backend words its message.
const REASON_MESSAGES: Record<string, string> = {
  KEPT_BY_PROCESS: t("Hồ sơ có quy trình được giữ lại; người nộp rút lại thay vì xóa"),
  HANDLER_ONLY: t("Chỉ vai xử lý của quy trình mới được thực hiện thao tác này"),
  OWNER_ONLY: t("Chỉ người nộp hồ sơ mới được thực hiện thao tác này"),
  FIELD_ROLE_ONLY: t("Trường này chỉ do vai được chỉ định điền"),
  FILE_ADDER_ONLY: t("Chỉ người đã thêm tệp mới gỡ được tệp"),
  STILL_REFERENCED: t("Vẫn còn hồ sơ khác tham chiếu tới hồ sơ này"),
  PARENT_OUT_OF_REACH: t("Hồ sơ cha nằm ngoài phạm vi của bạn"),
  SELF_DECISION: t("Người tạo hồ sơ không được tự xử lý hồ sơ của mình"),
  WRONG_STATE: t("Hồ sơ không thực hiện được thao tác này ở trạng thái hiện tại"),
  CONDITION_NOT_MET: t("Hồ sơ chưa đạt điều kiện của hành động này"),
  NOT_STARTED: t("Lượt đặt chưa tới giờ bắt đầu"),
  ASSIGNED_TO_OTHER: t("Hồ sơ đang được giao cho người khác"),
  ALREADY_APPROVED: t("Bạn đã đồng ý với hành động này rồi"),
  NOT_A_PARTY: t("Bạn không thuộc bên nào mà hành động này còn chờ"),
  NOT_DESIGNATED: t("Chỉ người được ghi trong hồ sơ mới được thực hiện thao tác này"),
  CHECK_UNAVAILABLE: t("Chưa hỏi được dịch vụ kiểm tra, vui lòng thử lại sau"),
  DOCUMENT_NOT_AVAILABLE: t("Chưa in được giấy này ở trạng thái hiện tại của hồ sơ"),
  MODEL_RETIRED: t("Mô hình đã ngừng dùng, liên hệ quản trị viên để mở lại."),
  MODEL_VERSION_CHANGED: t("Mô hình vừa được đổi, hãy tải lại trang rồi thử lại"),
  RECORD_CLOSED: t("Hồ sơ đã đóng, không thay đổi được"),
  RECORD_LOCKED: t("Hồ sơ đã qua bước cho sửa, người nộp không sửa được nữa"),
  SLOT_TAKEN: t("Tài nguyên đã có người đặt trong khung giờ này"),
  STATUS_BY_PROCESS_ONLY: t("Trạng thái chỉ đổi qua quy trình"),
  UNIT_OUT_OF_REACH: t("Đơn vị nằm ngoài phạm vi của bạn"),
  DRAFT_CLOSED: t("Bản nháp đã được áp dụng hoặc đã bỏ"),
  DRAFT_CHANGED: t("Bản nháp vừa được sửa, hãy xem lại bản mới"),
  DRAFT_STALE: t("Mô hình đã đổi sau khi bản nháp được soạn; hãy đối chiếu và lưu lại bản nháp"),
  DRAFT_BUSY: t("Bản nháp đang được sửa hoặc áp dụng, hãy thử lại"),
  PREPARATION_USED: t("Việc Agent soạn sẵn này đã được gửi rồi"),
  PREPARATION_FOR_ANOTHER: t("Việc Agent soạn sẵn này dành cho hồ sơ hoặc bước khác"),
  NOT_ASSIGNER: t("Vai của bạn không được giao hồ sơ này"),
  CANNOT_CREATE: t("Vai của bạn không được tạo hồ sơ này"),
  NO_ROLE_FOR_ENTITY: t("Vai của bạn không truy cập được loại hồ sơ này"),
  READ_ONLY: t("Vai của bạn chỉ được xem loại hồ sơ này"),
};

// A reason whose message names a role, an action, a state or a condition; the translated message says
// more than the reason, so it is used when the translator knows it.
const REASONS_WITH_DETAIL = new Set(["HANDLER_ONLY", "OWNER_ONLY", "PARENT_OUT_OF_REACH", "WRONG_STATE", "CONDITION_NOT_MET", "FIELD_ROLE_ONLY"]);

export function registerErrorMessages(messages: Record<string, string>) {
  Object.assign(ERROR_MESSAGES, messages);
}

// Replies that carry no backend message (the gateway answers 429 in plain text) get a Vietnamese text per status.
export function statusMessageFor(status: number): string {
  return status === 429 ? t("Bạn thao tác quá nhanh, vui lòng thử lại sau ít phút.") : t("Lỗi HTTP {status}", { status });
}

export function errorMessageFor(errorCode: string | undefined, backendMessage: string, reason?: string): string {
  const translated = translateBackend(backendMessage);
  const byReason = reason ? REASON_MESSAGES[reason] : undefined;
  if (byReason && !(REASONS_WITH_DETAIL.has(reason ?? "") && translated !== backendMessage)) return byReason;
  if (!errorCode) return translated;
  if (ERROR_MESSAGES[errorCode]) return ERROR_MESSAGES[errorCode];
  // A message the translator knows already says what went wrong; any other keeps the summary of its kind.
  if (translated !== backendMessage) return translated;
  const summary = DETAILED_ERROR_MESSAGES[errorCode];
  return summary ? `${summary} (${backendMessage})` : backendMessage;
}
