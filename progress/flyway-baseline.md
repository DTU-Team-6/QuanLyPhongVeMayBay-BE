## Task hiện tại

- Chức năng: thay liên kết quên mật khẩu bằng mã email.
- Nhánh: `flyway-baseline`.
- Cập nhật: 2026-12-10.

## Đã xong (đã commit)

- BE gửi mã sáu chữ số, giới hạn năm lần nhập sai, giữ refresh token hợp lệ của phiên hiện tại.
- Kiểm thử mục tiêu BE và `./gradlew build -x test` thành công.

## Đang dở

- Migration mới chưa được áp dụng hoặc kiểm thử trên database cô lập.
- Frontend chưa chuyển sang hợp đồng API mới.

## Việc tiếp theo

1. Cập nhật frontend nhập mã và điều hướng sau khi đặt lại mật khẩu.
2. Sửa thông báo tải hồ sơ, chạy kiểm thử và build frontend.
3. Kiểm thử migration và luồng đầu cuối trên môi trường cô lập.

## Quyết định đã chốt và lưu ý

- Mã dùng một lần, hết hạn sau 15 phút; mã mới vô hiệu mã cũ.
- Đổi mật khẩu thông thường vẫn dùng mật khẩu hiện tại.
- Không tự chạy migration trên database dùng chung.
