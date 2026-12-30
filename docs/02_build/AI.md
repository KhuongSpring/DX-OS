# Trí tuệ nhân tạo trong DX-OS

DX-OS dùng AI ở ba việc, cả ba đều tùy chọn:

| Việc | Ai dùng | Làm gì |
|---|---|---|
| **Trợ lý trên hồ sơ** | Cán bộ | Gợi ý loại hồ sơ từ nội dung tiếng Việt và chỉ ra cụm từ làm căn cứ; cán bộ xác nhận hoặc tự xử lý |
| **Agent của mỗi người** | Người đăng nhập | Đọc hồ sơ mà người đó xem được, ở loại hồ sơ đã mở, để trả lời việc gì đang chờ và còn thiếu gì; ở loại được phép thì soạn sẵn việc để người đó bấm; không ghi được hồ sơ ([cách mở](./MODEL.md#cho-agent-đọc-hồ-sơ)) |
| **Soạn mô hình** | Quản trị viên | Soạn tệp mô hình thành bản nháp qua ô hội thoại của bảng điều khiển hoặc qua Agent; người xem lại rồi tự áp dụng ([Dịch vụ soạn mô hình](../../authoring/README.md)) |

Trang này nói về trợ lý trên hồ sơ.
Ví dụ: nội dung «xin xem lại bài thi môn CSDL» được đề xuất giá trị **Phúc khảo** cho trường **Loại hồ sơ**.

## Vì sao dùng bộ phân loại

- Tập nhãn hữu hạn, do tệp mô hình nghiệp vụ khai báo.
- Hồi quy logistic đa lớp trên cụm ký tự và từ: chọn một nhãn hoặc từ chối.
- Chạy trên CPU trong dịch vụ trợ lý; không cần API đám mây, GPU hay máy chủ mô hình riêng.
- Ba tệp trọng số đi kèm image cộng lại khoảng 865 kB, chạy với Node.js.
- Một cơ chế cho nhiều nghiệp vụ qua `ai.tasks`; mỗi nghiệp vụ mới cần tập nhãn, dữ liệu và trọng số riêng.

Xem [quyết định kiến trúc QĐ-9](../../ARCHITECTURE.md) và [cách thêm bộ phân loại cho nghiệp vụ mới](../../tools/classifier/README.md#thêm-bộ-phân-loại-cho-nghiệp-vụ-mới).

## Luồng xử lý và an toàn

1. **Khai báo.** Tệp mô hình chọn trường văn bản làm đầu vào và một trường lựa chọn đơn trị làm đầu ra.
   - Bộ kiểm khai báo chặn trường đầu ra dùng để cấp nhóm quyền ([đặc tả](./MODEL.md#nhiệm-vụ-trợ-lý-nghiệp-vụ)).
2. **Rà soát.** Trợ lý đọc hồ sơ bằng phiên Core của người dùng và bỏ các đoạn khớp bộ lọc câu lệnh.
   - Đề xuất chỉ xuất hiện khi nhãn đạt ngưỡng và có cụm từ làm căn cứ.
3. **Xác nhận.** Người dùng duyệt giá trị đề xuất.
   - Trợ lý kiểm lại quyền, trạng thái và phiên bản hồ sơ trước khi ghi qua API Core ([luồng rà](../../assistant/README.md#rà-loại-hồ-sơ-ở-hộp-việc)).

Về vận hành:

- Trợ lý chạy trong mạng nội bộ, không có đường ra Internet.
- Bản cài full có thể dừng `assistant-control` và vẫn nhập, sửa, xử lý hồ sơ trên giao diện chuẩn.
- `dxos start --core` chỉ chạy tầng lõi (API lõi).
- Xem [cấu hình trợ lý](../../assistant/README.md#chạy-cấu-hình-và-tắt) và [chế độ chỉ lõi](../04_operate/OPERATIONS.md#chế-độ-chỉ-lõi).

## Dữ liệu và giấy phép

| Việc | Dữ liệu |
|---|---|
| Huấn luyện | 2.490 câu gốc và 22 câu từ chối do Claude soạn, cùng 300 câu lạc đề lấy mẫu từ MASSIVE vi-VN |
| Chọn ngưỡng | 420 câu giả lập do Claude soạn |
| Nghiệm thu | 450 câu riêng, do thành viên đội viết tay và duyệt chéo |

Giấy phép:

- Mã và trọng số: Apache-2.0.
- Dữ liệu của đội: CC BY 4.0, trong phạm vi đội có quyền.
- MASSIVE vi-VN 1.0: CC BY 4.0, có ghi công nguồn.
- Điều khoản Anthropic cấm dùng phần do Claude soạn để huấn luyện chatbot đa dụng hoặc mô hình sinh văn bản.
  Bên thứ ba tải bộ dữ liệu công khai về dùng như vậy là rủi ro đội không kiểm soát được; xem thẻ dữ liệu.

Xem [thẻ dữ liệu](../../tools/classifier/data/DATA_CARD.md), [bộ dữ liệu trên Kaggle](https://www.kaggle.com/datasets/hittungtran/dx-os-vietnamese-record-classification-data) và [danh mục giấy phép](../../DEPENDENCIES.txt).

## Kết quả nghiệm thu

Mỗi nghiệp vụ có 62 câu đúng phạm vi và 28 câu cần từ chối.
Điều kiện phát hành:

- Ít nhất 95% đúng trong số đề xuất.
- Ít nhất 50% đề xuất trên câu đúng phạm vi.
- Từ chối đủ 28 ca khó.

Cột dò từ khóa dùng tên nhãn, đo ở cùng độ phủ để đối chiếu cách làm đơn giản hơn.

| Nghiệp vụ | Đúng trên đề xuất | Độ phủ | Từ chối đúng | Dò từ khóa đúng trên đề xuất | Trạng thái |
| --- | ---: | ---: | ---: | ---: | --- |
| Một cửa (`onestop`) | 39/39 | 39/62 | 28/28 | 27,6% | Có trong bản cài |
| Hỗ trợ (`support`) | 32/32 | 32/62 | 28/28 | 20,4% | Có trong bản cài |
| Hẹn khám (`clinic`) | 47/47 | 47/62 | 28/28 | 23,6% | Có trong bản cài |
| Cấp quyền CNTT (`itaccess`) | 44/44 | 44/62 | 28/28 | 19,4% | Đạt số đo, trường đích cấp quyền nên không bật |
| Bán lẻ (`retail`) | 36/39 | 39/62 | 25/28 | 35,2% | Chưa đạt điều kiện phát hành |

Đọc kết quả:

- Ba bộ phân loại đi kèm bản cài đề xuất đúng toàn bộ ca đã đề xuất trên tập này, với độ phủ từ 51,6% đến 75,8%.
- Câu quá ngắn, cách nói mới, lỗi gõ nặng hoặc nhiều yêu cầu trong cùng hồ sơ vẫn có thể bị bỏ qua hoặc phân loại sai.
- Các phép đo dùng ca viết cho dự án; hiệu quả trên hồ sơ thực tế và thời gian cán bộ tiết kiệm được chưa được đo.

Tài nguyên của ba bộ đi kèm:

| Số đo | Giá trị |
|---|---|
| Độ trễ p95, một câu | 0,866 đến 1,276 ms |
| Độ trễ p95, lô 25 câu | 16,137 đến 66,056 ms |
| RAM đỉnh của tiến trình đo | 22,4 đến 22,5 MiB |

Phép đo chạy ngoại tuyến và chỉ đo bộ phân loại Python; độ trễ API và tài nguyên toàn dịch vụ cần đo trên hệ thống triển khai.
Xem [thẻ mô hình và bảng đo đầy đủ](../../tools/classifier/MODEL_CARD.md).

## Đo lại

Từ gốc kho mã, dùng Python 3 và các trọng số đã lưu trong kho:

```bash
for task in onestop support clinic itaccess retail; do
  python3 tools/classifier/evaluate.py --task "$task" \
    --input "tools/classifier/eval/acceptance/$task.csv" || exit
done
```

- Báo cáo in độ đúng, độ phủ, số từ chối, ma trận nhầm lẫn, số đo theo kiểu câu, so sánh ở cùng độ phủ và độ trễ.
- Thêm `--check` để thoát với mã 1 khi nhiệm vụ chưa đạt điều kiện phát hành.
- Workflow `Assistant` chạy lệnh này cho `onestop`, `itaccess`, `support` và `clinic`, không gồm `retail` vì chưa đạt.

Xem [cách huấn luyện, đo tập dev và đo dữ liệu tự chuẩn bị](../../tools/classifier/README.md).
