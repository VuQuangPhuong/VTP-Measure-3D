# Kiến trúc

## Hai mô-đun

| Mô-đun | Vai trò | Kiểm thử |
|---|---|---|
| `core` | Kotlin thuần JVM. Mọi phép tính, dữ liệu, dựng hình và tệp xuất | Chạy trên máy tính |
| `app` | Android, Compose, ARCore, mã hóa, xuất tệp. Lớp mỏng gọi vào `core` | Robolectric, phần AR cần máy thật |

Một bộ dựng hình phần mềm (`draw/Raster.kt`) và một danh sách lệnh vẽ (`draw/Drawing.kt`) dùng chung cho màn hình, PDF và PNG, nên nhãn và đường dóng giống nhau ở mọi nơi.

## Luồng màn hình

Dự án → Đo bằng camera (chụp kèm số đo) → Xem lại: Mô hình, Bảng, Ảnh, Kiểm tra → Xuất báo cáo. Từ Mô hình hoặc Bảng mở được Ảnh, và ngược lại. Mặt đã đo mở được màn hình Phủ ảnh.

## Hệ trục

- Công trình: Z hướng lên ngược trọng lực, XY nằm ngang, mét. Điểm A là gốc.
- ARCore: Y hướng lên. Đổi trục: `(x, y, z)_AR → (x, −z, y)`, là phép quay +90° quanh X (`ArAxes`). Không lật, không đổi độ dài.
- Trục X theo cạnh chuẩn: quay quanh trọng lực và quanh gốc. Không có bước co giãn nào.
- glTF: `(x, y, z) → (x, z, −y)`, vì chuẩn glTF dùng Y hướng lên.

## Chuỗi tọa độ khi đo

1. `Frame.hitTest` trả về vị trí trong hệ `world` của ARCore.
2. `AnchorMap` đổi sang khu vực đo. Mỗi đỉnh có một mốc gắn vào chính bề mặt nó nằm trên; phép đổi hệ là phép dời cứng khớp với mọi mốc còn theo dõi, mốc gần nặng ký hơn, mốc lạc bị giảm trọng số. Mốc kỹ thuật chỉ thêm khi đi xa hơn 5 m và không sinh đoạn đo.
   - Khi ARCore dời các mốc so với nhau từ 1,5 cm trở lên, ứng dụng đề xuất tinh chỉnh; hình học chỉ đổi khi người dùng đồng ý.
   - `DriftCheck` báo khi nét chênh cao với nền; `Reseat` cho người dùng kéo nét về một góc thật mà không đổi số đo.
   - `MapMaturity` đòi máy dịch chuyển khoảng 0,35 m trước điểm đầu tiên, vì chỉ xoay tại chỗ thì ARCore chưa biết đúng tỷ lệ.
3. `AimPipeline` gom ít nhất 8 mẫu trong ít nhất 0,35 giây, bỏ mẫu khi mục tiêu nhảy, rồi áp ràng buộc nếu có.
4. `Frame.toSite` đưa khu vực đo về hệ công trình. Phiên AR mới luôn mở khu vực riêng với `toSite = null` (chưa căn chỉnh).
5. `Alignment` ghép theo 4 bậc tự do (quay quanh trọng lực và tịnh tiến) từ ít nhất 3 mốc không thẳng hàng, kèm mốc kiểm tra độc lập.

Các hằng số ở bước 3 là điều kiện chốt điểm, **không phải sai số đo và không phải ngưỡng nghiệm thu**.

## Ảnh và số đo

- `Frame.acquireCameraImage()`, `Camera.getPose()`, `Camera.getImageIntrinsics()` và ảnh độ sâu lấy trong cùng một khung hình, sao chép rồi trả ảnh ngay.
- `getPose()` có trục theo ảnh cảm biến (+X phải, +Y lên, −Z hướng nhìn), nên chiếu thẳng vào ảnh CPU chưa xoay bằng `getImageIntrinsics()`.
- Ảnh quay về chiều đứng theo trọng lực; phép quay được lưu dưới dạng ma trận 2×3 (`toSaved`). Không cắt, không phóng.
- Ảnh gốc và lớp chú thích tách rời. `PhotoDim` giữ số đo, vị trí và phiên bản lúc chụp. Chế độ “Đã cập nhật” tính lại từ hình học hiện tại và đòi xác nhận trước khi vẽ.
- Chiều cao vẽ theo phương đứng 3D rồi mới chiếu, nên cột nghiêng hoặc ảnh chụp xiên vẫn đúng đại lượng.

## Lưu trữ

`files/du-an/<mã dự án>/`: `project.bin`, bản ngay trước đó `project.bin.bak`, `photo-*.bin`, `thumb-*.bin`. Mỗi lần ghi: tệp tạm, `fsync`, đổi tên. Mã hóa AES-256-GCM (Tink), ngữ cảnh gắn với mã dự án và loại tệp.

## Tài liệu đã đối chiếu (30/12/2026)

Trang chính thức của Google có thể thay đổi, hãy kiểm tra lại khi nâng phiên bản.

| Nội dung | Kết quả |
|---|---|
| [Thiết bị hỗ trợ](https://developers.google.com/ar/devices) | HONOR 400 Pro có trong danh sách, ghi “Supports Depth API” |
| [Depth](https://developers.google.com/ar/develop/depth) | Tốt nhất khoảng 0,5–5 m. Trang [Frame](https://developers.google.com/ar/reference/java/com/google/ar/core/Frame) ghi 0,5–15 m; ứng dụng dùng mức chặt hơn để nhắc lại gần |
| [Neo](https://developers.google.com/ar/develop/anchors) | Tránh đặt vật xa neo quá 8 m |
| [Camera](https://developers.google.com/ar/reference/java/com/google/ar/core/Camera) | Quy ước trục của `getPose()` như trên |
| [Bật ARCore](https://developers.google.com/ar/develop/java/enable-arcore) | Dùng chế độ AR Optional, kiểm tra khi chạy |
| [Quyền riêng tư](https://developers.google.com/ar/develop/privacy-requirements) | Câu thông báo về Google Play Services for AR đặt ở trang đầu |
