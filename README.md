# DX-OS

![DX-OS: lõi nguồn mở cho hệ thống hồ sơ có quy trình](website/static/img/banner.png)

🇻🇳 **Tiếng Việt** | 🇬🇧 [English](./README_EN.md)

> **Lõi dynamic nguồn mở cho hệ thống hồ sơ có quy trình.**
> Khai báo nghiệp vụ trong một tệp mô hình; DX-OS dựng cơ sở dữ liệu, tài khoản và vai, API có phân quyền, quy trình duyệt và giao diện.
> Đổi nghiệp vụ là đổi tệp, không đổi mã.

[![License: Apache 2.0](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](./LICENSE)
[![Release](https://img.shields.io/github/v/release/KhuongSpring/DX-OS)](https://github.com/KhuongSpring/DX-OS/releases)
[![SBOM](https://img.shields.io/badge/SBOM-CycloneDX-informational.svg)](./sbom/README.md)
[![REUSE status](https://api.reuse.software/badge/github.com/KhuongSpring/DX-OS)](https://api.reuse.software/info/github.com/KhuongSpring/DX-OS)
[![OpenSSF Best Practices](https://www.bestpractices.dev/projects/16682/badge)](https://www.bestpractices.dev/projects/16682)
[![OpenSSF Scorecard](https://api.securityscorecards.dev/projects/github.com/KhuongSpring/DX-OS/badge)](https://scorecard.dev/viewer/?uri=github.com/KhuongSpring/DX-OS)
[![CI](https://github.com/KhuongSpring/DX-OS/actions/workflows/ci-platform.yml/badge.svg)](https://github.com/KhuongSpring/DX-OS/actions/workflows/ci-platform.yml)

**[Bắt đầu nhanh](./docs/01_start/QUICKSTART.md)** · **[Tài liệu](https://khuongspring.github.io/DX-OS/)** · **[Tính năng](./docs/01_start/FEATURES.md)** · **[Kiến trúc](./ARCHITECTURE.md)** · **[Lộ trình](./ROADMAP.md)** · **[Thay đổi theo bản](./CHANGELOG.md)**

Tổ chức nào cũng chạy bằng quy trình, nhưng phần lớn quy trình nằm trong thói quen, tệp rời và tin nhắn: khó kiểm, khó đổi, và chưa thể giao cho AI một cách an toàn.
DX-OS biến quy trình thành một tệp mô hình: hệ thống dựng và ép đúng theo tệp đó, mọi bước để lại dấu vết, còn quyền quyết định luôn thuộc về người.
Nhờ vậy tổ chức giao việc cho AI mà vẫn kiểm soát được.

DX-OS lắp từ phần mềm nguồn mở có giấy phép được OSI công nhận, tự cài trên máy của bạn, dữ liệu không rời máy.

## Điểm nổi bật

- **Một tệp dựng cả hệ thống:** bảng dữ liệu, tài khoản, vai, quy trình, màn hình và tài liệu API đều sinh từ tệp mô hình.
- **AI giúp, người quyết định:** AI chỉ lưu được bản nháp, và chỉ đọc hồ sơ ở loại đã mở cho nó; quyền áp dụng và phê duyệt luôn thuộc về người.
- **Thử trước khi áp dụng:** chạy thử bản nháp với từng vai, không đụng tới hồ sơ thật.
- **Đổi nghiệp vụ khi đang chạy:** xem trước tác động, giữ dữ liệu cũ, quay về được phiên bản trước.
- **Quy trình và quyền không lách được:** không ai tự duyệt hồ sơ của mình, quá hạn thì tự báo, lịch sử có dấu kiểm để chỉ ra dòng bị xóa, chèn hoặc sửa phần cốt lõi.
- **Nối với hệ thống khác:** thay đổi báo ra ngoài kèm chữ ký, mỗi mô hình có tài liệu API riêng.

Danh sách đầy đủ ở [`docs/01_start/FEATURES.md`](./docs/01_start/FEATURES.md), mỗi tính năng kèm bài kiểm của nó ở [ma trận bằng chứng](https://khuongspring.github.io/DX-OS/docs/evidence-matrix).

## Bắt đầu nhanh

Cần máy Linux (hoặc WSL2 trên Windows) có Docker với Compose v2; không cần mã nguồn.

```bash
curl -fsSL https://github.com/KhuongSpring/DX-OS/releases/latest/download/dxos-install.sh | bash
dxos start
```

1. `dxos start` tải image ở lần đầu, chờ mọi dịch vụ sẵn sàng, tạo tài khoản `admin` với mật khẩu tạm in ra màn hình.
2. Đăng nhập `http://localhost:9080/console` bằng `admin` và đổi mật khẩu.
3. Vào **Mô hình**, bấm **Từ mẫu có sẵn**, chọn một mẫu, xem kế hoạch rồi áp dụng.

Muốn xem sẵn dữ liệu mẫu thì chạy `dxos demo`; cách đi qua một vòng nộp, xử lý và duyệt ở [`docs/01_start/DEMO.md`](./docs/01_start/DEMO.md).

## Tài liệu

Trang tài liệu: <https://khuongspring.github.io/DX-OS/>; mục lục đầy đủ ở [`docs/README.md`](./docs/README.md).

| Cần gì | Xem |
|---|---|
| Từ máy sạch đến một quy trình chạy được | [`docs/01_start/QUICKSTART.md`](./docs/01_start/QUICKSTART.md) |
| Viết tệp mô hình | [`docs/02_build/MODEL.md`](./docs/02_build/MODEL.md) |
| Nối vào ứng dụng của bạn, gọi API, webhook | [`docs/01_start/CONNECT.md`](./docs/01_start/CONNECT.md), [`docs/03_integrate/README.md`](./docs/03_integrate/README.md) |
| Triển khai, lệnh `dxos`, sao lưu, sự cố | [`docs/04_operate/DEPLOY.md`](./docs/04_operate/DEPLOY.md), [`docs/04_operate/OPERATIONS.md`](./docs/04_operate/OPERATIONS.md) |
| Thành phần bên thứ ba và giấy phép | [`DEPENDENCIES.txt`](./DEPENDENCIES.txt), [`NOTICE`](./NOTICE), [`sbom/`](./sbom/README.md) |

## Giới hạn đã biết

- Một bản cài chạy trên một máy bằng Docker Compose, chưa chạy nhiều bản sao của lõi.
- AI soạn mô hình cần một dịch vụ AI hoặc trợ lý của người dùng, nền tảng không kèm sẵn; bản nháp có thể sai ý nên người áp dụng phải đọc lại.
- Chữ ký số, két bí mật, che dữ liệu theo trường và đa thuê giữa các tổ chức nằm ngoài lõi; người triển khai gắn ở biên.

Danh sách đầy đủ và lý do ở [`BACKLOG.md`](./docs/dynamic-core/BACKLOG.md).

## Đóng góp

- **Báo lỗi hoặc đề xuất:** [tạo issue](https://github.com/KhuongSpring/DX-OS/issues/new/choose).
- **Gửi mã:** đọc [`CONTRIBUTING.md`](./CONTRIBUTING.md) và tuân theo [`CODE_OF_CONDUCT.md`](./CODE_OF_CONDUCT.md).
- **Lỗ hổng bảo mật:** không đăng công khai, làm theo [`SECURITY.md`](./SECURITY.md).

## Nhóm phát triển

| Tên | GitHub |
|---|---|
| Phạm Minh Khương | [@KhuongSpring](https://github.com/KhuongSpring) |
| Nguyễn Đình Duy Khánh | [@nddKhanh](https://github.com/nddKhanh) |
| Trần Quang Tùng | [@tung51652-alt](https://github.com/tung51652-alt) |

## Người đóng góp

Cảm ơn mọi người đã góp công cho DX-OS.

<p>
  <a href="https://github.com/nddKhanh"><img src="https://images.weserv.nl/?url=github.com/nddKhanh.png&w=120&h=120&fit=cover&mask=circle&output=png" width="40" height="40" alt="@nddKhanh" title="@nddKhanh"></a>
  <a href="https://github.com/tung51652-alt"><img src="https://images.weserv.nl/?url=github.com/tung51652-alt.png&w=120&h=120&fit=cover&mask=circle&output=png" width="40" height="40" alt="@tung51652-alt" title="@tung51652-alt"></a>
  <a href="https://github.com/ysfce"><img src="https://images.weserv.nl/?url=github.com/ysfce.png&w=120&h=120&fit=cover&mask=circle&output=png" width="40" height="40" alt="@ysfce" title="@ysfce"></a>
  <a href="https://github.com/Lazorisnotgood"><img src="https://images.weserv.nl/?url=github.com/Lazorisnotgood.png&w=120&h=120&fit=cover&mask=circle&output=png" width="40" height="40" alt="@Lazorisnotgood" title="@Lazorisnotgood"></a>
  <a href="https://github.com/shi1720"><img src="https://images.weserv.nl/?url=github.com/shi1720.png&w=120&h=120&fit=cover&mask=circle&output=png" width="40" height="40" alt="@shi1720" title="@shi1720"></a>
  <a href="https://github.com/Hiue259"><img src="https://images.weserv.nl/?url=github.com/Hiue259.png&w=120&h=120&fit=cover&mask=circle&output=png" width="40" height="40" alt="@Hiue259" title="@Hiue259"></a>
</p>

## Giấy phép

DX-OS phát hành theo [Apache License 2.0](./LICENSE), gồm mã nguồn, tài liệu, ảnh chụp màn hình, video và sơ đồ.
Các thành phần bên thứ ba giữ giấy phép riêng và đều được OSI công nhận, trừ một số ngoại lệ nhỏ như dữ liệu (kể cả dữ liệu của bộ phân loại, CC-BY-4.0), phông, công cụ dựng và công cụ chỉ chạy trong CI; phần 7 của [`DEPENDENCIES.txt`](./DEPENDENCIES.txt) nêu các ngoại lệ và lý do, [`NOTICE`](./NOTICE) tóm tắt lại.
ClamAV (GPL-2.0) chạy thành dịch vụ riêng, giao tiếp qua mạng, không liên kết mã với DX-OS.

## Tham khảo

[Giáo trình DX-OS](https://opendigitransform.gitbook.io/dx-os)

## Cảm ơn bạn đã gắn sao

Mỗi ngôi sao giúp thêm người biết tới DX-OS.

<a href="https://www.star-history.com/#KhuongSpring/DX-OS&Date">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/svg?repos=KhuongSpring/DX-OS&type=Date&theme=dark">
    <img src="https://api.star-history.com/svg?repos=KhuongSpring/DX-OS&type=Date" width="640" alt="Biểu đồ số sao của DX-OS theo thời gian">
  </picture>
</a>
