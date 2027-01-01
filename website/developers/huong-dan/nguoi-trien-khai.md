# Hướng dẫn cho người triển khai

Trang này dành cho người cài DX-OS lên máy chủ, chọn hoặc viết tệp mô hình nghiệp vụ, cấp tài khoản và vận hành.

> [!NOTE]
> Trang này chỉ vạch đường đi; từng lệnh và tùy chọn có ở [Cài đặt và vận hành](../tai-lieu/van-hanh.md).
> Muốn đi từ máy sạch đến một quy trình chạy được, hoặc nối DX-OS vào ứng dụng của bạn, theo [Bắt đầu nhanh](../tai-lieu/bat-dau-nhanh.md) và [Nối ứng dụng vào DX-OS](../tai-lieu/noi-ung-dung.md).

## Cài và chạy

```bash
curl -fsSL https://github.com/KhuongSpring/DX-OS/releases/latest/download/dxos-install.sh | bash
dxos start
```

| Lệnh | Việc |
|---|---|
| `dxos start` | Khởi động các dịch vụ và chờ chúng sẵn sàng; kèm một hay nhiều tệp mô hình thì áp dụng luôn |
| `dxos status` | Trạng thái từng dịch vụ và các địa chỉ |
| `dxos doctor` | Kiểm máy trước khi chạy |
| `dxos admin` | Đặt mật khẩu tạm cho tài khoản `admin`; bắt buộc đổi ở lần đăng nhập đầu |
| `dxos demo` | Tạo bốn tài khoản thử và hồ sơ mẫu để xem hệ thống có việc đang chạy |

Địa chỉ chính:

| Địa chỉ | Dùng để |
|---|---|
| `/` | Giao diện của người dùng |
| `/console` | Bảng điều khiển của bạn |
| `/portal/` | Liệt kê các địa chỉ và trạng thái dịch vụ |

## Chọn nghiệp vụ

Vào `/console` bằng tài khoản `ADMIN`.

- **Mẫu có sẵn:** chọn một trong các mẫu có sẵn (một cửa sinh viên, hỗ trợ kỹ thuật, đặt phòng, mượn thiết bị và các mẫu khác) rồi áp dụng.
- **Soạn và áp dụng:** viết tệp mô hình, hoặc dựng bằng form.
  - Cây bên trái cho thấy cả mô hình.
  - Bấm một trạng thái hay mũi tên trên sơ đồ quy trình là tới chỗ sửa nó.
  - Lỗi được chỉ đúng mục cần sửa, và mỗi phần có hướng dẫn nói rõ viết được những gì.
- **Mở rộng từ mẫu:** tệp có khóa `extends` chỉ ghi phần khác với một mẫu; form vẫn hiện đủ mô hình, còn vai và đơn vị của mẫu bị khóa tên.
  Cách ghép ở [Viết tệp mô hình](../tai-lieu/viet-mo-hinh.md#mở-rộng-từ-mẫu).

> [!TIP]
> Mở một mẫu hoặc một mô hình khác khi bản đang soạn có thay đổi chưa áp dụng thì bảng điều khiển hỏi trước; chọn Hủy giữ nguyên bản đang soạn.
> Sang trang khác rồi quay lại **Mô hình** thì chọn **Soạn tiếp** để làm tiếp; tải lại, đóng tab hoặc đăng xuất thì mất phần chưa lưu, nên hệ thống hỏi trước.
> Phiên đăng nhập hết hạn thì bấm **Đăng nhập lại** ở hộp thoại; đăng nhập đúng tài khoản đó thì bản đang soạn còn nguyên.

Thêm một nghiệp vụ mới là thêm một tệp mô hình; cách viết ở [Viết tệp mô hình](../tai-lieu/viet-mo-hinh.md).

## Đổi nghiệp vụ khi đã có dữ liệu

1. Mở phiên bản đang chạy trong trình soạn (nút **Sửa mô hình** ở trang **Mô hình**) và sửa.
2. Bấm **Xem kế hoạch**: kế hoạch nêu mức an toàn, thay đổi nào chuyển được dữ liệu, thay đổi nào bị từ chối và vì sao.
   - Lỗi trong tệp được chỉ đúng dòng và cột.
   - Khi một hành động của quy trình đổi, kế hoạch nói hành động nào đổi gì.
   - Nếu hành động đó vừa đòi thêm một trường, kế hoạch cho biết có bao nhiêu hồ sơ đang chờ còn thiếu trường ấy và sẽ bị từ chối cho đến khi được bổ sung.
   - Luật mới của một trường chỉ xét hồ sơ chưa đóng; hồ sơ đã đóng giữ giá trị cũ và được kế hoạch nêu số lượng.
     Riêng luật không trùng (`unique`, kể cả khóa ghép nhiều trường) xét cả hồ sơ đã đóng.
3. Bấm **Áp dụng** khi kế hoạch đúng ý; hệ thống đang chạy không bị dừng.
4. Muốn quay lại, ở trang **Mô hình** bấm **Lịch sử** của mô hình rồi **Quay về phiên bản trước**; việc quay về cũng có kế hoạch để xem trước.

> [!NOTE]
> Kế hoạch bị từ chối không đổi gì; hệ thống vẫn chạy phiên bản cũ.

- Từ dòng lệnh dùng `dxos plan <tệp>` và `dxos apply <tệp>`.
- Muốn tệp mô hình nằm trong git và tự được đối chiếu với hệ thống đang chạy thì dùng `dxos gitops`.

## Thử trước khi áp dụng

1. Ở trang **Bản nháp**, bấm vào một bản nháp có quy trình rồi mở tab **Chạy thử**.
   DX-OS dựng một bản tạm để bạn tạo hồ sơ và bấm hành động với từng vai; hồ sơ và lịch sử thật không bị đụng tới.
2. Ở tab **Kịch bản**, chạy kịch bản kiểm của mô hình, là tệp mô tả các bước gọi API và điều kiện đạt của từng bước.
3. Chọn **Chạy kịch bản kiểm trước khi áp dụng** nếu muốn kịch bản sai thì chưa áp dụng gì.

- Các mẫu có quy trình đều kèm kịch bản.
- Bản nháp vừa được người khác sửa thì bảng điều khiển không chạy và không áp dụng, mà báo để bạn xem lại bản mới.
- Cách viết kịch bản và lệnh `dxos model test` ở [Viết tệp mô hình](../tai-lieu/viet-mo-hinh.md#chạy-thử-và-kịch-bản-kiểm).

## Ngừng dùng và gỡ một mô hình

- Ở trang **Mô hình**, **Ngừng dùng** làm mô hình chỉ đọc được; **Mở lại** cho ghi trở lại và dời hạn xử lý đúng thời gian đã ngừng.
- **Gỡ hẳn** chỉ có ở mô hình đã ngừng dùng và phải gõ đúng tên mô hình.

> [!WARNING]
> Gỡ hẳn không hoàn tác được: xuất dữ liệu cần giữ trước. Lịch sử thay đổi và nhật ký audit được giữ lại.

Chi tiết ở [Viết tệp mô hình](../tai-lieu/viet-mo-hinh.md#ngừng-dùng-và-gỡ-mô-hình).

## Để AI soạn mô hình

- **Soạn bằng lời:** đặt địa chỉ và tên mô hình của một dịch vụ AI tương thích OpenAI trong `deploy/.env` thì trang **Mô hình** có nút **Sinh mô hình từ mô tả**.
- **Dùng Agent của bạn:** trang **Agent của tôi** ghi sẵn lệnh nối; trang **Tích hợp** → **Agent (MCP)** là nơi thu hồi kết nối của người khác.
- **Áp dụng:** mọi bản nháp nằm ở trang **Bản nháp**; đọc màn xem lại rồi mới bấm áp dụng.

> [!WARNING]
> Với cách soạn bằng lời, nội dung trao đổi và tệp mô hình được gửi tới dịch vụ AI đó.

Cấu hình ở [Cài đặt và vận hành](../tai-lieu/van-hanh.md#kết-nối-agent-soạn-mô-hình).
Muốn nhân viên dùng Agent để đọc hồ sơ thì xem [Cho nhân viên dùng Agent đọc hồ sơ](../tai-lieu/van-hanh.md#cho-nhân-viên-dùng-agent-đọc-hồ-sơ).

## Người dùng và vai

Trang **Người dùng** của `/console` cho:

- Tìm người dùng và tạo người dùng.
- Gán và gỡ vai và đơn vị.
- Khóa và mở tài khoản.
- Đặt lại mật khẩu.

> [!NOTE]
> Mật khẩu tạm hiện một lần và người dùng phải đổi ở lần đăng nhập đầu.
> Vai `ADMIN` của nền tảng không cấp ở trang này mà cấp ở Keycloak Admin Console.

## Nối hệ thống khác

| Việc | Cách làm | Đọc thêm |
|---|---|---|
| Webhook | Mọi thay đổi của hồ sơ được báo tới địa chỉ web hoặc kênh chat, có chữ ký để bên nhận kiểm tra | [Nhận webhook](../tai-lieu/webhook.md), [DX-OS báo ra hệ thống ngoài](../tai-lieu/tich-hop.md) |
| Ứng dụng ngoài | **Tích hợp** → **Ứng dụng ngoài**, hoặc `dxos client add` hay `dxos connect` | [Nối ứng dụng vào DX-OS](../tai-lieu/noi-ung-dung.md) |
| Dự án | Trang **Dự án** hoặc `dxos project add` | [Dự án](../tai-lieu/van-hanh.md#dự-án) |
| Hàng đợi sự kiện | **Tích hợp** → **Hàng đợi sự kiện** cho xem việc chờ gửi và thử lại khi lỗi | [DX-OS báo ra hệ thống ngoài](../tai-lieu/tich-hop.md) |
| Công cụ báo cáo | Nối bằng vai chỉ đọc `report_ro` | [Kết nối công cụ báo cáo](../tai-lieu/bao-cao.md) |

- `dxos connect` là một lệnh cho mọi vai, ghi sẵn `.env` của ứng dụng; `dxos client add` đăng ký một ứng dụng gọi API với đúng một vai của một mô hình.
- Dự án gom các mô hình và ứng dụng ngoài của một hệ thống tích hợp để lọc và xem phạm vi ảnh hưởng.

> [!NOTE]
> Dự án không cấp quyền và không tách dữ liệu.
> Quản trị viên của dự án (`dxos project member add --admin`) tự gán vai của các mô hình trong dự án cho thành viên của mình.

## Dữ liệu và an toàn

| Việc | Lệnh hoặc nơi làm | Ghi chú |
|---|---|---|
| Danh mục dữ liệu | Trang cùng tên | Dữ liệu của mỗi mô hình nằm ở đâu, ai được xem, đi vào từ đâu và đi ra đâu, đến từng trường |
| Sao lưu | `dxos backup` | Chụp bản mã hóa của cơ sở dữ liệu và tệp |
| Lịch sử chống sửa | `dxos history verify` | Kiểm chuỗi lịch sử của hồ sơ chưa bị sửa |
| Lưu trữ dài hạn | `dxos archive` | Ghi hồ sơ đã đóng ra tệp để lưu và kiểm lại |
| Quét mã độc tệp tải lên | `dxos av` | Bật sẵn; `dxos av off` để tắt |
| Kiểm tệp mô hình | `dxos lint <tệp>` | Báo lỗi theo dòng và cột mà không cần hệ thống đang chạy |
| Kiểm rào chắn của lõi | `dxos conformance <mô hình>` | Chạy trên stack đang chạy |
| Cập nhật | `dxos update` | Cài bản mới, giữ cấu hình và dữ liệu |
| Kéo từ git | `dxos gitops` | Kéo hạ tầng từ một kho DX-OS và các tệp mô hình từ một kho của bạn, rồi báo lệch, chờ bạn duyệt hoặc tự áp dụng |

> [!WARNING]
> Cất mật khẩu sao lưu ở nơi khác máy chủ.

Cách cấu hình `dxos gitops` ở mục Kéo từ git của [Cài đặt và vận hành](../tai-lieu/van-hanh.md#kéo-từ-git-gitops).
