# Đóng góp cho DX-OS

🇻🇳 **Tiếng Việt** | 🇬🇧 [English](./CONTRIBUTING_EN.md)

Cảm ơn bạn đã quan tâm.
Tài liệu này nói cách báo lỗi, dựng môi trường và gửi thay đổi.
Hướng thiết kế ở [`docs/dynamic-core/README.md`](./docs/dynamic-core/README.md), kiến trúc ở [`ARCHITECTURE.md`](./ARCHITECTURE.md).
Mọi người tham gia theo [`CODE_OF_CONDUCT.md`](./CODE_OF_CONDUCT.md).

## Báo lỗi và đề xuất

- **Lỗi:** [tạo bug report](https://github.com/KhuongSpring/DX-OS/issues/new?template=bug_report.yml), ghi các bước tái hiện và phiên bản.
- **Tính năng:** [tạo feature request](https://github.com/KhuongSpring/DX-OS/issues/new?template=feature_request.yml).
- **Lỗ hổng bảo mật:** không đăng công khai, làm theo [`SECURITY.md`](./SECURITY.md).

## Dựng môi trường

Cần Docker với Compose v2, JDK 21, Node 22 và Python 3.

```bash
deploy/make_env.sh                          # sinh deploy/.env
cd deploy && docker compose up -d --build   # dựng cả stack
cd ../backend && ./mvnw verify              # build và test backend
cd ../frontend && npm install && npm run dev
```

## Cấu trúc repository

| Thư mục | Tầng | Nội dung |
|---|---|---|
| `backend/dx-model` | Lõi | Định dạng tệp mô hình: đọc và kiểm tra |
| `backend/dx-core` | Lõi | Thư viện dùng chung: bảo mật, audit, lưu trữ, trạng thái, client Keycloak |
| `backend/dx-engine` | Lõi | Dịch vụ lõi: áp dụng mô hình, API chung, Flowable |
| `backend/dx-monitor` | Ứng dụng | Màn hình giám sát và truy vết |
| `frontend` | Ứng dụng | Giao diện react-admin dựng từ metadata, có tiếng Việt và tiếng Anh |
| `assistant` | Ứng dụng | Trợ lý nghiệp vụ: dịch vụ Node.js đề xuất giá trị một trường bằng bộ phân loại tự huấn luyện ([`assistant/README.md`](./assistant/README.md)) |
| `authoring` | Ứng dụng | Dịch vụ soạn mô hình bằng AI thay cho quản trị viên ([`authoring/README.md`](./authoring/README.md)) |
| `portal` | Ứng dụng | Trang liên kết các địa chỉ và trạng thái dịch vụ |
| `sso` | Lõi | Keycloak realm |
| `deploy` | Dùng chung | Compose, gateway APISIX, bộ cài và lệnh `dxos`, script vận hành |
| `examples` | Ngoài lõi | Chương trình mẫu: [`history-witness`](./examples/history-witness/README.md), [`itot-simulator`](./examples/itot-simulator/README.md), [`order_approval`](./examples/order_approval/README.md), [`appliance-store`](./examples/appliance-store/README.md), [`model-repo`](./examples/model-repo/README.md) và [`effort-benchmark`](./examples/effort-benchmark/README.md) |
| `tools` | Công cụ | Công cụ của người phát triển, như đếm mã tự viết và huấn luyện bộ phân loại hồ sơ ([`classifier`](./tools/classifier/README.md)) |
| `e2e` | Kiểm thử | Kiểm tự động trên stack đang chạy: API (`api/`), giao diện web bằng Playwright (`web/`) và tệp mô hình sai mẫu (`fixtures/`) |
| `website` | Tài liệu | Trang tài liệu (Docusaurus), đăng lên GitHub Pages |
| `docs` | Tài liệu | Chia thành các thư mục đánh số theo hành trình đọc (`01_start` đến `05_reference`): hướng dẫn kiểm thử, tệp mô hình, API, vận hành, giám sát, tích hợp, báo cáo, lưu trữ tệp; hướng thiết kế ở `dynamic-core/` |
| `sbom` | Giấy phép | Danh mục thành phần CycloneDX của backend, web, trợ lý và trang tài liệu |
| `LICENSES` | Giấy phép | Toàn văn giấy phép của kho theo chuẩn REUSE |
| `.github` | Dùng chung | Workflow CI, mẫu issue và pull request, quy tắc nhánh, script kiểm tra |

## Gửi một thay đổi

Bạn không cần biết hết dự án mới bắt đầu được: sửa một câu khó hiểu, dịch vài dòng hay thêm một mẫu đều có ích.
Chưa rõ ở bước nào thì cứ hỏi ngay trong issue hoặc pull request, bằng tiếng Việt hay tiếng Anh.

1. **Chọn một việc bạn thích.**
   Lần đầu thì nên xem nhãn [`good first issue`](https://github.com/KhuongSpring/DX-OS/issues?q=is%3Aissue+is%3Aopen+label%3A%22good+first+issue%22), vì các issue này ghi sẵn nên bắt đầu từ đâu.
   Có ý tưởng riêng thì [tạo một issue](#báo-lỗi-và-đề-xuất) để cùng bàn trước khi bạn bỏ công làm; lỗi nhỏ như sai chính tả thì gửi thẳng pull request.
2. **Nhắn ở issue là bạn muốn làm.**
   Một câu là đủ, kèm cách bạn định làm nếu đã hình dung ra.
   Nhóm sẽ giao issue cho bạn để không ai làm trùng.
3. **Lấy mã về máy.**
   Fork repository trên GitHub, rồi tạo nhánh từ `Khuong/main`, nơi gom thay đổi cho bản phát hành kế tiếp (`123` là số issue):

   ```bash
   git clone https://github.com/<tài-khoản-của-bạn>/DX-OS.git
   cd DX-OS
   git remote add upstream https://github.com/KhuongSpring/DX-OS.git
   git fetch upstream
   git switch --no-track -c docs/123-sua-huong-dan upstream/Khuong/main
   ```

4. **Sửa và thử.**
   Phần "Xong khi" của issue cho biết kết quả cần đạt.
   Gặp chỗ khác cũng đáng sửa thì nhắn ở issue, để pull request của bạn gọn và dễ xem.
   Thử bằng [lệnh kiểm](#lệnh-kiểm) của phần bạn đổi; chỉ sửa tài liệu thì không cần dựng hệ thống.
5. **Gửi pull request vào `Khuong/main`.**
   Đẩy nhánh lên bản fork bằng `git push -u origin HEAD`, rồi mở pull request trên GitHub; nhánh đích được chọn sẵn là `main`, bạn đổi sang `Khuong/main`.
   Kể ngắn bạn đổi gì và đã thử thế nào; mẫu có sẵn các mục để điền.
   Ghi số issue sau `Closes #` khi thay đổi đã đủ để đóng issue đó.
   Danh sách kiểm trong mẫu dùng chung cho mọi loại thay đổi, nên bạn chỉ giữ những dòng liên quan.
   Lệnh nào không chạy được trên máy của bạn thì ghi lại và để trống ô đó, CI sẽ chạy thay.
6. **Cùng nhóm hoàn thiện.**
   Nhóm đọc và góp ý ngay trên pull request; "Changes requested" nghĩa là còn vài điểm cần chỉnh, không phải bị từ chối.
   Đồng ý thì sửa rồi đẩy thêm commit lên cùng nhánh; thấy góp ý chưa hợp lý thì nói lý do để cùng bàn.
   CodeRabbit và Greptile là bot góp ý tự động, đôi khi nhận định sai, nên bạn không cần làm theo mọi điều chúng nói.

### Phần nhóm lo

- Cho CI chạy: pull request từ bản fork cần nhóm duyệt, nên lúc đầu chưa thấy check nào là bình thường.
- Gắn issue với pull request, gộp khi đã ổn, rồi báo kết quả ở issue.
- Đóng issue khi bản phát hành kế tiếp lên `main`, nên issue còn mở một thời gian sau khi gộp.

### Những chỗ hay sót

Xem nhanh trước khi gửi để đỡ phải sửa lại:

- Con số, tên hay danh sách bạn vừa đổi còn nằm ở nơi khác: tìm bằng `git grep "<chữ vừa đổi>"`.
- Tài liệu có bản tiếng Anh: sửa cả hai bản, rồi ghi dấu theo bảng lệnh kiểm.
- Thay đổi người dùng thấy được: thêm một dòng vào mục `[Unreleased]` của `CHANGELOG.md`.
- Quyền hoặc quy trình duyệt: thử cả người được phép lẫn người phải bị chặn.
- Tệp thử, mật khẩu hay dữ liệu thật lẫn trong thay đổi: gỡ ra trước khi commit.

### Khi nào cần viết test

- **Cần:** tính năng mới, và bản sửa lỗi khi kiểm được đúng lỗi đó.
- **Không cần:** sửa tài liệu, bản dịch, và các ca chỉ kiểm hình thức như đầu vào thông thường, câu chữ báo lỗi hay định dạng.
  Quy tắc đầu vào hoặc câu báo lỗi quyết định hành vi, hay từng gây lỗi, thì vẫn nên có test.
- **Kiểm điều gì:** chỗ mà sai thì gây hại, như hỏng hệ thống, mất dữ liệu, sai quyền, sai logic nghiệp vụ hoặc lỗi từng xảy ra.
- **Viết ở đâu:** `backend/*/src/test` cho backend, Vitest ở `frontend/src` cho logic thuần của web, và script `e2e/api/check_*.py` khi tính năng chỉ chạy trên stack thật.
- **Viết thế nào:** mỗi test một hành vi, tệp ngắn.

### Lệnh kiểm

Chỉ cần chạy những dòng ứng với phần bạn đổi.

| Phần đổi | Lệnh kiểm |
|---|---|
| Backend | `./mvnw spotless:check` rồi `./mvnw verify` trong `backend/`; các nhóm test và cách đo độ phủ ở [`docs/04_operate/TESTING.md`](./docs/04_operate/TESTING.md), «Test của backend» |
| Tệp mô hình | `deploy/dxos lint <tệp>`, không cần hệ thống đang chạy ([cách chuẩn bị](./docs/02_build/MODEL.md#kiểm-tệp-trước-khi-áp-dụng)); mẫu đi kèm thì chạy thêm `./mvnw -pl dx-engine -am test -Dtest='BundledTemplatesTest,TemplateScenariosTest' -Dsurefire.failIfNoSpecifiedTests=false` trong `backend/` |
| Frontend | `npx tsc --noEmit`, `npm run lint` rồi `npm test` trong `frontend/` |
| Toàn stack | Các script `e2e/api/check_*.py` theo thứ tự ở [`docs/04_operate/TESTING.md`](./docs/04_operate/TESTING.md), mục 4, trên stack mới dựng |
| Giấy phép | `python3 .github/scripts/check_licenses.py`; `python3 .github/scripts/check_license_inventory.py check`; `python3 .github/scripts/check_license_texts.py` (cần mạng) |
| Header giấy phép | `pipx run --spec reuse==6.3.0 reuse lint` |
| Mã lõi không có từ của một lĩnh vực | `python3 .github/scripts/check_core_vocabulary.py` |
| Bộ phân loại | `python3 -m unittest discover -s tools/classifier/tests`; `python3 tools/classifier/evaluate.py --task <task> --input tools/classifier/eval/acceptance/<task>.csv --check` |
| Giấy phép của phiên bản đang dùng | `GITHUB_TOKEN=... python3 .github/scripts/check_upstream_licenses.py` và `python3 -m unittest discover -s .github/scripts/tests` |
| Trích dẫn giữa các tài liệu | `python3 .github/scripts/check_doc_refs.py` |
| Tài liệu có hai ngôn ngữ | `python3 .github/scripts/check_translations.py`; hai bản đã khớp thì ghi dấu bằng `--stamp <tệp>` |
| Trang docs | `npm run build` trong `website/` |
| Giao diện trên trình duyệt | Xem [`e2e/README.md`](./e2e/README.md) |
| Workflow | `docker run --rm -v "$PWD:/repo" -w /repo rhysd/actionlint:1.7.12` |

### Khi CI báo đỏ

- **Lỗi biên dịch, test hỏng hay giấy phép sai:** mở log của check đó, sửa rồi đẩy commit mới; CI không tự chạy lại các lỗi này.
  Đọc log chưa hiểu thì hỏi ngay trong pull request.
- **Lỗi mạng hoặc hạn mức của dịch vụ mà job tải về (Maven Central, GitHub API):** bạn không cần làm gì, CI tự chạy lại.

Chi tiết cho người sửa workflow:

- Bước dựng image chạy lại ngay trong job tối đa ba lần, và workflow `Rerun` chạy lại các job lỗi của một run tối đa hai lần khi mọi job lỗi đều vì mạng hoặc hạn mức; danh sách lỗi ở [`.github/scripts/transient_errors.txt`](.github/scripts/transient_errors.txt).
- `Rerun` đọc log của job lỗi tối đa ba lần, thêm một lần sau một phút nếu chưa đọc được lần nào (lý do không đọc được nằm trong tóm tắt của job), và chờ một đến hai phút trước khi chạy lại, để hạn mức của dịch vụ có thời gian qua.
- `Rerun` chỉ có hiệu lực khi nằm trên `main`, vì GitHub chỉ kích hoạt `workflow_run` từ nhánh mặc định.
- Workflow `Platform` dựng năm image của repo một lần ở job `images` và giữ trong cache của Actions theo hash của các tệp tạo ra chúng, các job cần stack nạp image từ đó, nên một commit không đổi tệp nào trong số đó thì không dựng lại gì.
- Pull request vào `main` phải có các check xanh theo ruleset ở [`.github/rulesets/README.md`](.github/rulesets/README.md).

## Quy ước

Bạn chỉ cần đọc những dòng liên quan tới phần mình đổi.

- **Nhánh:** `<loại>/<số issue>-<mô tả ngắn>`, ví dụ `feat/272-prometheus-metrics`, với loại là `feat`, `fix`, `docs`, `refactor`, `test` hoặc `chore`; không có issue thì bỏ phần số.
  Thành viên nhóm tạo nhánh thẳng trên repository; `main` chỉ nhận bản đã phát hành.
- **Commit:** tiếng Anh, thể mệnh lệnh, kèm số issue (nếu có) ở cuối tiêu đề, ví dụ `feat: add the approval template (#123)`.
- **Mã:** Java 21, định dạng theo google-java-format (chạy `./mvnw spotless:apply`); comment ngắn, nêu hành vi hiện tại, tiếng Anh.
- **API:** mô tả `@Operation` bằng tiếng Anh; mọi response bọc trong `ApiResponse`.
- **Tên job CI:** một động từ và đối tượng của nó, tối đa bốn từ, như `Test the API`; động từ cho biết loại việc: `Build`, `Test`, `Check`, `Validate`, `Lint`, `Scan`, `Plan`, `Package`, `Publish`, `Rerun` hoặc `Summarize`, và biến thể của ma trận ghi trong ngoặc ở cuối.
  Tên job là tên của check bắt buộc ở `.github/rulesets/main.json` nên hai workflow không dùng cùng một tên; đổi tên một job thì đổi cả ruleset rồi nhập lại ở GitHub, và `check_workflow_names.py` kiểm các điều này.
- **Tài liệu:** tiếng Việt, mỗi câu một dòng, chỉ ghi trạng thái hiện tại.
- **Bản tiếng Anh của tài liệu:** tệp `<TÊN>_EN.md` trong `docs/en/` (ví dụ `docs/en/03_integrate/API_EN.md`), `README_EN.md`, `CONTRIBUTING_EN.md`, `SECURITY_EN.md` và `CODE_OF_CONDUCT_EN.md` ở gốc, và các trang viết riêng cho trang docs ở `website/i18n/en/`.
  Sửa một bên thì sửa bên kia trong cùng pull request, rồi chạy `python3 .github/scripts/check_translations.py --stamp <tệp>` để ghi rằng hai bản khớp nhau; bước `Docs` của CI đỏ khi hai bản lệch, và script chỉ kiểm hai bản còn cùng cấu trúc và cùng đang được xác nhận, không kiểm bản dịch đúng hay sai.
- **Issue và pull request:** viết bằng tiếng Việt hoặc tiếng Anh; nhóm đọc và trả lời cả hai.
- **Thông báo của backend:** viết bằng tiếng Anh kèm `errorCode`; mỗi thông báo mới cần thêm một mẫu dịch ở `frontend/src/shell/backendMessages.ts`, nếu không giao diện hiện nguyên văn tiếng Anh.
- **Mã lõi không chứa tên thực thể, vai hay luồng của một lĩnh vực**; nghiệp vụ nằm trong tệp mô hình.
  `check_core_vocabulary.py` giữ điều này bằng một danh sách từ hẹp của lĩnh vực (ở đầu script); ví dụ trong mã dùng từ trung lập, còn từ của một lĩnh vực chỉ nằm ở các mẫu mô hình và bản dịch tên mẫu.
- **Header giấy phép:** hai dòng `SPDX-FileCopyrightText: 2026 HaUI-ImplSolution` và `SPDX-License-Identifier: Apache-2.0` ở đầu mọi file mã nguồn; file không chèn được chú thích (hoặc đã phát hành, như migration SQL) khai trong `REUSE.toml`; `reuse lint` kiểm cả hai.

## Tình huống thường gặp

| Tình huống | Cách xử lý |
|---|---|
| Không còn thời gian làm tiếp | Nhắn ở issue hoặc pull request để nhóm giao lại; bạn luôn có thể quay lại với một issue khác |
| Commit hiện tên một tài khoản khác | Đặt `git config user.email` trùng email của tài khoản GitHub của bạn trước khi commit; với commit cuối đã có thì chạy `git commit --amend --reset-author` |
| Nhánh bị tụt so với `Khuong/main` | `git fetch upstream`, `git rebase upstream/Khuong/main`, sửa xung đột, rồi `git push --force-with-lease`; nhánh nằm thẳng trên repository thì thay `upstream` bằng `origin` |
| Lỡ mở pull request vào `main` | Bấm **Edit** cạnh tiêu đề và đổi nhánh đích sang `Khuong/main`; `main` chỉ nhận bản phát hành |
| Xung đột ở tệp khóa (`package-lock.json`...) | Lấy bản của `Khuong/main`, chạy lại trình cài gói để sinh lại tệp khóa, rồi commit |
| Sai commit message, chưa push | `git commit --amend` |
| Sai commit message, đã push nhánh của mình | `git commit --amend` rồi `git push --force-with-lease`; không bao giờ làm trên `Khuong/main` hay `main` |
| Lỡ commit bí mật | Đổi bí mật đó ngay vì coi như đã lộ, báo nhóm, rồi mới gỡ khỏi mã; gitleaks sẽ báo ở pull request |
| Pull request đã gộp gây lỗi | Mở pull request `git revert <sha>` vào `Khuong/main`; không sửa lịch sử của `Khuong/main` và `main` |

## Dependency và dữ liệu

- Chỉ dùng thành phần theo giấy phép được OSI công nhận; `check_licenses.py` chặn giấy phép ngoài danh sách, trừ vài gói có lý do ở `.github/licenses/dependency-exceptions.json`.
  Thêm một ngoại lệ vào tệp đó thì nêu nó cả ở phần 7 của [`DEPENDENCIES.txt`](./DEPENDENCIES.txt) và mục 4 của `website/docs/dependencies.md`, trong cùng pull request.
  Dữ liệu huấn luyện theo giấy phép dữ liệu mở; CC-BY-4.0 chỉ được nhận ở các đường dẫn dữ liệu bộ phân loại nêu trong `check_licenses.py`.
- Không fork, vá hay đóng gói mã nguồn của dự án khác vào repository; dùng bản gốc và cấu hình nó.
- Đổi dependency thì sinh lại SBOM theo [`sbom/README.md`](./sbom/README.md) và chạy `python3 .github/scripts/check_license_inventory.py generate` (thêm `--maven` khi đổi Maven) để cập nhật [`docs/05_reference/DEPENDENCY_INVENTORY.md`](./docs/05_reference/DEPENDENCY_INVENTORY.md), nơi mọi gói, kể cả gói dev, test và plugin build, có phiên bản và giấy phép; vai trò của thành phần cấp cao ghi ở các bảng của [`DEPENDENCIES.txt`](./DEPENDENCIES.txt).
- Mỗi image do dự án phát hành chép `LICENSE`, `NOTICE` và văn bản giấy phép của thư viện nó chứa vào `/licenses`; bản sao `LICENSE` và `NOTICE` nằm ở thư mục `licenses/` cạnh mỗi Dockerfile (build context không thấy thư mục gốc) và `check_licenses.py` chặn khi lệch tệp gốc.
  Đổi thư viện Java thì chạy `python3 .github/scripts/check_third_party_notices.py generate`; đổi image bên thứ ba thì chạy `python3 .github/scripts/check_image_packages.py generate`.
- Dependabot chỉ mở pull request cho bản vá và bản phụ; bản chính, dòng hỗ trợ dài hạn khác và image gốc khác nâng bằng tay, sau khi kiểm giấy phép OSI, thời hạn hỗ trợ và tương thích (xem [`.github/dependabot.yml`](.github/dependabot.yml)).
- Image (kể cả image chép vào bằng `COPY --from`), bản phát hành tải bằng `ADD`, mô hình và tệp trọng số, tài liệu, nén phải khai báo ở [`.github/licenses/component-catalog.json`](.github/licenses/component-catalog.json) với giấy phép được phép; `check_licenses.py` kiểm danh mục này.
  `check_upstream_licenses.py` đọc giấy phép của dự án gốc ở đúng phiên bản đang dùng của từng image và bản tải về, ở mỗi pull request và mỗi tuần: giấy phép khác bản đã khai, ngoài danh sách OSI, không xác định được hoặc không đọc được đều làm job đỏ, nên một pull request của Dependabot đổi tag image bị kiểm ở chính phiên bản nó đề xuất.
  Câu trả lời của GitHub được giữ trong cache của CI nên mỗi lần chạy chỉ hỏi về phiên bản chưa gặp, và lượt chạy hằng tuần không dùng cache.
  Hết hạn mức thì script chờ nếu hạn mức reset trong một phút, hoặc thử lại không token một lần, rồi báo giờ reset; mỗi lần bị từ chối được in ra log.
  Mục nào của danh mục không đọc được theo cách đó thì ghi cách xác minh ở mục ấy (`refs`, `text`) hoặc lý do ở `unverified`.
  `check_licenses.py sbom <tệp>` kiểm giấy phép của SBOM sinh lại từ pull request, nên bản mới của một thư viện Maven hay npm bị kiểm trước khi `sbom/` được sinh lại.
- Không đưa mật khẩu, khóa hay dữ liệu thật vào kho mã; `deploy/.env` nằm ngoài Git.

## Công cụ AI hỗ trợ

Một phần mã, tài liệu và dữ liệu của dự án được viết với sự hỗ trợ của công cụ AI (Claude của Anthropic và Codex của OpenAI).
Nhiều commit mang dòng `Co-Authored-By` của công cụ, nhưng không phải commit nào có dùng công cụ cũng mang dòng đó.
Dữ liệu của bộ phân loại do Claude soạn và không có phần nào do Codex soạn; nguồn gốc và điều khoản ghi ở thẻ dữ liệu của nó.
Công cụ chỉ là người viết nháp: người gửi pull request đọc, chạy và chịu trách nhiệm về từng dòng như mã tự viết.
Mọi thay đổi vào `Khuong/main` và `main` đi qua pull request và các kiểm tra của CI, kể cả thay đổi do công cụ viết.
Người đóng góp bên ngoài được dùng công cụ AI với cùng điều kiện, và phải bảo đảm phần gửi lên không sao chép mã hay tài liệu có giấy phép ngoài danh sách OSI (xem mục dưới).
Không đưa bí mật hay dữ liệu thật vào công cụ AI.

## Giấy phép của phần đóng góp

Phần đóng góp, gồm mã, tài liệu, ảnh, video và sơ đồ, được cấp phép theo Apache License 2.0 như cả dự án (mục 5 của giấy phép), trừ khi bạn nêu rõ khác ngay trong pull request.
Mã, tài liệu hay ảnh lấy từ nơi khác phải có giấy phép được OSI công nhận và tương thích với Apache-2.0, được khai ở [`DEPENDENCIES.txt`](./DEPENDENCIES.txt) hoặc `REUSE.toml`, và nêu nguồn trong mô tả pull request.

## Phát hành

Bản phát hành là tag `vX.Y.Z` nhẹ trên `main`, kèm mục tương ứng trong [`CHANGELOG.md`](./CHANGELOG.md).
Đẩy tag thì workflow `Release Package` tạo GitHub Release kèm gói `.tar.gz`, `.sha256` và SBOM; workflow chỉ nhận tag nằm trên `main`.
Sau đó chạy tay workflow `Release Images` trên tag để build và đẩy image lên GHCR, vì bộ cài `dxos-install.sh` kéo image theo tag đó.

## Thêm một nghiệp vụ mới

Viết một tệp mô hình theo các mẫu ở [`backend/dx-engine/src/main/resources/templates/`](./backend/dx-engine/src/main/resources/templates); muốn nó hiện ở thư viện mẫu thì đặt tệp vào đó và khai trong `index.json`.
Áp dụng bằng `POST /api/v1/models/apply`, `dxos apply <tệp>` hoặc `dxos start <tệp>...`; không cần sửa mã lõi.
Sau khi áp dụng, `python3 e2e/api/check_conformance.py <tên mô hình>` kiểm mô hình giữ các rào chắn của lõi.
Loại hồ sơ mặc định đóng với Agent của người dùng; mở bằng `ai.agents` khi nội dung được phép gửi tới dịch vụ AI, và mẫu có sẵn thì để đóng.
Kiểu trường, ràng buộc, `required_when` và khối `ui:` mô tả ở [`docs/02_build/MODEL.md`](./docs/02_build/MODEL.md); tài liệu OpenAPI của mô hình ở `GET /api/v1/meta/models/{model}/openapi` dùng để sinh client, và một dịch vụ ngoài đăng ký bằng `dxos client add`.
Nếu nghiệp vụ cần một năng lực mà tệp mô hình chưa khai báo được, mở một issue mô tả: một năng lực mới chỉ được thêm khi cần ở ít nhất ba lĩnh vực và khai báo được mà không cần cú pháp mới.
