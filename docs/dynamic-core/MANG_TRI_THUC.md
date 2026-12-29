# Mạng tri thức

Định hướng cho bước "Nối các nơi" của [lộ trình](../../ROADMAP.md): làm gì, vì sao, tới đâu thì dừng.
Cách triển khai nằm ở thư mục [`mang-tri-thuc/`](./mang-tri-thuc/).

> [!NOTE]
> **Đang tạm gác.**
> Ưu tiên là để Agent xử lý được hồ sơ trước (phần 2), vì đó là phần có giá trị rõ nhất và không phụ thuộc phần 1.
> Mở lại khi Agent đã xử lý hồ sơ thật và làm sai vì thiếu tài liệu.

## 1. Mục tiêu

> Giúp nhân viên và Agent làm đúng việc, không phải giúp họ biết mọi thứ về công ty.

Quy trình là bộ khung, tri thức móc vào từng bước của quy trình.

## 2. Phạm vi

| Phần | Trả lời câu hỏi | Giúp ai | Trạng thái |
|---|---|---|---|
| 1. [Báo trước khi sửa quy trình](./mang-tri-thuc/BAO_TRUOC_KHI_SUA.md) | Sửa chỗ này thì kéo theo chỗ nào? | Người sửa quy trình | Tạm gác |
| 2. [Agent xử lý hồ sơ](./mang-tri-thuc/AGENT_VA_TAI_LIEU.md#agent-xử-lý-hồ-sơ) | Agent làm hồ sơ này bằng cách nào? | Agent và người giao việc | **Làm trước**, có plan |
| 3. [Gắn tài liệu vào từng bước](./mang-tri-thuc/AGENT_VA_TAI_LIEU.md#gắn-tài-liệu-vào-từng-bước) | Làm bước này cần đọc gì, hỏi ai? | Nhân viên và Agent | Tạm gác |

Phần 1 là nền, chưa phải mạng tri thức: phải biết các chỗ trong một quy trình dính với nhau thế nào, rồi mới gắn thêm tài liệu được.
Mạng tri thức thật sự bắt đầu từ phần 3.

**Phần 1 làm tới đâu**

- Khi ai đó sửa một quy trình, DX-OS cho biết việc sửa kéo theo những chỗ nào, trước khi áp dụng.
- Chỉ xét trong một quy trình, tức một tệp mô hình.
- Chỉ nhắc, không chặn; người sửa vẫn là người quyết định.
- Chỗ nào không biết chắc thì nói là không biết.

Khi mở lại phần 1 thì bắt đầu từ các câu A1 đến A5 trong [tệp của phần 1](./mang-tri-thuc/BAO_TRUOC_KHI_SUA.md#còn-phải-bàn).

## 3. Tri thức nào được vào mạng

> Nếu thiếu hoặc sai mẩu tri thức này, có người hay Agent nào làm sai một bước cụ thể không?

Chỉ ra được bước đó thì đưa vào mạng, không chỉ ra được thì để ngoài.

| Tri thức, với quy trình hoàn tiền | Bước sai nếu thiếu nó | Kết quả |
|---|---|---|
| Chính sách hoàn tiền | Kế toán duyệt nhầm phiếu | Vào |
| Cách phân biệt lỗi của hãng và lỗi do khách | Nhân viên kiểm hàng kết luận sai | Vào |
| "Khách này hay trả hàng, nhớ kiểm kỹ" | Kiểm hàng, nhưng đây là dữ liệu về một khách | Để ở hồ sơ |
| Biên bản họp về việc sửa chính sách | Không bước nào; bước chỉ cần chính sách đã ban hành | Ngoài |
| Báo cáo thị trường | Không bước nào | Ngoài |

- **Vào mạng** là ghi một dòng: bước nào dựa vào nó, bản gốc ở đâu và đang ở bản mấy, ai giữ nó.
- **Để ngoài** không phải là cấm dùng: tài liệu vẫn ở chỗ cũ, DX-OS chỉ không theo dõi nó.
- Ranh giới đổi theo quy trình: khi có quy trình duyệt giá bán dựa vào báo cáo thị trường thì báo cáo đó vào mạng.

## 4. Vấn đề

**Người sửa thường không biết ai đang dựa vào mình.**

- Nhận việc thì phải đi hỏi và đi tìm trước khi làm được, và không chắc thứ tìm được là bản mới nhất.
- Sửa một chỗ thì không biết chỗ nào bị kéo theo, đến khi có người gặp lỗi.
- Agent làm nỗi đau này nặng hơn: người còn hỏi miệng được, Agent thì làm nhanh mà không biết mình đang thiếu gì hay đụng tới ai.

**DX-OS đang giữ gì cho một việc**

| Cần biết để làm đúng | DX-OS có giữ không |
|---|---|
| Làm bước nào, ai quyết định | Có, trong tệp mô hình |
| Trước đây xử lý ra sao, vì lý do gì | Có, trong lịch sử hồ sơ; lý do chỉ có khi người làm đã ghi |
| Căn cứ vào đâu | Chưa; phần 3 |
| Không chắc thì hỏi ai | Một phần: biết vai, chưa biết ai giữ tài liệu |

## 5. Nguyên tắc đã chốt

| Nguyên tắc | Lý do |
|---|---|
| Đường nối nghĩa là "đang dựa vào", không phải "có liên quan" | Có như vậy thay đổi lan kiểu domino mới có chỗ dừng |
| Bản gốc nằm nguyên ở nơi của nó | Chép về một chỗ thì mau cũ và mất quyền |
| Đường nối tự sinh từ quy trình khi có thể, người chỉ khai phần còn lại | Bắt khai hết bằng tay thì không ai làm, hoặc khai một lần rồi để cũ |
| Không bao giờ trả lời "không ảnh hưởng"; luôn tách **biết chắc** với **chưa nhìn thấy** | Thiếu đường nối thì mạng im lặng, và im lặng trông giống an toàn |
| Thay đổi lan theo luật và dừng ở nơi nghĩa không đổi | Báo quá nhiều thì không ai đọc |
| Mỗi kết quả nêu được lý do | Người quyết định cần hiểu vì sao mình bị đụng |
| Người quyết định; mạng và Agent chỉ nêu và đề xuất | Giữ đúng cách DX-OS giao việc cho AI |
| Dùng trong một tổ chức | Chưa cần nối nhiều tổ chức |

## 6. Ranh giới với lõi

- **Phần 1 nằm ở lõi**, vì nó xét bản nháp chưa áp dụng, và giúp sửa quy trình an toàn là việc chính của DX-OS.
- **Phần 2 và 3 là chức năng bổ sung**, bật tắt được; không bật hoặc bị lỗi thì mọi quy trình vẫn chạy đủ.
- Lõi không biết tên kho tri thức nào bên ngoài; muốn nối thì đi qua định dạng công khai.

## 7. Khi nào coi là đạt

Phần 3 chỉ làm khi phần 2 đã đạt; phần 1 làm lúc nào cũng được.

| Phần | Đạt khi |
|---|---|
| 1 | Người sửa quy trình thấy đủ chỗ "phải sửa" và "phải xem lại", không sót chỗ nào trong bộ thử |
| 2 | Agent nhận và chuẩn bị xong một hồ sơ qua công cụ có sẵn, còn việc duyệt do người làm |
| 3 | Người hoặc Agent mở một bước là có đúng tài liệu cần đọc, và tài liệu đổi thì DX-OS chỉ ra bước phải xem lại |

## 8. Không làm

| Thứ | Lý do |
|---|---|
| Gom tài liệu công ty về một chỗ | Mau cũ, mất quyền, và DX-OS không phải nơi giữ nội dung |
| Tìm kiếm chung, hỏi đáp về mọi thứ | [Glean](https://www.glean.com/press/glean-introduces-third-generation-ai-assistant-new-enterprise-graph-to-enable-the-superintelligent-enterprise) đã có, Microsoft đã [ngừng Viva Topics](https://learn.microsoft.com/en-us/microsoft-365/topics/topics-changes-faq); điểm riêng của DX-OS là làm đúng việc và kiểm soát thay đổi |
| Theo dõi tài liệu mà không bước nào cần tới | Không ai làm sai việc gì khi nó đổi |
| Theo dõi ai xem gì để đoán đường nối | Mở xem chưa phải là dựa vào, và không ai muốn bị theo dõi |
| Mạng nơ-ron, GNN | Chưa có dữ liệu để học, và mỗi kết quả phải nêu được lý do |
| Agent tự nhắn nhau để lan tin | Phải có câu trả lời đầy đủ trước khi đổi, không chờ từng nơi trả lời |
| Cơ sở dữ liệu đồ thị | Số đường nối nhỏ, tính trong bộ nhớ là đủ |

## 9. Rủi ro còn lại

| Rủi ro | Cách giảm | Còn lại |
|---|---|---|
| Thiếu đường nối; bản đồ phụ thuộc của ngành CNTT [hay hỏng vì lý do này](https://www.servicenow.com/community/itom-forum/what-is-cmdb-and-why-it-fails-in-many-organizations/m-p/3515213) | Bắt đầu ở vùng khai đủ được là tệp mô hình | Việc không chạy trên DX-OS thì không có bước nào để móc vào |
| Báo quá nhiều | Luật lan có chỗ dừng | Luật viết sai thì vẫn ồn hoặc sót |
| Người giữ tài liệu chịu thêm trách nhiệm, người hưởng lợi là người khác | Khi đổi tài liệu thì có sẵn danh sách bước phải xem lại | Chưa thử với người thật |
| Đơn vị nhỏ hỏi miệng nhanh hơn | Nhắm vào nơi giao việc cho nhiều Agent | Chưa có người dùng ngoài đội |
| Phần 1 không chứng minh được mạng tri thức | Phần 1 vẫn có ích riêng cho người sửa quy trình | Phải thử phần 3 mới biết ý tưởng lớn đúng hay sai |

## 10. Câu hỏi lớn còn mở

Cột cuối là hướng đang nghiêng về, chưa phải quyết định.
Câu hỏi của từng phần nằm trong tệp chi tiết của phần đó.

| # | Câu hỏi | Nghiêng về |
|---|---|---|
| D1 | Ai là người dùng ngoài đội đầu tiên? | Một đội đang giao việc cho nhiều Agent; chưa có ai |
| D2 | Kiến thức chỉ nằm trong đầu người thì sao? | Chỉ ghi "hỏi vai nào", không bắt viết ra |
