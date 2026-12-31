# VTP Measure 3D

Ứng dụng Android đo không gian 3D bằng camera sau: đo nhiều đường, rẽ nhánh, dựng nhiều mặt, chụp ảnh kèm kích thước đúng vị trí, liên kết ảnh với mô hình 3D và xuất báo cáo. Giao diện tiếng Việt, thao tác một tay, chạy ngoại tuyến.

> Số đo AR phục vụ khảo sát sơ bộ. Cần đo đối chứng trước khi gia công, thi công hoặc nghiệm thu.

| Đo | Mô hình | Ảnh kèm số đo | Phủ ảnh |
|---|---|---|---|
| ![](docs/man-hinh/do.jpg) | ![](docs/man-hinh/mo-hinh.jpg) | ![](docs/man-hinh/anh-cot.jpg) | ![](docs/man-hinh/phu-anh.jpg) |

Ảnh màn hình chụp từ kiểm thử tự động với dữ liệu và khung hình giả lập, nên nền camera để trắng.

## Trạng thái kiểm chứng (phiên bản 0.1.2)

### Đã chạy và đạt

- **88 kiểm thử lõi**: hình học, nhánh, khép một phần tuyến, sửa đỉnh chung, hoàn tác, đổi đơn vị, chiếu ảnh ở 4 chiều xoay máy và 4 góc chụp, căn chỉnh 3 mốc, khép vòng, lưu và mở lại, tệp hỏng, PDF, CSV, GLB, che riêng tư. Ví dụ mẫu cho đúng AB = 6 m, BC = 3 m, BCDE = 12 m², chu vi 14 m, BD = 5 m, trừ cửa còn 10,11 m².
- **16 kiểm thử giao diện** (Robolectric, khung hình AR giả lập): đi hết kịch bản A…H bằng nút bấm.
- **Build** bản thử và bản phát hành (rút gọn mã), lint không lỗi.
- **Máy ảo Android 14** (không ARCore). 0.1.1: cài đè lên 0.1.0 và mở được. 0.1.0: cài, cài đè, mở, khóa bọc bằng Android Keystore, tạo dự án, nhập tay, dựng nhà mẫu, đi từ bảng sang ảnh, xem trước PDF, thông báo khi không có ARCore.
- **Tệp mẫu trong trình xem độc lập**: PDF bằng poppler, GLB bằng trình kiểm Khronos (0 lỗi) và three.js không có mạng (ô cửa trống, ảnh không lật).

### Phản hồi từ máy thật

- 0.1.0 trên HONOR 400 Pro (31/12/2026): cài và mở được, màn hình đo hiện ra nhưng đứng ở “Đang khởi động camera”. Chưa xác định được nguyên nhân gốc.
- 0.1.1: thử lại khi camera bận, tự đổi cấu hình khi camera không gửi hình, báo lý do kèm thông tin kỹ thuật thay vì chờ mãi. **Đã xác nhận trên HONOR 400 Pro: camera AR lên hình, chốt điểm và đo được.**
- 0.1.1, lỗi do người dùng báo: chốt các góc một viên gạch, quay đi rồi quay lại thì nét lệch khỏi ô. Ảnh chụp màn hình cho thấy nét chênh nền khoảng 15 cm. Nguyên nhân thiết kế: cả bộ nét treo vào một mốc giữa không trung.
- 0.1.2: mỗi đỉnh có mốc gắn vào chính bề mặt, nét khớp theo mọi mốc; báo khi nét lệch nền; cho căn lại nét mà không đổi số đo; đề xuất tinh chỉnh số đo khi ARCore hiểu rõ hơn; đòi máy dịch chuyển trước điểm đầu. Mô phỏng: 15,4 cm giảm còn dưới 0,5 cm. **Chờ thử lại trên máy.**

### Mới kiểm tra bằng mã, chưa chạy trên thiết bị

Toàn bộ phần gọi ARCore (`app/.../ar/ArEngine.kt`): bám vị trí, hit-test, độ sâu, neo, chụp ảnh trong phiên AR, đèn, định vị lại. Khóa dự án bằng sinh trắc học. Lưu và chia sẻ tệp qua ứng dụng khác.

### Chưa kiểm chứng

- Sai số đo trên HONOR 400 Pro hoặc bất kỳ máy nào. **Chưa có số liệu thực địa.**
- Độ khớp giữa đường kích thước và ảnh thật. Phép chiếu đúng về toán học, nhưng còn phụ thuộc tư thế và thông số camera do ARCore cung cấp.
- Mở CSV bằng Excel thật, mở PDF bằng Adobe Reader.

Quy trình và biểu mẫu trống: [docs/KIEM_THU_THUC_DIA.md](docs/KIEM_THU_THUC_DIA.md).

## Tài liệu

- [Hướng dẫn sử dụng](docs/HUONG_DAN_SU_DUNG.md)
- [Build, cài đặt, ký và phát hành](docs/BUILD_VA_PHAT_HANH.md)
- [Kiến trúc và hệ trục](docs/KIEN_TRUC.md)
- [Bảo mật và quyền riêng tư](docs/BAO_MAT.md)
- [Giới hạn và việc tiếp theo](docs/GIOI_HAN.md)
- [Báo cáo mẫu từ dữ liệu giả lập](bao-cao-mau/README.md)
- [Yêu cầu gốc](docs/YEU_CAU_GOC.md)

## Giấy phép thành phần

Phông Be Vietnam Pro (SIL OFL 1.1), ARCore SDK (điều khoản bổ sung của Google), Tink, AndroidX, Kotlin (Apache 2.0).
