// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { describe, expect, it } from "vitest";
import { translateBackend, translateData } from "./backendMessages";
import { errorMessageFor, registerErrorMessages, statusMessageFor } from "./errorMessages";

describe("messages of the backend", () => {
  it("keeps the English text for another language and an unknown message", () => {
    expect(translateBackend("Something new", "en")).toBe("Something new");
    expect(translateBackend("Something new")).toBe("Something new");
    expect(translateBackend("")).toBe("");
    expect(translateBackend("a new problem; another one")).toBe("a new problem; another one");
  });

  it("translates the position of a problem in a model file", () => {
    expect(translateBackend("line 3, column 5: Something new")).toBe("dòng 3, cột 5: Something new");
  });

  it("translates the reasons the account service gives for a refused input", () => {
    expect(translateBackend("username: contains characters that are not allowed")).toBe("username: Có ký tự không được phép");
    expect(translateBackend("email: is not a valid email address")).toBe("email: Không phải địa chỉ email hợp lệ");
    expect(translateBackend("username: must have between 3 and 255 characters")).toBe("username: Phải có từ 3 đến 255 ký tự");
    expect(translateBackend("temporaryPassword: does not meet the password policy: minimum length 8")).toBe(
      "temporaryPassword: Không đạt chính sách mật khẩu: minimum length 8",
    );
  });

  it("translates a problem of a file that extends a template, with the note about its line", () => {
    const note = "(line numbers are those of the file merged with template notes, shown by POST /api/v1/models/merge)";
    const noteVi = "(số dòng tính theo tệp đã ghép với mẫu notes, xem bằng POST /api/v1/models/merge)";
    expect(translateBackend(`line 14, column 21: unknown type nope, use text, number, date, file or code ${note}`)).toBe(
      `dòng 14, cột 21: Kiểu nope không có, hãy dùng text, number, date, file hoặc code ${noteVi}`,
    );
    expect(translateBackend(`Something new ${note}`)).toBe(`Something new ${noteVi}`);
    expect(translateBackend(`Something new ${note}`, "en")).toBe(`Something new ${note}`);
  });

  it("translates why a step of a scenario failed, with the message of its call", () => {
    expect(translateBackend("criterion $statusCode == 403 is false, the answer was 503: The check of approve could not be asked")).toBe(
      "Điều kiện $statusCode == 403 không đúng, câu trả lời là 503: Chưa hỏi được dịch vụ kiểm tra của hành động approve",
    );
    expect(translateBackend("answered 404")).toBe("Câu trả lời là 404");
  });

  it("translates lists and the fields of a form, and leaves other values", () => {
    expect(translateData(["Something new", 2])).toEqual(["Something new", 2]);
    expect(translateData({ title: "Something new", rows: 2 })).toEqual({ title: "Something new", rows: 2 });
    expect(translateData(null)).toBeNull();
  });

  it("prefers a registered message of an error code", () => {
    registerErrorMessages({ ERR_TEST: "Thông báo thử" });
    expect(errorMessageFor("ERR_TEST", "raw")).toBe("Thông báo thử");
    expect(errorMessageFor(undefined, "raw")).toBe("raw");
    expect(errorMessageFor("ERR_UNKNOWN", "raw")).toBe("raw");
    expect(statusMessageFor(500)).toContain("500");
  });
});
