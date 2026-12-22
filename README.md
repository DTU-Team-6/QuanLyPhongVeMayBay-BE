# QuanLyPhongVeMayBay-BE

Backend dùng Java 21, Spring Boot và Gradle. Nhóm dùng TiDB Cloud chung qua TLS; Flyway quản lý migration.

- [Dựng môi trường và chạy BE](agents-docs/be/02-dung-moi-truong.md)
- [Quy trình Flyway và database](agents-docs/be/03-database.md)

## Nhận kết quả thanh toán VNPay

- Khi dùng cổng VNPay, cấu hình `VNPAY_TMN_CODE`, `VNPAY_HASH_SECRET` và `VNPAY_PAY_URL` phù hợp với môi trường.
- Đăng ký URL HTTPS công khai `https://<backend>/api/v1/thanh-toan/vnpay/ipn` với VNPay. Đây là điểm nhận kết quả để cập nhật đơn. Trang khách quay về đọc trạng thái đã ghi nhận và hiển thị đang chờ nếu IPN chưa đến.
- Khi demo cục bộ, có thể bật `VNPAY_SIMULATION_ENABLED=true` cùng một `VNPAY_HASH_SECRET` riêng cho môi trường demo. Trang demo hiển thị QR mẫu và chỉ ghi nhận sau khi người dùng xác nhận qua `POST /api/v1/thanh-toan/vnpay/mo-phong/xac-nhan`. Giữ cờ mô phỏng ở `false` cho môi trường dùng cổng thanh toán.
- Cấu hình `VNPAY_QUERY_URL` và `VNPAY_QUERY_IP` cho cùng merchant. Backend định kỳ truy vấn VNPay khi link hết hạn và kiểm tra lại các khoản PayPal đang xử lý, kể cả khi khách đóng trang. Đơn chỉ mở lại cho hủy hoặc thanh toán mới sau khi biết kết quả giao dịch trước.
- Nhân viên và quản trị viên xem các khoản đã thu cần đối soát qua `GET /api/v1/thanh-toan/can-doi-soat`. Danh sách có mã đơn, mã giao dịch ở cổng, số tiền, thời điểm và lý do. Khoản cần đối soát được ghi nhận riêng để phòng vé xử lý hoàn tiền theo quy trình của cổng.
- Danh sách đối soát cũng hiển thị giao dịch VNPay báo đảo hoặc bất thường, đơn đã được PayPal duyệt nhưng không thể thu và khoản PayPal thu lệch báo giá. Với giao dịch PayPal cũ thiếu báo giá đã lưu, phòng vé cần đối chiếu khoản thu trước khi xuất vé.
- Quản trị viên đóng ca qua `POST /api/v1/thanh-toan/can-doi-soat/{maGiaoDich}/dong`, với `ketQua` là `DA_HOAN_TIEN` hoặc `KHONG_THU_TIEN`, `maXacNhan` từ cổng và `ghiChu` tùy chọn. Thực hiện và xác minh việc hoàn tiền trên cổng trước khi ghi nhận kết quả trong ứng dụng.

## Giữ chỗ và quyền quản lý đơn

- Đơn giữ ghế trong 30 phút mặc định. Có thể cấu hình số phút bằng `BOOKING_HOLD_MINUTES`. Sau thời hạn, hệ thống trả ghế ở lượt quét kế tiếp nếu đơn còn chờ thanh toán và không có giao dịch chưa xác định kết quả.
- `POST /api/v1/dat-cho/khu-hoi` tạo hai mã đặt chỗ trong một giao dịch database. Khi thử lại cùng lượt đặt, gửi cùng UUID `maYeuCau` và cùng thông tin để nhận lại hai mã cũ.
- `POST /api/v1/dat-cho/khu-hoi/thanh-toan-chung` giữ ghế cả hai chiều và trả một mã khứ hồi. Thanh toán mã này bằng VNPay hoặc PayPal để ghi nhận kết quả cho vé cả hai chiều.
- `POST /api/v1/dat-cho/khu-hoi/gop` nhận `donThuNhat` và `donThuHai` là hai ID đơn cũ cùng lượt đặt, còn hạn và chưa tạo giao dịch. API chuyển vé về sang mã chiều đi, giữ nguyên số ghế và trả tổng tiền hai chiều.
- `POST /api/v1/dat-cho` chấp nhận UUID `maYeuCau` trong query string. Gửi lại cùng mã và nội dung để lấy đơn đã tạo. Nếu cùng mã nhưng nội dung đã đổi, API trả `BOOKING_REQUEST_CONFLICT`.
- API đặt chỗ và lịch sử trả về `hetHanGiuCho` của đơn chờ thanh toán theo ISO 8601. Lịch sử trả thêm `thoiDiemMayChu` để tính thời gian giữ chỗ còn lại.
- Khách hàng quản lý các đơn đã gắn với tài khoản của mình. Đơn vãng lai do phòng vé quản lý và vẫn tra cứu hành trình được qua luồng tra cứu mã đặt chỗ.
