# Tiến độ nhánh bảo vệ tài khoản

## Task hiện tại

- Bảo vệ tài khoản, xử lý đăng nhập và khôi phục mật khẩu.
- Nhánh: `fix/bao-ve-tai-khoan`.

## Đã xong

- Bổ sung thu hồi phiên khi ngừng hoạt động khách hàng, nhân viên hoặc thay đổi vai trò; kiểm tra trạng thái khi tạo và làm mới phiên.
- Chặn tự ngừng hoạt động, tự đổi vai trò và ngừng hoạt động hoặc hạ quyền quản trị viên hoạt động cuối cùng.
- 78 kiểm thử chọn lọc cho đăng nhập, OAuth, phiên và quản lý nhân viên, khách hàng thành công; `./gradlew build -x test` thành công. Chưa chạy build với toàn bộ test vì chưa xác nhận database cô lập.
- Bỏ kiểm tra định dạng email khi đăng nhập, giữ kiểm tra không trống và độ dài. `./gradlew test --tests 'com.team6.quanlyvemaybay.controller.AuthSecurityTest' build` thành công.
- Tài khoản đang hoạt động chưa có mật khẩu được đặt mật khẩu qua mã email; tài khoản ngừng hoạt động vẫn bị từ chối. Build với các test `PasswordResetServiceTest` và `AuthSecurityTest` thành công.
- Cập nhật tài liệu API và triển khai về mở khóa, thu hồi phiên, khôi phục mật khẩu và giới hạn IP sau ingress/proxy.

## Đang dở

- Chưa xác nhận tính đúng đắn của khóa đồng thời trên MySQL/TiDB thực tế.

## Việc tiếp theo

1. Kiểm thử đồng thời trên database cô lập khi có môi trường phù hợp.

## Quyết định đã chốt và lưu ý

- Dùng `FOR UPDATE` thuần, không dùng `FOR UPDATE OF alias`; không chạy test ghi trên database dùng chung.
- Access token đã phát không bị thu hồi ngay; thời hạn token là 15 phút, có thể cộng độ lệch đồng hồ khi xác thực.
- Chưa bật tin forwarded headers; API và giao diện mở khóa là việc riêng.
