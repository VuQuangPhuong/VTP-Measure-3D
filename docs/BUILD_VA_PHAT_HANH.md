# Build, cài đặt và phát hành

## Yêu cầu

- JDK 17 trở lên (đã dùng 21), Android SDK 37.2, Build Tools 37. Android Studio phiên bản tương thích AGP 9.5.
- Gradle tự tải qua `gradlew`. Phiên bản thư viện khai báo tại `gradle/libs.versions.toml`.

## Lệnh

Kiểm thử lõi:

```bash
./gradlew :core:test
```

Kiểm thử giao diện:

```bash
./gradlew :app:testDebugUnitTest
```

Bản cài thử (đã tắt gỡ lỗi và rút gọn mã, ký bằng khóa debug của máy build):

```bash
./gradlew :app:assembleThu
```

## Cài APK trực tiếp

1. Nhận APK từ nguồn bạn tin. So mã SHA-256 với mã được gửi qua kênh khác:

```bash
sha256sum VTP-Measure-3D-0.1.1-thu.apk
```

2. Xem chứng thư ký:

```bash
$ANDROID_HOME/build-tools/37.0.0/apksigner verify --print-certs VTP-Measure-3D-0.1.1-thu.apk
```

3. Trên điện thoại, cho phép ứng dụng quản lý tệp cài APK, mở tệp, cài, rồi tắt lại quyền đó. Giữ nguyên Google Play Protect. Không cần root.

Bản thử ký bằng khóa debug tạm. Hai bản thử build trên hai máy có chữ ký khác nhau nên **không cài đè được**: phải gỡ bản cũ, và gỡ thì mất dữ liệu. Hãy xuất PDF, CSV, GLB trước khi đổi bản.

## Ký bản phát hành trên máy của bạn

Không gửi khóa hay mật khẩu cho bất kỳ ai, kể cả trong cuộc trò chuyện.

```bash
keytool -genkeypair -v -keystore vtp-release.jks -alias vtp -keyalg RSA -keysize 4096 -validity 10000
```

Tạo tệp `keystore.properties` ở thư mục gốc (đã nằm trong `.gitignore`):

```
storeFile=/duong/dan/vtp-release.jks
storePassword=...
keyAlias=vtp
keyPassword=...
```

```bash
./gradlew :app:bundleRelease :app:assembleRelease
```

Cất khóa ở hai nơi an toàn. Mất khóa thì không cập nhật được ứng dụng đã cài trực tiếp.

## Phát hành an toàn

1. Chạy hết kiểm thử và biểu mẫu thực địa (`docs/KIEM_THU_THUC_DIA.md`).
2. Tăng `versionCode`, ghi thay đổi.
3. Kiểm tra quyền trong APK: chỉ có camera, sinh trắc học và quyền nội bộ của AndroidX (`aapt2 dump permissions`).
4. Tải AAB lên **Google Play Console → Internal testing**, bật Play App Signing, mời người thử bằng email.
5. Điền phần An toàn dữ liệu: ứng dụng không thu thập, không chia sẻ dữ liệu. Khai báo quyền camera và liên kết chính sách quyền riêng tư của bạn.
6. Đọc lại yêu cầu hiện hành của Google Play về phiên bản API đích và ARCore trước mỗi lần phát hành.
