# Tiến độ nhánh feature/hoan-thien-dat-ve-thanh-toan-tin-tuc

## Task hiện tại

- Chức năng: sửa 4 lỗi đã thống nhất theo thứ tự ưu tiên:
  1. Thanh toán giả lập luôn thành công.
  2. Hủy vé không có bước xác nhận.
  3. Ảnh tin tức lớn hơn 1 MB bị lỗi.
  4. Giới hạn số khách không thống nhất.
- Nhánh: `feature/hoan-thien-dat-ve-thanh-toan-tin-tuc`
- Cập nhật lần cuối: 2026-12-01, agent Codex

## Đã xong (chưa commit)

- Mục 1 – Thanh toán giả lập luôn thành công: viết lại `PayPalService` để chỉ ghi nhận
  thành công khi PayPal xác nhận capture COMPLETED, hoặc khi bật rõ ràng chế độ mô phỏng
  bằng `PAYPAL_SIMULATION_ENABLED=true`.
  - `PaymentProperties`: bỏ client-id/secret và tmn-code/hash-secret test cứng (để rỗng),
    thêm cờ `simulationEnabled` cho cả VNPay và PayPal.
  - `application.yml`: client-id/secret, tmn-code/hash-secret mặc định rỗng; thêm
    `simulation-enabled` đọc từ biến môi trường, mặc định `false`.
  - `PayPalService`:
    - Chưa cấu hình và không bật mô phỏng thì trả `503 PAYMENT_GATEWAY_NOT_CONFIGURED`.
    - Capture gọi PayPal bằng order id thật đã lưu ở `maGiaoDichDoiTac`, không tin mã FE gửi.
    - Đọc mã lỗi HTTP PayPal qua `PayPalApiException` (status + issue); 400/404/422 coi là
      order bị từ chối (chưa thu tiền), lỗi khác giữ `CHO_XU_LY` để xác nhận lại.
    - Xử lý capture PENDING, kiểm tra `reference_id` khớp giao dịch, idempotency khi đã
      THANH_CONG, chặn capture cho đơn DA_HUY / DA_THANH_TOAN.
    - Đổi import Jackson 2 (`com.fasterxml.jackson.databind`) sang Jackson 3
      (`tools.jackson.databind`) cho đúng quy ước Spring Boot 4 của project; `asText` ->
      `asString`; bắt thêm `tools.jackson.core.JacksonException` khi body lỗi không phải JSON.

## Đang dở

- Chưa commit mục 1 (chờ người dùng xem).
- Chưa làm mục 2, 3, 4.

## Việc tiếp theo (theo thứ tự)

1. Người dùng review mục 1, rồi commit `feat(payment): ...` cho riêng mục 1.
2. Mục 2 – thêm bước xác nhận khi hủy vé.
3. Mục 3 – sửa lỗi ảnh tin tức > 1 MB.
4. Mục 4 – thống nhất giới hạn số khách.

## Quyết định đã chốt và lưu ý

- Project dùng Spring Boot 4 + Jackson 3 (`tools.jackson.*`); phần lõi/databind khác
  Jackson 2, chỉ annotation vẫn ở `com.fasterxml.jackson.annotation`.
- `secret` PayPal chỉ ở BE, xác nhận thanh toán do BE tự xác minh với PayPal.

## Kết quả build thật

- Mạng trong sandbox bị chặn nên `./gradlew` không tải được wrapper/metadata.
- Biên dịch bằng `javac` với classpath dựng từ cache `~/.gradle` (Jackson 2 + 3 đều có):
  biên dịch toàn bộ 173 file nguồn `src/main/java` thành công, 192 .class, không lỗi,
  `-Xlint:deprecation` không còn cảnh báo cho `PayPalService`.
- Chưa chạy được `./gradlew build` (cần mạng để Gradle resolve plugin Spring Boot).
