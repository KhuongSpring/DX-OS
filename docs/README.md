# Tài liệu

Trang này giúp xem nhanh DX-OS và biết tìm từng phần ở đâu.
Giới thiệu đầy đủ ở [`README.md`](../README.md).
Một số tài liệu có bản tiếng Anh, nằm ở [`en/`](./en) với tên có hậu tố `_EN` (ví dụ `en/API_EN.md`); trang docs có nút đổi sang bộ tài liệu tiếng Anh.

## Xem nhanh

Không cần cài gì:

1. **Hệ thống là gì (1 phút):** [`README.md`](../README.md), mục Giới thiệu và sơ đồ ở mục Cách hoạt động; từ nào lạ thì tra ở [`GLOSSARY.md`](./01_start/GLOSSARY.md).
2. **Bấm gì theo vai (2 phút):** [người nộp](https://khuongspring.github.io/DX-OS/docs/huong-dan/nguoi-nop), [người xử lý](https://khuongspring.github.io/DX-OS/docs/huong-dan/nguoi-xu-ly) và [người triển khai](https://khuongspring.github.io/DX-OS/developers/docs/huong-dan/nguoi-trien-khai).
3. **Đổi nghiệp vụ bằng tệp (1 phút):** hai đoạn video ở [trang hình ảnh](https://khuongspring.github.io/DX-OS/docs/hinh-anh): một hồ sơ đi từ nộp đến duyệt, và một lần sửa tệp mô hình rồi áp dụng mà dữ liệu cũ vẫn còn.
4. **Mức hoàn thiện (30 giây):** [ma trận bằng chứng](https://khuongspring.github.io/DX-OS/docs/evidence-matrix) cho từng tính năng: cách kiểm, bước CI, lệnh chạy lại và giới hạn đã biết.
5. **Kiểm tự động (30 giây):** tab [Actions](https://github.com/KhuongSpring/DX-OS/actions), workflow `Platform` và `Compliance`.

Tự cài thì theo [`QUICKSTART.md`](./01_start/QUICKSTART.md), cài xong thì chạy thử theo [`DEMO.md`](./01_start/DEMO.md), nối vào ứng dụng của bạn thì theo [`CONNECT.md`](./01_start/CONNECT.md) và [`03_integrate/README.md`](./03_integrate/README.md); hướng dẫn kiểm tay ở [`TESTING.md`](./04_operate/TESTING.md).

## Tài liệu trong thư mục này

Tài liệu chia theo hành trình đọc; số ở đầu tên thư mục là thứ tự nên đọc.

### Bắt đầu: [`01_start/`](./01_start)

| Tệp | Nội dung |
|---|---|
| [`FEATURES.md`](./01_start/FEATURES.md) | Danh sách đầy đủ những gì DX-OS làm được, viết bằng lời thường |
| [`QUICKSTART.md`](./01_start/QUICKSTART.md) | Từ máy sạch đến một quy trình chạy được trên giao diện web của DX-OS |
| [`CONNECT.md`](./01_start/CONNECT.md) | Nối DX-OS vào ứng dụng bạn đã có: cấp tài khoản máy, đưa biến vào Docker Compose, gọi API |
| [`DEMO.md`](./01_start/DEMO.md) | Chạy thử: bản có dữ liệu mẫu, gắn vào ứng dụng có sẵn, soạn mô hình bằng AI, phép thử lan can |
| [`FAQ.md`](./01_start/FAQ.md) | Câu hỏi thường gặp khi cài, nối và gọi API |
| [`GLOSSARY.md`](./01_start/GLOSSARY.md) | Thuật ngữ dùng trong tài liệu và giao diện |

### Xây dựng nghiệp vụ: [`02_build/`](./02_build)

| Tệp | Nội dung |
|---|---|
| [`MODEL.md`](./02_build/MODEL.md) | Cách viết tệp mô hình: trường, ràng buộc, quyền, quy trình, tài liệu in |
| [`AI.md`](./02_build/AI.md) | Trợ lý phân loại hồ sơ, rào chắn, thống kê dữ liệu, giấy phép, nghiệm thu và cách đo lại |

### Tích hợp ứng dụng của bạn: [`03_integrate/`](./03_integrate/README.md)

Trang tài liệu có khu [Nhà phát triển](https://khuongspring.github.io/DX-OS/developers/) gom nhóm này với `CONNECT.md` và `MODEL.md`; dấu "?" ở thanh trên của Console mở tới đó.

| Tệp | Nội dung |
|---|---|
| [`README.md`](./03_integrate/README.md) | Chọn cách nối và việc phải làm ở phía bạn: bắt đầu từ đây |
| [`AUTH.md`](./03_integrate/AUTH.md) | Cấp client, lấy token và gọi API bằng curl, Python, Node.js, Java và PHP |
| [`DATA.md`](./03_integrate/DATA.md) | API dữ liệu: danh sách, lọc, tìm, sửa có kiểm phiên bản, khóa chống gửi trùng |
| [`ERRORS.md`](./03_integrate/ERRORS.md) | Khung phản hồi, từng mã lỗi và giới hạn tốc độ |
| [`WEBHOOK.md`](./03_integrate/WEBHOOK.md) | Nhận webhook từng bước: bật, kiểm chữ ký, khử trùng, bên nhận bằng bốn ngôn ngữ |
| [`CLIENT_LIBRARIES.md`](./03_integrate/CLIENT_LIBRARIES.md) | Sinh thư viện client từ OpenAPI của mô hình |
| [`EXTENSIONS.md`](./03_integrate/EXTENSIONS.md) | Phần mềm của bạn gọi vào DX-OS: dịch vụ riêng gọi API, giao diện ngoài, bên nhận webhook, route riêng |
| [`INTEGRATIONS.md`](./03_integrate/INTEGRATIONS.md) | DX-OS báo ra ngoài: webhook có chữ ký, dòng sự kiện, lịch sử chống sửa, hồ dữ liệu, cầu nối MQTT tùy chọn |
| [`API.md`](./03_integrate/API.md) | Đường dẫn API Core và API trợ lý nghiệp vụ |
| [`REPORTING.md`](./03_integrate/REPORTING.md) | Nối công cụ báo cáo vào dữ liệu chỉ đọc |

### Triển khai và vận hành: [`04_operate/`](./04_operate)

| Tệp | Nội dung |
|---|---|
| [`OPERATIONS.md`](./04_operate/OPERATIONS.md) | Cài đặt, các lệnh `dxos`, biến `.env`, sao lưu, ứng phó sự cố, quản trị người dùng và dự án |
| [`DEPLOY.md`](./04_operate/DEPLOY.md) | Đưa lên máy chủ có tên miền và HTTPS: biến cần đổi, lệnh cần chạy, kiểm tra và cập nhật |
| [`STORAGE.md`](./04_operate/STORAGE.md) | Kho tệp đính kèm SeaweedFS: cách hoạt động và cấu hình |
| [`SIZING.md`](./04_operate/SIZING.md) | Số người dùng đồng thời và cấu hình nhỏ nhất, kèm cách đo lại |
| [`MONITORING.md`](./04_operate/MONITORING.md) | Số đo, nhật ký, màn hình giám sát, Prometheus tùy chọn |
| [`COMPATIBILITY.md`](./04_operate/COMPATIBILITY.md) | Những gì giữ nguyên giữa các bản: API, số đo, tệp mô hình, webhook, cơ sở dữ liệu |
| [`TESTING.md`](./04_operate/TESTING.md) | Các loại kiểm, độ phủ, cách dựng stack, các script kiểm API và danh sách kiểm tay trước khi phát hành |

### Tham chiếu: [`05_reference/`](./05_reference)

| Tệp | Nội dung |
|---|---|
| [`DEPENDENCY_INVENTORY.md`](./05_reference/DEPENDENCY_INVENTORY.md) | Từng gói dự án dùng ở mọi bước, kèm phiên bản và giấy phép (tệp sinh tự động) |
| [`IMAGE_PACKAGES.md`](./05_reference/IMAGE_PACKAGES.md) | Gói bên trong các image bên thứ ba mà stack chạy, kèm giấy phép (tệp sinh tự động) |
| [`diagrams/`](./diagrams) | Nguồn draw.io của sơ đồ kiến trúc |

### Hướng thiết kế: [`dynamic-core/`](./dynamic-core/README.md)

| Tệp | Nội dung |
|---|---|
| [`README.md`](./dynamic-core/README.md) | Hướng thiết kế và phạm vi của lõi |
| [`BACKLOG.md`](./dynamic-core/BACKLOG.md) | Việc chưa làm, chưa kiểm và giới hạn đã biết |

Kiến trúc ở [`ARCHITECTURE.md`](../ARCHITECTURE.md) và các liên kết chính ở [`README.md`](../README.md#tài-liệu), mục Tài liệu.
Các tài liệu sản phẩm cũng đọc được trên [trang docs](https://khuongspring.github.io/DX-OS/), có mục lục và liên kết giữa các trang.

## Giới hạn đã biết

Việc chưa làm và giới hạn chấp nhận ở [`BACKLOG.md`](./dynamic-core/BACKLOG.md).
Giới hạn của từng tính năng ở [ma trận bằng chứng](https://khuongspring.github.io/DX-OS/docs/evidence-matrix).
AI soạn mô hình là tùy chọn, xem [`authoring/README.md`](../authoring/README.md); trí tuệ nhân tạo trên hồ sơ có hai phần: trợ lý đề xuất giá trị một trường bằng bộ phân loại tự huấn luyện, xem [`assistant/README.md`](../assistant/README.md), và Agent của từng người đọc hồ sơ và soạn sẵn việc ở loại đã mở, xem [Vận hành](./04_operate/OPERATIONS.md#cho-nhân-viên-dùng-agent-đọc-hồ-sơ).
