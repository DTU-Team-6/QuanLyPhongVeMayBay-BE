## Task hiện tại

- Chức năng: thay liên kết quên mật khẩu bằng mã email.
- Nhánh: `flyway-baseline`.
- Cập nhật: 2026-12-10.

## Đã xong (đã commit)

- BE gửi mã sáu chữ số, giới hạn năm lần nhập sai, giữ refresh token hợp lệ của phiên hiện tại.
- BE xác nhận mã trước khi cấp quyền đặt lại mật khẩu một lần qua cookie HttpOnly; không cần migration mới.
- BE từ chối mật khẩu mới trùng mật khẩu hiện tại với mã `PASSWORD_UNCHANGED`; giao dịch rollback để có thể thử lại.
- Kiểm thử mục tiêu BE và `./gradlew build -x test` thành công.

## Đang dở

- Migration mới chưa được áp dụng hoặc kiểm thử trên database cô lập.
- Frontend trên nhánh `feature/quan-ly-khach-hang` đã tách xác nhận mã ở trang quên mật khẩu khỏi trang nhập mật khẩu mới; các thay đổi chưa commit theo yêu cầu người dùng.
- Frontend hiển thị thông báo khi mật khẩu mới trùng mật khẩu hiện tại; đã build và kiểm tra giao diện bằng API giả lập.
- Frontend đã build, 34 test hiện có thành công; kiểm tra giao diện bằng API giả lập cho mã sai, mã đúng và cả hai trạng thái đăng nhập.
- Kiểm thử rollback qua transaction proxy thành công; chưa kiểm thử rollback trên database cô lập.

## Việc tiếp theo

1. Kiểm thử migration và luồng đầu cuối với email trên môi trường cô lập.
2. Người dùng kiểm tra và quyết định commit các thay đổi frontend.

## Quyết định đã chốt và lưu ý

- Mã dùng một lần, hết hạn sau 15 phút; mã mới vô hiệu mã cũ.
- Đổi mật khẩu thông thường vẫn dùng mật khẩu hiện tại.
- Không tự chạy migration trên database dùng chung.
