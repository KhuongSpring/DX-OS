# SBOM

Danh mục thành phần phần mềm theo định dạng CycloneDX (JSON, đặc tả 1.6).
Chỉ gồm dependency chạy thật, không gồm scope test và dev.
Giấy phép của từng thành phần ở [`DEPENDENCIES.txt`](../DEPENDENCIES.txt); `docs/05_reference/DEPENDENCY_INVENTORY.md` liệt kê cả gói dev, test và plugin build.

## Các tệp

| Tệp | Nguồn |
|---|---|
| `backend.cdx.json` | Maven, `backend` (gốc `dx-os-parent`, cả bốn module `dx-model`, `dx-core`, `dx-engine`, `dx-monitor`) |
| `frontend.cdx.json` | npm, `frontend` |
| `website.cdx.json` | npm, `website` (trang tài liệu), thêm mã mà RapiDoc mang sẵn trong tệp của nó |
| `assistant.cdx.json` | npm, `assistant` |
| `authoring.cdx.json` | npm, `authoring`, thêm mã mà gói MCP mang sẵn trong tệp của nó |

Các tệp chỉ gồm thư viện của mã do nhóm viết.
Image bên thứ ba khai báo ở [`.github/licenses/component-catalog.json`](../.github/licenses/component-catalog.json), giấy phép của chúng ở phần Hạ tầng và công cụ của [`DEPENDENCIES.txt`](../DEPENDENCIES.txt), và `deploy/docker-compose.yml` ghim phiên bản và digest.

## Sinh lại

Sinh lại sau khi đổi dependency hoặc số phiên bản của dự án.
Với các dự án npm, chạy `npm ci --ignore-scripts` ngay trước khi sinh, vì sinh sau khi dựng thì SBOM thiếu mã băm của từng gói.
Dùng npm 11, đi kèm Node 24 như workflow `Compliance`: npm 9 cài thêm các gói `musl` không dùng trên máy, nên SBOM của `website` thừa gói so với CI.

```bash
# Backend
cd backend
./mvnw org.cyclonedx:cyclonedx-maven-plugin:2.9.1:makeAggregateBom -DoutputFormat=json -DoutputName=backend.cdx -DincludeTestScope=false
cp target/backend.cdx.json ../sbom/

# Frontend
cd frontend && npx @cyclonedx/cyclonedx-npm@6.0.1 --omit dev --output-format JSON --output-file ../sbom/frontend.cdx.json

# Website: api-viewer.mjs thêm mã nhúng của RapiDoc
cd website && npx @cyclonedx/cyclonedx-npm@6.0.1 --omit dev --output-format JSON --output-file ../sbom/website.cdx.json
node scripts/api-viewer.mjs sbom ../sbom/website.cdx.json

# Assistant
cd assistant && npx @cyclonedx/cyclonedx-npm@6.0.1 --omit dev --output-format JSON --output-file ../sbom/assistant.cdx.json

# Authoring: bundled.mjs thêm mã nhúng và giấy phép đầy đủ của gói MCP
cd authoring && npx @cyclonedx/cyclonedx-npm@6.0.1 --omit dev --output-format JSON --output-file ../sbom/authoring.cdx.json
node scripts/bundled.mjs sbom ../sbom/authoring.cdx.json
```

Công cụ npm ghim đúng phiên bản `6.0.1` như workflow `Compliance`, để SBOM giữ đặc tả 1.6.
Backend sinh lại bằng Maven vì `pom.xml` không ghi phiên bản của các gói do Spring Boot quản lý.

## Kiểm tra tự động

| Kiểm gì | Ở đâu | Khi nào |
|---|---|---|
| Mọi thành phần có giấy phép nằm trong danh sách OSI; ngoại lệ có lý do ở `.github/licenses/dependency-exceptions.json` | `.github/scripts/check_licenses.py`, job `Check licenses` của workflow `Compliance` | Mỗi pull request |
| Giấy phép của gói trong SBOM sinh lại từ pull request, trước khi `sbom/` được sinh lại | `check_licenses.py sbom <tệp>`, job `Check SBOMs against lockfiles` của `Compliance` (frontend, website), `Test the assistant` của `Assistant` (assistant), `Test model authoring` của `Authoring` (authoring) và `Scan backend SBOM` của `Dependencies` (backend) | Mỗi pull request |
| `docs/05_reference/DEPENDENCY_INVENTORY.md` liệt kê mọi gói của lockfile, của Maven, action và công cụ, mỗi gói có giấy phép OSI hoặc ngoại lệ có lý do | `.github/scripts/check_license_inventory.py check`, job `Check licenses` của `Compliance` (npm) và `Scan backend SBOM` của `Dependencies` (Maven, thêm `--maven`) | Mỗi pull request |
| SBOM của `frontend` và `website` khớp tệp khóa | `.github/scripts/check_sbom_fresh.py`, job `Check SBOMs against lockfiles` của `Compliance` | Mỗi pull request |
| SBOM của `assistant` khớp tệp khóa | `.github/scripts/check_sbom_fresh.py`, job `Test the assistant` của `Assistant` | Khi đổi `assistant/` |
| Danh sách mã nhúng của RapiDoc khớp tệp thông báo của gói đã cài | `website/scripts/api-viewer.mjs check`, job `Check SBOMs against lockfiles` của `Compliance` | Mỗi pull request |
| SBOM của `authoring` khớp tệp khóa; danh sách mã nhúng khớp sourcemap của gói đã cài | `check_sbom_fresh.py` và `authoring/scripts/bundled.mjs check`, job `Test model authoring` của `Authoring` | Khi đổi `authoring/` |
| SBOM của `backend` khớp các gói Maven đã giải | `check_sbom_fresh.py`, job `Scan backend SBOM` của workflow `Dependencies`, sinh lại SBOM rồi so | Khi file khai báo đổi và mỗi tuần |
| Lỗ hổng HIGH hoặc CRITICAL đã có bản vá chặn CI | Trivy, job `Scan dependencies` và `Scan backend SBOM` của `Dependencies` | Khi file khai báo đổi và mỗi tuần |
| Lỗ hổng của image bên thứ ba trong `deploy/docker-compose.yml`, chỉ báo bằng cảnh báo | Job `Scan third-party images` của `Dependencies` | Khi file khai báo đổi và mỗi tuần |
| Cập nhật phiên bản | Dependabot (`.github/dependabot.yml`) mở pull request vào `Khuong/main` | Theo lịch |

## Phát hành

Workflow `Release Package` đính kèm các tệp này vào GitHub Release.
