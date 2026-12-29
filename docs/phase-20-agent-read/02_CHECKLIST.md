# Checklist: Phase 20

Ký hiệu: `[ ]` chưa làm, `[~]` đang làm, `[x]` xong, `[-]` bỏ (ghi lý do).
Mã dòng: `WP20-{xx}-{lớp}-{nn}`; dòng BE ghi module trong ngoặc vuông.

## WP20-01: Kiểm trước

Kết quả đầu ra: bốn giả định G1 đến G4 có kết quả ghi trong plan.

- [x] WP20-01-DOC-01 Viết plan của hai phase.
- [x] WP20-01-INFRA-01 G1: đổi token qua client thứ hai, và sau khi thu hồi phiên.
- [x] WP20-01-INFRA-02 G2: vai của hai mô hình, nhóm đơn vị, không có `ADMIN`, API tài khoản từ chối.
- [x] WP20-01-INFRA-03 G3: phiên đã nối phải đồng ý lại khi thêm phạm vi.
- [x] WP20-01-INFRA-04 G4: nối từ máy khác qua HTTPS.

## WP20-02: Công tắc trong tệp mô hình

Kết quả đầu ra: bật và tắt được từng loại hồ sơ, kế hoạch nêu rõ.

- [x] WP20-02-DOC-01 `MODEL.md`: khóa `ai.agents`.
- [x] WP20-02-BE-01 [dx-model] Đọc khóa, lỗi theo dòng và cột, JSON Schema.
- [x] WP20-02-BE-02 [dx-engine] Loại thay đổi trong kế hoạch, dữ kiện cho màn xem lại, nhắc loại được trỏ tới mà chưa bật.
- [x] WP20-02-BE-03 [dx-model] Từ chối `ai.agents` ở dòng con.
- [x] WP20-02-FE-01 Công tắc trong trình soạn, chú thích, chữ hai ngôn ngữ.
- [x] WP20-02-TEST-01 Case T20-01, T20-02.

## WP20-03: Cửa đọc của Agent ở lõi

Kết quả đầu ra: token của cửa Agent chỉ đọc được loại hồ sơ đã bật, trong quyền của người chủ.

- [x] WP20-03-DOC-01 `API.md` và Swagger: cửa Agent gọi được gì, API "làm được gì, còn thiếu gì".
- [x] WP20-03-BE-01 [dx-core] `UserContext` cho biết client của token.
- [x] WP20-03-BE-02 [dx-engine] Danh sách API của cửa Agent.
- [x] WP20-03-BE-03 [dx-engine] Chặn loại hồ sơ chưa bật ở `DataService.access`; dòng con theo hồ sơ cha.
- [x] WP20-03-BE-04 [dx-engine] `GET …/{id}/actions`.
- [x] WP20-03-BE-05 [dx-engine] Dòng nhật ký `AGENT_READ`.
- [x] WP20-03-BE-06 [dx-engine] Mô tả loại hồ sơ cho biết có mở cho Agent không.
- [x] WP20-03-BE-07 [dx-core] Đếm lượt gọi của cửa Agent riêng.
- [x] WP20-03-BE-08 [dx-core] Tham số bỏ qua một loại hành động ở API nhật ký.
- [-] WP20-03-FE-01 Màn nhật ký ẩn `AGENT_READ`: bỏ, vì web không có màn nhật ký chung; màn giám sát không tính các dòng này vào thao tác quản trị.
- [x] WP20-03-TEST-01 Case T20-03 đến T20-08.

## WP20-04: Công cụ đọc hồ sơ

Kết quả đầu ra: Agent của nhân viên gọi đủ bảy công cụ trên hai mô hình khác nhau.

- [x] WP20-04-DOC-01 `authoring/README.md`: hai nhóm công cụ, ai thấy nhóm nào.
- [x] WP20-04-INFRA-01 Client đổi token cho hồ sơ có phạm vi `profile`, thử lại G2, phạm vi đồng ý của `dxos-agent`, đồng bộ khi cập nhật bản đã cài.
- [x] WP20-04-BE-01 [authoring] Nhận người không phải `ADMIN`, chọn nhóm công cụ theo người gọi.
- [x] WP20-04-BE-02 [authoring] Bảy công cụ, giới hạn dung lượng, đường dẫn tới hồ sơ trên web.
- [x] WP20-04-BE-03 [authoring] Hướng dẫn gửi kèm cho Agent.
- [x] WP20-04-TEST-01 Case T20-09 đến T20-13, T20-18.

## WP20-05: Nhân viên nối Agent từ máy của mình

Kết quả đầu ra: nhân viên tự nối từ máy khác và tự ngắt.

- [x] WP20-05-DOC-01 `OPERATIONS.md`: nối Agent của nhân viên, tra `AGENT_READ`.
- [x] WP20-05-FE-01 Trang "Agent của tôi" cho mọi người đăng nhập.
- [x] WP20-05-FE-02 Trạng thái cần HTTPS, chưa có loại nào bật, dịch vụ chưa chạy.
- [x] WP20-05-BE-01 [authoring] Giới hạn lượt gọi theo người.
- [x] WP20-05-INFRA-01 Giới hạn theo địa chỉ của route `/mcp`.
- [~] WP20-05-TEST-01 Case T20-14 đến T20-17; còn T20-14 do user thử.

## WP20-06: Tài liệu

Kết quả đầu ra: người chưa biết dự án bật và nối được theo tài liệu.

- [x] WP20-06-DOC-01 Các tài liệu ở mục 9 của [`00_OVERVIEW.md`](./00_OVERVIEW.md).
- [x] WP20-06-DOC-02 Hướng dẫn người xử lý và người nộp: dùng Agent của bạn.
- [x] WP20-06-TEST-01 Script kiểm cửa Agent trong `e2e/api/` vào CI.

## Đóng phase

- [x] `./mvnw spotless:check` và `./mvnw compile` đạt cho toàn bộ module, `npx tsc --noEmit` đạt cho web và `authoring/`, và đã đọc lại diff.
- [x] Comment mới trong diff ngắn, chỉ nêu hành vi hiện tại, bằng tiếng Anh, không có nhãn phase.
- [x] Swagger khớp code, `@Operation` bằng tiếng Anh.
- [ ] `deploy/.env.example` chạy được trên clone sạch (CI chạy); mô hình có và không có `ai.agents` áp dụng được vào hệ thống rỗng.
- [x] `dx-model` không phụ thuộc module nào, `dx-core` không phụ thuộc `dx-engine`, mã lõi và `authoring/` không chứa tên thực thể, vai hay luồng của một lĩnh vực.
- [x] Không có secret, mật khẩu hay dữ liệu thật trong diff.
- [x] Giao diện mới đã xem trên web bằng tài khoản nhân viên và quản trị viên, cả tiếng Việt và tiếng Anh.
- [ ] CI của pull request vào `Khuong/main` xanh.
- [x] Mọi tiêu chí ở `00_OVERVIEW.md` mục 6 đã đạt và có bằng chứng.
- [x] Đọc lại plan phase 21 theo những gì học được ở phase này.
