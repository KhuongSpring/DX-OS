# Web (React, Vite)

Giao diện web của DX-OS.
Web đăng nhập OIDC qua Keycloak và dựng mọi màn hình từ metadata của lõi bằng react-admin: hộp việc, danh sách, biểu mẫu, chi tiết, hành động của quy trình, tệp đính kèm, chế độ xem lịch (kéo một lượt để đổi giờ), bảng điều khiển của người triển khai (`/console`), giao việc và dòng lịch sử.
Cửa sổ hẹp hơn 1024 px tự thu gọn menu bên trái; người dùng vẫn mở lại được.
Hộp việc đổi từ bảng sang danh sách thẻ khi cửa sổ hẹp hơn 900 px.

## Cấu trúc

| Đường dẫn | Nội dung |
|---|---|
| `src/App.tsx` | Đăng nhập OIDC, xử lý callback, đăng xuất một lần |
| `src/shell/` | `auth` (OIDC), `api` (gọi backend, bóc `ApiResponse`), `errorMessages` và `backendMessages` (thông báo của backend bằng tiếng Việt), `liveChanges` (luồng sự kiện báo hồ sơ đổi để màn hình tải lại), `locale`, `i18n` và `viMessages` (chữ của react-admin), `theme` (sáng và tối), `format`, `PageHeader`, `back` (nút Quay lại và địa chỉ giữ tìm kiếm của danh sách) |
| `src/admin/` | Ứng dụng react-admin: đọc metadata, `dataProvider`, `authProvider`, màn hình dựng theo loại hồ sơ (danh sách có chọn cột và truy vấn đã lưu, chi tiết, biểu mẫu), hộp việc, lịch |
| `src/assistant/` | Trợ lý nghiệp vụ: trang trợ lý, gợi ý giá trị trường ở hồ sơ và đánh dấu hồ sơ cần xem lại ở hộp việc |
| `src/agents/` | Trang Agent của tôi: lệnh nối, loại hồ sơ Agent đọc được, phiên đang mở; bảng phiên dùng chung với bảng điều khiển |
| `src/shell/HelpButton.tsx` | Dấu "?" ở thanh trên: ngăn hướng dẫn ngắn kèm liên kết tới trang tài liệu (`docsUrl.ts` đọc địa chỉ từ `/config.json`) |
| `src/console/` | Bảng điều khiển của người triển khai: mô hình đang chạy (kèm tiếp tục hoặc hủy bỏ lần áp dụng dừng giữa chừng), mẫu có sẵn, trình soạn và kế hoạch, soạn bằng lời, xem lại và áp dụng bản nháp mô hình, kết nối Agent, hàng đợi sự kiện, sơ đồ quy trình, người dùng (vai, đơn vị, tạo, khóa, mật khẩu, lịch sử thay đổi), nhãn tiếng Việt của kế hoạch (`labels`) |

## Ngôn ngữ

Giao diện có tiếng Việt và tiếng Anh, chọn bằng nút VI và EN.
Trang đăng nhập Keycloak theo ngôn ngữ đang chọn (`ui_locales`).
Lựa chọn nằm ở `localStorage` với khóa `dxos.locale` và được portal đọc chung; đổi ngôn ngữ thì tải lại trang.
Khi bảng điều khiển còn phần đang soạn chưa lưu, nút hỏi xác nhận trước khi tải lại; đăng xuất cũng vậy, còn tải lại hoặc đóng tab thì trình duyệt hỏi (`shell/unsavedWork.ts`).
Hết phiên đăng nhập thì trang giữ nguyên và mời đăng nhập lại (`shell/SignInAgain.tsx`); mã gọi API lấy token qua `getToken` hoặc `withToken` của `shell/auth.ts`, hai hàm này tự gia hạn và tự chờ người dùng đăng nhập lại.
Backend trả thông báo tiếng Anh kèm `errorCode` ổn định; `shell/backendMessages.ts` dịch chúng theo từng mẫu câu, nên thông báo mới của backend cần thêm một mẫu ở đó, nếu không sẽ hiện nguyên văn.
Chữ có sẵn của react-admin nằm ở `shell/viMessages.ts`.
Ngôn ngữ hiện tại giữ ở `shell/locale.ts`, nên thêm một ngôn ngữ là thêm bảng thông báo, bảng mẫu câu của backend và một nút gọi `setLocale`.

## Chạy

```bash
npm install
npm run dev        # http://localhost:5173
npm run build      # tsc -b rồi vite build, ra dist/
npx tsc --noEmit   # kiểm kiểu
npm run lint       # phân tích tĩnh bằng Biome
npm test           # test đơn vị bằng Vitest, chạy trên Node
npm run coverage   # test kèm độ phủ của mã web
```

Test nằm cạnh mã ở `src/**/*.test.ts` và chỉ kiểm phần logic thuần; thành phần React do Playwright và các script e2e kiểm (xem [`docs/04_operate/TESTING.md`](../docs/04_operate/TESTING.md), mục Độ phủ).

Dev cần backend và Keycloak chạy qua gateway (`docker compose up -d` trong `deploy/`); client `dxos-web` đã cho phép redirect `http://localhost:5173/*`.

## Cấu hình

Biến `VITE_*` nhúng vào bundle lúc build; mẫu ở [`.env.example`](.env.example) (sao chép thành `.env` khi chạy `npm run dev`):

| Biến | Mặc định | Ý nghĩa |
|---|---|---|
| `VITE_API_BASE_URL` | `http://localhost:9080` | Địa chỉ API; rỗng thì cùng origin |
| `VITE_KEYCLOAK_URL` | `<origin>/realms/dxos` | Realm URL của Keycloak |
| `VITE_KEYCLOAK_CLIENT_ID` | `dxos-web` | Client OIDC (Authorization Code + PKCE) |

Trong Compose, ba biến này để rỗng hoặc `dxos-web`: gateway phục vụ web cùng origin với API và Keycloak (`deploy/docker-compose.yml`, service `frontend`).

## Đóng gói

`Dockerfile` build hai giai đoạn: `node:22-alpine` chạy `npm run build`, rồi `nginx:1.30-alpine-slim` phục vụ `dist/`.
`nginx/default.conf.template` trả `index.html` cho mọi đường dẫn (SPA) và `/config.json` mang `docsUrl` lấy từ biến `DOCS_URL` của container, địa chỉ mà dấu "?" ở thanh trên mở tới.
Service không publish cổng, gateway APISIX phục vụ web.
