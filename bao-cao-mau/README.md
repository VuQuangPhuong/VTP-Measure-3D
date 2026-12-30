# Báo cáo mẫu từ dữ liệu giả lập

Mọi tệp ở đây sinh từ hình học đã biết trước, do chương trình vẽ ra. **Không phải kết quả đo thực địa** và không nói gì về sai số của điện thoại.

| Tệp | Nội dung |
|---|---|
| `GIA-LAP-bao-cao-hien-truong.pdf` | 10 trang A4: ảnh kèm kích thước, hình chiếu, sơ đồ vị trí chụp, bảng có liên kết tới trang ảnh |
| `GIA-LAP-bao-cao-tong-hop.pdf` | Phối cảnh, mặt bằng, mặt đứng, bảng kích thước, cảnh báo |
| `GIA-LAP-doan-do.csv`, `-toa-do-diem.csv`, `-dien-tich-mat.csv` | UTF-8 có BOM, dấu `;`, số thập phân dùng dấu phẩy (Excel tiếng Việt) |
| `GIA-LAP-mo-hinh-co-anh.glb` | Mô hình có ảnh phủ đã duyệt, mở được khi không có mạng |
| `GIA-LAP-mo-hinh-khong-anh.glb` | Cùng mô hình, không chứa ảnh nào |

Tạo lại: `./gradlew :core:test`, kết quả nằm trong `core/build/mau/`.
