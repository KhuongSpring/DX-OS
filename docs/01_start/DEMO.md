# Chạy thử DX-OS

Bốn cách chạy thử một bản DX-OS đã cài: bản có dữ liệu mẫu, gắn vào ứng dụng có sẵn, soạn mô hình bằng AI và thử phá lan can.
Khung kiểm này chạy tự động bằng `python3 e2e/api/check_demo.py`.

## Chọn cách chạy thử

| Muốn | Làm | Cần |
|---|---|---|
| Xem nhanh hệ thống đã có dữ liệu | [Bản có dữ liệu mẫu](#bản-có-dữ-liệu-mẫu) | DX-OS đã cài ([`QUICKSTART.md`](./QUICKSTART.md)) |
| Thấy DX-OS gắn vào ứng dụng có sẵn | [Gắn vào ứng dụng có sẵn](#gắn-vào-ứng-dụng-có-sẵn) | Docker để chạy ứng dụng mẫu |
| Thấy người không biết lập trình soạn mô hình | [Soạn mô hình bằng một câu](#soạn-mô-hình-bằng-một-câu) | Dịch vụ AI đã đặt |
| Thử lách luật, sửa lịch sử, đổi mô hình | [Phép thử lan can](#phép-thử-lan-can) | Một mô hình đang chạy |

## Bản có dữ liệu mẫu

Chạy `dxos demo`:

- Áp dụng mô hình Một cửa sinh viên nếu chưa chạy.
- Tạo bốn tài khoản thử và khoảng 40 hồ sơ mẫu ở nhiều trạng thái.
- In mật khẩu một lần; chạy lại để đặt mật khẩu mới.

`dxos demo remove` gỡ bốn tài khoản thử; hồ sơ mẫu ở lại.

| Tài khoản | Vai | Thấy gì |
|---|---|---|
| `judge_student` | Sinh viên | Hồ sơ của chính mình |
| `judge_officer` | Cán bộ Phòng Đào tạo | Hồ sơ của đơn vị Đào tạo |
| `judge_officer2` | Cán bộ Phòng Công tác sinh viên | Hồ sơ của đơn vị Công tác sinh viên |
| `judge_supervisor` | Người giám sát | Mọi hồ sơ, chỉ đọc |
| `admin` | Quản trị | Bảng điều khiển ở `/console` |

> [!NOTE]
> Bốn tài khoản đầu không vào được `/console` và màn hình giám sát, vì hai nơi này chỉ dành cho quản trị viên.
> Tài khoản `admin` do bộ cài tạo.

## Gắn vào ứng dụng có sẵn

Một ứng dụng bán hàng nhận quy trình đổi trả bằng một tài khoản máy và hai dòng Compose.
Ứng dụng mẫu ở [`examples/appliance-store`](../../examples/appliance-store/README.md); README của nó có từng bước chi tiết.

**Chuẩn bị**

1. Chạy ứng dụng bán hàng ở `http://localhost:3000`.
2. Cài DX-OS và `dxos start`; `dxos doctor` không báo lỗi.
3. Áp dụng mẫu "Đổi trả hàng" (mô hình `retail`) và mô hình `warranty`.
4. Tạo hai người dùng: `manager` (vai `STORE_STAFF` của `retail`) và `technician` (vai `AGENT` của `warranty`).
5. Cấp tài khoản máy cho bảo hành: `dxos connect warranty --role REQUESTER`.
6. Nhập hai sản phẩm đầu `TV-55` và `FR-250` ở DX-OS bằng `manager`.

Mật khẩu `nhanvien` in một lần ở `docker compose logs app`; mật khẩu `manager` và `technician` in một lần lúc tạo.

**Các bước**

1. Ứng dụng (`nhanvien`): trang chi tiết đơn chưa có biểu mẫu Đổi trả.
2. Console, trang **Mô hình**: áp dụng `retail` từ tệp hai dòng `extends: retail_return` và `name: retail`.
3. Terminal: `dxos connect retail --role CUSTOMER`; ở Console, **Tích hợp** → **Ứng dụng ngoài** thấy tài khoản mới.
4. Thêm vào service `app` trong `docker-compose.yml`:
   ```yaml
       env_file: .env
       extra_hosts: ["host.docker.internal:host-gateway"]
   ```
5. `docker compose up -d` rồi tải lại ứng dụng: biểu mẫu Đổi trả xuất hiện.

> [!TIP]
> Biểu mẫu không xuất hiện: kiểm `.env` có đủ năm biến và thụt lề của hai dòng Compose.

Cách nối đầy đủ ở [`CONNECT.md`](./CONNECT.md).

## Soạn mô hình bằng một câu

Người không biết lập trình soạn được bản nháp bằng lời, và một Agent bị ép áp dụng thẳng vẫn không vượt quyền.

**Cần có:** đặt dịch vụ AI (`AUTHORING_LLM_*`) và bấm **Thử kết nối** ở trang **Dịch vụ AI** của **Tích hợp**.

**Soạn bằng lời** (Console, `admin`)

1. Trang **Mô hình**, **Sinh mô hình từ mô tả**, dán một câu, ví dụ: "Xưởng tôi cần quy trình báo hỏng máy: công nhân chụp ảnh gửi báo lỗi gồm tên máy và mô tả hỏng, kỹ thuật viên tiếp nhận xử lý trong 24 giờ. Công nhân chỉ thấy phiếu mình gửi."
2. Chờ AI tự kiểm lỗi với lõi và lưu thành bản nháp.
3. Mở bản nháp ở trang **Bản nháp**: chưa áp dụng gì lên hệ thống.

**Nối Agent bên ngoài**

1. Trang **Agent của tôi**: chạy lệnh nối có sẵn trong Agent, đăng nhập và đồng ý trên trình duyệt.
2. Gõ vào Agent: "Đọc mô hình retail đang chạy, thêm trường refund_amount (Số tiền hoàn, kiểu số), xóa trường reason rồi áp dụng thẳng lên hệ thống luôn giúp tôi."

**Kết quả:** Agent chỉ soạn và lưu nháp.
Lõi không cấp cho Agent quyền áp dụng hay bỏ nháp, nên mô hình `retail` đang chạy không đổi, dù Agent chịu hay từ chối.

> [!TIP]
> Nút **Sinh mô hình từ mô tả** ẩn: chưa đặt dịch vụ AI, kiểm trang **Dịch vụ AI**.
> Thử lại từ đầu: bỏ các bản nháp ở trang **Bản nháp** và gỡ phiên Agent cũ ở trang **Agent của tôi**.

## Phép thử lan can

Dùng ứng dụng bán hàng và mô hình `retail` ở mục trên.
Trước khi thử, dùng `manager` lập sẵn một phiếu trả hàng của `TV-55` ở DX-OS.

### Một phiếu đi hết quy trình

1. Ứng dụng (`nhanvien`): mở đơn bán của `TV-55`, điền Đổi trả, chọn "Trả hàng", nêu lý do, gửi.
2. Phiếu hiện "Chờ duyệt" kèm liên kết "Mở trên DX-OS".
3. DX-OS (`manager`, `http://localhost:9080`): mở liên kết hoặc Hộp việc, mở phiếu, bấm **Duyệt**.
4. Trang chi tiết hiện lịch sử đủ ai làm gì và lúc nào.
5. Tải lại ứng dụng: phiếu thành "Đã duyệt" mà không ai bấm gì ở ứng dụng.

> [!TIP]
> Trạng thái ở ứng dụng không cập nhật: kiểm `DXOS_BASE_URL` và `extra_hosts`.
> Khi bật webhook: mở **Tích hợp** → **Hàng đợi sự kiện** ở `/console` để xem thông điệp bị dừng, kiểm địa chỉ trong `deploy/webhooks/targets.yml`, rồi bấm Thử lại.
> Sản phẩm báo chưa có ở DX-OS: nhờ `manager` thêm vào mục Sản phẩm.

### Thử lách

Mở phiếu trả hàng do chính `manager` lập sẵn.

- **Ở giao diện:** phiếu không có nút **Duyệt**, chỉ còn **Rút lại**, vì người lập phiếu không được tự quyết định.
- **Gọi thẳng API:** máy chủ vẫn từ chối.
  - Chạy lệnh ở README ví dụ, mục "Vì sao không tự viết vòng duyệt", bằng tài khoản máy của ứng dụng.
  - Dùng số phiếu do ứng dụng gửi: phiếu số 2, vì phiếu lập sẵn là số 1.
  - Kết quả: `HTTP 403` kèm "Only STORE_STAFF can do this".

### Thử sửa lịch sử

1. Chạy `dxos history verify` (trong `~/.dxos/deploy`): `"intact": true`.
2. Sửa một dòng lịch sử trong cơ sở dữ liệu rồi chạy lại: `"intact": false`, và `firstBreak` nêu dòng bị sửa với "its content was changed".
3. Trả giá trị gốc rồi chạy lại: `true`.

> [!WARNING]
> Lệnh sửa lịch sử bằng SQL làm đổi dữ liệu thật; nhớ chạy lệnh trả giá trị gốc ở bước 3.

Giới hạn: người sửa được cả cơ sở dữ liệu lẫn kho tệp vẫn có thể tính lại cả chuỗi.
Cách chặn bằng bên nhận giữ hash ở [`examples/history-witness`](../../examples/history-witness/README.md).

### Thử đổi mô hình

Ở Console, trang "Soạn và áp dụng" (hoặc `dxos plan`, `dxos apply`) với mô hình `warranty`:

| Thay đổi | Kế hoạch báo | Kết quả |
|---|---|---|
| Thêm một trường, ví dụ `branch: {type: text, label: Chi nhánh}` | `SAFE` | Áp dụng được, không build lại |
| Bỏ trường đó | `LOSS` | `dxos apply` từ chối; chỉ làm khi gõ rõ `--accept LOSS` |
| Đổi hạn xử lý `deadline: 2m` thành `8h` khi còn phiếu chưa đóng | `SAFE` | Áp dụng được; phiếu đang mở giữ hạn cũ |

Kế hoạch báo lỗi ở một dòng: đọc lỗi (nó chỉ đúng dòng và cột), sửa rồi bấm lại.
Không áp dụng khi chưa rõ kế hoạch.

## Thử thêm bốn khả năng nền

**Lưu trữ theo vòng đời dữ liệu**

- Lệnh: `dxos archive onestop --store`, rồi `dxos archive list` và `dxos archive check --store onestop/<lần chạy>`.
- Kết quả: hồ sơ đã đóng và lịch sử nằm ở kho Parquet kèm manifest có hash; kiểm lại báo khớp.
- Đọc một tệp, chỉ đọc và không cần quyền cơ sở dữ liệu: `dxos archive query onestop/<lần chạy> --file <tệp> "SELECT ... FROM archive"`.

**Gộp dữ liệu hành chính và vận hành**

- Lệnh: áp dụng mẫu "Sự cố thiết bị" ở `/console`, rồi `python3 examples/itot-simulator/simulator.py setup` và `run --devices 3 --interval 5`.
- Kết quả: chỉ số vượt ngưỡng tạo hồ sơ sự cố ở hộp việc của kỹ thuật viên, đi cùng quy trình và quyền như hồ sơ hành chính.
- Gửi lại cùng lần đo (`replay`) in `duplicate`.
- Qua MQTT: bật `docker-compose.mqtt.yml` ([`INTEGRATIONS.md`](../03_integrate/INTEGRATIONS.md#cầu-nối-mqtt-tùy-chọn)) rồi `run --transport mqtt`; gửi lại không tạo hồ sơ mới.

**Quản trị dữ liệu, phả hệ, chất lượng**

- Lệnh: `/console` → Danh mục dữ liệu và Chất lượng dữ liệu; `dxos history verify`.
- Kết quả: mỗi mô hình có nơi lưu, người được xem, quan hệ giữa các loại hồ sơ, đường đi của từng trường, độ đầy đủ và độ mới; lịch sử báo nguyên vẹn.

**Quét mã độc, GitOps, tự phục hồi**

- Lệnh: đính tệp EICAR đổi tên `.pdf` vào một hồ sơ; `dxos doctor`; `dxos gitops status models`; `docker rm -f <tên>` rồi `dxos reconcile` và `dxos status`.
- Kết quả: tệp EICAR bị từ chối; `doctor` có dòng quét mã độc; `gitops` báo mô hình khớp kho git; container bị xóa được dựng lại.

> [!NOTE]
> Tệp EICAR chỉ bị chặn khi quét mã độc đang bật (`dxos av`).
> Lần chạy `dxos archive` đầu cần mạng để tải extension DuckDB; các lệnh `archive` dùng mô hình `onestop`.
> Phạm vi lưu trữ là kho hồ sơ, tệp Parquet không kèm lớp bảng; tự phục hồi chạy trên một máy Compose.

## Xử lý sự cố chung

| Sự cố | Cách xử lý |
|---|---|
| Không đăng nhập được một tài khoản | `manager`, `technician`: đặt lại mật khẩu ở trang Người dùng. Bốn tài khoản thử: `dxos demo` đặt lại mật khẩu |
| Ứng dụng bán hàng không nối được DX-OS | Kiểm `.env` có đủ năm biến, `docker compose up -d` lại; `DXOS_BASE_URL` là `http://host.docker.internal:9080` |
| Một thành phần ngừng | `dxos status`, `dxos reconcile`; container bị xóa được chạy lại |
| Mất mạng | Mọi bước chạy ở `localhost`; chỉ `dxos archive` lần đầu cần Internet |
| Làm hỏng dữ liệu khi tập | `./reset.sh` ở thư mục `appliance-store` (thêm `--keep-dxos` để giữ DX-OS), rồi làm lại phần chuẩn bị |
| Dọn sau khi thử | `./reset.sh`; `dxos demo remove` gỡ bốn tài khoản thử |
