# Yêu cầu gốc của chủ dự án (nguyên văn)

Tên tạm “Đo Nhà 3D” trong văn bản này đã được đổi thành **VTP Measure 3D**. Khi khác nhau, `CLAUDE.md` được ưu tiên.

---

Hãy thiết kế, lập trình và kiểm thử một ứng dụng Android đo không gian 3D bằng camera sau. Tên tạm là “Đo Nhà 3D”. Hãy làm việc như một kỹ sư Android có kinh nghiệm về ARCore, hình học không gian, đo đạc hiện trường và bảo mật ứng dụng di động.

Tôi muốn thao tác đơn giản như dùng thước đo AR trên điện thoại. Điểm khác biệt quan trọng nhất là tôi có thể đi qua nhiều khu vực, đo nhiều đường, rẽ nhánh, dựng nhiều mặt và lưu tất cả trong cùng một công trình. Hãy thiết kế giao diện riêng bằng tiếng Việt, dễ thao tác một tay ngoài hiện trường.

Yêu cầu cốt lõi là vừa đo vừa chụp ảnh thật, đặt đường kích thước đúng lên từng bộ phận trong ảnh và liên kết nhiều góc chụp thành một không gian nhà ở 3D có thể khám phá. Người xem phải biết từng số đo thuộc vị trí nào và có thể đối chiếu với ảnh chụp tại chỗ.

1. HÃY DÙNG TÌNH HUỐNG SAU LÀM BÀI KIỂM THỬ XUYÊN SUỐT

Tôi tạo dự án “Khảo sát nhà”, đứng ở đầu ngõ, hướng tâm ngắm vào một mốc trên nền và bấm “Đặt điểm đầu” để tạo A. Tôi đi đến gần chân cột và đặt B. Dù tôi đi vòng tránh vật cản, đoạn AB vẫn là khoảng cách thẳng giữa hai điểm đã chọn. Nếu muốn đo chiều dài tuyến gấp khúc, tôi chủ động thêm các đỉnh trung gian.

Từ B, tôi ngắm lên đỉnh cột và đặt C. Ứng dụng hiện chiều cao theo phương trọng lực, chiều dài thực BC và độ lệch ngang. Từ C, tôi đo ngang đến D ở góc trên còn lại của tường, hạ xuống E ở chân tường, rồi chọn “Khép mặt” và chạm lại B. Ứng dụng chỉ tạo mặt BCDE, giữ AB là đoạn riêng. Tôi có thể khoanh ô cửa để trừ diện tích.

Tôi bấm “Ngắt nét”, đi sang một cột khác, bắt đầu tại F và đo đến G. Không vẽ đoạn EF hay BF. Sau đó tôi chọn lại B để đo thêm nhánh BH mà vẫn giữ nguyên cột và tường cũ. Tôi có thể dừng ở bất kỳ điểm nào, giữ một đường hở hoặc quay lại một điểm trước đó để tiếp tục.

Khi đo cổng, tôi chọn hai mép trong của trụ để đo chiều rộng thông thủy và chọn nền cùng mép dưới đà cổng để đo chiều cao thông thủy. Tôi lùi đến vị trí thấy trọn cổng, bấm “Chụp kèm số đo” và tiếp tục đo ngay. Ảnh phải thể hiện đúng hai kích thước này. Phân biệt chiều rộng thông thủy với chiều rộng phủ bì và chiều cao trụ.

Khi đo cột BC, ví dụ nếu chiều cao đã chốt là 3,00 m, ảnh phải có đường kích thước đứng, hai đường dóng tới chân và đỉnh cột, cùng nhãn “Cột C01 · Cao 3,00 m”. Tôi chụp thêm một ảnh từ sân thấy cả cổng, cột và tường. Khi xem lại, tôi có thể đi từ ảnh tổng thể đến ảnh chi tiết của từng đối tượng hoặc chọn đối tượng ngay trên mô hình 3D.

Khi tôi bấm “Hoàn tất dự án”, hãy cho tôi xoay mô hình, xem từng kích thước, kiểm tra các đoạn còn nghi ngờ và xuất báo cáo cho người khác xem mà không cần cài ứng dụng.

2. GIAO DIỆN VÀ QUY TẮC THAO TÁC

• Màn hình đo có camera toàn màn hình, tâm ngắm cố định, điểm dự kiến, đường xem trước từ điểm cuối, số đo tạm thời và trạng thái bám vị trí. Chỉ ghi điểm khi tôi xác nhận. Không tự ghi quãng đường điện thoại di chuyển.
• Giữ nút “+ Đặt điểm” lớn ở giữa phía dưới. Đặt “Hoàn tác” và “Ngắt nét” hai bên. Cho phép rung nhẹ khi chốt thành công. Đưa thao tác ít dùng vào bảng công cụ để tránh che camera.
• “Ngắt nét” giữ nguyên dữ liệu và chờ điểm đầu mới. “Nối từ điểm cũ” tạo nhánh từ điểm đã chọn. “Khép mặt” cho chọn đỉnh đầu của phần cần khép, kể cả khi đỉnh đó nằm giữa tuyến. Hiển thị đường bao dự kiến để tôi xác nhận.
• “Tạm dừng” lưu công việc và ngừng camera. “Đo tiếp” kiểm tra khả năng định vị lại. “Hoàn tất dự án” lưu một phiên bản có thể mở lại, chỉnh sửa và xuất lại. Không tự khép các đường còn hở.
• Hỗ trợ chọn, đổi tên, dịch điểm, đo lại, xóa, hoàn tác và làm lại. Khi sửa một đỉnh dùng chung, cho xem những đoạn và mặt bị ảnh hưởng, sau đó cập nhật đồng bộ khi xác nhận.
• Cho phép nhóm theo tầng, phòng, khu vực và loại đối tượng như cột, tường, nền, trần, cửa. Chạm vào một dòng kích thước để tô sáng đối tượng tương ứng trên mô hình và ngược lại.

2.1. CHỤP ẢNH TRONG LÚC ĐO VÀ GHI KÍCH THƯỚC LÊN ẢNH

• Đặt nút biểu tượng máy ảnh “Chụp kèm số đo” cạnh nút đặt điểm. Một lần chạm lưu ảnh trong phiên AR hiện tại, giữ nguyên điểm đang chọn, nhánh đo, mốc định vị và chế độ 1×. Không mở ứng dụng camera khác. Hiện ảnh thu nhỏ để xem, chụp lại, thêm ghi chú hoặc xóa ảnh mà không mất số đo.
• Cho chọn “Đối tượng đang đo”, “Nhiều đối tượng” hoặc “Toàn cảnh”. Một ảnh có thể liên kết nhiều đối tượng và một đối tượng có thể có nhiều ảnh. Khi chụp giữa chừng, chỉ ghi kích thước đã xác nhận. Cho gắn thêm số đo về sau nếu hệ tọa độ còn khớp, đồng thời ghi rõ đó là chú thích bổ sung.
• Mỗi lần chụp lưu ảnh gốc sạch, không chứa nút giao diện, và lớp chú thích có thể bật tắt độc lập. Bản có kích thước được kết xuất từ hai lớp. Ghi mã ảnh, thời điểm chụp, mã khu vực, mã đối tượng, mã điểm, phiên bản số đo, nguồn số đo và tình trạng bám vị trí lúc chụp. Giữ được ảnh gốc và số đo tại thời điểm chụp sau khi chỉnh sửa dự án.
• Lấy ảnh, tư thế camera, thông số nội tại, vị trí các đỉnh và quan hệ với hệ trục công trình đồng bộ theo cùng khung hình AR. Với ARCore, xem xét Frame.acquireCameraImage(), Camera.getPose(), Camera.getImageIntrinsics() và Frame.transformCoordinates2d(). Lưu bản sao thông số cần thiết trước khi sang khung hình mới. Giải phóng ảnh sau khi xử lý. Nếu chưa lấy được ảnh, báo chụp lại mà không làm mất phiên đo.
• Chiếu các điểm 3D đã chốt lên đúng hệ pixel của ảnh lưu. Xử lý xoay máy, cắt khung, thay đổi tỷ lệ và chênh lệch giữa ảnh camera với màn hình xem trước. Dùng giá trị hình học đã đo cho nhãn dù ảnh chụp xiên. Tránh đặt chữ che mép đối tượng. Cho kéo nhãn để dễ đọc nhưng giữ cố định hai đầu đo.
• Khi một đầu đo nằm ngoài ảnh, bị che khuất hoặc vị trí chiếu không đáng tin cậy, hướng dẫn người dùng đổi góc, lùi lại an toàn hoặc chụp bổ sung. Cho lưu dưới dạng “Ảnh tham khảo” nếu chưa đủ điều kiện vẽ kích thước. Không tự suy đoán mép khuất. Khi chỉnh số đo về sau, cho chọn xem “Lúc chụp” hoặc “Đã cập nhật”, ghi rõ phần thay đổi và kiểm tra lại độ khớp trước khi vẽ lại.

3. ĐO BẰNG CAMERA VÀ KIỂM SOÁT SAI SỐ

• Ưu tiên Kotlin, Jetpack Compose và ARCore. Dùng camera sau kết hợp cảm biến chuyển động có sẵn trên máy. Không bắt buộc LiDAR, ToF, thiết bị đo ngoài, tài khoản hay máy chủ. Kiểm tra hỗ trợ ARCore và Depth API khi chạy. Nếu thiếu Depth, dùng mặt phẳng và điểm đặc trưng đủ tin cậy, đồng thời nêu hạn chế. Nếu máy không hỗ trợ AR, vẫn cho xem dự án, nhập số đo thủ công và xuất báo cáo.
• Đo ở trường nhìn gốc của cấu hình camera AR, mức 1× khi được hỗ trợ. Vô hiệu hóa zoom số, thao tác chụm ngón và chuyển ống kính trong lúc đo. Dùng thông số nội tại và phép biến đổi tọa độ đúng với khung hình hiện tại. Không suy khoảng cách chỉ từ số pixel. Cho phép phóng to khi xem mô hình đã lưu.
• Dùng hit-test từ tâm ngắm, ưu tiên bề mặt thực phù hợp với đối tượng đang đo. Kiểm tra độ ổn định qua nhiều khung hình khi người dùng giữ tâm trên cùng một mục tiêu. Hạn chế lấy nhầm nền phía sau mép cột hoặc góc tường. Khi không xác định được đỉnh cột, hướng dẫn đổi góc nhìn hoặc đo lại. Không tự tạo điểm giả.
• Có chế độ tự do 3D, phương đứng theo trọng lực, phương ngang, bám mặt phẳng và bắt dính vào đỉnh cũ. Phân biệt rõ điểm đo thực, điểm chiếu theo ràng buộc hình học và điểm nhập tay. Luôn cho xem trước khi áp dụng ràng buộc. Không ép cột nghiêng thành thẳng đứng hoặc tường xiên thành góc vuông.
• Khi đo xa, hướng dẫn tôi di chuyển lại gần từng mốc. Dùng các cụm neo cục bộ (anchor), lưu quan hệ giữa chúng và các mốc chung. Phân biệt mốc kỹ thuật dùng để duy trì định vị với đỉnh do tôi chủ động tạo. Mốc kỹ thuật không làm phát sinh đoạn đo hoặc thay đổi chiều dài tuyến.
• Theo tài liệu ARCore, dữ liệu độ sâu thường tốt nhất khi camera cách bề mặt khoảng 0,5–5 m. Google cũng khuyến nghị giữ đối tượng ảo trong khoảng 8 m tính từ neo tương ứng. Hai thông số này phục vụ hai mục đích khác nhau. Không dùng chúng làm giới hạn tổng chiều dài tuyến hay cam kết sai số. Kiểm tra lại tài liệu hiện hành trước khi triển khai.
• Hiện trạng thái “Ổn định”, “Cần kiểm tra” hoặc “Chưa thể đo” kèm lý do và hành động cụ thể. Xử lý thiếu sáng, tường trơn, kính, vật phản chiếu, vật di động, rung và mất bám vị trí. Khóa nút chốt khi theo dõi không hợp lệ. Không hiển thị phần trăm tin cậy hoặc sai số ±mm nếu chưa có dữ liệu kiểm chứng.
• Cho phép đo lặp, nhập chiều dài đối chứng từ thước thép hoặc máy laser, và đánh dấu những đoạn cần đo lại. Khi quay về mốc cũ, cho phép đo độc lập vị trí mốc trước khi bắt dính để tính độ lệch khép vòng. Không dùng thao tác chọn lại cùng một đỉnh để báo sai số bằng 0. Giữ số liệu gốc, ghi lịch sử hiệu chỉnh và yêu cầu xác nhận trước khi thay đổi hình học.
• Tự lưu sau từng thao tác đã xác nhận. Lưu mô hình trong hệ tọa độ công trình độc lập với phiên AR. Sau khi đóng ứng dụng, tôi vẫn xem được mô hình. Muốn đo nối sau khi mất định vị hoặc sang phiên khác, hướng dẫn nhận diện lại các mốc chung, chẳng hạn ít nhất ba mốc không thẳng hàng phân bố tốt, và kiểm tra bằng mốc độc lập nếu có. Nếu chưa đủ cơ sở ghép, lưu khu vực riêng với trạng thái “Chưa căn chỉnh”. Không tự ghép sai tọa độ.

4. DỮ LIỆU, TÍNH TOÁN VÀ MÔ HÌNH 3D

• Mô hình dữ liệu phải hỗ trợ điểm, cạnh, chuỗi cạnh có thứ tự, nhánh, mặt có lỗ mở và khối kín. Mỗi đối tượng có mã duy nhất. Dùng chung đỉnh và cạnh khi thích hợp. Một cạnh có thể thuộc nhiều mặt. Không cộng trùng cạnh khi thống kê tổng chiều dài các cạnh duy nhất.
• Chọn A làm gốc tọa độ công trình. Quy ước Z hướng lên, XY nằm ngang. Cho chọn hướng X theo một cạnh chuẩn nằm ngang và mô tả cách chuyển đổi từ hệ trục ARCore. Tính nội bộ bằng mét với độ chính xác số phù hợp, chỉ làm tròn khi hiển thị. Hỗ trợ mm, cm, m, m² và m³. Số chữ số hiển thị phải phù hợp chất lượng đo.
• Với mỗi đoạn, tính chiều dài 3D = √(ΔX² + ΔY² + ΔZ²), chiều dài ngang = √(ΔX² + ΔY²), chênh cao có dấu = ΔZ, chiều cao tuyệt đối = |ΔZ|. Hiện góc nghiêng, góc giữa hai cạnh, tổng chiều dài tuyến và khoảng cách thẳng đầu–cuối riêng biệt. Xử lý đoạn đứng, điểm trùng và đoạn dài bằng 0.
• Với một mặt, kiểm tra số đỉnh, độ đồng phẳng, đường bao tự cắt và lỗ mở. Tính diện tích trên mặt phẳng của chính đối tượng, kể cả mặt đứng hoặc nghiêng. Báo diện tích gộp, phần ô cửa và diện tích còn lại. Cảnh báo nếu ô cửa nằm ngoài tường hoặc chồng nhau. Chỉ tính thể tích thực của mô hình khi khối khép kín hợp lệ. Ghi rõ mọi thể tích ước tính dựa trên giả định.
• Dựng mô hình 3D từ các điểm, cạnh và mặt đã đo. Cho xem khung dây, mặt tô bán trong suốt, phối cảnh, mặt bằng và mặt đứng của tường được chọn. Cho xoay, di chuyển, phóng to, ẩn hiện từng nhóm và nhãn kích thước. Tránh chồng chữ, có đường dóng và mã đối chiếu với bảng. Giữ vùng chưa đo ở trạng thái trống.
• Tách tính năng dựng hình từ điểm đo khỏi tính năng quét bề mặt tự động. Nếu thiết bị phù hợp, đề xuất quét bổ sung bằng Depth API để tạo đám mây điểm hoặc lưới bề mặt ở giai đoạn sau. Đánh dấu rõ phần nội suy. Không dùng bề mặt suy đoán thay cho số đo đã xác nhận.

4.1. GHÉP ẢNH HIỆN TRƯỜNG VÀO KHÔNG GIAN NHÀ Ở 3D

• Trên mặt bằng và mô hình 3D, đặt biểu tượng máy ảnh tại từng vị trí chụp đã định vị được, có mũi tên chỉ hướng nhìn. Chạm vào biểu tượng để về đúng góc chụp và chuyển giữa “Ảnh gốc”, “Ảnh có kích thước” và “Mô hình 3D”. Ảnh chưa định vị được vẫn nằm trong album của đối tượng.
• Cho người xem lần lượt đi từ đầu ngõ qua cổng, sân, cột, tường rồi vào từng phòng bằng các điểm chuyển góc nhìn. Chạm vào cột C01 trên ảnh toàn cảnh để mở ảnh cận cảnh, số đo và vị trí cột trên mặt bằng. Chọn một kích thước trong bảng cũng mở được ảnh tương ứng.
• Ngoài các điểm xem ảnh, triển khai chế độ “Phủ ảnh thật lên mô hình”. Hướng dẫn chụp nhiều góc có vùng chồng lấn. Với mặt tường, cổng hoặc mặt cột đã đo, căn ảnh theo các mốc hình học tương ứng, hiệu chỉnh phối cảnh, cắt theo đường bao rồi phủ phần ảnh phù hợp lên đúng mặt 3D (texture mapping). Tách riêng các mặt khác độ sâu, giữ lỗ cửa thông thoáng, tránh kéo giãn một ảnh lên toàn bộ căn nhà.
• Kiểm tra sai lệch khi chiếu ngược lên các ảnh nguồn. Chỉ ghép các vùng đủ khớp và cho xem trước để xác nhận. Ưu tiên ảnh rõ, ít bị che, góc chụp phù hợp. Chỗ thiếu ảnh dùng màu trung tính và cho phép chụp bổ sung. Nếu ghép chưa đạt, giữ ảnh liên kết theo góc nhìn và đánh dấu mặt cần chụp lại. Không tạo thêm chi tiết hiện trường bằng AI. Không thay đổi số đo để làm ảnh trông khớp hơn.
• Đặt lớp kích thước độc lập với lớp ảnh bề mặt. Khi xoay mô hình, nhãn luôn dễ đọc và chỉ hiển thị các cạnh phù hợp với góc nhìn. Cho bật tắt ảnh thật, khung hình học, nhãn và vị trí chụp.

5. LƯU VÀ XUẤT KẾT QUẢ

• Lưu dự án trên máy, có tên công trình, ngày đo, người đo nếu nhập, ghi chú, thiết bị, chế độ đo, phiên bản và lịch sử chỉnh sửa. Cho phép mở lại, đổi tên, tạo bản sao và xóa có xác nhận.
• PDF khổ A4 có trang tổng quan phối cảnh 3D, mặt bằng, mặt đứng, bảng kích thước theo khu vực và danh sách cảnh báo. Dùng phông hỗ trợ tiếng Việt, ghi đơn vị, đánh số trang, lặp tiêu đề bảng khi sang trang. Ghi “Không theo tỷ lệ” nếu hình chưa được kiểm soát tỷ lệ in.
• Có mẫu báo cáo “Hiện trường kèm kích thước”. Trang đầu đặt ảnh toàn cảnh đã chọn cạnh phối cảnh 3D với cùng mã cổng, cột và tường. Các trang chi tiết đặt ảnh có đường kích thước cạnh hình chiếu kỹ thuật tương ứng, kèm sơ đồ nhỏ chỉ vị trí và hướng chụp. Dưới mỗi ảnh ghi mã ảnh, mã đối tượng, số đo, đơn vị, nguồn và trạng thái kiểm tra. Bảng thống kê có số trang dẫn tới ảnh để người xem bản in dễ tra cứu.
• Cho xuất PNG hoặc JPG theo lựa chọn gồm ảnh gốc, ảnh có kích thước, ảnh mô hình nền sạch hoặc ảnh ghép so sánh hiện trường và mô hình cùng góc nhìn. Cho xem trước và chọn rõ những ảnh được phép chia sẻ.
• CSV UTF-8 mở được bằng Excel, gồm mã đoạn, khu vực, điểm đầu, điểm cuối, chiều dài 3D, chiều dài ngang, chênh cao, đơn vị, nguồn số đo, trạng thái và ghi chú. Có bảng riêng cho tọa độ điểm và diện tích mặt. Xử lý an toàn nội dung nhập tay khi mở trong bảng tính.
• GLB để xoay mô hình trong trình xem 3D tương thích. Kiểm tra đơn vị, hướng trục và khả năng hiển thị cả đoạn rời lẫn mặt. Không phụ thuộc vào trình xem GLB để đọc nhãn kích thước. PDF và CSV phải đủ thông tin đối chiếu. Cân nhắc DXF cho CAD ở giai đoạn sau.
• Trước khi xuất, cho xem trước nội dung, chọn khu vực và chọn có kèm dữ liệu cần kiểm tra hay không. Ghi rõ “Số đo AR phục vụ khảo sát sơ bộ. Cần đo đối chứng trước khi gia công, thi công hoặc nghiệm thu.”

• Khi người dùng chọn chia sẻ mô hình có ảnh thật, nhúng các ảnh bề mặt đã duyệt vào GLB để người nhận có thể xoay xem ngoại tuyến. Không nhúng toàn bộ album gốc. Với trình xem không hỗ trợ tương tác theo điểm chụp, cung cấp PDF ảnh kèm mã đối chiếu.

6. BẢO MẬT, QUYỀN RIÊNG TƯ VÀ CÀI ĐẶT

• Thiết kế để chức năng đo, lưu và xem cơ bản chạy ngoại tuyến sau khi cài đủ thành phần cần thiết. Không tích hợp quảng cáo, theo dõi người dùng, Cloud Anchors, Geospatial API hoặc tự tải dữ liệu công trình lên mạng. Kiểm tra quyền INTERNET trong manifest sau khi hợp nhất. Giải thích mọi ngoại lệ kỹ thuật trước khi bổ sung.
• Chỉ xin quyền camera khi mở chức năng đo. Không yêu cầu micro, vị trí, danh bạ, SMS, quyền quản lý toàn bộ tệp, trợ năng hoặc quản trị thiết bị. Nếu bị từ chối quyền, vẫn cho xem dữ liệu cũ. Dừng camera khi ứng dụng chuyển nền. Chỉ lưu ảnh khi người dùng chủ động bấm chụp. Không tự ghi video hoặc đồng bộ ảnh vào thư viện chung.
• Bảo vệ cả ảnh gốc, ảnh thu nhỏ và ảnh phủ mô hình trong vùng riêng của dự án. Trước khi xuất, cho phép che mặt người, biển số, số nhà và chi tiết riêng tư trên bản chia sẻ. Loại bỏ siêu dữ liệu không cần thiết, đặc biệt tọa độ GPS. Áp dụng vùng che cả trên PDF, ảnh và bề mặt GLB, không để ảnh chưa che trong tệp xuất. Nếu người dùng không chọn chia sẻ ảnh, chỉ xuất hình học và số liệu.
• Thông báo rõ vai trò của Google Play Services for AR, các yêu cầu cài đặt, cập nhật, xử lý dữ liệu và liên kết chính sách quyền riêng tư theo tài liệu hiện hành. Phân biệt hoạt động của ứng dụng với dịch vụ hệ thống. Không tuyên bố toàn bộ điện thoại không có kết nối mạng.
• Lưu dữ liệu nhạy cảm trong vùng riêng của ứng dụng, dùng cơ chế mã hóa đã được kiểm chứng và bảo vệ khóa bằng Android Keystore. Không tự viết thuật toán mã hóa. Loại trừ hồ sơ nhạy cảm khỏi sao lưu tự động và chuyển dữ liệu ngoài ý muốn. Cho phép khóa mở dự án bằng xác thực hệ thống. Nêu rõ rủi ro mất dữ liệu nếu gỡ ứng dụng hoặc mất máy khi chưa xuất bản sao.
• Chỉ xuất tệp theo thao tác của tôi qua bộ chọn tệp hệ thống. Chia sẻ bằng URI nội dung với quyền đọc tạm thời, giới hạn đúng tệp. Xóa tệp tạm khi an toàn. Cảnh báo rằng bản xuất ra ngoài có thể được sao chép. Không ghi ảnh, tọa độ hoặc thông tin công trình vào nhật ký lỗi.
• Kiểm tra các thành phần được phép truy cập từ ứng dụng khác, quyền phát sinh từ thư viện, phiên bản phụ thuộc và cấu hình bản phát hành. Tắt gỡ lỗi cho bản release. Không nhúng khóa ký, mật khẩu hay bí mật vào mã nguồn. Không tải mã thực thi từ xa.
• Ưu tiên phân phối qua kênh thử nghiệm nội bộ của Google Play. Nếu bàn giao APK để cài trực tiếp, hướng dẫn kiểm tra nguồn, chứng thư ký và SHA-256 qua kênh tin cậy. Không yêu cầu root, tắt Play Protect hoặc vô hiệu hóa bảo vệ hệ thống. Nêu rủi ro còn lại và cách cập nhật an toàn. Không cam kết “không thể bị hack”.

7. KIỂM THỬ VÀ TIÊU CHÍ BÀN GIAO

• Viết kiểm thử tự động cho hình học, thao tác tạo nhánh, đóng một phần tuyến, sửa đỉnh chung, hoàn tác, lưu mở lại, đổi đơn vị và xuất dữ liệu. Dùng dữ liệu giả lập dưới đây cho kiểm thử toán học, tuyệt đối không báo thành kết quả đo thực địa.
• Ví dụ theo mét, A(0,0,0), B(6,0,0), C(6,0,3), D(6,4,3), E(6,4,0). Kỳ vọng AB = 6 m, BC = 3 m, diện tích BCDE = 12 m², chu vi mặt = 14 m, đường chéo BD = 5 m. Trừ một ô cửa hợp lệ 0,9 × 2,1 m thì diện tích còn lại là 10,11 m². Mặt BCDE không chứa A. Tạo FG sau “Ngắt nét” không làm phát sinh cạnh nối với nhóm cũ.
• Thử ngoài hiện trường bằng thước đối chứng tại các chiều dài đề xuất 1, 3, 5, 10 và 20 m nếu điều kiện cho phép. Đo lặp ít nhất 5 lần mỗi cấu hình để khảo sát ban đầu. Ghi mẫu máy, điều kiện sáng, bề mặt, có hoặc không có Depth, chiều dài chuẩn, từng kết quả, sai số tuyệt đối, sai số tương đối, sai số trung bình tuyệt đối, sai số lớn nhất, số lần không đo được và độ lệch khép vòng. Tách kết quả trong nhà, ngoài trời và tuyến qua nhiều khu vực. Không suy rộng kết quả một máy cho mọi máy.
• Thử quay nhanh, mất bám, chuyển nền, khóa màn hình, mở lại ứng dụng, từ chối quyền camera, thiếu bộ nhớ, mất mạng và máy không hỗ trợ Depth. Kiểm tra không mất dữ liệu đã xác nhận và không tạo số đo giả. Mở thử PDF, CSV, ảnh và GLB trong trình xem độc lập. Đối chiếu mã đối tượng và số liệu giữa các định dạng.
• Nếu chưa có điện thoại thật hoặc thiết bị đối chứng, cung cấp quy trình và biểu mẫu kiểm thử trống. Tách rõ phần đã chạy, phần mới kiểm tra bằng mã, phần chưa kiểm chứng và lỗi còn tồn tại.

• Kiểm thử chụp cổng, cột cao 3,00 m theo dữ liệu mẫu và tường trong cùng một phiên. Chụp dọc, ngang, chính diện, xiên và từ nhiều vị trí. Xác nhận ảnh gốc sạch, đường dóng đúng chân và đỉnh cột, nhãn không bị lệch sau khi lưu, xoay máy, mở lại và xuất PDF. Chụp xong phải tiếp tục được nét đo cũ mà không tạo thêm điểm. Kiểm tra tình huống thiếu một đầu đo, mất bám, chụp lại, sửa kích thước và xóa ảnh.
• Kiểm tra đường dẫn hai chiều giữa ảnh toàn cảnh, ảnh chi tiết, bảng số liệu và mô hình. Mở GLB trên thiết bị khác khi không có mạng, kiểm tra mặt phủ ảnh không bị lật, lỗ cửa không bị lấp và vùng riêng tư đã được che. So sánh với bản xuất không chọn ảnh để xác nhận không còn ảnh nhúng hay ảnh thu nhỏ hiện trường.

8. CÁCH TRIỂN KHAI TÔI MONG MUỐN

Trước khi viết mã, hãy hỏi gộp một lần về mẫu điện thoại, phiên bản Android, chiều dài tuyến lớn nhất, khoảng cách ngắm xa nhất, sai số chấp nhận cho từng loại phép đo và mục đích sử dụng nếu còn thiếu. Nêu các giới hạn có thể ảnh hưởng đến mục tiêu. Không tự đặt ngưỡng nghiệm thu.

Sau khi có thông tin, hãy trình bày ngắn gọn kiến trúc, luồng màn hình và kế hoạch, rồi bắt tay tạo dự án Android Studio đầy đủ. Ưu tiên một phiên bản chạy được từ đặt điểm đến lưu và xem lại. Tiếp tục hoàn thiện các tính năng còn lại theo thứ tự sau.

Giai đoạn 1 — Đo AR nhiều điểm, ngắt nét, rẽ nhánh, khép mặt, kiểm soát chất lượng, chụp kèm kích thước ngay khi đo, tự lưu, xem 3D có liên kết ảnh theo đối tượng, bảng kích thước, xuất PDF hiện trường và PNG. Áp dụng bảo mật ngay từ đầu.
Giai đoạn 2 — Đo nối nhiều khu vực, căn chỉnh lại sau khi mở dự án, xử lý ô cửa, mặt bằng, mặt đứng, kiểm tra khối kín, chuyển góc nhìn theo vị trí chụp, phủ ảnh thật lên mô hình, xuất CSV và GLB có ảnh đã duyệt, kiểm thử thực địa và rà soát bảo mật.
Giai đoạn 3 — Sau khi phần cốt lõi ổn định, đề xuất quét bề mặt tự động, DXF và các cải tiến phù hợp với năng lực thiết bị.

Bàn giao mã nguồn, cấu hình Gradle và thư viện, hướng dẫn build, cài đặt, sử dụng bằng tiếng Việt, bộ kiểm thử, báo cáo mẫu từ dữ liệu giả lập có ghi nhãn, danh sách giới hạn và các bước phát hành an toàn. Chỉ báo build thành công khi đã chạy build và có kết quả. Nếu môi trường không thể tạo APK hoặc chưa có khóa ký phát hành của chủ sở hữu, hãy nói rõ, cung cấp phần đã thực hiện và hướng dẫn ký cục bộ. Không yêu cầu tôi gửi khóa ký hoặc mật khẩu vào cuộc trò chuyện.

TÀI LIỆU CHÍNH THỨC CẦN ĐỐI CHIẾU KHI TRIỂN KHAI

Ảnh và tọa độ khung hình ARCore — https://developers.google.com/ar/reference/java/com/google/ar/core/Frame
Thông số camera ARCore — https://developers.google.com/ar/reference/java/com/google/ar/core/Camera
ARCore Depth — https://developers.google.com/ar/develop/depth
Neo không gian — https://developers.google.com/ar/develop/anchors
Thiết bị được hỗ trợ — https://developers.google.com/ar/devices
Cấu hình ARCore — https://developers.google.com/ar/develop/java/enable-arcore
Quyền riêng tư ARCore — https://developers.google.com/ar/develop/privacy-requirements
Android Keystore — https://developer.android.com/privacy-and-security/keystore
Sao lưu an toàn — https://developer.android.com/privacy-and-security/risks/backup-best-practices
Chia sẻ tệp an toàn — https://developer.android.com/training/secure-file-sharing
