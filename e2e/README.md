# Kiểm tự động trên stack đang chạy

- `api/`: các script Python `check_*.py` kiểm API, phục hồi, hồ sơ, đổi mô hình, quy trình, đặt chỗ, sự kiện, tài liệu in, người dùng, cổng, dòng lệnh, soạn mô hình (quyền của dịch vụ soạn, bản nháp, Agent, hội thoại), Agent đọc hồ sơ và kịch bản trình diễn, cùng `kc.py` giữ các hàm dùng chung; `eval_authoring.py` đo bộ đề mẫu soạn mô hình với một dịch vụ AI thật.
  `load_test.py` và `load_override.yml` đo tải; thứ tự chạy và cách dùng ở [`docs/04_operate/TESTING.md`](../docs/04_operate/TESTING.md).
- `fixtures/invalid-models/`: tệp mô hình sai mẫu mà các script đó gửi lên để kiểm lỗi.
- `web/`: dự án Playwright kiểm giao diện web (`tests/`, kèm `helpers/case.py` dựng dữ liệu), mô tả dưới đây.

## Kiểm giao diện trên trình duyệt

Bài kiểm Playwright của bảng điều khiển, chạy trên một stack đang chạy.
`web/tests/console.spec.ts` đăng nhập bằng tài khoản `ui_admin`, dùng một mẫu trong thư viện mẫu, xem kế hoạch, áp dụng, thấy mô hình chạy và đi qua các mục quản trị của bảng điều khiển.
`web/tests/edit-record.spec.ts` áp dụng mẫu Ghi chú, cấp cho `ui_admin` vai `notes/EDITOR` qua `kc.py`, tạo một hồ sơ rồi sửa nó trên form; yêu cầu lưu phải trả 200 và không mang `webUrl` hay khóa nào khác ngoài các trường của mô hình.
Bài này cần `python3` và `deploy/.env` ở thư mục gốc repository, cùng `KEYCLOAK_ADMIN_CONSOLE=true` như bước tạo tài khoản ở dưới.
`web/tests/console-draft.spec.ts` viết một bản đang soạn ở trình soạn rồi dùng một mẫu: hộp thoại "Thay bản đang soạn?" hiện ra, Hủy giữ nguyên bản đang soạn và trang hiện tại, Thay thế mở mẫu; chưa viết gì thì mở ngay, không hỏi.
Bài này còn kiểm bản đang soạn còn nguyên sau khi sang Hộp việc, và trình duyệt hỏi trước khi tải lại trang.
`web/tests/session-over.spec.ts` cho token hết hạn và máy chủ từ chối gia hạn khi trình soạn còn phần chưa lưu: hộp thoại mời đăng nhập lại hiện ra, đăng nhập ở cửa sổ riêng xong thì trang vừa bấm mở ra và phần đang soạn còn nguyên.
`web/tests/phone.spec.ts` chạy ở cỡ điện thoại 390 px và kiểm bảng điều khiển cùng hộp việc không rộng hơn màn hình.
`web/tests/stale-decision.spec.ts` có năm ca: cán bộ mở một hồ sơ Một cửa, hồ sơ (hoặc mô hình) bị đổi ở nơi khác, rồi cán bộ bấm Duyệt, Nhận việc hoặc Duyệt hàng loạt; bốn ca chặn luồng sự kiện để trang không tự đọc lại, ca còn lại để trang tự đọc bản mới trong lúc cán bộ gõ lý do từ chối.
Mỗi ca kiểm quyết định không được nhận, màn hình báo hồ sơ vừa đổi (hoặc mô hình vừa đổi thì báo tải lại trang) và hồ sơ hiện nội dung mới; ca gõ lý do kiểm thêm lý do còn nguyên khi mở lại.
Bài này gọi `web/helpers/case.py` để áp dụng mẫu Một cửa nếu chưa có, tạo hai tài khoản `stu1` và `off1`, tạo hồ sơ, sửa hồ sơ và áp dụng một phiên bản mới của mô hình; cần `python3` và `deploy/.env` ở thư mục gốc repository, cùng `KEYCLOAK_ADMIN_CONSOLE=true` như bước tạo tài khoản ở dưới.
`web/tests/live-record.spec.ts` có hai ca trên một hồ sơ cần hai bên đồng ý, mở bằng tài khoản của một bên: bên kia đồng ý qua API thì trang đang mở tự hiện lượt đồng ý và dòng lịch sử của nó; lượt đọc hồ sơ bị trả `429` lúc đang gõ ghi chú thì trang báo chưa đọc lại được, nút Thử lại đọc được hồ sơ và ghi chú còn nguyên khi mở lại hành động.
Bài này gọi `web/helpers/case.py` để áp dụng mô hình nhỏ `pair` nếu chưa có và tạo hai tài khoản `acc1` và `dir1`.
`web/tests/reporting.spec.ts` có hai ca: bảng theo trạng thái của danh sách Hồ sơ (cột có tổng số và mười thẻ, "Xem cả N hồ sơ" mở danh sách đã lọc, tải lại vẫn ở chế độ bảng, không có nút Cột hay Xuất CSV) và thẻ thời gian trung bình ở từng trạng thái của trang Thống kê; bài gọi `web/helpers/case.py fill` để có thêm mười hai hồ sơ.
`web/tests/assistant.spec.ts` có hai ca của trợ lý nghiệp vụ: đề xuất chỉ được ghi vào Core sau khi chủ đề xuất xác nhận, và xác nhận giá trị hồ sơ đã có thì không đổi gì.
Hai ca cần stack ở chế độ full và một hồ sơ do người chạy chọn, nên tự bỏ qua khi không đặt `E2E_ASSISTANT_RECORD_PATH` hay `E2E_ASSISTANT_UNCHANGED_RECORD_PATH`; CI không đặt hai biến này.

### Chạy

Cần một stack rỗng đã lên (xem [`docs/04_operate/TESTING.md`](../docs/04_operate/TESTING.md), mục 3) và tài khoản `ui_admin` vai `ADMIN`:

```bash
python3 -c "import sys; sys.path.insert(0, 'e2e/api'); import kc; kc.ensure_user('ui_admin', ['ADMIN'])"
cd e2e/web
npm ci
npx playwright install chromium
npx playwright test
```

### Cấu hình

| Biến | Mặc định | Ý nghĩa |
|---|---|---|
| `DXOS_BASE_URL` | `http://localhost:9080` | Địa chỉ gateway của stack cần kiểm |
| `E2E_USER` | `ui_admin` | Tài khoản đăng nhập |
| `E2E_PASSWORD` | mật khẩu thử của `e2e/api/kc.py` | Mật khẩu của tài khoản đó |
| `E2E_ASSISTANT_USER` | `business-demo` | Tài khoản của bài trợ lý |
| `E2E_ASSISTANT_RECORD_PATH` | không đặt | Đường dẫn hồ sơ mà đề xuất khác giá trị hiện tại; không đặt thì ca này bỏ qua |
| `E2E_ASSISTANT_UNCHANGED_RECORD_PATH` | không đặt | Đường dẫn hồ sơ mà đề xuất trùng giá trị hiện tại; không đặt thì ca này bỏ qua |

### Kết quả

- `web/screenshots/`: ảnh chụp từng bước.
- `web/test-results/`: vết của bài hỏng.
- Cả hai thư mục không vào git.

CI chạy bài này ở job `Test in a browser` của workflow `Platform`, trên stack dựng từ commit đang kiểm.
