# Hướng dẫn sử dụng

## Đo lần đầu

1. Bấm **Dự án mới**, đặt tên, bấm **Tạo và đo**. Cho phép camera. Lần đầu máy có thể yêu cầu cài hoặc cập nhật Google Play Services for AR (cần mạng một lần).
2. **Bước hoặc đưa máy qua lại khoảng nửa mét**, lia chậm quanh nền và tường tới khi trạng thái chuyển **Ổn định**. Chỉ xoay máy tại chỗ thì ARCore chưa biết đúng tỷ lệ và số đo dễ sai.
3. Đưa tâm ngắm vào mốc, giữ yên, bấm **Đặt điểm đầu** (A). Đi tới mốc tiếp theo, bấm **Đặt điểm** (B). AB là khoảng cách thẳng giữa hai điểm, không phải quãng đường bạn đi.
4. Đo cột: chọn **Phương đứng**, ngắm lên đỉnh cột, chốt C. Bấm nhãn **Cao cột** để đặt tên Cột C01.
5. Đo ngang tới D, xuống E. Mở **Công cụ → Khép mặt**, chọn B, xem đường bao rồi bấm **Khép mặt**. Chỉ BCDE thành mặt, AB vẫn là đoạn riêng.
6. **Ngắt nét** rồi sang cột khác. Muốn rẽ nhánh: **Công cụ → Nối từ điểm cũ**.

## Chụp kèm số đo

- Bấm **Chụp** bất cứ lúc nào. Nét đo đang làm dở không thay đổi.
- Đổi chế độ (đối tượng đang đo, nhiều đối tượng, toàn cảnh) trong **Công cụ**.
- Nếu thiếu một đầu đo, ứng dụng nói rõ điểm nào ngoài khung hoặc bị che, và cách chụp bổ sung.
- Trong màn hình ảnh, kéo nhãn để dễ đọc. Hai đầu đo không đổi.

## Khi trạng thái không ổn định

| Thông báo | Việc cần làm |
|---|---|
| Thiếu ánh sáng | Bật đèn ở góc trên phải hoặc chuyển chỗ sáng hơn |
| Bề mặt thiếu chi tiết | Tránh tường trơn, kính, mặt bóng. Dán tạm một mẩu giấy có vân làm mốc |
| Tâm ngắm sát mép | Dời tâm vào trong đối tượng, hoặc lại gần |
| Ngắm xa | Lại gần mốc còn khoảng 1–4 m |
| Chưa nhận lại được chỗ đo trước | Quay về nơi vừa đo. Nếu không được, bấm **Mở khu vực mới** |

## Khi nét vẽ lệch khỏi vật thật

ARCore có thể hiểu lại không gian khi bạn quay đi rồi quay lại. Lia máy chậm quanh chỗ vừa đo vài giây để nét tự khớp.

- Nếu vẫn lệch: **Công cụ → Căn lại nét vẽ**, chọn một góc, đưa tâm vào góc **thật** rồi bấm chốt. Nét dời về đúng chỗ, số đo không đổi. Nếu còn xoay lệch, căn thêm một góc ở xa.
- Nếu hiện **Vị trí … điểm đã rõ hơn**: bấm **Xem thay đổi** để so số cũ và số mới, rồi tự quyết định. Có thể hoàn tác.
- Đo trên nền hoặc tường phẳng: bấm nút **Ngắm** để chọn **Nền, chân** hoặc **Mặt đứng**. Gạch bóng dễ làm độ sâu tức thời lệch vài cm.

## Khi không mở được camera

Ứng dụng tự thử vài cách trong khoảng 20 giây. Nếu vẫn không được, màn hình **Chưa mở được camera AR** nêu lý do. Đóng ứng dụng đang dùng camera hoặc đèn pin, bấm **Thử lại**. Nếu lặp lại, khởi động lại máy và cập nhật Google Play Services for AR. Bấm **Chép thông tin lỗi** để gửi; phần này không chứa dữ liệu dự án.

## Đo tiếp ngày khác

Phiên mới không tự biết vị trí so với số đo cũ. Bấm **Nhận diện lại mốc**, ngắm lại ít nhất 3 mốc cũ không thẳng hàng và cách nhau càng xa càng tốt, thêm một mốc kiểm tra. Xem độ lệch rồi tự quyết định **Ghép khu vực**. Nếu chưa đủ mốc, chọn **Đo khu vực riêng**.

## Kiểm soát sai số

- **Số đối chứng:** chạm đoạn → **Số đối chứng**. Lưu số chỉ để so sánh. Muốn đổi hình phải bấm **Hiệu chỉnh hình** và chọn điểm sẽ dời.
- **Đo lặp:** chạm đoạn → **Thêm lần đo**.
- **Khép vòng:** **Công cụ → Kiểm tra khép vòng**, ngắm lại mốc cũ. Ứng dụng ghi độ lệch, không kéo mốc về.
- **Ngưỡng của bạn:** trình đơn dự án → **Thông tin và ngưỡng**. Để trống thì ứng dụng không kết luận đạt hay không đạt.

## Chia sẻ

1. Mở từng ảnh, dùng **Che riêng tư** cho mặt người, biển số, số nhà. Bật **Cho phép đưa vào tệp chia sẻ**.
2. Vào **Xuất báo cáo**, chọn khu vực và ảnh, xem trước, rồi **Lưu tệp** hoặc **Chia sẻ**.
3. Không chọn ảnh thì tệp chỉ có hình học và số liệu.

Che vùng riêng tư là thao tác bằng tay. Ứng dụng không tự nhận diện khuôn mặt hay biển số.
