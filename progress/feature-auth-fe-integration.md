# Tiến độ nhánh kết nối đăng ký/đăng nhập FE

## Task hiện tại

- Chức năng: Bổ sung dữ liệu hồ sơ khách hàng cho API đăng ký để FE gửi đầy đủ biểu mẫu
- Nhánh: `feature/auth-fe-integration`
- Cập nhật lần cuối: 2026-11-17

## Đã xong (đã commit)

- Bổ sung `tieuChi=EMAIL|HO_TEN` cho danh sách khách hàng, giữ cách tìm cũ khi không truyền tiêu chí. Build và test chọn lọc controller/service/repository thành công; repository được kiểm tra trên MySQL cục bộ cô lập, không ghi vào TiDB.
- Bổ sung `cmndPassport` và `quocTich` vào `RegisterRequest` và lưu vào hồ sơ `KhachHang`.
- Cập nhật tài liệu endpoint CSRF và hợp đồng request đăng ký.
- Kiểm tra schema hiện có; không cần migration.
- `./gradlew test --tests 'com.team6.quanlyvemaybay.service.AuthServiceTest' --tests 'com.team6.quanlyvemaybay.controller.AuthControllerTest'` thành công.
- Triển khai refresh token, rotation, phát hiện dùng lại và thu hồi trong commit `ddde9f1`.
- Mở rộng `GET/PUT /auth/me` để đọc và sửa quốc tịch, CMND/hộ chiếu của khách hàng; không cần migration. Các trường mới bị bỏ qua hoặc `null` được giữ nguyên.
- Test chọn lọc `AuthServiceTest`, `AuthControllerTest`, `AuthSecurityTest` và `./gradlew build -x test` thành công.

## Đang dở (chưa commit hoặc chưa chạy được)

- Đã thêm giới hạn quên mật khẩu dùng chung qua MySQL: một yêu cầu/email/60 giây, 10 yêu cầu/IP trong cửa sổ cố định 15 phút; vượt mức trả 429. Người dùng đồng ý áp dụng migration `V20261119_1125__them_gioi_han_quen_mat_khau.sql` vào `ve_may_bay_fe_test_moi` và migration đã áp dụng thành công. 34 test chọn lọc thành công, gồm test MySQL dùng dữ liệu giả kiểm tra đồng thời, hết hạn và dọn dữ liệu trong bảng tạm; `./gradlew build -x test` thành công. Chưa kiểm thử HTTP thật sau thay đổi. Lỗi SMTP vẫn có thể làm lộ sự khác biệt giữa tài khoản phù hợp và không phù hợp.
- Ngày 2026-11-19, bổ sung 540 chuyến bay giả mã `DEMO26A` và 1.080 hạng vé vào `ve_may_bay_fe_test_moi`, từ 20/11 đến 19/12/2026, gồm 18 tuyến hai chiều giữa SGN và 9 sân bay. Tổng cộng có 568 chuyến. Đã kiểm tra API top 10, tìm kiếm và chi tiết trên ba tuyến/ngày mẫu với BE tạm; không sửa dữ liệu cũ.
- Ngày 2026-11-19, với xác nhận của người dùng, đã dựng database riêng `ve_may_bay_fe_test_moi` từ 19 bảng schema, migration snapshot vé, refresh token, OAuth và avatar; `xac_thuc_token` đã có sẵn trong schema. Không chạy các lệnh DROP hoặc sửa database cũ. Đã thêm dữ liệu giả cho chuyến bay, tài khoản, nhân viên, đặt chỗ và giao dịch; không giao dịch thật.
- Kiểm tra API top 10, tìm kiếm, chi tiết chuyến, đăng ký, đăng nhập, đổi mật khẩu, hồ sơ, thêm/sửa/ngừng nhân viên, tạo đặt chỗ và xem lịch sử mẫu thành công. Danh sách nhân viên GET trả HTTP 500 do chưa có endpoint trên nhánh này; API giá theo ngày trả 404. Một khách thử khác xem được lịch sử của khách thử ban đầu; đặt chỗ mới qua API chưa gắn `khach_hang_id`. Cần xử lý các lỗi này trước khi dùng dữ liệu thật. Chưa thử thanh toán sandbox.
- Người dùng chọn khôi phục mật khẩu bằng liên kết dùng một lần, hết hạn sau 15 phút; chỉ áp dụng cho tài khoản đã có mật khẩu. Email dùng Mailtrap Sandbox khi dev/test và Brevo SMTP khi production; đã đồng ý thêm dependency Spring Boot Mail.
- Người dùng xác nhận đã áp dụng migration `V20261119_0817__them_bang_xac_thuc_token.sql` vào database kiểm thử và cung cấp kết quả `SHOW CREATE TABLE` khớp cấu trúc. `./gradlew build -x test` thành công.
- Đã thêm Spring Boot Mail, cấu hình SMTP và hai API khôi phục mật khẩu. Test chọn lọc `PasswordResetServiceTest`, `AuthServiceTest`, `AuthSecurityTest`, `AuthControllerTest` thành công. Với `MAIL_FROM` tạm thời, người dùng xác nhận nhận email Mailtrap, đặt lại mật khẩu, đăng nhập thành công và không dùng lại được liên kết. Ngày 2026-11-19, người dùng xác nhận liên kết mới bị từ chối sau khi chờ quá 15 phút; truy vấn database xác nhận liên kết mới nhất đã hết hạn và chưa được đánh dấu sử dụng. Cần xử lý nguy cơ phân biệt tài khoản khi SMTP lỗi trước production.
- Đã thêm API ký upload avatar và xác minh/lưu ảnh Cloudinary; migration `V20261118_1246__them_public_id_avatar.sql` chưa áp dụng. Test chọn lọc service/controller/security cho avatar đạt; chưa kiểm thử Cloudinary thật.
- Sửa `CloudinaryAvatarClient` tự tạo `RestClient`, không phụ thuộc bean `RestClient.Builder` bị thiếu khi khởi động. Cần chạy lại `bootRun` trong terminal có cấu hình `JWT_SECRET` và database.
- Chưa kiểm tra tích hợp chỉnh sửa hồ sơ với FE thật.
- Người dùng xác nhận đăng nhập Google và Facebook thật thành công trên môi trường phát triển.
- Người dùng xác nhận database kiểm thử `ve_may_bay_dong_bo_test` có bảng `dinh_danh_oauth` với cấu trúc khớp migration. Lệnh chạy migration trả lỗi bảng đã tồn tại; không sửa hay xóa bảng.
- Các test `OAuthAccountServiceTest`, `OAuthLoginHandlerTest`, `OAuthSecurityTest`, `AuthSecurityTest` và `./gradlew build -x test` thành công.
- Người dùng đã áp dụng migration vào database kiểm thử và khởi động lại BE. Kiểm tra API thật: cookie phiên/có thời hạn, rotation, đăng xuất, dùng lại token và hai refresh đồng thời đều đạt; dùng lại token thu hồi token mới.
- Đã tạo một tài khoản giả trong database kiểm thử; không xoá dữ liệu. Chưa chờ hết hạn thực tế 7 ngày.
- Sửa tài liệu database cho khớp cấu hình thực tế: repo chưa dùng Flyway và không tự chạy SQL khởi tạo.
- Đã bổ sung hướng dẫn agent BE cấu hình môi trường và database kiểm thử cho các chức năng tài khoản FE.
- Chưa xác minh tích hợp FE/BE.

## Việc tiếp theo (theo thứ tự)

0. Kết nối màn hình khách hàng FE với API, kiểm tra thêm/sửa/ngừng hoạt động bằng dữ liệu giả lập.
1. Kiểm tra tích hợp FE/BE trên giao diện và đồng bộ nhiều tab.
2. Áp dụng migration avatar và cấu hình signed upload preset Cloudinary trên môi trường kiểm thử, sau đó thử upload thật.
3. Tạo Pull Request vào `develop` sau khi đồng bộ nhánh và chạy build theo quy trình.

## Quyết định đã chốt và lưu ý

- Trường CMND/Passport được kiểm tra bắt buộc và giới hạn 20 ký tự; quốc tịch tối đa 50 ký tự, mặc định `Việt Nam`.
- Dùng các cột `khach_hang.cmnd_passport` và `khach_hang.quoc_tich` hiện có; không sửa migration và không thêm dependency.
- OAuth: không tự liên kết khi email trùng; tài khoản mới tạo khách hàng bằng dữ liệu nhà cung cấp, quốc tịch mặc định `Việt Nam`, chưa kiểm tra tuổi nếu thiếu ngày sinh.
- OAuth sử dụng cookie phiên, chưa hỗ trợ lựa chọn ghi nhớ; cần bật `APP_OAUTH2_ENABLED` và cấu hình thông tin nhà cung cấp ở BE.
- Với Facebook ở chế độ phát triển, Meta tự cho phép callback localhost; người dùng đã thêm quyền `email` trong cấu hình use case để đăng nhập thử.
- Database kiểm thử đã có bảng `lien_ket_oauth` cũ tham chiếu `tai_khoan`; người dùng đồng ý tạo bảng mới `dinh_danh_oauth` tham chiếu `nguoi_dung`, không sửa bảng cũ.

## Lỗi đang gặp (nếu có)

- Các test `PhienLamMoiServiceTest`, `AuthServiceTest`, `AuthControllerTest`, `AuthSecurityTest` thành công; `./gradlew build -x test` thành công. Chưa chạy toàn bộ test.
