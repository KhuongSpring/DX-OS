# Vận hành

Tài liệu cho người cài, triển khai và chạy DX-OS hằng ngày.

| Bạn cần | Xem |
|---|---|
| Cài DX-OS và tra lệnh `dxos` | [Cài đặt và lệnh `dxos`](#cài-đặt-và-lệnh-dxos) |
| Đưa lên máy chủ có tên miền | [`DEPLOY.md`](./DEPLOY.md) |
| Đổi biến `.env`, bật tắt thành phần | [Cấu hình](#cấu-hình) |
| Đưa tệp mô hình vào hệ thống | [Mô hình nghiệp vụ](#mô-hình-nghiệp-vụ) |
| Quản lý người dùng, ứng dụng ngoài, dự án | [Người dùng, ứng dụng ngoài và dự án](#người-dùng-ứng-dụng-ngoài-và-dự-án) |
| Nhập, lưu trữ, sao lưu dữ liệu | [Dữ liệu và sao lưu](#dữ-liệu-và-sao-lưu) |
| Xử lý lỗi và sự cố | [Giám sát và sự cố](#giám-sát-và-sự-cố) |
| Ước lượng máy chủ | [Tài nguyên và thời gian](#tài-nguyên-và-thời-gian) |

Log, giới hạn tốc độ, sự kiện đăng nhập, audit, số đo cho Prometheus và màn hình giám sát ở [`MONITORING.md`](./MONITORING.md).
Webhook sự kiện, API kéo sự kiện, lịch sử chống sửa và hồ dữ liệu ở [`INTEGRATIONS.md`](../03_integrate/INTEGRATIONS.md).
Kết nối công cụ báo cáo bằng vai PostgreSQL chỉ đọc ở [`REPORTING.md`](../03_integrate/REPORTING.md).

## Cài đặt và lệnh `dxos`

### Cài và chạy

```bash
curl -fsSL https://github.com/KhuongSpring/DX-OS/releases/latest/download/dxos-install.sh | bash
dxos start
```

Bộ cài ([`get.sh`](../../deploy/get.sh), phát hành kèm mỗi bản với tên `dxos-install.sh`) tải gói của bản phát hành, so với SHA-256 trong `dx-os-X.Y.Z.sha256`, rồi chạy [`install.sh`](../../deploy/install.sh) của gói đó.
Gói sai SHA-256 thì không cài gì.
`install.sh` làm bốn việc:

- Chép `deploy/`, `sso/realm-dxos.json` và ba script `e2e/api/` mà `dxos conformance` chạy vào `~/.dxos` (đổi bằng `--prefix` hoặc biến `DXOS_HOME`).
- Sinh `deploy/.env` bằng [`make_env.sh`](../../deploy/make_env.sh).
- Đặt `COMPOSE_PROJECT_NAME=dxos` cùng image GHCR của bản đó.
- Tạo liên kết `~/.local/bin/dxos`.
Chọn bản bằng `--version vX.Y.Z`; cài từ gói có sẵn trên máy bằng `--file dx-os-X.Y.Z.tar.gz`.

### Windows (WSL2)

DX-OS chạy trên Windows 10/11 bằng Docker Desktop với WSL2; bộ cài và lệnh `dxos` là Bash nên chạy trong một bản phân phối WSL, không chạy trong PowerShell.
Trong Docker Desktop, bật WSL integration cho bản phân phối đó (Settings, Resources, WSL integration).
Mở terminal của bản phân phối WSL rồi chạy lệnh cài và `dxos start` như ở trên.
Thư mục cài mặc định `~/.dxos` nằm trong ổ của WSL; không đặt nó dưới `/mnt/c`.
`dxos doctor` báo FAIL khi `docker info` không chạy được trong WSL, tức là WSL integration chưa bật hoặc Docker Desktop chưa chạy.
Gateway ở cổng `APISIX_HOST_PORT` (mặc định 9080); từ trình duyệt Windows mở `http://localhost:9080/console`.

### Bảng lệnh

#### Vận hành stack

| Lệnh | Việc |
|---|---|
| `dxos start [--core\|--full] [tệp...]` | Khởi động stack và chờ mọi dịch vụ sẵn sàng; chi tiết ở [Chi tiết các lệnh](#chi-tiết-các-lệnh) |
| `dxos stop` | Dừng các container, giữ dữ liệu |
| `dxos status` | Trạng thái từng dịch vụ, các địa chỉ và trạng thái quét mã độc |
| `dxos logs [dịch vụ]` | Theo dõi log |
| `dxos admin` | Đặt mật khẩu tạm mới cho `admin`, tạo tài khoản nếu chưa có |
| `dxos update [vX.Y.Z]` | Cài bản mới hơn (mặc định bản mới nhất), giữ `.env`, `data/` và `apisix/local.yaml`; nên sao lưu trước |
| `dxos doctor`, `dxos backup` | Chạy `doctor.sh`, `backup.sh` |
| `dxos av [on\|off]` | Bật hoặc tắt quét mã độc tệp tải lên ([Quét mã độc tệp tải lên](#quét-mã-độc-tệp-tải-lên)); không có đối số thì in trạng thái quét |
| `dxos reconcile [install\|uninstall]` | Đưa stack về đúng khai báo; `install` chạy mỗi phút bằng systemd user timer ([Tự phục hồi](#tự-phục-hồi)) |
| `dxos demo [--password MẬT_KHẨU]`, `dxos demo remove` | Tạo bốn tài khoản thử và khoảng 40 hồ sơ mẫu; chi tiết ở [Chi tiết các lệnh](#chi-tiết-các-lệnh) |
| `dxos version` | In bản đang cài (thẻ image) và thư mục cài |
| `dxos uninstall [--purge]` | Xóa container và lệnh `dxos`; `--purge` xóa cả dữ liệu và thư mục cài, phải gõ xác nhận |

##### Chi tiết các lệnh

**`dxos start`** làm lần lượt:

1. Chạy `doctor.sh`, tải image còn thiếu.
2. Khởi động; chạy lại được khi stack mới lên một phần, nó dựng nốt phần còn thiếu.
3. Chờ mọi dịch vụ sẵn sàng (`--core` chỉ chạy Tầng 1, xem [Chế độ chỉ lõi](#chế-độ-chỉ-lõi)).
4. Realm chưa có ai vai `ADMIN` thì tạo tài khoản `admin` với mật khẩu tạm in ra một lần.
5. Có tệp mô hình thì đưa các tệp vào và in kết quả của từng tệp ([Tệp mô hình lúc khởi động](#tệp-mô-hình-lúc-khởi-động)).
6. In các địa chỉ.

**`dxos update`** thay tệp chạy, giữ `.env`, `data/` và `apisix/local.yaml`, thêm biến mới, rồi chạy `update.sh`. Script này:

- Gán cho `dxos-backend-admin` scope `kc-admin-api` mà Keycloak 26.8 đòi (`lib/keycloak-admin-scope.sh`, chạy lại được).
- Bật tiếng Việt và tiếng Anh cho trang đăng nhập của realm chưa đặt ngôn ngữ (`lib/keycloak-locale.sh`).

> [!WARNING]
> Nên sao lưu trước khi cập nhật vì cơ sở dữ liệu của Keycloak không hạ phiên bản được.

**`dxos demo`:**

- Áp dụng mô hình Một cửa sinh viên nếu chưa chạy.
- Tạo bốn tài khoản thử `judge_student`, `judge_officer`, `judge_officer2` và `judge_supervisor` với một mật khẩu: ngẫu nhiên nếu không nêu và in một lần; chạy lại thì đặt và in mật khẩu mới.
- Nộp khoảng 40 hồ sơ mẫu qua API chung, mỗi bước do đúng người làm; chạy lại không nộp thêm hồ sơ.
- `remove` chỉ gỡ bốn tài khoản; hồ sơ có quy trình không xóa được nên còn lại.
- Cần client `dxos-cli` như `dxos plan`.

> [!NOTE]
> Hạn xử lý 72 giờ của mô hình nên hồ sơ quá hạn chỉ có sau ba ngày kể từ lần nộp.

**`dxos uninstall --purge`** xóa cả dữ liệu, kho sao lưu trong `deploy/backups` và thư mục cài.

> [!NOTE]
> Kho ở `BACKUP_DIR` hoặc `BACKUP_REPOSITORY` ngoài thư mục cài được giữ nguyên.

#### Tệp mô hình

| Lệnh | Việc |
|---|---|
| `dxos plan [--check] [--json] <tệp>`, `dxos apply <tệp> [--accept MỨC] [--json]` | In kế hoạch của một tệp mô hình, hoặc áp dụng nó ([Đổi mô hình bằng dòng lệnh](#đổi-mô-hình-bằng-dòng-lệnh)) |
| `dxos lint <tệp>...` | Kiểm tệp mô hình bằng bộ đọc của backend, không cần hệ thống đang chạy ([Kiểm tệp mô hình](#kiểm-tệp-mô-hình-và-rào-chắn-của-lõi)) |
| `dxos conformance <mô hình> [--allow-test-users]` | Kiểm các rào chắn của lõi cho một mô hình đã áp dụng ([Kiểm tệp mô hình](#kiểm-tệp-mô-hình-và-rào-chắn-của-lõi)) |
| `dxos model upgrade [--write] <tệp>` | Xem diff nâng tuần tự tệp lên format hiện hành; `--write` thay tệp nguyên tử sau khi in diff ([Nâng format](#nâng-format-tệp-mô-hình)) |
| `dxos model draft list`, `show <số>`, `apply <số> --revision N [--accept MỨC]` | Liệt kê, đọc kèm kế hoạch và áp dụng bản nháp mô hình ([Bản nháp mô hình](#bản-nháp-mô-hình)) |
| `dxos model test <tệp mô hình> <tệp kịch bản>`, `dxos apply <tệp> --scenario <tệp kịch bản>` | Dựng mô hình ở bản tạm, chạy kịch bản rồi xóa; `apply --scenario` dừng nếu kịch bản hỏng và lưu kịch bản cùng phiên bản ([Chạy thử và kịch bản kiểm](../02_build/MODEL.md#chạy-thử-và-kịch-bản-kiểm)) |
| `dxos model export <mô hình> [--out THƯ-MỤC]` | Ghi tệp mô hình và kịch bản của phiên bản đang chạy thành hai tệp |
| `dxos model retire <mô hình>`, `reopen <mô hình>`, `remove <mô hình> [--yes]` | Ngừng dùng, mở lại và gỡ hẳn một mô hình; `remove` in kế hoạch rồi bắt gõ lại tên mô hình, `--yes` bỏ bước hỏi ([Ngừng dùng và gỡ](#ngừng-dùng-và-gỡ-mô-hình)) |
| `dxos model merge <tệp>` | In tệp mô hình đầy đủ của một tệp có `extends` (xem [`MODEL.md`](../02_build/MODEL.md#mở-rộng-từ-mẫu)) |
| `dxos gitops sync [models\|infra]`, `status [models\|infra]`, `approve [infra] <commit> [--accept MỨC]`, `install`, `uninstall` | Kéo hạ tầng và tệp mô hình từ git, so với bản cài và mô hình đang chạy; `install` chạy mỗi 5 phút bằng systemd user timer ([Kéo từ git](#kéo-từ-git-gitops)) |

#### Ứng dụng ngoài và dự án

| Lệnh | Việc |
|---|---|
| `dxos connect <mô hình> --role R [--role R ...] [--project P]`, `dxos client add <tên> --model M --role R [--project P]`, `dxos client list`, `dxos client role <tên> --role R`, `dxos client rotate <tên>`, `dxos client remove <tên>` | Đăng ký và quản lý ứng dụng ngoài gọi API bằng token máy ([Ứng dụng ngoài](#ứng-dụng-ngoài)) |
| `dxos client browser add <tên> --redirect-uri URL [...]`, `dxos client browser list`, `dxos client browser remove <tên>` | Đăng ký và quản lý public OIDC client dùng PKCE cho giao diện trình duyệt ở origin khác ([Giao diện trình duyệt ngoài](#giao-diện-trình-duyệt-ngoài)) |
| `dxos project list`, `dxos project add <tên> [--label NHÃN] [--description MÔ_TẢ]`, `dxos project remove <tên>`, `dxos model project <mô hình> <dự án\|->`, `dxos client project <tên> <dự án\|->` | Gom mô hình và ứng dụng ngoài theo dự án để lọc và xem phạm vi ảnh hưởng ([Dự án](#dự-án)) |
| `dxos project member list <dự án>`, `dxos project member add <dự án> <tên đăng nhập> [--admin]`, `dxos project member remove <dự án> <tên đăng nhập>` | Thành viên và quản trị viên của một dự án, để quản trị người dùng theo dự án ([Thành viên và quản trị viên dự án](#thành-viên-và-quản-trị-viên-dự-án)) |

#### Dữ liệu và lịch sử

| Lệnh | Việc |
|---|---|
| `dxos import <mô hình> <loại hồ sơ> <tệp.csv> --client TÊN [--dry-run] [--secret-file TỆP] [--offset +HH:MM]` | Tạo mỗi dòng của tệp CSV thành một hồ sơ qua API dữ liệu, bằng ứng dụng ngoài đã đăng ký ([Nhập hồ sơ từ tệp CSV](#nhập-hồ-sơ-từ-tệp-csv)) |
| `dxos archive <mô hình> [--before YYYY-MM-DD] [--out THƯ_MỤC \| --store]`, `dxos archive query <mô hình>/<lần chạy> ...`, `dxos archive check <thư mục> \| --store <mô hình>/<lần chạy>`, `dxos archive list` | Xuất hồ sơ đã xong ra Parquet, truy vấn chỉ đọc một lần chạy bằng DuckDB, kiểm một bản xuất, liệt kê các lần chạy trong kho (xem [`INTEGRATIONS.md`](../03_integrate/INTEGRATIONS.md#hồ-dữ-liệu)) |
| `dxos archive auto`, `dxos archive schedule [install\|uninstall]` | Ghi vào kho hồ sơ đã đóng quá `ARCHIVE_AFTER_DAYS` ngày; `schedule install` chạy mỗi ngày bằng systemd user timer ([Lưu trữ hồ sơ đã đóng](#lưu-trữ-hồ-sơ-đã-đóng)) |
| `dxos history verify`, `dxos history anchor` | Kiểm lịch sử hồ sơ chưa bị sửa, hoặc ghi điểm neo ngay (xem [`INTEGRATIONS.md`](../03_integrate/INTEGRATIONS.md#lịch-sử-chống-sửa)) |

### Thành phần tùy chọn và route riêng

Prometheus là thành phần tùy chọn nằm ngoài stack mặc định; cách bật ở [`MONITORING.md`](./MONITORING.md#prometheus-kèm-theo-tùy-chọn).
Cầu nối MQTT là thành phần tùy chọn nằm ngoài stack mặc định; cách bật, cấu hình tuyến và giới hạn ở [`INTEGRATIONS.md`](../03_integrate/INTEGRATIONS.md#cầu-nối-mqtt-tùy-chọn).
Trợ lý nghiệp vụ chạy cùng stack ở chế độ full; cấu hình, thay khóa và gỡ ở [`assistant/README.md`](../../assistant/README.md).
Dịch vụ soạn mô hình (`authoring`) chạy cùng stack ở cả hai chế độ, không tới được cơ sở dữ liệu và kho tệp; xem [`authoring/README.md`](../../authoring/README.md).
File route riêng `deploy/apisix/local.yaml` được giữ khi cập nhật và ghép với cấu hình lõi mới sau khi kiểm; cấu hình xung đột làm cập nhật dừng trước khi thay container.
Cách khai báo và nạp lại ở [Route riêng trong APISIX](../03_integrate/EXTENSIONS.md#route-riêng-trong-apisix).

### Kiểm tra trước khi chạy

`./doctor.sh` (trong `deploy/`) chỉ đọc, không đổi gì và không in giá trị nào của `.env`.
Thoát với mã 1 khi có `FAIL`, nên chạy trước `./update.sh` và `docker compose up -d` trên máy chủ.

Nó kiểm:

| Mục | Kết quả |
|---|---|
| Docker và Compose, RAM, ổ đĩa, các cổng | `FAIL` hoặc `WARN` khi không đạt |
| `deploy/.env` (kể cả `DXOS_MODE` khớp với profile `app`) | Biến `${NAME:?}` mà Compose bắt buộc phải có mà thiếu hoặc để trống bị `FAIL` |
| Biến có trong `.env` mà `.env.example` không liệt kê | `WARN` |
| `KEYCLOAK_HOSTNAME` đã đặt (đứng sau proxy HTTPS) và mọi yêu cầu của một ngày gần nhất trong `monitor.gateway_event` đều tới từ một địa chỉ riêng của mạng Docker | `WARN` kèm dòng `header_up CF-Connecting-IP {remote_host}` còn thiếu ở proxy; chưa có dữ liệu giám sát thì bỏ qua |
| Quét mã độc | Báo là bật hay tắt; `STORAGE_SCAN_HOST=clamav` mà `COMPOSE_PROFILES` không có `av` bị `FAIL`, vì ClamAV sẽ không chạy và mọi tệp tải lên bị từ chối |

#### Kiểm các cổng

Với mỗi cổng `APISIX_HOST_PORT` và `POSTGRES_HOST_PORT`, `doctor` phân biệt:

- Cổng do container của chính stack giữ: ổn, kể cả khi stack mới lên một phần và `dxos start` sẽ dựng nốt.
- Cổng bị chương trình khác ngoài stack giữ: `FAIL`.

> [!TIP]
> Cổng bị chương trình ngoài giữ thì `dxos stop` không giải phóng được: đổi giá trị của khóa đó trong `deploy/.env` hoặc dừng chương trình đó.

> [!NOTE]
> Khi Docker không trả lời, `doctor` không kết luận cổng đang bị chương trình ngoài giữ: cổng đang dùng chỉ bị báo `WARN`, vì không biết container của stack có giữ nó không.

**Trên Windows (WSL):**

- Chương trình giữ cổng ở phía Windows không hiện trong WSL, nên `doctor` và `dxos start` còn hỏi chính Windows qua `powershell.exe`: gateway phải trả JSON trạng thái của nó và PostgreSQL phải trả lời gói `SSLRequest`.
- Cổng mà một chương trình khác ở phía Windows giữ độc quyền bị báo `FAIL` nêu khóa `APISIX_HOST_PORT` hoặc `POSTGRES_HOST_PORT` cần đổi, dù Docker vẫn khởi động được container.
- `dxos start` thoát mã 1 ở cả hai lúc, trước khi dựng và sau khi stack đã lên.
- Khi `powershell.exe` không gọi được từ WSL, `doctor` bỏ qua bước này; nếu Docker không mở được cổng thì `dxos start` vẫn dừng ở lỗi của Docker và nêu khóa cần đổi.

### Kiểm image phát hành theo digest

Mỗi image `ghcr.io/khuongspring/dxos-*` do `release-images.yml` đẩy lên kèm SBOM (SPDX) và thông tin dựng (SLSA), nên mỗi tag là một chỉ mục gồm image và manifest attestation.
`docker pull` và `dxos update` kéo image như bình thường.

Lấy digest của tag đang chạy, rồi đọc hai attestation theo digest đó:

```bash
D=$(docker buildx imagetools inspect ghcr.io/khuongspring/dxos-backend:vX.Y.Z --format '{{.Manifest.Digest}}')
docker buildx imagetools inspect ghcr.io/khuongspring/dxos-backend:vX.Y.Z@$D --format '{{json .SBOM}}'
docker buildx imagetools inspect ghcr.io/khuongspring/dxos-backend:vX.Y.Z@$D --format '{{json .Provenance}}'
```

SBOM liệt kê các gói trong image; thông tin dựng ghi lần dựng của image đó, gồm commit (`vcs:revision`) và tag (`refs/tags/vX.Y.Z`) được dựng, nên commit này phải trùng commit của tag.
Digest không đổi giữa các lần kiểm thì vẫn là cùng một image.

Attestation của BuildKit không có chữ ký.
Chữ ký của người phát hành là attestation do workflow `Release Images` ký bằng Sigstore, không có khóa nào phải giữ; kiểm bằng `gh` (cần đăng nhập `gh auth login`):

```bash
gh attestation verify oci://ghcr.io/khuongspring/dxos-backend:vX.Y.Z --repo KhuongSpring/DX-OS
```

Lệnh in lỗi và thoát với mã 1 khi image không do workflow của repo này dựng.

Tệp trên GitHub Release (`.tar.gz`, `dxos-install.sh`, `dxos-lint.jar`, `LICENSE`, `NOTICE`, `.sha256`, SBOM) được workflow `Release Package` ký theo cách đó:

```bash
gh attestation verify dx-os-X.Y.Z.tar.gz --repo KhuongSpring/DX-OS
```

## Triển khai lên máy chủ

Các bước đưa DX-OS lên máy chủ có tên miền và HTTPS, đổi cấu hình và cập nhật bản mới ở [`DEPLOY.md`](./DEPLOY.md).

## Cấu hình

### Biến cấu hình `.env`

Cấu hình của DX-OS nằm ở `.env` trong thư mục `deploy`: `~/.dxos/deploy/.env` với bản cài bằng `dxos`, `deploy/.env` khi chạy từ mã nguồn.
Bản cài tạo sẵn tệp này, điền ngẫu nhiên mọi mật khẩu và khóa, nên hệ thống chạy được mà không cần sửa gì.
Sửa xong thì chạy `dxos start` để các dịch vụ nhận giá trị mới; `dxos doctor` kiểm lại tệp.
Danh sách đầy đủ kèm chú thích từng dòng ở [`deploy/.env.example`](../../deploy/.env.example).

#### Biến bạn có thể phải đổi

| Biến | Mặc định | Đổi khi nào |
|---|---|---|
| `PUBLIC_HOST` | `localhost` | Người dùng hoặc ứng dụng ở máy khác cần vào hệ thống: đặt IP hoặc tên miền của máy chủ; `GATEWAY_PUBLIC_URL` tự theo. Đặt trước lần `dxos start` đầu tiên; container trên cùng máy gọi qua `host.docker.internal` nên không cần đổi. Giao diện web chỉ đăng nhập được qua HTTPS hoặc `localhost`, xem [`DEPLOY.md`](./DEPLOY.md) |
| `APISIX_HOST_PORT` | `9080` | Cổng 9080 của máy chủ đã bị chiếm |
| `KEYCLOAK_HOSTNAME` | không đặt | Hệ thống đứng sau proxy HTTPS: đặt bằng `GATEWAY_PUBLIC_URL`, nếu không đăng nhập lỗi |
| `STAFF_OTP_FLOW` | `DISABLED` | Máy chủ thật: đặt `CONDITIONAL` để vai `ADMIN` phải nhập mã một lần; phải đặt trước lần `dxos start` đầu tiên |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173,http://127.0.0.1:5173` | Giao diện trình duyệt ở tên miền khác gọi API; `dxos client browser add` tự thêm origin |
| `DXOS_MODE` | `full` | `core` để chỉ chạy lõi, không có giao diện web; đổi bằng `dxos start --core` hoặc `--full`, không sửa tay |
| `DOCS_URL` | `https://khuongspring.github.io/DX-OS/` | Địa chỉ trang tài liệu mà dấu "?" ở thanh trên của web mở tới; đổi khi bạn tự đăng tải bản tài liệu của mình |
| `KEYCLOAK_ADMIN_CONSOLE` | `false` | `true` để mở trang quản trị Keycloak tại `/admin` |
| `METRICS_PASSWORD` | ngẫu nhiên | Để trống thì endpoint số đo cho Prometheus đóng; xem [`MONITORING.md`](./MONITORING.md) |

#### Biến đã điền sẵn, không cần đổi

Các biến này bắt buộc có giá trị, và bản cài đã điền.
Mật khẩu và khóa là giá trị ngẫu nhiên; không đổi sau khi đã có dữ liệu, trừ khi bạn biết rõ việc đó ảnh hưởng gì.

| Nhóm | Biến |
|---|---|
| Đăng nhập (Keycloak) | `KEYCLOAK_ADMIN_USERNAME`, `KEYCLOAK_ADMIN_PASSWORD`, `KEYCLOAK_ADMIN_CLIENT_ID`, `KEYCLOAK_ADMIN_CLIENT_SECRET`, `DXOS_CLI_SECRET`, `KEYCLOAK_DB_PASSWORD` |
| Cơ sở dữ liệu | `POSTGRES_USER`, `POSTGRES_PASSWORD`, `POSTGRES_DB`, `POSTGRES_DATA_DIR`, `POSTGRES_HOST_PORT`, `REPORT_DB_PASSWORD` |
| Lưu tệp | `S3_ACCESS_KEY`, `S3_SECRET_KEY`, `S3_ENDPOINT`, `S3_BUCKET`, `STORAGE_SCAN_HOST` |
| Giám sát | `MONITOR_DB_PASSWORD`, `KEYCLOAK_READONLY_DB_PASSWORD`, `MONITOR_INGEST_KEY`, `MONITOR_OIDC_CLIENT_SECRET` |
| Sao lưu | `BACKUP_PASSWORD`: cất một bản ngoài máy chủ, mất là mất mọi bản sao lưu |
| Image và chế độ chạy | `DXOS_IMAGE_PREFIX`, `DXOS_IMAGE_TAG`, `COMPOSE_PROJECT_NAME`, `COMPOSE_PROFILES`: do `dxos` đặt và cập nhật, không sửa tay |

#### Biến tùy chọn

Trong `.env` các biến này nằm dưới dạng dòng chú thích (`# TÊN=giá trị`); bỏ dấu `#` để đặt, không đặt thì dùng giá trị mặc định ghi dưới đây.

| Chức năng | Biến (mặc định) | Việc |
|---|---|---|
| Webhook | `DXOS_WEBHOOK_URL` (trống), `DXOS_WEBHOOK_SECRET` (trống), `DXOS_WEBHOOK_FORMAT` (`json`) | Đích mặc định nhận mọi thay đổi của hồ sơ; chi tiết ở [`INTEGRATIONS.md`](../03_integrate/INTEGRATIONS.md#webhook-sự-kiện) |
| Hàng đợi và hạn xử lý | `DXOS_OUTBOX_MAX_ATTEMPTS` (`20`), `DXOS_OUTBOX_POLL_MS` (`2000`), `DXOS_OVERDUE_SWEEP_MS` (`60000`), `DXOS_DUE_SOON_BEFORE` (`24h`) | Số lần gửi thử, nhịp quét hàng đợi và hồ sơ quá hạn, báo sắp đến hạn |
| Mô hình lúc khởi động | `DXOS_MODEL_FILE` (trống) | Do `dxos start <tệp>` đặt; xem [Tệp mô hình lúc khởi động](#tệp-mô-hình-lúc-khởi-động) |
| Giới hạn gọi API | `RATE_LIMIT_ENABLED` (`true`) | `false` khi thử tải |
| Tệp tải lên | `STORAGE_PRESIGN_TTL` (`15m`), `DXOS_FILE_DELETE_DELAY` (`24h`) | Hạn của link tải tệp và thời gian chờ trước khi xóa tệp đã gỡ |
| Lưu trữ hồ sơ đã đóng | `S3_ARCHIVE_BUCKET` (`dxos-archive`), `ARCHIVE_AFTER_DAYS` (`365`), `ARCHIVE_QUERY_MEMORY_LIMIT` (`2GB`), `ARCHIVE_QUERY_THREADS` (`2`), `ARCHIVE_QUERY_TEMP_LIMIT` (`4GB`) | Xem [Lưu trữ hồ sơ đã đóng](#lưu-trữ-hồ-sơ-đã-đóng) |
| Kéo từ git | `GITOPS_REPO`, `GITOPS_REF` (`main`), `GITOPS_PATH` (`models`), `GITOPS_MODE` (`report`), `GITOPS_INFRA_REPO`, `GITOPS_INFRA_REF` (`main`), `GITOPS_INFRA_MODE` (`report`), `GITOPS_SSH_KEY`, `GITOPS_KNOWN_HOSTS`, `GITOPS_REQUIRE_SIGNED` (`false`), `GITOPS_ALLOWED_SIGNERS` | Xem [Kéo từ git](#kéo-từ-git-gitops) |
| Giám sát | `METRICS_REFRESH_MS` (`30000`), `ALERT_WEBHOOK_URL`, `ALERT_WEBHOOK_URL_ADMIN` | Nhịp cập nhật số đo và kênh nhận cảnh báo; xem [`MONITORING.md`](./MONITORING.md) |
| Sao lưu | `BACKUP_DIR` (`./backups`), `BACKUP_REPOSITORY` (trống) | Nơi đặt kho sao lưu; xem [Sao lưu và khôi phục](#sao-lưu-và-khôi-phục) |

### Chế độ chỉ lõi

`dxos start --core` chỉ chạy Tầng 1: cổng vào APISIX, Keycloak, dịch vụ lõi, PostgreSQL và kho tệp SeaweedFS, thêm ClamAV khi bật quét mã độc.
Dịch vụ soạn mô hình cũng chạy trong chế độ này.
Ứng dụng web, portal, dịch vụ giám sát và trợ lý không chạy, và gateway không có route của chúng: `/`, `/portal/`, `/monitor/`, `/console` và `/assistant-api/` trả 404.
Hồ sơ và thông điệp webhook không có trường `webUrl`.
Gateway cũng không gửi nhật ký truy cập tới dịch vụ giám sát.
API, đăng nhập, áp dụng tệp mô hình, `/v3/api-docs`, OpenAPI theo mô hình và lưu tệp dùng như ở chế độ đầy đủ.

Chế độ được lưu trong `deploy/.env` bằng `DXOS_MODE` và profile `app` của `COMPOSE_PROFILES`; `dxos` sửa cả hai cùng lúc.
`dxos start --core` gỡ container của Tầng 2 nếu đang chạy, và `dxos start --full` chạy lại đủ.
`dxos start`, `dxos stop`, `dxos status`, `dxos update` và `dxos reconcile` giữ chế độ đã lưu, nên không bật lại thành phần nào của Tầng 2; `docker compose up -d` chạy tay trong `deploy/` cũng theo `.env`.
Không có `DXOS_MODE` thì là chế độ đầy đủ, như các bản cài trước.
Không có bảng điều khiển ở chế độ lõi: áp dụng mô hình bằng `dxos apply` hoặc `POST /api/v1/models/apply`, và quản trị người dùng bằng API hoặc `dxos admin`.

### Keycloak Admin Console

Gateway không mở Keycloak Admin Console mặc định: `/admin` và `/admin/*` trả 404, và `/swagger-ui.html` cùng `/swagger-ui/*` cũng vậy vì lõi không kèm Swagger UI.
Dịch vụ lõi gọi Admin API của Keycloak qua mạng nội bộ, nên quản lý tài khoản, vai và client không bị ảnh hưởng.
`dxos admin` và `dxos start` đặt tài khoản `admin` của realm bằng `kcadm.sh` trong container, không cần gateway.

Mở Admin Console khi cần vận hành:

1. Đặt `KEYCLOAK_ADMIN_CONSOLE=true` trong `deploy/.env`.
2. Chạy `docker compose up -d apisix-config` rồi `docker compose restart apisix` trong `deploy/`.
3. Mở `<địa chỉ>/admin/` và đăng nhập bằng `KEYCLOAK_ADMIN_USERNAME` và `KEYCLOAK_ADMIN_PASSWORD`; `dxos status` in địa chỉ này khi cờ đang bật.

Đặt lại `false` rồi làm lại bước 2 để đóng.
Các script kiểm ở `e2e/api` gọi Keycloak Admin API qua gateway nên cần cờ này bật (xem [`docs/04_operate/TESTING.md`](../04_operate/TESTING.md)).

### Quét mã độc tệp tải lên

Mọi tệp đính kèm được ClamAV quét trước khi xử lý và lưu.
Tệp nhiễm bị từ chối với HTTP 422 `ERR_FILE_INFECTED` và lần chặn được ghi vào `audit_log` (`FILE_INFECTED`, kèm tên mẫu mã độc).
ClamAV không trả lời thì tệp không được lưu và người dùng nhận HTTP 503 `ERR_SCAN_UNAVAILABLE`, vì tệp chưa quét không được coi là sạch (fail-closed).
`deploy/.env` sinh từ `.env.example` có sẵn `av` trong `COMPOSE_PROFILES` và `STORAGE_SCAN_HOST=clamav`, nên quét bật ngay từ lần cài đầu; ClamAV cần khoảng 1 GB RAM.
`dxos av off` tắt quét và `dxos av on` bật lại: lệnh sửa `COMPOSE_PROFILES` và `STORAGE_SCAN_HOST` trong `.env`, rồi khởi động hoặc gỡ ClamAV, tạo lại backend và khởi động lại APISIX nếu stack đang chạy.
Không dùng `dxos` thì sửa hai biến đó bằng tay (`COMPOSE_PROFILES` bỏ hoặc có `av`, `STORAGE_SCAN_HOST` để trống hoặc `clamav`) rồi `docker compose up -d`.
Quét tắt thì tệp nhiễm được lưu bình thường, và `dxos doctor` báo `WARN`.
`install.sh --upgrade` giữ nguyên lựa chọn của bản đã cài: bản chưa từng bật quét vẫn tắt, bật bằng `dxos av on`.
Chữ ký virus tải về lần đầu mất vài phút và được giữ trong volume `clamav_data`.
Image chính thức tự cập nhật chữ ký một lần mỗi ngày từ mạng phân phối của ClamAV; không dùng `curl` hay script riêng để tải chúng, vì ClamAV có thể giới hạn hoặc chặn cách tải đó.
Mã 429 trong log của `clamav` là bị giới hạn tốc độ (hay gặp ở IP máy chủ đám mây dùng chung), và chữ ký cũ vẫn dùng được cho đến lần cập nhật sau.
ClamAV chặn tải chữ ký với phiên bản đã hết hỗ trợ, nên nâng image `clamav/clamav` trong `clamav/Dockerfile` khi bản đang ghim tới hạn (chính sách ở https://docs.clamav.net/faq/faq-eol.html).
Mỗi lần clamd nạp lại chữ ký (hằng ngày và sau khi khởi động) nó không quét được khoảng 10 giây, và người dùng gặp 503 trong lúc đó; chờ rồi tải lại.
Thử bằng tệp EICAR (chuỗi kiểm thử chuẩn của ngành diệt virus): tệp chỉ gồm đúng chuỗi đó, đổi tên `.pdf` rồi đính vào một yêu cầu; `e2e/api/check_demo.py` tự làm bước này khi `STORAGE_SCAN_HOST` có giá trị, cùng với tệp sạch và tệp tải lên lúc ClamAV dừng, và nhóm chế độ lõi của job `Test the API` chạy nó trong CI.

## Mô hình nghiệp vụ

### Đổi mô hình bằng dòng lệnh

`dxos plan <tệp>` in kế hoạch của tệp mô hình mà không đổi gì; mã thoát 1 khi kế hoạch bị từ chối.
Kế hoạch in bằng chữ tiếng Anh: mô hình và phiên bản, mức rủi ro, mỗi thay đổi một dòng, hồ sơ đang xử lý, tác động lên hành động, chỗ bị đụng, dòng vi phạm, hồ sơ đã đóng được giữ nguyên, lý do từ chối và lệnh `dxos apply` kèm `--accept` cần dùng.
`dxos plan --json <tệp>` in JSON đầy đủ, gồm cả các câu lệnh SQL; không có `jq` thì lệnh luôn in JSON.
Thay đổi hành động của quy trình hiện từng hành động và từng thuộc tính đổi (nhãn, vai, người thực hiện `by_field` và `approvals`, `needs_note`, điều kiện kiểm, `require` thêm hoặc bỏ).
Hành động nhận thêm `require`:

- Kế hoạch vẫn ở mức SAFE và có thêm mục `impacts`.
- Mỗi hành động nêu số hồ sơ đang chờ ở trạng thái nguồn mà còn thiếu trường mới; trống hoặc chỉ có khoảng trắng cũng là thiếu.
- Hành động từ chối những hồ sơ đó cho đến khi bổ sung.
Chế độ `auto` của GitOps vẫn tự áp dụng kế hoạch SAFE, nên `impacts` chỉ là cảnh báo cho người đọc kế hoạch, không chặn lần áp dụng.
Kế hoạch còn nêu chỗ mà thay đổi kéo tới và chỗ lõi không nhìn thấy, để người sửa đọc trước khi áp dụng; cả hai không chặn lần áp dụng:

| Mục | Nghĩa | Ví dụ khi hạ ngưỡng của một nhánh duyệt |
|---|---|---|
| `To read again` | Vẫn chạy nhưng quyết định hoặc quyền đã khác | Hành động của nhánh còn lại |
| `Good to know` | Có người thấy khác đi, quyết định không đổi | Vai làm hành động vừa đổi |
| `Not seen` | Chỗ lõi không nhìn thấy | Ứng dụng ngoài, nơi nhận webhook, việc làm ngoài DX-OS |

`dxos plan --check <tệp>` thoát với mã 0 khi mô hình đang chạy giống tệp, 2 khi kế hoạch có thay đổi và 1 khi bị từ chối, để dùng trong pipeline.
`dxos apply <tệp> [--accept SAFE|MIGRATION|LOSS] [--json]` lấy kế hoạch rồi áp dụng với phiên bản của kế hoạch làm `base`.
Khi áp dụng thành công, lệnh in tên mô hình, phiên bản và các bước đã chạy bằng chữ tiếng Anh, còn `--json` in phản hồi JSON cho công cụ đọc.
Kế hoạch có mức cao hơn `--accept` (mặc định `SAFE`) thì bị từ chối với mã thoát 1 và không đổi gì; lệnh không bao giờ tự nâng mức.
Tệp giống mô hình đang chạy và không có gì lệch thì in "Nothing to apply" và thoát với mã 0.
Tệp giống nhưng bảng hoặc Keycloak đã lệch khỏi tệp thì kế hoạch ghi `repair`; `dxos apply` sửa phần lệch, và cần `--accept MIGRATION` khi kế hoạch ở mức đó.
Còn hồ sơ chưa đóng vi phạm ràng buộc phải dựng lại thì kế hoạch bị từ chối và nêu số dòng; sửa các dòng đó rồi áp dụng lại.
Việc kiểm lệch chỉ chạy khi xem kế hoạch hoặc áp dụng, không chạy lúc backend khởi động.

| Thừa do sửa tay | Cách xử lý |
|---|---|
| Bảng hoặc cột | Bị từ chối, không bị xóa |
| Vai ở client của mô hình, nhóm đơn vị | Không bị đụng |
| Chỉ mục hoặc ràng buộc | Bị xóa khi áp dụng, với mức `MIGRATION` |
Đường dẫn tương đối tính theo thư mục gõ lệnh.

Lệnh đăng nhập bằng client `dxos-cli` của realm, dùng `DXOS_CLI_SECRET` trong `.env`; tài khoản dịch vụ của client giữ vai `ADMIN`, và lịch sử áp dụng ghi tên nó (`service-account-dxos-cli`).
Bí mật nằm trong `.env` của máy chủ, nên chạy được trong pipeline GitOps trên chính máy đó.
Realm đã import từ trước chưa có client này: thêm client `dxos-cli` ở Keycloak Admin Console (mở theo [Keycloak Admin Console](#keycloak-admin-console)) hoặc dựng lại realm.

### Bản nháp mô hình

Bản nháp là tệp mô hình đã lưu trên hệ thống để một quản trị viên xem rồi mới áp dụng ([`API.md`](../03_integrate/API.md)).
`dxos model draft list` liệt kê các nháp đang mở, `--all` thêm nháp đã áp dụng và đã bỏ.
`dxos model draft show <số>` in nguồn, người lưu, lời yêu cầu, nội dung và kế hoạch của nháp so với mô hình đang chạy, kèm lệnh áp dụng.
`dxos model draft apply <số> --revision N [--accept MỨC]` áp dụng đúng lần sửa `N` đã đọc; nháp đã sửa sau đó thì bị từ chối và cần đọc lại.
Mô hình đã đổi phiên bản kể từ khi nháp được viết thì nháp ghi là cũ và không áp dụng được.
Chế độ chỉ lõi áp dụng nháp bằng các lệnh này.
Ở bảng điều khiển, trang **Bản nháp** liệt kê các nháp, tìm theo mã và lọc theo trạng thái, và mở màn xem lại của từng nháp: mục bị bỏ, kế hoạch, tệp mô hình so với bản trước và tóm tắt bằng câu chữ.
Tóm tắt đánh dấu từng dòng về vai, quyền, trường và quy trình là mới, đổi (kèm cũ và mới) hay bỏ, và mặc định chỉ hiện phần thay đổi.
Áp dụng, bỏ hoặc mở trong trình soạn ngay tại đó; kế hoạch cao hơn `SAFE` đòi xác nhận mức rủi ro.
Sửa trong trình soạn thì bấm **Lưu vào bản nháp** rồi áp dụng ở màn xem lại.
Tệp đang soạn mà chưa thuộc nháp nào thì **Lưu bản nháp** tạo nháp mới.
Địa chỉ `/console?draft=<số>` mở thẳng một nháp.

### Kết nối Agent soạn mô hình

Quản trị viên nối Agent của mình vào địa chỉ MCP `<GATEWAY_PUBLIC_URL>/mcp` để soạn mô hình.
Agent đọc đặc tả, mô hình và mẫu, kiểm tệp rồi lưu bản nháp; áp dụng và bỏ bản nháp do người làm.
Bản nháp lưu qua Agent kèm đường dẫn màn xem lại trên bảng điều khiển; ở chế độ lõi, kèm lệnh `dxos model draft show <số>`.
Trang **Agent của tôi** trên web ghi sẵn lệnh nối cho bản cài đang chạy, cùng địa chỉ MCP, mã client và địa chỉ callback để sao chép.
Với Claude Code:

```bash
claude mcp add --transport http --client-id dxos-agent --callback-port 18792 dxos http://localhost:9080/mcp
claude mcp login dxos
```

Lệnh thứ hai mở trang đăng nhập của DX-OS trên trình duyệt.
Sau khi đăng nhập, DX-OS hỏi bạn có cấp quyền cho `DX-OS agent` không; chỉ đồng ý khi chính bạn vừa chạy lệnh nối.
Máy không mở được trình duyệt thì thêm `--no-browser`, mở đường dẫn được in ra rồi dán lại địa chỉ trình duyệt được chuyển tới.
Agent khác cần hỗ trợ MCP qua streamable HTTP và đăng nhập OAuth bằng client khai sẵn `dxos-agent`, callback `http://localhost:18792/callback`, hoặc `http://localhost:18792/callback/` kèm một mã riêng của Agent.
DX-OS không hỗ trợ Dynamic Client Registration, nên cấu hình của Agent phải khai mã client này.

Với Codex, chạy một lệnh kèm cổng callback cố định; Codex tự lưu cấu hình, mở trình duyệt đăng nhập và thêm mã riêng vào sau `/callback/`, mà `dxos-agent` đã nhận sẵn:

```bash
codex mcp add -c mcp_oauth_callback_port=18792 dxos --url http://localhost:9080/mcp --oauth-client-id dxos-agent
```

Nếu sau này phiên bị thu hồi và cần đăng nhập lại, chạy:

```bash
codex mcp login -c mcp_oauth_callback_port=18792 dxos --scopes openid,offline_access
```

Không đặt `-c mcp_oauth_callback_port=18792` thì Codex chọn cổng ngẫu nhiên và Keycloak từ chối địa chỉ callback (có thể đặt sẵn `mcp_oauth_callback_port = 18792` ở đầu `~/.codex/config.toml`).
Lệnh `claude mcp add` không dùng được cho Codex.

Agent dùng callback riêng thì khai địa chỉ đó vào `AUTHORING_AGENT_REDIRECT_URIS` rồi chạy `dxos start` (chạy từ mã nguồn: `docker compose up -d` trong `deploy/`).
Ví dụ với Antigravity, đặt trong `deploy/.env`:

```bash
AUTHORING_AGENT_REDIRECT_URIS=https://antigravity.google/oauth-callback
```

và thêm vào `mcp_config.json` của Antigravity, thay địa chỉ bằng địa chỉ MCP của bản cài:

```json
{
  "mcpServers": {
    "dxos": {
      "serverUrl": "http://localhost:9080/mcp",
      "oauth": { "clientId": "dxos-agent" }
    }
  }
}
```

Mã đăng nhập được gửi tới địa chỉ khai thêm, nên chỉ khai địa chỉ của Agent mà đơn vị tin dùng.

Mỗi người cắt phiên Agent của mình ở trang **Agent của tôi**; quản trị viên cắt phiên của người khác ở **Tích hợp** → **Agent (MCP)**:

- **Thu hồi** cắt một phiên.
  Phiên là một lần đăng nhập của trình duyệt đã nối Agent, và các Agent nối trong cùng lần đăng nhập đó chung phiên.
  Trình duyệt đó còn đăng nhập trên phiên thì cũng bị đăng xuất, và hộp xác nhận nói trước.
- **Ngắt mọi Agent** cắt mọi phiên Agent của một người mà không đăng xuất trình duyệt nào; lần nối sau DX-OS hỏi cấp quyền lại.
- Agent bị cắt bị từ chối ngay ở yêu cầu kế tiếp và phải đăng nhập lại.
- Đăng xuất web không cắt Agent.

Ở chế độ lõi, xem và thu hồi bằng `/api/v1/agent-sessions` ([`docs/03_integrate/API.md`](../03_integrate/API.md)).

| Biến trong `deploy/.env` | Ý nghĩa |
|---|---|
| `AUTHORING_AGENT_CALLBACK_PORT` | Cổng trên máy người dùng mà trình duyệt trả về sau đăng nhập, mặc định 18792 |
| `AUTHORING_AGENT_REDIRECT_URIS` | Địa chỉ callback thêm cho Agent khác, cách nhau bằng dấu phẩy: `https`, hoặc `http` của `localhost`; không nhận ký tự đại diện |
| `AUTHORING_AGENT_IDLE_DAYS` | Số ngày không dùng thì phiên của Agent hết hạn, mặc định 7; tối đa theo offline session của realm (mặc định 30 ngày) |
| `AUTHORING_AGENT_MINUTE_LIMIT` | Số lượt mỗi phút các Agent của một người gọi được, mặc định 120 |
| `AUTHORING_CLIENT_ID` | Tên client Keycloak của dịch vụ soạn, mặc định `dxos-authoring` |
| `AGENT_RECORDS_CLIENT_ID` | Tên client Keycloak để đọc hồ sơ thay người dùng, mặc định `dxos-agent-records`; hai tên này phải khác nhau và khác `dxos-agent` |

Đổi biến thì chạy lại `dxos start` hoặc `docker compose up -d`; `authoring-sso` cập nhật các client của Agent lúc khởi động và không đổi client, người dùng hay vai khác.
`dxos start` và `dxos update` chờ `authoring-sso` xong; chạy `docker compose up -d` thì chờ `docker compose ps -a authoring-sso` báo đã thoát, khoảng một phút, trước khi đăng nhập Agent.
Nếu mật khẩu quản trị Keycloak trong `deploy/.env` không còn đúng, `authoring-sso` chỉ ghi cảnh báo; xem `docker compose logs authoring-sso`.
Token của Agent chỉ gọi được dịch vụ `authoring`, không gọi thẳng lõi.
Ranh giới này không giữ được nếu người dùng đưa cho Agent mật khẩu quản trị hoặc terminal của máy chủ.

### Cho nhân viên dùng Agent đọc hồ sơ

Ai có tài khoản cũng nối được Agent của mình, bằng cùng địa chỉ MCP và cùng lệnh nối ở trên.
Agent của người không phải quản trị viên chỉ có công cụ đọc hồ sơ, và công cụ soạn sẵn việc khi người đó đã đồng ý lúc đăng nhập.

1. Mở loại hồ sơ cho Agent bằng khóa `ai.agents` trong tệp mô hình: `read` để đọc, `prepare` để đọc và soạn sẵn ([cách khai](../02_build/MODEL.md#cho-agent-đọc-hồ-sơ)); mặc định mọi loại đều đóng.
2. Bật HTTPS nếu Agent nằm ở máy khác máy chủ ([Triển khai lên máy chủ](./DEPLOY.md)).
3. Chỉ nhân viên tới trang **Agent của tôi** và hướng dẫn [Dùng Agent của bạn](https://khuongspring.github.io/DX-OS/docs/huong-dan/agent-cua-ban).

- Agent đã nối từ trước bản có tính năng này bị báo `invalid_scope`: người dùng đăng nhập lại và đồng ý thêm quyền đọc hồ sơ và soạn sẵn việc.
- Bản cài dùng chứng chỉ nội bộ thì khai chứng chỉ gốc cho Agent; với Claude Code:

```bash
export NODE_EXTRA_CA_CERTS=/duong-dan/chung-chi-goc.crt
```

- Bản Agent soạn sẵn mà không ai đổi trong 30 ngày thì bị xóa; đổi số ngày bằng `AGENT_PREPARATION_DAYS`.
- Muốn ngừng ngay với mọi người: bỏ `ai.agents` rồi áp dụng lại mô hình, có hiệu lực từ lần đọc kế tiếp; chỉ ngừng việc soạn sẵn thì đổi `prepare` thành `read`.
- Tra Agent của ai đã đọc hồ sơ nào bằng các dòng `AGENT_READ`, và đã soạn gì bằng `AGENT_PREPARE`, của nhật ký quản trị ([Giám sát và nhật ký](./MONITORING.md)).

> [!WARNING]
> Nội dung hồ sơ mà Agent đọc được gửi tới dịch vụ AI của từng người, ngoài tầm kiểm soát của DX-OS.
> Quy định trước nhân viên được dùng Agent nào.

### Soạn bằng hội thoại trong Console

Quản trị viên không có Agent riêng mô tả nhu cầu bằng lời bằng nút **Sinh mô hình từ mô tả** ở trang **Mô hình** của bảng điều khiển.
AI hỏi lại chỗ thiếu, kiểm tệp, tự sửa theo lỗi rồi lưu bản nháp; người xem lại và áp dụng như mọi bản nháp.
Nút chỉ hiện khi đã cấu hình một dịch vụ AI; nền tảng không kèm và không bắt buộc dịch vụ hay mô hình nào.
Trang **Tích hợp** → **Dịch vụ AI** cho biết dịch vụ đã bật chưa, dịch vụ và mô hình nào nhận nội dung, khóa đã đặt hay chưa, và các biến cần đặt.
Nút **Thử kết nối** trên trang đó gọi một lượt ngắn kèm một công cụ, tính vào số lượt mỗi giờ, và báo riêng khi không gọi được dịch vụ, khóa bị từ chối, không có địa chỉ hoặc mô hình, hay dịch vụ từ chối yêu cầu.
Trang chỉ đọc: địa chỉ, mô hình và khóa đặt trong `deploy/.env`, và khóa không gửi về trình duyệt.
Cùng dịch vụ đó rà bản nháp từ cả hai nguồn khi người xem bấm **Nhờ AI rà** trên màn xem lại: một lượt đọc riêng nêu chỗ đáng ngờ, không chặn áp dụng và không sửa nháp.
Cảnh báo có thể sai hoặc thiếu, nên không thay cho việc xem lại; chưa cấu hình thì màn xem lại ghi là không có rà soát của AI.
Dịch vụ đó cần phục vụ `chat/completions` kiểu OpenAI-compatible có gọi công cụ (tool calling); đây là giao diện phổ biến trên thực tế, không phải chuẩn của tổ chức tiêu chuẩn.

```bash
# deploy/.env
AUTHORING_LLM_BASE_URL=http://host.docker.internal:8080/v1
AUTHORING_LLM_MODEL=<tên mô hình của dịch vụ>
AUTHORING_LLM_API_KEY=
```

Ví dụ trên trỏ tới một máy chủ suy luận chạy ngay trên máy cài; máy chủ đó phải nghe ở địa chỉ mà container gọi tới được.
Với `llama-server` của llama.cpp, thêm `--jinja` để gọi được công cụ.
Mô hình có chế độ suy nghĩ thì tắt chế độ đó trong template, ví dụ `--chat-template-kwargs '{"enable_thinking":false}'`; cắt phần suy nghĩ bằng `--reasoning-budget 0` có thể làm mô hình trả lời bằng chữ thay vì gọi công cụ.
Mỗi lượt gửi kèm hướng dẫn định dạng tệp mô hình, nên mô hình cần cửa sổ ngữ cảnh từ khoảng 32 nghìn token.
Trên máy chỉ có CPU, lần gọi đầu sau khi bật máy chủ suy luận đọc cả hướng dẫn nên có thể quá thời hạn của lượt; các lượt sau dùng lại phần đã đọc và nhanh hơn nhiều.
Mô hình nhỏ đủ chạy trên CPU thường gọi được công cụ nhưng ít khi viết đúng tệp, nên đo bằng bộ đề dưới đây trước khi dùng.

| Biến trong `deploy/.env` | Ý nghĩa |
|---|---|
| `AUTHORING_LLM_BASE_URL` | Địa chỉ của dịch vụ, thường kết thúc bằng `/v1` |
| `AUTHORING_LLM_MODEL` | Tên mô hình; thiếu địa chỉ hoặc tên thì hội thoại tắt |
| `AUTHORING_LLM_API_KEY` | Khóa của dịch vụ, để trống nếu máy chủ không đòi; chỉ dịch vụ soạn giữ |
| `AUTHORING_LLM_HOURLY_LIMIT` | Số lượt hội thoại và rà bản nháp của mỗi người trong một giờ, mặc định 60 |

Đổi biến thì chạy lại `docker compose up -d`.
Lời người soạn, tệp mô hình, mẫu và bản nháp mà AI đọc được gửi tới địa chỉ đã cấu hình; ô hội thoại và màn xem lại ghi rõ địa chỉ đó, và hồ sơ cùng tài khoản không được gửi đi.
Dịch vụ soạn không lưu hội thoại: sang trang khác của web rồi quay lại thì còn, tải lại trang, đóng tab hoặc đăng xuất thì mất, bản nháp thì vẫn còn.
Mỗi người chạy một lượt một lúc, và một lượt phải xong trong thời hạn phiên đăng nhập (khoảng 5 phút).
Một lượt soạn thường gọi mô hình vài lần đến hơn mười lần, nên hạn mức theo phút và theo ngày của dịch vụ cần đủ cho mức đó; gói miễn phí thường rất thấp.
Dịch vụ ngoài có điều khoản riêng về việc giữ và dùng nội dung gửi tới; đọc điều khoản trước khi đưa mô hình thật vào.

Đo chất lượng soạn của mô hình đã cấu hình bằng bộ đề ở `authoring/eval/cases.json`, trên stack phát triển vì lệnh dùng tài khoản thử:

```bash
python3 e2e/api/eval_authoring.py
```

### Kiểm tệp mô hình và rào chắn của lõi

`dxos lint <tệp>...` chạy được khi chưa có `deploy/.env`; hợp đồng đầu vào, đầu ra và mã thoát ở [`docs/02_build/MODEL.md`](../02_build/MODEL.md#kiểm-tệp-trước-khi-áp-dụng).
Nó chạy `dxos-lint.jar` trong image backend, hoặc trên Java 21 của máy khi đặt `DXOS_LINT_JAR`.

`dxos conformance <mô hình>` chạy `e2e/api/check_conformance.py` trên stack này, cho một mô hình đã áp dụng:
- Trạng thái của hồ sơ có quy trình không ghi được qua API dữ liệu (403).
- Yêu cầu không có token bị từ chối (401).
- Người dùng của mô hình không chạm tới dữ liệu của mô hình khác.

Mỗi kiểm in một dòng `PASS` hoặc `FAIL` kèm nhãn `CF-xx`, và mã thoát là 1 khi có kiểm hỏng, kể cả khi mô hình chưa được áp dụng.
Lệnh cần stack đang chạy, Python 3 và `KEYCLOAK_ADMIN_CONSOLE=true` (xem [Keycloak Admin Console](#keycloak-admin-console)), vì nó gọi Keycloak Admin API qua gateway.
Nó tạo client `dxos-check` (đăng nhập bằng mật khẩu) và người dùng thử `cf_<mô hình>` trong Keycloak, nên dùng trên stack tạm của CI hoặc máy dev.
Stack có `PUBLIC_HOST` khác `localhost` từ chối chạy nếu thiếu `--allow-test-users`.

### Tệp mô hình lúc khởi động

`dxos start <tệp>...` chép các tệp vào `deploy/model/` (chỉ giữ các tệp vừa đưa vào), ghi tên chúng theo thứ tự, cách nhau bằng dấu phẩy, vào `DXOS_MODEL_FILE` trong `.env` và khởi động lại backend nếu nó đang chạy.
Tên tệp chỉ gồm chữ, số, dấu chấm, gạch ngang và gạch dưới, và hai tệp không được trùng tên.
Backend chờ Keycloak trả lời (tối đa 300 giây) rồi áp dụng lần lượt từng tệp với người thực hiện `bootstrap`, và chỉ khi tệp chưa từng được áp dụng, kế hoạch ở mức an toàn không có từ chối hay dòng vi phạm, và mô hình không có lần áp dụng dở.
Mỗi tệp ghi đúng một dòng `Model bootstrap: <kết quả> <chi tiết>` ở mỗi lần khởi động, và `dxos start` in từng dòng:

| Kết quả | Ý nghĩa |
|---|---|
| `applied` | Đã áp dụng, kèm tên mô hình và phiên bản |
| `unchanged` | Mô hình đang chạy chính tệp này |
| `skipped` | Không áp dụng, kèm lý do; xử lý ở bảng điều khiển |
| `failed` | Tệp không đọc được hoặc không qua kiểm tra (kèm dòng và cột), Keycloak không trả lời kịp, hoặc việc áp dụng lỗi giữa chừng |

Backend chạy ở mọi kết quả, và một tệp lỗi không chặn các tệp sau nó.
Hai tệp cùng tên mô hình thì tệp đứng sau là `skipped`.
`dxos start` chờ đủ dòng kết quả của mọi tệp, tối đa 300 giây (đổi bằng `DXOS_MODEL_TIMEOUT`), rồi thoát với mã 4; có tệp `failed` thì thoát với mã 3.
Backend chỉ đọc tệp khi khởi động, nên `dxos start` không tham số trên hệ thống đang chạy không đọc lại tệp.
Tệp hỏng vẫn nằm trong `.env` và được báo lại ở mỗi lần backend khởi động cho đến khi sửa hoặc thay.
Cấu hình đặt tên các tệp ở `DXOS_MODEL_FILE`, cách nhau bằng dấu phẩy, và thư mục chứa chúng ở `ENGINE_MODEL_DIR` (`/models` trong container).

### Nâng format tệp mô hình

`dxos model upgrade <tệp>` gọi API nâng format và in unified diff mà không ghi tệp.
`dxos model upgrade --write <tệp>` in cùng diff rồi ghi toàn bộ kết quả vào file tạm cùng thư mục và rename qua tệp gốc.
Quyền, chủ sở hữu và nhóm của tệp được giữ lại (không giữ được chủ sở hữu thì lệnh cảnh báo), nội dung được ghi xuống đĩa trước khi rename, và tệp là liên kết mềm thì nâng tệp đích còn liên kết giữ nguyên.
Format `0` được nâng tuần tự lên format hiện hành `1`; chạy lại format `1` không đổi nội dung, còn format mới hơn bản lõi hoặc thiếu một bước migration bị từ chối.
Sau khi ghi tệp đã nâng, `dxos apply` lần đầu tạo thêm một phiên bản không đổi bảng hay quyền nào (kế hoạch báo SAFE, không có thay đổi), và `dxos plan --check` trả 2 cho đến lúc đó.

Nếu lệnh lỗi trước rename, tệp gốc giữ nguyên.
Xóa file `.dxos-model-upgrade.*` còn sót sau khi máy bị dừng đột ngột, sửa nguyên nhân rồi chạy lại; sau khi rename, khôi phục bằng Git hoặc bản sao lưu nếu cần.

### Kéo từ git (GitOps)

`dxos gitops sync` kéo từ git hai thứ, mỗi thứ một kho và một chế độ riêng, và cần `git` trên máy chạy `dxos` (thêm `ssh` cho địa chỉ SSH):

- **Hạ tầng:** thư mục `deploy/`, cấu hình cổng vào và số phiên bản image của bản cài, từ một kho DX-OS.
- **Mô hình:** các tệp mô hình nghiệp vụ, từ một kho của người triển khai.

Cấu hình trong `deploy/.env`, mẫu ở `.env.example`:

| Biến | Ý nghĩa |
|---|---|
| `GITOPS_INFRA_REPO` | Kho DX-OS chứa `deploy/` và `sso/`: `https://`, `ssh://`, `user@host:đường/dẫn`, `file://` hoặc đường dẫn tuyệt đối; để trống thì không kéo hạ tầng |
| `GITOPS_INFRA_REF` | Tag phát hành `vX.Y.Z` (đổi luôn `DXOS_IMAGE_TAG` thành tag đó) hoặc nhánh (giữ nguyên `DXOS_IMAGE_TAG`), mặc định `main` |
| `GITOPS_INFRA_MODE` | `report`, `approve` hoặc `auto`, mặc định `report` |
| `GITOPS_REPO` | Kho chứa tệp mô hình, cùng dạng địa chỉ; để trống thì không kéo mô hình |
| `GITOPS_REF`, `GITOPS_PATH`, `GITOPS_MODE` | Nhánh hoặc tag (mặc định `main`), thư mục chứa các tệp `.yaml` hoặc `.yml` không đệ quy (mặc định `models`), chế độ (mặc định `report`) |
| `GITOPS_SSH_KEY`, `GITOPS_KNOWN_HOSTS` | Đường dẫn tuyệt đối tới deploy key chỉ đọc và tệp `known_hosts`, đặt ngoài git, dùng cho cả hai kho |
| `GITOPS_REQUIRE_SIGNED`, `GITOPS_ALLOWED_SIGNERS` | `true` thì chỉ nhận commit có chữ ký SSH của người trong tệp `allowed_signers`, cho cả hai kho |

`.env` chỉ giữ đường dẫn tới khóa, không giữ nội dung khóa.
Nên dùng địa chỉ SSH với deploy key chỉ đọc; địa chỉ `https://` có token trong URL làm token nằm trong cấu hình của bản sao ở `deploy/gitops/`, thư mục chỉ chủ sở hữu đọc được.
Địa chỉ SSH kiểm host theo `GITOPS_KNOWN_HOSTS` hoặc `~/.ssh/known_hosts`, không tự chấp nhận host lạ.

Mỗi lượt kéo ref đã cấu hình, xác minh chữ ký nếu bật, rồi so với bản cài.
Kết quả mỗi mục là một trong `in-sync`, `drift`, `pending`, `rejected`, `applied` và `failed`.
Ba chế độ khác nhau ở việc có áp dụng hay không:

- `report` chỉ báo lệch (`drift`) và không đổi gì.
- `approve` để thay đổi nằm chờ (`pending`) cho đến khi người có quyền chạy `dxos gitops approve [infra] <commit>`.
- `auto` tự áp dụng; chi tiết khác nhau giữa hai nguồn ở dưới.

Commit không có chữ ký hợp lệ khi `GITOPS_REQUIRE_SIGNED=true` bị từ chối cả lượt, lệnh thoát với mã 1 và không áp dụng gì.
Lượt lỗi, như kho không với tới được hay một lần áp dụng thất bại, được thử lại ở lượt sau.
Sự duyệt gắn với một commit và hết khi thay đổi được áp dụng; một lệch khác về sau cần duyệt lại.
`dxos gitops install` chạy `sync` mỗi 5 phút bằng systemd user timer, `uninstall` gỡ; lượt chạy bỏ qua khi stack đã dừng bằng `dxos stop`.
`dxos doctor` kiểm các biến `GITOPS_*` khi một trong hai kho có giá trị.

**Hạ tầng.**
Lệnh so các tệp chạy của kho (cùng danh sách mà `install.sh` chép) với bản cài, và so tag image nếu `GITOPS_INFRA_REF` là tag phát hành.
Mục `infra` báo số tệp đổi, thêm và bỏ.
Áp dụng là chạy `install.sh --upgrade` từ bản sao trong kho rồi `update.sh`, đúng như `dxos update`: giữ `.env`, `data/` và `apisix/local.yaml`, kiểm cấu hình cổng vào trước khi thay container, chỉ tạo lại container có image đổi.
Nếu `update.sh` lỗi, ví dụ kéo image thất bại, mục `infra` ở trạng thái `failed` và `update.sh` chạy lại ở lượt sau cho đến khi xong, dù tệp đã khớp kho.
Stack đang dừng thì chỉ thay tệp, và stack dùng chúng khi khởi động.
`auto` cho hạ tầng bắt buộc `GITOPS_REQUIRE_SIGNED=true`, vì đây là thay đổi không có người bấm.
Nâng cấp không quay lui được cơ sở dữ liệu của Keycloak, nên cần sao lưu trước khi bật `auto`.
`dxos reconcile` vẫn lo phần tự phục hồi từng phút: container bị xóa hay lệch được tạo lại theo khai báo.
Áp dụng chạy `install.sh` lấy từ chính kho, tức mã trong kho chạy trên máy này; người chạy `dxos gitops approve infra` cần đọc diff của `deploy/` trước, và kho hạ tầng chỉ nên ghi được bởi người tin cậy.

**Mô hình.**
Mỗi tệp được lập kế hoạch rồi áp dụng bằng `dxos apply`.
`auto` chỉ áp dụng kế hoạch mức `SAFE`; kế hoạch cao hơn nằm chờ như ở `approve`, kể cả kế hoạch cấp thêm hoặc mở rộng quyền của một vai.
`dxos gitops approve <commit> [--accept MỨC]` duyệt đến mức nêu (mặc định `SAFE`), và phải nêu mức của kế hoạch nếu cao hơn.
Kế hoạch bị từ chối (`rejected`) không bao giờ được áp dụng, và một tệp lỗi không chặn các tệp khác.
Muốn quay lại thì `git revert` ở kho rồi để lượt sau kéo về; kế hoạch mất dữ liệu vẫn phải được duyệt ở mức `LOSS`, và phiên bản mô hình cũ vẫn quay về được bằng API quay lui.

`dxos gitops status [models|infra]` in lượt gần nhất và thoát với mã 0 khi mọi mục khớp, 2 khi còn mục lệch hoặc chờ duyệt, 1 khi lượt gần nhất lỗi.
`deploy/gitops/<models|infra>/history.log` ghi một dòng mỗi khi commit hoặc kết quả của một mục đổi; lỗi của lần áp dụng gần nhất nằm ở `last-apply-error.log` cùng thư mục.
Ví dụ kho mô hình kèm workflow dán kế hoạch vào pull request ở [`examples/model-repo`](../../examples/model-repo/README.md).

### Lần áp dụng dừng giữa chừng

Mô hình có lần áp dụng dừng giữa chừng bị đóng với người dùng và hiện nhãn "Đang dừng dở" ở bảng điều khiển.
Chọn Tiếp tục để hoàn tất, hoặc Hủy bỏ để đưa các bảng về phiên bản đang chạy; chạy `deploy/backup.sh` trước khi Hủy bỏ nếu cần giữ dữ liệu.
Nhóm đơn vị mà lần dở đã tạo ở Keycloak không bị xóa, vì các mô hình dùng chung nhóm theo tên; quản trị viên xóa nhóm rỗng ở Keycloak nếu muốn.
Trước khi áp dụng thay đổi mức mất dữ liệu (`accept=LOSS`), chạy `deploy/backup.sh`.

### Ngừng dùng và gỡ mô hình

Tab Mô hình của Console có nút Ngừng dùng, Mở lại và Gỡ hẳn; `dxos model retire|reopen|remove` làm cùng việc.
Quy tắc và những gì còn lại sau khi gỡ nằm ở [`MODEL.md`](../02_build/MODEL.md#ngừng-dùng-và-gỡ-mô-hình).

- Chạy `deploy/backup.sh` hoặc `dxos archive` trước khi gỡ hẳn nếu cần giữ dữ liệu.
- Mô hình đã ngừng dùng gỡ được cả khi còn hồ sơ đang xử lý; hộp thoại và kế hoạch của `dxos model remove` nêu số hồ sơ sẽ mất.
- Mở lại một mô hình dời hạn xử lý của hồ sơ đang xử lý đúng thời gian đã ngừng, và `auto_close` tính từ lúc mở lại; hồ sơ đã quá hạn từ trước khi ngừng vẫn có thể nhận thông báo quá hạn hay leo thang khi hạn mới qua.
- Lần gỡ dừng giữa chừng làm mô hình hiện nhãn "Đang dừng dở"; chọn Tiếp tục để hoàn tất.

### Chạy thử bản nháp

Mở một bản nháp ở Console có khung Chạy thử; `dxos model test` chạy cùng việc từ dòng lệnh.
Quy tắc và cú pháp kịch bản nằm ở [`MODEL.md`](../02_build/MODEL.md#chạy-thử-và-kịch-bản-kiểm).

- Bản tạm tốn một schema và một bản triển khai quy trình trong lúc mở; tối đa ba bản cùng lúc.
- Mở thêm khi đã đủ thì bản cũ nhất của cùng người đóng lại.
- Backend khởi động lại thì mọi bản tạm bị xóa.
- Giới hạn chỉnh bằng `engine.trial.max` và `engine.trial.minutes`.
### Mô hình đã lưu không còn qua bộ kiểm

Khi một bản mới siết thêm một luật kiểm, phiên bản đã lưu của một mô hình có thể vi phạm luật đó.

| Tình huống | Kết quả |
|---|---|
| Bỏ phần vi phạm vẫn an toàn | Mô hình tiếp tục chạy; danh sách mô hình (`GET /api/v1/models`) ghi `warnings` về phần đã bị bỏ. Hiện chỉ có `auto_close` gọi hành động cần ghi chú, và `auto_close` đó không chạy |
| Không bỏ được | Mô hình bị loại khỏi hoạt động: danh sách ghi `leftOut` kèm `problems`, các yêu cầu dữ liệu của nó trả 409 nêu lý do, `dxos_models_left_out` khác 0 và log ghi lý do khi khởi động |

Dữ liệu và các phiên bản đã lưu không mất.

- Mô hình có `warnings` sửa bằng cách sửa tệp mô hình rồi `dxos apply`: lần áp dụng tạo phiên bản mới và xóa cảnh báo.
- Mô hình `leftOut` chưa sửa được bằng `dxos apply`, vì kế hoạch và lần áp dụng đọc phiên bản đã lưu trước và gặp lại chính lỗi đó.

> [!NOTE]
> Mô hình `leftOut` chạy lại khi phiên bản đã lưu qua được bộ kiểm, và hiện chỉ sửa được ở bảng `engine.model_version`.

## Người dùng, ứng dụng ngoài và dự án

### Quản trị người dùng

Trang Người dùng của bảng điều khiển (`/console`, ADMIN) cho tìm người dùng, xem vai theo từng ứng dụng, gán và gỡ vai và đơn vị của các mô hình đang chạy, tạo người dùng, khóa và mở, đặt lại mật khẩu.
Mật khẩu tạm do hệ thống sinh, hiện một lần và người dùng phải đổi ở lần đăng nhập đầu.
Tên đăng nhập, email, họ tên hoặc mật khẩu tạm sai khuôn bị từ chối với 400 nêu trường và lý do; hộp thoại Tạo người dùng kiểm tên đăng nhập và email trước khi gửi.
Vai chỉ thấy hồ sơ của đơn vị mình (quyền `unit`) có ghi chú ở hộp thoại người dùng, và hộp thoại nhắc khi người đó chưa thuộc đơn vị nào mà mô hình khai, vì danh sách hồ sơ của họ sẽ rỗng.
Vai `ADMIN` của nền tảng không cấp được ở trang này; cấp ở Keycloak Admin Console (Users, Role mapping), mở theo [Keycloak Admin Console](#keycloak-admin-console).
Người dùng đăng nhập bằng nhà cung cấp ngoài, chính sách mật khẩu và MFA do Keycloak quản lý.
Backend cần tài khoản dịch vụ `dxos-backend-admin` có quyền client và scope `kc-admin-api`; `update.sh` gán scope này cho Keycloak dựng từ trước (xem [`sso/README.md`](../../sso/README.md)).

### Ứng dụng ngoài

Một dịch vụ ngoài gọi API bằng token máy.
Đăng ký nó theo một trong ba cách:

- Trang **Ứng dụng ngoài** của bảng điều khiển (`/console`, vai ADMIN).
- `dxos client add <tên> --model <mô hình> --role <vai>`.
- `dxos connect`, khi cần nối một ứng dụng với một hay nhiều vai.

**Cách hoạt động**

- Mỗi ứng dụng là một client Keycloak `dxos-app-<tên>` dạng client credentials, giữ đúng một vai của một mô hình.
- Vai `ADMIN` và các vai của nền tảng không cấp được.
- Ứng dụng lấy token bằng `grant_type=client_credentials` ở `<địa chỉ>/realms/dxos/protocol/openid-connect/token`, rồi gọi API dữ liệu của mô hình đó.
- Mô hình khác, API quản trị và API người dùng trả 403.

> [!IMPORTANT]
> Mã bí mật hiện một lần khi đăng ký hoặc đổi.
> Hệ thống không giữ lại và không ghi vào nhật ký hay lịch sử.

**`dxos connect`**

```bash
dxos connect <mô hình> --role R [--role R ...]
```

Một lệnh làm cho mọi vai:

- Đăng ký client `dxos-app-<mô hình>-<vai>`.
- Ghi `DXOS_BASE_URL`, `DXOS_<VAI>_CLIENT_ID` và `DXOS_<VAI>_CLIENT_SECRET` vào `.env` ở thư mục hiện tại, quyền `600` khi tạo mới.
- Đăng nhập thử bằng client đầu tiên.
- In hai dòng cần thêm vào `docker-compose.yml` của ứng dụng.

Chạy lại thì client đã có secret trong tệp được giữ nguyên; client đã đăng ký mà tệp không có secret của nó cần `--rotate`.

| Cờ | Đổi gì |
|---|---|
| `--app` | Tên dùng để đặt tên client |
| `--prefix` | Tiền tố biến |
| `--env-file` | Tệp ghi |
| `--base-url` | Địa chỉ ghi vào `DXOS_BASE_URL`; mặc định `http://host.docker.internal:<cổng>`, dùng được từ container cùng máy khi service có `extra_hosts: ["host.docker.internal:host-gateway"]` |

**Lệnh `dxos client`**

| Lệnh | Làm gì |
|---|---|
| `add`, `rotate` kèm `--env <TIỀN_TỐ>` (ví dụ `--env DXOS_REQUESTER`) | Chỉ in hai dòng `<TIỀN_TỐ>_CLIENT_ID=...` và `<TIỀN_TỐ>_CLIENT_SECRET=...`, nối thẳng vào `.env` của ứng dụng bằng `>>` |
| `list` | Liệt kê ứng dụng kèm mô hình và vai |
| `test <tên>` | Đăng nhập bằng client đó rồi gọi API của mô hình của nó, và nói bước nào hỏng: không tới được địa chỉ, sai mã bí mật hay mô hình chưa áp dụng |
| `role <tên> --role <vai>` | Chuyển ứng dụng sang vai khác của cùng mô hình, giữ nguyên tên và mã bí mật; cũng có nút đổi vai ở trang Ứng dụng ngoài |
| `rotate <tên>` | Cấp mã mới; mã cũ hết hiệu lực ngay |
| `remove <tên>` | Xóa client; hồ sơ ứng dụng đã tạo vẫn còn |

- `dxos client test` lấy mã bí mật từ `--secret-file`, biến `DXOS_CLIENT_SECRET` hoặc hỏi lúc chạy, không bao giờ nằm trên dòng lệnh; `--url` đổi địa chỉ cổng vào cần thử.
- Đổi sang mô hình khác thì gỡ ứng dụng rồi đăng ký lại.
- Tài khoản dịch vụ của ứng dụng không hiện trong danh sách người dùng.
- Nhật ký quản trị ghi `CLIENT_CREATED`, `CLIENT_SECRET_ROTATED` và `CLIENT_DELETED` kèm tên ứng dụng; khi tạo hoặc xóa còn ghi mô hình và vai của nó.
- Lệnh dùng client `dxos-cli` như `dxos plan`, nên cần `DXOS_CLI_SECRET` trong `.env`.

> [!NOTE]
> Token đã cấp trước khi đổi mã, đổi vai hoặc xóa ứng dụng vẫn dùng được đến khi hết hạn, tối đa khoảng 5 phút.
> Token của lần đổi vai vẫn mang vai cũ cho đến lúc đó.

#### Giao diện trình duyệt ngoài

Đăng ký một giao diện ở tên miền khác bằng một hoặc nhiều redirect URI chính xác:

```bash
dxos client browser add partner-ui \
  --redirect-uri https://partner.example/auth/callback \
  --redirect-uri https://partner.example/silent-renew
```

Lệnh tạo public client `dxos-browser-partner-ui` dùng Authorization Code với PKCE S256, không có secret, password grant hay service account.
Mỗi origin của redirect được thêm vào `CORS_ALLOWED_ORIGINS` trong `deploy/.env`; backend đang chạy được tạo lại để nhận cấu hình.
Token có audience `dxos-api`, vai của người dùng và nhóm đơn vị như web chính.

Redirect phải dùng HTTPS, trừ `localhost`, `127.0.0.1` và `[::1]` được dùng HTTP khi phát triển.
Không nhận wildcard, user info, fragment, host hoặc cổng sai; `CORS_ALLOWED_ORIGINS` chỉ nhận origin, không có path, query hay dấu `/` cuối.
`dxos doctor` kiểm allowlist trước khi khởi động.

`dxos client browser list` liệt kê client trình duyệt.
`dxos client browser remove partner-ui` xóa client nhưng giữ origin trong allowlist vì giao diện khác có thể dùng chung; xóa origin không còn dùng khỏi `CORS_ALLOWED_ORIGINS` rồi tạo lại backend.
Hướng dẫn cấu hình ứng dụng từ đầu đến cuối ở [`docs/03_integrate/EXTENSIONS.md`](../03_integrate/EXTENSIONS.md#giao-diện-ngoài).

### Dự án

Một dự án gom các mô hình và các ứng dụng ngoài mà một nơi tích hợp dùng, để lọc danh sách và xem một thay đổi chạm tới ai.
Nó là tên gọi để quản trị và để chia việc quản trị người dùng: dự án không cô lập dữ liệu, không cấp quyền đọc hay ghi dữ liệu, và vai vẫn là `dxos-m-<mô hình>`.
`ADMIN` của hệ thống vẫn quản trị tất cả; quản trị viên của một dự án chỉ quản trị người dùng trong dự án đó (xem [Thành viên và quản trị viên dự án](#thành-viên-và-quản-trị-viên-dự-án)).
Dự án nằm ngoài tệp mô hình, nên đổi dự án không tạo phiên bản mới và không cần áp dụng lại.
Hệ thống không đoán dự án từ tên mô hình, tên ứng dụng hay người áp dụng; chỉ có liên kết được khai rõ.

Một mô hình thuộc tối đa một dự án, một ứng dụng ngoài cũng vậy; mô hình và ứng dụng chưa khai nằm ở nhóm chưa phân loại và chạy như trước.
Ứng dụng có dự án riêng của nó, không theo dự án của mô hình nó gọi, nên ứng dụng của dự án B gọi mô hình của dự án A là cách dùng chung một mô hình.
Client trình duyệt (`dxos client browser`) chưa có dự án.

Quản lý dự án ở trang Dự án của bảng điều khiển (`/console`, ADMIN); hai trang Mô hình và Ứng dụng ngoài lọc theo dự án và cho đổi dự án ngay trên từng dòng, và Danh mục dữ liệu ghi dự án của mô hình.
Hoặc bằng lệnh:

```bash
dxos project add <tên> [--label NHÃN] [--description MÔ_TẢ]   # tên: chữ thường, số, - và _
dxos project list                                              # mỗi dự án kèm mô hình và ứng dụng của nó
dxos project remove <tên>
dxos model project <mô hình> <dự án>                           # dấu - đưa ra khỏi dự án
dxos client project <tên ứng dụng> <dự án>
dxos client add <tên> --model M --role R --project P           # đăng ký và gán trong một bước
dxos connect <mô hình> --role R --project P                    # gán cho client mới do lệnh tạo
```

Xóa dự án còn mô hình hoặc ứng dụng bị từ chối (409); đưa chúng ra khỏi dự án hoặc sang dự án khác trước.
Xóa một ứng dụng thì liên kết của nó biến mất theo.
Nhật ký quản trị ghi `PROJECT_CREATED`, `PROJECT_UPDATED`, `PROJECT_DELETED`, `MODEL_PROJECT_CHANGED` và `CLIENT_PROJECT_CHANGED`.

#### Thành viên và quản trị viên dự án

Một tài khoản là thành viên (`MEMBER`) hoặc quản trị viên (`ADMIN`) của một dự án, và thuộc nhiều dự án khi được thêm vào từng dự án một cách rõ ràng.
Thành viên chỉ là tư cách để nhận vai của các mô hình trong dự án; quyền đọc và ghi dữ liệu vẫn đến từ vai của mô hình, và có vai của mô hình A không cho chạm vào mô hình B.

Quản trị viên của dự án A làm được những việc này, chỉ trong dự án A:

- Xem tài khoản thành viên của A, với vai của các mô hình thuộc A; không thấy đơn vị và không thấy vai của dự án khác.
- Gán và gỡ vai của mô hình thuộc A cho thành viên của A; người chưa là thành viên bị từ chối, nên thêm thành viên là bước riêng.
- Thêm và bớt thành viên thường; không đổi cấp của quản trị viên, không nâng ai lên quản trị viên.

Chỉ `ADMIN` của hệ thống làm được: tạo tài khoản, khóa và mở, đặt lại mật khẩu, đơn vị, nâng và hạ quản trị viên dự án, tạo và xóa dự án, đổi dự án của mô hình hay ứng dụng, và mọi việc với mô hình chưa thuộc dự án nào.
Việc ngoài phạm vi trả 403 và được ghi vào nhật ký từ chối; tài khoản không quản trị dự án nào bị từ chối ở mọi API người dùng.
Phạm vi đọc từ cơ sở dữ liệu ở từng yêu cầu, nên đổi cấp hay đổi dự án của mô hình có hiệu lực ngay; vai trong token vẫn trễ tối đa khoảng 5 phút.
Việc gán và gỡ vai ghi thêm `project` của mô hình vào nhật ký.

Gỡ một thành viên, hoặc chuyển mô hình sang dự án khác, không gỡ các vai đã cấp: vai còn đến khi bị gỡ, và bảng điều khiển cảnh báo trước khi làm.
Xóa dự án xóa các thành viên của nó; dự án còn mô hình hoặc ứng dụng vẫn bị từ chối.
Nhật ký quản trị ghi `PROJECT_MEMBER_ADDED`, `PROJECT_MEMBER_CHANGED` và `PROJECT_MEMBER_REMOVED`.

```bash
dxos project member list <dự án>
dxos project member add <dự án> <tên đăng nhập> [--admin]      # --admin: quản trị viên của dự án
dxos project member remove <dự án> <tên đăng nhập>
```

Thành viên cũng quản lý ở trang Dự án của bảng điều khiển (nút Thành viên); quản trị viên dự án đăng nhập thấy hai mục Người dùng và Thành viên dự án.

Nhiều dự án dùng chung một bản cài khi cùng một nhóm quản trị chịu trách nhiệm cho tất cả, hoặc khi mỗi dự án chỉ cần người quản trị người dùng riêng cho các mô hình của mình.
Quản trị viên dự án không phải ranh giới giữa các tổ chức: các dự án vẫn chung một realm, một danh sách tài khoản (nhìn thấy qua `ADMIN` của hệ thống và qua tìm người), một hạ tầng và một `ADMIN`.
Tách bản cài, hoặc ít nhất tách realm Keycloak, khi các dự án thuộc miền tin cậy khác nhau, cần danh sách người dùng riêng, hoặc không được để `ADMIN` chung nhìn thấy dữ liệu của nhau.

## Dữ liệu và sao lưu

### Nhập hồ sơ từ tệp CSV

`dxos import <mô hình> <loại hồ sơ> <tệp.csv> --client TÊN` tạo mỗi dòng của tệp thành một hồ sơ qua API dữ liệu chung, bằng một ứng dụng ngoài đã đăng ký (`dxos client add`).
Quyền là quyền của vai gắn với ứng dụng đó, nên mỗi dòng đi qua đúng quyền, ràng buộc, quy tắc và quy trình như hồ sơ tạo tay; lõi không có đường ghi riêng cho việc nhập.
Bí mật của ứng dụng lấy từ `--secret-file`, biến `DXOS_CLIENT_SECRET` hoặc hỏi nhập, giống `dxos client test`.
Lệnh cần Python 3.9 trở lên và dừng trước khi tạo gì nếu vai của ứng dụng không có quyền ghi.

Tệp CSV:

- Dòng đầu là tiêu đề cột, viết bằng tên trường hoặc nhãn trường.
  Cột lạ, cột của trường tệp hoặc trường mã, hay thiếu cột của một trường bắt buộc thì lệnh dừng trước khi tạo gì.
- Dấu phân cách là `,`, `;` hoặc tab, nhận theo dòng đầu; mã hóa UTF-8, có hoặc không có dấu BOM của Excel.
  Dòng trống bị bỏ qua, ô trống là không có giá trị, tối đa 10.000 dòng mỗi tệp.
- Số đọc được cả dấu chấm và dấu phẩy thập phân (`12.500.000,5` và `1,5`).
  Ngày viết `YYYY-MM-DD` hoặc `DD/MM/YYYY`; ngày giờ viết `YYYY-MM-DD HH:MM`, `DD/MM/YYYY HH:MM` hoặc ISO-8601, và ngày giờ không có múi giờ lấy `--offset` (mặc định `+07:00`).
  Đúng/sai viết `true`, `false`, `1`, `0`, `có` hoặc `không`; nhiều lựa chọn ngăn bằng `|`; trường tham chiếu là id của hồ sơ.

Kết quả:

- Lệnh in mỗi dòng bị từ chối kèm số dòng và lý do (tối đa 50 dòng), rồi số dòng tạo mới, đã nhập trước đó và bị từ chối; các dòng khác vẫn chạy.
  Mã thoát là 0 khi mọi dòng đạt, và 1 khi có dòng bị từ chối hoặc tệp sai.
- `--dry-run` kiểm cột, kiểu giá trị, trường bắt buộc và lựa chọn mà không tạo gì; mẫu chuỗi, giới hạn giá trị, giá trị duy nhất và quy tắc quy trình do lõi kiểm khi nhập thật.
- Mỗi dòng gửi `Idempotency-Key` sinh từ nội dung dòng, nên gửi lại cùng tệp không tạo trùng trong 24 giờ khóa còn được giữ, và sửa một dòng bị từ chối rồi gửi lại chỉ tạo dòng đó.
  Hai dòng giống hệt nhau trong tệp vẫn tạo hai hồ sơ, và gửi lại tệp sau 24 giờ tạo trùng.
- Gặp giới hạn tốc độ (429) lệnh chờ rồi gửi tiếp; ba lần liên tiếp bị từ chối quyền thì dừng.

### Tệp bị gỡ khỏi hồ sơ

Gỡ hoặc thay một tệp, xóa hồ sơ hay xóa loại hồ sơ thì đối tượng rời kho sau `DXOS_FILE_DELETE_DELAY` (mặc định 24 giờ).
Backend ghi một thông điệp `file.delete` vào outbox trong cùng giao dịch, đến hạn thì xóa đối tượng.
Đối tượng đã mất thì thông điệp coi như xong; kho đang ngừng thì thông điệp được thử lại.
Một lượt sao lưu ngắn hơn khoảng trễ này luôn có đủ tệp cho mọi dòng tệp đính kèm trong bản dump.
Tệp của giao dịch bị hủy (đã vào kho nhưng dòng không được ghi) bị xóa ngay.

### Lưu trữ hồ sơ đã đóng

`dxos archive schedule install` cài `dxos-archive.timer` (systemd user timer) chạy `dxos archive auto` lúc 03:30 mỗi ngày, `dxos archive schedule uninstall` gỡ.
Mỗi lượt ghi vào bucket `S3_ARCHIVE_BUCKET` của SeaweedFS các hồ sơ đã đóng quá `ARCHIVE_AFTER_DAYS` ngày (mặc định 365) mà kho chưa giữ, và ghi kết quả vào `deploy/archive.log`.
Dữ liệu trong cơ sở dữ liệu giữ nguyên; `dxos archive list` xem các lần chạy, `dxos archive check --store <mô hình>/<lần chạy>` kiểm một lần.
Lần chạy đầu cần mạng để DuckDB tải extension.

Truy vấn hồ dữ liệu chỉ mở đúng một tệp Parquet, chọn bằng `--file`, của lần chạy được nêu trong `model/run`; tệp phải có trong manifest và khớp số dòng và SHA-256 của nó.
Lệnh dựng bảng tạm `archive` từ tệp đó, tắt truy cập đường dẫn ngoài và chỉ nhận một câu `SELECT`, `WITH` hoặc `EXPLAIN` không chứa dấu `;`, kể cả trong chuỗi.
Bộ nhớ, số thread và dung lượng tệp tạm lấy từ `ARCHIVE_QUERY_MEMORY_LIMIT`, `ARCHIVE_QUERY_THREADS` và `ARCHIVE_QUERY_TEMP_LIMIT`; bước kiểm SHA-256 cũng chạy trong giới hạn bộ nhớ và số thread đó, nên tệp lớn hơn giới hạn bị từ chối thay vì làm cạn bộ nhớ.
Ví dụ: `dxos archive query onestop/20261111T030000Z --file request.parquet --param "status='CLOSED'" 'SELECT id, status FROM archive WHERE status = $status ORDER BY id'`.
Tham số dùng cú pháp literal của DuckDB; giá trị chuỗi đặt trong dấu nháy đơn.

### Sao lưu và khôi phục

`./backup.sh` (trong `deploy/`) chụp một bản sao lưu mã hóa của những gì không dựng lại được từ repo.
Gồm toàn bộ Postgres (dữ liệu nghiệp vụ, tài khoản Keycloak) và tệp trong SeaweedFS.
Không gồm `apisix/local.yaml` của bản cài; cất bản sao của nó cùng cấu hình triển khai.
Script dùng restic chạy trong container nên chỉ cần Docker.
Bản sao lưu khử trùng lặp và mã hóa bằng `BACKUP_PASSWORD`.
Cất mật khẩu này ở nơi khác máy chủ, vì mất nó là không đọc lại được.

```bash
cd deploy
./backup.sh              # chụp, rồi giữ 7 bản theo ngày, 4 theo tuần, 6 theo tháng
./backup.sh verify       # nạp bản dump mới nhất vào một Postgres tạm và kiểm tra
./backup.sh snapshots    # liệt kê các bản
```

`verify` in số mô hình đã áp dụng và tổng số dòng trong các bảng `m_*` của bản dump.
Mô hình có phiên bản trong `engine.model_version` mà không có bảng nào trong schema `m_<mô hình>` làm `verify` báo `FAILED` kèm tên mô hình.
`verify` còn khôi phục bản chụp của kho vào một Docker volume tạm và khởi động một SeaweedFS tạm trên đó (filer HTTP chỉ mở trong container), rồi kiểm mọi khóa trong `engine.attachment` của bản dump đều có tệp.
`verify` không so nội dung từng tệp, không kiểm quy trình đang chạy và không kiểm quyền sau khi khôi phục.
Thiếu tệp thì `verify` báo `FAILED` kèm tên các tệp thiếu và thoát với mã 1.
`backup.sh` dump Postgres rồi mới chụp kho, và tệp bị gỡ chỉ rời kho sau `DXOS_FILE_DELETE_DELAY`, nên bản sao lưu luôn có tệp của mọi dòng trong bản dump, miễn là cả hai bước ngắn hơn khoảng đó.
Lượt chạy lâu hơn khoảng đó thì `backup.sh` in `WARNING`; khi đó tăng `DXOS_FILE_DELETE_DELAY`.

Kho nằm ở `deploy/backups` (đổi bằng `BACKUP_DIR`) hoặc ở một kho restic từ xa (`BACKUP_REPOSITORY`, ví dụ `s3:...`).
Kho cùng máy với dữ liệu không cứu được khi mất máy, nên chép nó ra ngoài (rsync, rclone) hoặc dùng kho từ xa.
Chạy theo lịch bằng cron, ví dụ mỗi đêm: `0 2 * * * cd /đường/dẫn/deploy && ./backup.sh >> backups/backup.log 2>&1`, và chạy `verify` mỗi tuần.
Máy chủ dùng tệp env khác `.env` thì đặt `ENV_FILE=.env.dev ./backup.sh`.
CI chạy một lượt backup và verify trên Postgres thật có một mô hình hai dòng và một tệp đính kèm thật ở job `Test backup and restore` của workflow `Platform`, rồi thêm một dòng tệp không có trong kho và mong `verify` thất bại.

#### Khôi phục

Áp dụng cho máy mới hoặc sau khi mất dữ liệu.
Chạy các lệnh trong `deploy/`, với cùng `deploy/.env` như lúc chụp bản sao lưu và kho sao lưu đặt ở nơi tệp đó trỏ tới.

> [!WARNING]
> Chỉ nạp vào một Postgres trống.
> Stack đã khởi động một lần là Postgres đã có bảng, và nạp vào đó báo hàng nghìn dòng lỗi rồi lẫn hai bộ dữ liệu.

1. Lấy bản sao lưu ra thư mục tạm:

   ```bash
   ./backup.sh restore /tmp/dxos-restore
   ```

2. Dừng stack và chuyển dữ liệu cũ đi chỗ khác; máy mới chưa từng khởi động stack thì bỏ qua bước này.
   Lệnh đọc thư mục của Postgres từ `POSTGRES_DATA_DIR` trong `deploy/.env`, và mỗi lần chạy giữ dữ liệu cũ ở một thư mục mang giờ riêng:

   ```bash
   ./dxos stop
   docker compose rm -f postgres seaweedfs
   pgdata="$(bash -c 'ENV_VALUE_FILE=.env; source lib/env.sh; env_value POSTGRES_DATA_DIR')"
   old="old-$(date +%Y%m%d-%H%M%S)"
   sudo test ! -e "${pgdata:?}" || sudo mv "$pgdata" "${pgdata%/}.$old"
   sudo test ! -e data/seaweedfs || sudo mv data/seaweedfs "data/seaweedfs.$old"
   ```

   Lệnh nào báo lỗi thì dừng lại, vì nạp tiếp là nạp vào dữ liệu cũ.

3. Khởi động riêng Postgres, rồi nạp bản dump (chỉ người đã chạy sao lưu đọc được tệp này nên dùng `sudo`):

   ```bash
   docker compose up -d --wait postgres
   sudo gunzip -c /tmp/dxos-restore/stage/postgres.sql.gz \
     | docker compose exec -T postgres sh -c 'psql -U "$POSTGRES_USER" postgres' > /dev/null
   ```

   Lệnh in đúng bốn dòng lỗi `already exists`, vì Postgres mới đã tạo sẵn chúng: role và database của `POSTGRES_USER`, `POSTGRES_DB` (mặc định `dxos`), role `keycloak_app` và database `keycloak`.
   Có dòng lỗi khác thì Postgres chưa trống: làm lại từ bước 2.

4. Chép tệp đính kèm vào `data/` (các tệp thuộc root nên dùng `sudo`), rồi khởi động stack:

   ```bash
   sudo cp -a /tmp/dxos-restore/data/seaweedfs data/
   ./dxos start
   ```

5. Đăng nhập, mở một hồ sơ có tệp đính kèm, tải tệp đó về mở thử, và chạy `./dxos history verify`.
   Kiểm xong thì xóa thư mục tạm, vì nó chứa toàn bộ dữ liệu không mã hóa; các thư mục `.old-*` của bước 2 xóa khi không cần nữa:

   ```bash
   sudo rm -rf /tmp/dxos-restore
   ```

### Dữ liệu cá nhân ra nước ngoài

Cài đặt chạy trên máy chủ của người triển khai nên dữ liệu ở lại nơi máy chủ đặt.
Dữ liệu chỉ ra nước ngoài khi người triển khai tự chọn một đích ngoài lãnh thổ Việt Nam.
Các chỗ cấu hình có thể làm việc đó:

- `BACKUP_REPOSITORY` trỏ tới kho restic ở máy chủ hoặc dịch vụ lưu trữ nước ngoài (xem [Sao lưu và khôi phục](#sao-lưu-và-khôi-phục)).
- Webhook sự kiện, `ALERT_WEBHOOK_URL` và `ALERT_WEBHOOK_URL_ADMIN` trỏ tới dịch vụ nước ngoài, và nội dung gửi đi có dữ liệu cá nhân.
- Đặt cả stack trên máy chủ ảo hoặc dịch vụ đám mây của nhà cung cấp nước ngoài.

Văn bản áp dụng (đọc ngày 2026-11-11):

- [Luật Bảo vệ dữ liệu cá nhân số 91/2025/QH15](https://congbao.chinhphu.vn/van-ban/luat-so-91-2025-qh15-45578.htm), có hiệu lực từ 2026-01-01.
- [Nghị định 356/2025/NĐ-CP](https://congbao.chinhphu.vn/van-ban/nghi-dinh-so-356-2025-nd-cp-468371.htm) hướng dẫn luật, ban hành 2025-12-31, có hiệu lực từ 2026-01-01.

Điều 20 của luật coi là chuyển xuyên biên giới ba trường hợp:

- Chuyển dữ liệu đang lưu ở Việt Nam sang hệ thống lưu trữ ngoài lãnh thổ.
- Chuyển cho tổ chức hoặc cá nhân ở nước ngoài.
- Dùng nền tảng ngoài lãnh thổ để xử lý dữ liệu thu thập ở Việt Nam.

Bên chuyển phải lập hồ sơ đánh giá tác động chuyển dữ liệu cá nhân xuyên biên giới:

- Gửi một bản chính cho cơ quan chuyên trách về bảo vệ dữ liệu cá nhân trong 60 ngày kể từ ngày đầu tiên chuyển.
- Hồ sơ lập một lần cho suốt thời gian hoạt động và được cập nhật khi có thay đổi.
- Điều 18 của nghị định quy định hồ sơ gồm báo cáo theo Mẫu số 09, bản sao hợp đồng hoặc văn bản chuyển giao dữ liệu, và các chính sách, quy trình bảo vệ dữ liệu cá nhân liên quan.

Luật không đòi hồ sơ này trong các trường hợp sau:

- Cơ quan nhà nước có thẩm quyền chuyển dữ liệu.
- Cơ quan, tổ chức lưu dữ liệu cá nhân của chính người lao động của mình trên dịch vụ điện toán đám mây.
- Chủ thể dữ liệu tự chuyển dữ liệu của mình.
- Các trường hợp Điều 17 của nghị định liệt kê thêm: báo chí và truyền thông, dữ liệu đã công khai theo pháp luật, tình huống khẩn cấp để bảo vệ tính mạng, sức khỏe và tài sản, quản lý nhân sự xuyên biên giới theo quy chế lao động, và dữ liệu cung cấp để ký hợp đồng hoặc làm thủ tục vận chuyển, chuyển tiền, thanh toán, khách sạn, thị thực, học bổng.

Cơ quan chuyên trách:

- Được kiểm tra định kỳ không quá một lần mỗi năm.
- Kiểm tra đột xuất khi có vi phạm hoặc sự cố lộ, mất dữ liệu.
- Có quyền yêu cầu ngừng chuyển khi dữ liệu bị dùng vào hoạt động có thể gây tổn hại quốc phòng, an ninh quốc gia.

> [!TIP]
> Giữ máy chủ, kho sao lưu và đích webhook trong lãnh thổ Việt Nam là cách tránh phát sinh nghĩa vụ này.

> [!WARNING]
> Mục này tóm tắt văn bản, không phải tư vấn pháp lý.
> Hai liên kết trỏ tới bản đăng trên Công báo điện tử, và nội dung các điều được nêu ở trên đã đối chiếu với bản PDF ở đó.
> Điều kiện áp dụng cho từng bản cài, như vai trò bên kiểm soát hay bên xử lý và loại dữ liệu nhạy cảm, cần luật sư hoặc cơ quan chuyên trách xác nhận.

## Giám sát và sự cố

### Lỗi thường gặp

| Sự cố | Cách xử lý |
|---|---|
| Một thành phần ngừng | `dxos status`, rồi `dxos reconcile`; mọi service chạy lâu tự khởi động lại khi tiến trình thoát |
| Máy không chạy được stack | `dxos doctor` chỉ đọc, báo thiếu biến trong `.env`, cổng bị chiếm, thiếu RAM hay ổ đĩa |
| `dxos start` báo cổng không dùng được | Một chương trình khác giữ cổng, kể cả chương trình ở phía Windows; `dxos doctor` và `dxos start` nêu khóa `APISIX_HOST_PORT` hoặc `POSTGRES_HOST_PORT` cần đổi trong `deploy/.env` |
| Mọi tệp tải lên bị từ chối | Quét mã độc bật mà ClamAV không chạy; `dxos doctor` báo `FAIL`, chạy `dxos av on` hoặc `dxos av off` |
| Không đăng nhập được tài khoản thử | `dxos demo` đặt lại mật khẩu và in mật khẩu mới |
| Sau lần áp dụng, một bản `backend` trả 404 | Chỉ chạy một bản `backend`, hoặc khởi động lại cả hai |

### Tự phục hồi

- Mọi service chạy lâu có `restart: unless-stopped`, nên Docker khởi động lại chúng khi tiến trình thoát hoặc máy khởi động lại.
- `dxos reconcile` chạy `docker compose up -d --no-build` theo các image đã ghim trong `.env`:
  - Container bị xóa được tạo lại.
  - Container lệch cấu hình được tạo lại theo khai báo.
  - Container đang đúng thì để nguyên.
- Mỗi lượt có thay đổi ghi một dòng vào `deploy/reconcile.log`; lượt đến khi lượt trước còn chạy thì bỏ qua.
- `dxos stop` để lại tệp `deploy/.stopped`, và `dxos reconcile` không bật lại stack có tệp này; `dxos start` xóa nó.

> [!NOTE]
> `update.sh` và `backup.sh` giữ cùng khóa `deploy/.reconcile.lock`, nên khi một lần cập nhật hoặc sao lưu đang chạy thì `dxos reconcile` bỏ qua lượt.
> Hai script đợi tối đa 5 phút để lấy khóa rồi báo lỗi.

`dxos reconcile install` cài `dxos-reconcile.timer` (systemd user timer) chạy lệnh trên mỗi phút, `dxos reconcile uninstall` gỡ.

- Máy không có systemd thì chạy `dxos reconcile` từ cron mỗi phút.
- Timer của user chỉ chạy khi user còn phiên đăng nhập, trừ khi bật `loginctl enable-linger <user>`.

### Giám sát từ ngoài

`./online-check.sh` (trong `deploy/`) gọi web, portal, trang đăng nhập và `/api/v1/system/status` qua địa chỉ công khai.
Nó thoát với mã 1 khi một đường không trả 200 hoặc khi `backend` hoặc `storage` không `UP`.

- Địa chỉ lấy từ `GATEWAY_PUBLIC_URL` trong `.env`; biến `PUBLIC_URL` trong shell ghi đè để kiểm địa chỉ khác.
- Khi `.env` có `ALERT_WEBHOOK_URL_ADMIN` (hoặc `ALERT_WEBHOOK_URL`), script gửi một tin vào kênh khi site chuyển sang lỗi và một tin khi site trở lại, không gửi lặp trong lúc còn lỗi.
- Người đã có Prometheus thì đọc số hồ sơ theo trạng thái, hồ sơ quá hạn, hàng đợi sự kiện và lần áp dụng mô hình ở `/actuator/prometheus`, cách đọc ở [Giám sát và log](./MONITORING.md#số-đo-cho-prometheus).

Chạy theo lịch bằng cron, ví dụ mỗi 12 giờ:

```text
0 */12 * * * cd /đường/dẫn/deploy && ./online-check.sh >> online-check.log 2>&1
```

> [!NOTE]
> Script chạy trên chính máy chủ nên không phát hiện được việc máy chủ tắt hẳn.
> Muốn phát hiện, thêm một dịch vụ ping ngoài (ví dụ UptimeRobot) trỏ vào `/api/v1/system/status`.

### Ứng phó sự cố

Nghi bị xâm nhập, tệp bị mã hóa hay dữ liệu đổi lạ thì làm lần lượt bốn bước dưới đây.
Mỗi bước ghi lại thời điểm và việc đã làm.

1. **Cách ly.**
   Gỡ các timer tự chạy để không gì dựng lại thứ vừa dừng: `dxos reconcile uninstall`, `dxos gitops uninstall` và `dxos archive schedule uninstall`.
   Rồi `dxos stop`: lệnh dừng các container, giữ nguyên dữ liệu và log của container, và để lại `deploy/.stopped` nên `dxos reconcile` không bật lại.
   Cắt đường vào từ Internet ở tường lửa, ở đường hầm hoặc ở reverse proxy đặt trước gateway.
   Nghi máy chủ đã bị chiếm thì chép log ra máy khác trước: `docker compose logs --timestamps --no-color > su-co.log` trong `deploy/`.
   Đừng chạy `docker compose down` hay `dxos uninstall --purge`: `down` xóa container kèm log của chúng, còn `--purge` xóa cả dữ liệu.
   Chưa xóa gì khác, vì `deploy/data` và kho sao lưu còn cần cho các bước sau.
2. **Khoanh vùng.**
   Bật lại stack khi đường vào từ Internet đã cắt (`dxos start`), rồi `dxos history verify`.
   Lệnh tính lại chuỗi hash của lịch sử hồ sơ và so với các điểm neo ở ngoài PostgreSQL; chuỗi hỏng thì in dòng đầu tiên bị sửa, xóa hoặc chèn.
   Chuỗi nguyên vẹn nghĩa là lịch sử tới điểm neo gần nhất không bị đổi, không có nghĩa là dữ liệu hiện tại sạch.
   Xem ai đã làm gì ở `audit_log` (nhật ký quản trị ở trang Người dùng) và ở màn hình giám sát `/monitor/`.
   `./backup.sh snapshots` liệt kê các bản sao lưu để chọn bản chụp trước lúc sự cố.
3. **Làm sạch.**
   Cài lại đúng bản phát hành đang dùng bằng `dxos update vX.Y.Z`, hoặc bằng bộ cài trên một máy mới nếu nghi máy chủ bị chiếm quyền root; chép `deploy/.env` từ bản lưu ngoài máy sang máy mới.
   Đổi bí mật nghi bị lộ: `dxos admin` cấp mật khẩu tạm mới cho `admin`, `dxos client rotate <tên>` cấp mã mới cho từng ứng dụng ngoài, và khóa hoặc đặt lại mật khẩu tài khoản nghi bị lộ ở trang Người dùng.
   Các bí mật khác trong `deploy/.env` đổi theo hướng dẫn của thành phần tương ứng.
   Không đổi `BACKUP_PASSWORD`, vì các bản sao lưu đã có sẽ không đọc được nữa.
4. **Khôi phục.**
   Làm theo mục [Khôi phục](#khôi-phục) với bản đã chọn ở bước 2.
   `./backup.sh restore` chỉ lấy bản mới nhất.
   Bản mới nhất chụp sau lúc sự cố bắt đầu thì lấy bản cũ hơn bằng `restic restore <ID>` trực tiếp trên kho, với ID từ `./backup.sh snapshots`; chưa có lệnh riêng cho việc này.
   Khôi phục xong chạy `dxos history verify` và `dxos status`, mở lại đường vào, rồi cài lại các timer đã gỡ (`dxos reconcile install`, và `dxos gitops install` hay `dxos archive schedule install` nếu đang dùng).
   Báo người dùng khoảng thời gian dữ liệu bị mất, từ bản sao lưu tới lúc sự cố.

Sau sự cố, lập biên bản: lúc phát hiện, bản đã khôi phục, khoảng dữ liệu mất và nguyên nhân.
Sự cố có đụng tới dữ liệu cá nhân thì báo cáo theo quy định về bảo vệ dữ liệu cá nhân.

## Tài nguyên và thời gian

### Tài nguyên và số bản sao

Số đo trên máy 12 CPU, 31 GB RAM, với stack tám service (không bật `clamav`) đang rảnh sau khi nạp 40 hồ sơ mẫu bằng `dxos demo`.

| Service | RAM (MiB) |
|---|---|
| `keycloak` | 624 |
| `backend` | 494 |
| `monitor` | 287 |
| `apisix` | 275 |
| `postgres` | 117 |
| `seaweedfs` | 75 |
| `frontend`, `portal` | 11 mỗi service |

Cả stack dùng khoảng 1,9 GiB RAM, CPU gần 0 lúc rảnh; số này chưa gồm `clamav` (khoảng 1 GB RAM, bật sẵn, `dxos av off` để bỏ) `assistant-control` và `authoring` (mỗi dịch vụ giới hạn 256 MB RAM và 0,5 CPU trong `docker-compose.yml`).
Số nhân và RAM cần cho một số người dùng đồng thời nhất định, và cách đo lại trên máy của bạn, ở [`docs/04_operate/SIZING.md`](SIZING.md).
Image chiếm khoảng 3,5 GiB đĩa (kích thước `docker images` của tám service); cơ sở dữ liệu 12 MB.

Dựng stack rỗng khi image đã có trên máy, với một tệp mô hình: stack lên và mô hình áp dụng xong sau khoảng 1 phút, và tài khoản ADMIN đầu tiên (`dxos admin`) thêm vài giây.
Trên mô hình đã có 40 hồ sơ, `dxos plan` và `dxos apply` một trường mới mất dưới 1 giây và các hồ sơ còn nguyên.
Giao diện, cổng vào, trang đăng nhập Keycloak và bảng điều khiển không tải tài nguyên từ ngoài cổng vào của hệ thống.

`backend` chạy một bản.
Chạy hai bản sau gateway thì mỗi bản giữ danh sách mô hình riêng trong bộ nhớ: sau một lần áp dụng, bản kia trả 404 cho mô hình mới và tiếp tục phục vụ mô hình đang bị giữ, cho đến khi khởi động lại cả hai.

### Thời gian dựng từ tệp mô hình

Số đo trên máy chủ 8 CPU, 7 GB RAM, đã xóa stack cũ và năm image `dxos-*`, bản `2.0.0` cài bằng `dxos-install.sh`.

| Bước | Thời gian |
|---|---|
| `dxos start <tệp mô hình>`: kéo năm image `dxos-*` từ GHCR, khởi động tám service, áp dụng `onestop.yaml` | 174 giây |
| `dxos av on`: tải ClamAV, khởi động lại backend | 32 giây |
| `dxos demo`: bốn tài khoản thử và 40 hồ sơ mẫu | 98 giây |

Từ tệp mô hình đến hệ thống chạy mất khoảng ba phút khi quét mã độc còn tắt, và bản cài mặc định thêm ClamAV nên lâu hơn khoảng 32 giây; image của bên thứ ba (`postgres`, `apisix`, `seaweedfs`) đã có sẵn trên máy nên không nằm trong số này.
