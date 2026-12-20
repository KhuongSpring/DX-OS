# Lưu tệp (SeaweedFS)

Kho object tương thích S3 giữ tệp đính kèm của hồ sơ.

- Phía Backend là `core.storage` (`StorageService`).
- Service `seaweedfs` dùng image `chrislusf/seaweedfs` ghim theo tag và digest.

## Cách hoạt động

### Kho

- `seaweedfs` chạy `weed server` với S3 gateway; master, volume và filer nằm trong cùng tiến trình.
- Filer không mở HTTP nên object chỉ truy cập được qua API S3 với khóa `S3_ACCESS_KEY` / `S3_SECRET_KEY`.
- gRPC của filer (quản lý user, policy và STS của S3) chỉ nhận lời gọi ký bằng `S3_SECRET_KEY` (`WEED_JWT_FILER_SIGNING_KEY`), nên container khác trong mạng compose không tự tạo được user S3.
- Bucket `S3_BUCKET` (mặc định `dxos-uploads`) riêng tư, Backend tự tạo lúc khởi động.
- Khóa object là `<uuid>.<đuôi tệp>`, metadata `uploaded-by` (`sub` của người tải lên) và `source`.
- Log của `seaweedfs` chỉ gồm cảnh báo và lỗi (`-v=-1` trong compose); đổi thành `-v=0` để xem log thông tin.

### Khi tải tệp lên

Backend kiểm lần lượt trước khi lưu; client không ghi thẳng vào kho:

| Bước | Kiểm | Kết quả khi vi phạm |
|---|---|---|
| 1 | Quét mã độc bằng ClamAV (`STORAGE_SCAN_HOST`, xem [Cài đặt và vận hành](OPERATIONS.md)) | Tệp nhiễm bị từ chối và không chạm kho |
| 2 | Tên và loại tệp (`engine.files.allowed-extensions`); các byte đầu của tệp pdf, png, jpg, jpeg, gif, webp, zip và tệp office (doc, docx, xls, xlsx, ppt, pptx, odt, ods, odp) phải khớp đuôi (pdf chỉ cần có `%PDF-` trong 1024 byte đầu); tệp txt, csv, md không so | Từ chối; tệp có chữ ký RAR cũng bị từ chối vì ClamAV của dự án không mở được RAR |
| 3 | Dung lượng, tối đa `spring.servlet.multipart.max-file-size` (mặc định 10 MB) | `413` và `ERR_PAYLOAD_TOO_LARGE`; ứng dụng web kiểm dung lượng trước khi gửi |

### Khi tải tệp xuống

- Client nhận link tải có hạn (mặc định 15 phút, `storage.presign-ttl`).
- Link ký theo địa chỉ client dùng gọi API nên tải được qua mọi địa chỉ của gateway.
- Cổng S3 không publish ra host: link đi qua gateway (route `/<bucket>/*`, chỉ `GET` và `HEAD`).

> [!NOTE]
> Gateway giữ nguyên đường dẫn của link vì chữ ký phủ cả đường dẫn.

## Biến môi trường (`deploy/.env`)

| Biến | Ý nghĩa |
|---|---|
| `S3_ENDPOINT` | Địa chỉ nội bộ, mặc định `http://seaweedfs:8333` |
| `S3_ACCESS_KEY`, `S3_SECRET_KEY` | Khóa S3 của Backend; secret tối thiểu 16 ký tự vì cũng là khóa ký gRPC của filer |
| `S3_BUCKET` | Tên bucket; route tải tệp ở `deploy/apisix/common.yaml` trỏ `/dxos-uploads/*`, đổi tên thì sửa route theo |
| `STORAGE_PRESIGN_TTL` | Thời hạn của link tải, mặc định `15m` |
| `GATEWAY_PUBLIC_URL` | Địa chỉ gateway mà trình duyệt truy cập, dùng ký link khi không có request |

Dữ liệu ở `deploy/data/seaweedfs` (bind mount).

> [!WARNING]
> Dữ liệu mất khi chạy `deploy/reset.sh`.

`deploy/backup.sh` sao lưu thư mục này cùng cơ sở dữ liệu, xem [Cài đặt và vận hành](OPERATIONS.md).

## Giới hạn

- Backend dùng chung một khóa S3, chưa có tài khoản dịch vụ quyền hẹp.
- Tệp dữ liệu được sao lưu khi `seaweedfs` đang chạy; cần bản chắc chắn nhất quán thì dừng `seaweedfs` trong lúc chạy `backup.sh`.
