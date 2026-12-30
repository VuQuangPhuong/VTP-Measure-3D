# Bảo mật và quyền riêng tư

## Biện pháp đang áp dụng

| Nội dung | Cách làm | Mức kiểm tra |
|---|---|---|
| Lưu trữ | AES-256-GCM (Tink 1.24), khóa bọc bởi Android Keystore, từ chối chạy nếu Keystore hỏng | Kiểm thử tự động và máy ảo Android 14 |
| Tráo tệp | Ngữ cảnh mã hóa gắn mã dự án và loại tệp | Kiểm thử tự động |
| Mạng | Không có quyền `INTERNET`, bị gỡ chủ động khi hợp nhất manifest | Kiểm tra APK |
| Sao lưu | `allowBackup=false`, loại trừ khỏi sao lưu đám mây và chuyển máy | Đọc manifest trong APK |
| Thành phần | Chỉ `MainActivity` mở cho hệ thống. `FileProvider` không công khai, chỉ mở thư mục `cache/chia-se` | Kiểm tra APK |
| Chia sẻ | URI nội dung, quyền đọc tạm cho đúng tệp. Tệp tạm xóa sau 1 giờ, dọn khi mở ứng dụng | Kiểm thử tự động |
| Vùng che | Tô trực tiếp lên điểm ảnh trước khi nén, áp dụng cho ảnh, PDF và bề mặt GLB | Kiểm thử tự động |
| Siêu dữ liệu | Ảnh luôn nén lại từ điểm ảnh nên không có EXIF, GPS | Kiểm thử tự động |
| Bảng tính | Vô hiệu hóa công thức trong ô chữ | Kiểm thử tự động |
| Nhật ký | Không ghi ảnh, tọa độ hay tên công trình | Đọc mã |
| Khóa dự án | Khóa màn hình hoặc sinh trắc học, chặn chụp màn hình khi mở dự án khóa | Đọc mã, chưa thử máy thật |

## Rủi ro còn lại

- **Mất dữ liệu:** gỡ ứng dụng, xóa dữ liệu ứng dụng hoặc mất máy khi chưa xuất thì không khôi phục được.
- **Máy đã root hoặc nhiễm mã độc cấp hệ thống:** có thể đọc dữ liệu khi ứng dụng đang mở. Không ứng dụng nào loại bỏ được rủi ro này.
- **Khóa dự án là khóa giao diện:** khóa mã hóa dùng chung cho toàn ứng dụng, không yêu cầu xác thực cho từng dự án.
- **Tệp đã xuất** không còn mã hóa và có thể bị sao chép.
- **Che riêng tư làm bằng tay**, có thể bỏ sót.
- **Google Play Services for AR** là phần mềm riêng của Google, có thể dùng mạng để cập nhật và tra hồ sơ thiết bị.
- Tệp phông và ảnh xuất tạm nằm trong bộ nhớ đệm riêng của ứng dụng, không mã hóa trong thời gian chờ chia sẻ.

Không có cam kết “không thể bị tấn công”.
