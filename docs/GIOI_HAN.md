# Giới hạn và việc tiếp theo

## Giới hạn hiện tại

**Đo đạc**
- Chưa có số liệu sai số trên máy thật. Tuyến dài tích lũy độ trôi; ứng dụng ghi độ lệch khép vòng nhưng chưa phân bổ sai số cho cả tuyến.
- Đỉnh cột và mép tường là chỗ dễ bắt nhầm nền phía sau nhất. Ứng dụng cảnh báo khi khoảng cách quanh tâm ngắm thay đổi đột ngột, nhưng không bảo đảm phát hiện mọi trường hợp.
- Kính, mặt bóng, tường trơn một màu và vùng tối có thể không đo được.
- Phiên AR mất khi tắt ứng dụng. Đo nối phải nhận diện lại mốc.

**Ảnh**
- Ảnh lấy từ luồng ảnh CPU của ARCore để cùng khung hình với tư thế camera, nên độ phân giải thấp hơn ứng dụng chụp ảnh. Màn hình Công cụ ghi rõ kích thước ảnh máy cung cấp.
- Phủ ảnh chỉ dùng cho mặt phẳng đã đo. Nhiều ảnh trên một mặt xếp theo thứ tự ưu tiên, chưa hòa màu ở chỗ giáp.
- Che riêng tư bằng tay.

**Dữ liệu**
- Lịch sử Hoàn tác không giữ qua lần tắt ứng dụng. Phiên bản hoàn tất và nhật ký thì có.
- Ngưỡng diện tích chưa có ô nhập trên giao diện.
- Chưa có chức năng nhập lại dự án từ tệp xuất. PDF, CSV, GLB không khôi phục thành dự án được.
- Số đối chứng chỉnh từng đoạn, chưa bình sai toàn mạng.

**Kiểm thử**
- Hộp thoại có ô nhập không chạy được trong Robolectric; đã thử một lần trên máy ảo.
- Phần ARCore chỉ kiểm được trên máy thật.

## Còn thiếu so với giai đoạn 2

Kiểm thử thực địa, và chỉnh sửa theo kết quả thực địa.

## Đề xuất giai đoạn 3

Chỉ làm sau khi có số liệu thực địa:

1. **Sao lưu dự án mã hóa bằng mật khẩu** để chuyển máy và phòng mất dữ liệu. Nên làm trước tiên.
2. **Quét bề mặt bằng Raw Depth API**: đám mây điểm có mức tin cậy, tách riêng khỏi số đo đã chốt, phần nội suy tô màu khác.
3. **DXF** cho mặt bằng và mặt đứng, tách lớp theo loại đối tượng.
4. **Phân bổ sai số khép vòng**, xem trước và xác nhận trước khi đổi hình.
5. **Kết nối máy đo laser qua Bluetooth** để nhập số đối chứng tự động (cần thêm quyền).
