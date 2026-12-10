# QuanLyPhongVeMayBay-BE

## Nhận kết quả thanh toán VNPay

- Khi dùng cổng VNPay, cấu hình `VNPAY_TMN_CODE`, `VNPAY_HASH_SECRET` và `VNPAY_PAY_URL` phù hợp với môi trường.
- Đăng ký URL HTTPS công khai `https://<backend>/api/v1/thanh-toan/vnpay/ipn` với VNPay. Đây là điểm nhận kết quả để cập nhật đơn. Trang khách quay về đọc trạng thái đã ghi nhận và hiển thị đang chờ nếu IPN chưa đến.
- Khi demo cục bộ, có thể bật `VNPAY_SIMULATION_ENABLED=true` cùng một `VNPAY_HASH_SECRET` riêng cho môi trường demo. Giữ cờ mô phỏng ở `false` cho môi trường dùng cổng thanh toán.
