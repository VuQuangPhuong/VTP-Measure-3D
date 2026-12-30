# Quy trình kiểm thử thực địa

**Trạng thái: chưa thực hiện.** Biểu mẫu `bieu-mau-thuc-dia.csv` đang để trống. Không điền số giả lập vào biểu mẫu này.

## Chuẩn bị

- Điện thoại (ghi đúng mẫu máy, phiên bản Android, phiên bản Google Play Services for AR và phiên bản ứng dụng).
- Thước thép hoặc máy laser còn hạn kiểm định, ghi số hiệu.
- Đánh dấu hai đầu mỗi chiều dài chuẩn bằng dấu chữ thập có vân.

## Phép đo chiều dài

Các chiều dài đề xuất: 1, 3, 5, 10, 20 m nếu điều kiện cho phép. Mỗi cấu hình đo ít nhất 5 lần, mỗi lần ngắm lại cả hai đầu và tắt **Bắt dính**. Tách riêng trong nhà, ngoài trời, tuyến nhiều khu vực.

Với chiều dài chuẩn `L` và các lần đo `x_i`:

- Sai số tuyệt đối `|x_i − L|`, sai số tương đối `|x_i − L| / L`
- Sai số trung bình tuyệt đối, sai số lớn nhất, số lần không đo được
- Độ lệch khép vòng: đo lại mốc đầu bằng **Kiểm tra khép vòng**, ghi độ lệch và chiều dài tuyến

Kết quả của một máy không suy rộng cho máy khác. Ngưỡng đạt hay không đạt do bạn quyết định.

## Kịch bản bắt buộc trên máy thật

| # | Việc làm | Kết quả mong đợi | Đạt / Không | Ghi chú |
|---|---|---|---|---|
| 1 | Đo A–B–C–D–E, khép BCDE, ngắt nét F–G, rẽ nhánh B–H | Không có đoạn EF, BF; tường còn nguyên | | |
| 2 | Đo cổng: rộng và cao thông thủy, chụp, đo tiếp ngay | Ảnh có đúng hai kích thước, nét đo cũ tiếp tục | | |
| 3 | Chụp cột: dọc, ngang, chính diện, xiên, bật và tắt khóa xoay | Ảnh đứng thẳng, đường dóng chạm đúng chân và đỉnh thật | | |
| 4 | Quay máy nhanh, che camera | Nút chốt khóa, có lý do; không sinh điểm | | |
| 5 | Chuyển ứng dụng, khóa màn hình, quay lại | Nhận lại chỗ cũ, hoặc báo rõ và cho mở khu vực mới | | |
| 6 | Tắt hẳn ứng dụng, mở lại, nhận diện 3 mốc | Độ lệch tại mốc và mốc kiểm tra hợp lý | | |
| 7 | Từ chối quyền camera | Vẫn xem và xuất dự án cũ được | | |
| 8 | Chế độ máy bay | Đo, lưu, xem, xuất đều chạy | | |
| 9 | Gần đầy bộ nhớ | Báo lỗi lưu, không mất số đo đã chốt | | |
| 10 | Tường trơn, kính, thiếu sáng | Trạng thái phù hợp, không báo “Ổn định” sai | | |
| 11 | Khóa một dự án, thử mở | Hỏi khóa màn hình, không chụp được màn hình | | |
| 12 | Mở PDF, CSV, GLB trên máy khác, không có mạng | Mã và số liệu khớp với ứng dụng | | |
| 13 | Máy không có Depth API (nếu mượn được) | Vẫn đo bằng mặt phẳng, có cảnh báo | | |

Kịch bản 3 quan trọng nhất: đây là phép kiểm duy nhất cho độ khớp giữa ảnh thật và số đo.
