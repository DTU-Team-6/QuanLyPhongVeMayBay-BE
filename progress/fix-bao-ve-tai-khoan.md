# Tiến độ nhánh bảo vệ tài khoản

## Task hiện tại

- Bảo vệ tài khoản, xử lý đăng nhập và khôi phục mật khẩu.
- Nhánh: `fix/bao-ve-tai-khoan`.

## Đã xong

- Bổ sung thu hồi phiên khi ngừng hoạt động khách hàng, nhân viên hoặc thay đổi vai trò; kiểm tra trạng thái khi tạo và làm mới phiên.
- Chặn tự ngừng hoạt động, tự đổi vai trò và ngừng hoạt động hoặc hạ quyền quản trị viên hoạt động cuối cùng.
- 78 kiểm thử chọn lọc cho đăng nhập, OAuth, phiên và quản lý nhân viên, khách hàng thành công; `./gradlew build -x test` thành công.
- Bỏ kiểm tra định dạng email khi đăng nhập, giữ kiểm tra không trống và độ dài. `./gradlew test --tests 'com.team6.quanlyvemaybay.controller.AuthSecurityTest' build` thành công.
- Tài khoản đang hoạt động chưa có mật khẩu được đặt mật khẩu qua mã email; tài khoản ngừng hoạt động vẫn bị từ chối. Build với các test `PasswordResetServiceTest` và `AuthSecurityTest` thành công.
- Cập nhật tài liệu API và triển khai về mở khóa, thu hồi phiên, khôi phục mật khẩu và giới hạn IP sau ingress/proxy.
- Bỏ dấu cách trong số điện thoại mới lưu ở đăng ký, hồ sơ, khách hàng, nhân viên và đặt chỗ; tra cứu đặt chỗ tiếp tục đối chiếu được số cũ có dấu cách. Không chuyển đổi dữ liệu cũ.
- Kiểm tra các service xác thực, khách hàng, nhân viên, đặt chỗ, tra cứu và hai controller chọn lọc; `./gradlew test` với các bộ này kèm `build` thành công.
- Bổ sung kiểm tra giấy tờ 6–20 chữ/số cho API đăng ký, hồ sơ và quản lý khách hàng; đồng bộ thông báo `CCCD / Hộ chiếu`.
- Đăng ký bộ giải `@AuthenticationPrincipal` trong `NhanVienControllerMacDinhTest`. Test riêng thành công; toàn bộ 230 test chạy với MySQL tạm cô lập: không lỗi, 3 test bỏ qua. `./gradlew build` thành công.

## Đang dở

- Chưa xác nhận tính đúng đắn của khóa đồng thời trên MySQL/TiDB thực tế.

## Việc tiếp theo

1. Kiểm thử đồng thời trên database cô lập khi có môi trường phù hợp.

## Quyết định đã chốt và lưu ý

- Dùng `FOR UPDATE` thuần, không dùng `FOR UPDATE OF alias`; không chạy test ghi trên database dùng chung.
- Access token đã phát không bị thu hồi ngay; thời hạn token là 15 phút, có thể cộng độ lệch đồng hồ khi xác thực.
- Chưa bật tin forwarded headers; API và giao diện mở khóa là việc riêng.
