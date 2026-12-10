# QuanLyPhongVeMayBay-BE

## Nhận kết quả thanh toán VNPay

- Khi dùng cổng VNPay, cấu hình `VNPAY_TMN_CODE`, `VNPAY_HASH_SECRET` và `VNPAY_PAY_URL` phù hợp với môi trường.
- Đăng ký URL HTTPS công khai `https://<backend>/api/v1/thanh-toan/vnpay/ipn` với VNPay. Đây là điểm nhận kết quả để cập nhật đơn. Trang khách quay về đọc trạng thái đã ghi nhận và hiển thị đang chờ nếu IPN chưa đến.
- Khi demo cục bộ, có thể bật `VNPAY_SIMULATION_ENABLED=true` cùng một `VNPAY_HASH_SECRET` riêng cho môi trường demo. Giữ cờ mô phỏng ở `false` cho môi trường dùng cổng thanh toán.
- Cấu hình `VNPAY_QUERY_URL` và `VNPAY_QUERY_IP` cho cùng merchant. Backend định kỳ truy vấn VNPay khi link hết hạn và kiểm tra lại các khoản PayPal đang xử lý, kể cả khi khách đóng trang. Đơn chỉ mở lại cho hủy hoặc thanh toán mới sau khi biết kết quả giao dịch trước.
- Nhân viên và quản trị viên xem các khoản đã thu cần đối soát qua `GET /api/v1/thanh-toan/can-doi-soat`. Danh sách có mã đơn, mã giao dịch ở cổng, số tiền, thời điểm và lý do. Khoản cần đối soát được ghi nhận riêng để phòng vé xử lý hoàn tiền theo quy trình của cổng.
- Danh sách đối soát cũng hiển thị giao dịch VNPay báo đảo hoặc bất thường, đơn đã được PayPal duyệt nhưng không thể thu và khoản PayPal thu lệch báo giá. Với giao dịch PayPal cũ thiếu báo giá đã lưu, phòng vé cần đối chiếu khoản thu trước khi xuất vé.

## Giữ chỗ và quyền quản lý đơn

- Đơn giữ ghế trong 30 phút mặc định. Có thể cấu hình số phút bằng `BOOKING_HOLD_MINUTES`. Sau thời hạn, hệ thống trả ghế ở lượt quét kế tiếp nếu đơn còn chờ thanh toán và không có giao dịch chưa xác định kết quả.
- Khách hàng quản lý các đơn đã gắn với tài khoản của mình. Đơn vãng lai do phòng vé quản lý và vẫn tra cứu hành trình được qua luồng tra cứu mã đặt chỗ.
