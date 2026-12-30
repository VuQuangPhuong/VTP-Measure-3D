# VTP Measure 3D: hướng dẫn dự án

Ứng dụng Android đo không gian 3D bằng camera sau (ARCore), chụp ảnh kèm kích thước và dựng mô hình nhà ở.
Yêu cầu đầy đủ, nguyên văn: `docs/YEU_CAU_GOC.md`.

## Nguyên tắc bắt buộc

1. Trả lời, báo cáo tiến độ và làm giao diện bằng tiếng Việt, dễ thao tác một tay ngoài hiện trường.
2. Ưu tiên Kotlin, Jetpack Compose, ARCore. Kho này chỉ chứa VTP Measure 3D. Không sửa, xóa hay làm ảnh hưởng Xưởng PDF và VTP Memories.
3. Đo, lưu và xem cơ bản chạy ngoại tuyến. Không quảng cáo, không theo dõi, không thu thập dữ liệu cá nhân, không tự tải dữ liệu công trình lên mạng.
4. Không tạo điểm đo giả. Không tự đặt ngưỡng nghiệm thu. Không ghi sai số ±mm hay phần trăm tin cậy khi chưa có dữ liệu kiểm chứng.
5. Dữ liệu giả lập phải ghi nhãn, không báo thành kết quả thực địa.
6. Chỉ báo build thành công khi đã chạy build. Tách rõ phần đã chạy, phần mới kiểm tra bằng mã và phần chưa kiểm chứng.
7. Không yêu cầu gửi khóa ký hoặc mật khẩu vào cuộc trò chuyện. Không đưa chúng vào mã nguồn.
8. Đối chiếu tài liệu ARCore và Android hiện hành trước khi triển khai.
9. Không thiết lập tác vụ định kỳ.
10. Báo chủ dự án trước khi thay đổi môi trường lập trình dùng chung.

## Thiết bị mục tiêu

- HONOR 400 Pro: có trong danh sách ARCore và được đánh dấu hỗ trợ Depth API (tra ngày 30/12/2026 tại https://developers.google.com/ar/devices, cần kiểm tra lại khi phát hành).
- Vẫn phải chạy trên máy không có Depth và máy không hỗ trợ AR (xem, nhập tay, xuất báo cáo).

## Cấu trúc

- `core/`: Kotlin thuần JVM, không phụ thuộc Android. Hình học, dữ liệu, hoàn tác, chất lượng đo, chiếu ảnh, dựng hình, PDF, CSV, GLB.
- `app/`: Android, Compose, ARCore, mã hóa, xuất tệp. Chỉ là lớp mỏng, mọi quy tắc tính toán đặt ở `core/`.
- Hệ trục công trình: Z hướng lên, XY nằm ngang, đơn vị mét. Đổi trục ARCore tại `ArAxes`.

## Lệnh

- Kiểm thử: `./gradlew :core:test :app:testDebugUnitTest`
- Bản cài thử: `./gradlew :app:assembleThu` (cần `local.properties` trỏ tới Android SDK 37.2)
- Lint và bản phát hành chưa ký: `./gradlew :app:lintRelease :app:assembleRelease`

## Lưu ý khi sửa

- Không đặt thư mục tài nguyên tên `fonts/` trong `core`: nó che phông của Robolectric.
- `flush()` chờ ghi đĩa trên luồng chính, nên việc ghi không được chuyển về luồng chính.
- Phần ARCore không chạy được trong kiểm thử tự động. Mọi thay đổi ở `ArEngine.kt` phải ghi là chưa kiểm chứng tới khi thử trên máy thật.
