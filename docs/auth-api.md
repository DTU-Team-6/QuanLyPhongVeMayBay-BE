# API đăng ký và đăng nhập (phạm vi tạm thời)

Các endpoint dùng tiền tố `/api/v1/auth`. Token không được trả trong JSON; sau khi đăng nhập, token được đặt trong cookie HttpOnly.

BE dùng Flyway; cấu trúc `phien_lam_moi` nằm trong `V1__khoi_tao.sql`. Xác nhận database đích có schema và lịch sử phù hợp trước khi dùng; xem quy trình trong `agents-docs/be/03-database.md`.

## Đăng nhập Google và Facebook

- Sao chép `.env.example` thành `.env` và điền cấu hình riêng. Spring Boot không tự đọc `.env`; với Bash hoặc Zsh, chỉ nạp file do bạn tin cậy, dùng cú pháp shell hợp lệ và đặt giá trị chứa ký tự đặc biệt trong dấu nháy phù hợp:

  ```bash
  cp -n .env.example .env
  chmod 600 .env
  # Chỉnh sửa .env trước khi nạp.
  set -a
  . ./.env
  set +a
  ./gradlew bootRun
  ```

  File `.env` chứa thông tin nhạy cảm, không commit hoặc chia sẻ; không đặt secret trong frontend. Trên PowerShell, đặt các biến môi trường theo hướng dẫn tại `agents-docs/be/02-dung-moi-truong.md`.
- Để bật OAuth, xác nhận database có bảng `dinh_danh_oauth` trong schema V1; không đụng bảng `lien_ket_oauth` cũ. Đặt `APP_OAUTH2_ENABLED=true`, `APP_FRONTEND_URL` và cặp `GOOGLE_CLIENT_ID`/`GOOGLE_CLIENT_SECRET` hoặc `FACEBOOK_CLIENT_ID`/`FACEBOOK_CLIENT_SECRET` trong môi trường BE. Không đặt secret ở FE hoặc commit vào repo.
- Đăng ký URI callback BE với nhà cung cấp: `<địa chỉ BE>/login/oauth2/code/google` hoặc `<địa chỉ BE>/login/oauth2/code/facebook`. Cấu hình URL công khai HTTPS và các yêu cầu của nhà cung cấp phù hợp với môi trường.
- Khi kiểm thử Facebook, bật quyền `email` trong cấu hình use case. Ở chế độ phát triển, Meta tự cho phép callback `http://localhost`; ứng dụng phải đáp ứng yêu cầu của Meta trước khi phát hành.
- FE chuyển cả trang đến `/oauth2/authorization/google` hoặc `/oauth2/authorization/facebook`. BE xác thực qua OAuth2 rồi chuyển về `<APP_FRONTEND_URL>/auth/callback`; nếu có nhiều origin, dùng origin đầu tiên.
- Thành công cấp cookie phiên HttpOnly và FE gọi `/api/v1/auth/me`. OAuth hiện không áp dụng lựa chọn “Ghi nhớ đăng nhập”. Thất bại chuyển về callback với `error` là `OAUTH_FAILED`, `OAUTH_PROFILE_INVALID`, `EMAIL_ALREADY_REGISTERED` hoặc `ACCOUNT_INACTIVE`.
- Nhận diện theo nhà cung cấp và mã định danh, không tự liên kết khi email đã tồn tại. Người mới cần email và họ tên; Google phải xác nhận email. Tài khoản mới là khách hàng, không có mật khẩu, quốc tịch mặc định `Việt Nam`, chưa kiểm tra tuổi nếu thiếu ngày sinh. Facebook có thể không cung cấp email, khi đó đăng nhập thất bại.

## Ảnh đại diện Cloudinary

Trước khi dùng, xác nhận database có cột `nguoi_dung.anh_dai_dien_public_id` trong schema V1. Cấu hình `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET` và `CLOUDINARY_AVATAR_UPLOAD_PRESET` trong môi trường BE. Upload preset phải là signed preset; giới hạn định dạng JPEG/PNG/WebP và kích thước tối đa 5 MB.

### `POST /api/v1/auth/avatar/upload-signature`

Yêu cầu đăng nhập và CSRF token hợp lệ. FE gửi cookie và header `X-XSRF-TOKEN`, không cần request body. BE trả về `cloudName`, `apiKey`, `uploadUrl`, `timestamp`, `publicId`, `signature`, `uploadPreset`, `allowedFormats` và `maxFileSize`. FE dùng các giá trị đã ký này để tải file trực tiếp lên Cloudinary; không gửi API secret.

### `POST /api/v1/auth/avatar`

Sau khi Cloudinary xác nhận upload thành công, FE gửi public ID do BE cấp:

```json
{
  "publicId": "avatar_123_<chuỗi-uuid-hex>"
}
```

BE xác minh asset qua Cloudinary (public ID, loại tài nguyên, định dạng, kích thước và URL) rồi mới gắn ảnh vào hồ sơ. Thành công trả hồ sơ mới trong `data.profile` cùng `data.oldAvatarCleanupStatus`, có thể là `NOT_REQUIRED`, `DELETED`, `LEGACY_NOT_TRACKED` hoặc `FAILED`. Ảnh cũ chỉ được xóa khi public ID được BE theo dõi và thuộc tài khoản; lỗi xóa không làm mất ảnh mới đã lưu.

## Luồng gọi từ frontend

1. Gọi `GET /api/v1/auth/csrf`, nhận cookie `XSRF-TOKEN`.
2. Với request `POST`, gửi cookie cùng header `X-XSRF-TOKEN` có giá trị tương ứng.
3. Gọi đăng ký hoặc đăng nhập với `credentials: "include"`.
4. Sau đăng nhập, trình duyệt tự gửi cookie `access_token`; gọi `/api/v1/auth/me` để lấy tài khoản hiện tại. Khi access token hết hạn, gọi `/api/v1/auth/refresh` rồi thử lại.

Không gửi token trong response body hoặc tự lưu token vào `localStorage`.

## Endpoint

### `GET /api/v1/auth/csrf`

Khởi tạo CSRF cookie.

- Thành công: `204 No Content`
- Cookie: `XSRF-TOKEN` (được FE đọc), `SameSite=Lax`; `Secure` theo `COOKIE_SECURE`.

### `POST /api/v1/auth/register`

Tạo tài khoản khách hàng và hồ sơ khách hàng. Đăng ký không tự đăng nhập.

```json
{
  "email": "khach@example.com",
  "password": "MatKhau123",
  "hoTen": "Nguyễn Văn A",
  "soDienThoai": "+84901234567",
  "ngaySinh": "1995-04-20",
  "gioiTinh": "Nam",
  "cmndPassport": "ABC123456",
  "quocTich": "Việt Nam"
}
```

`soDienThoai`, `ngaySinh`, `gioiTinh` là tùy chọn. Nếu thiếu `gioiTinh`, hệ thống dùng `Khac`. Vai trò do server gán là `KHACH_HANG`.

- Số điện thoại được bỏ dấu cách trước khi lưu; dữ liệu đã lưu trước đó không được tự động chuyển đổi.
- `cmndPassport` bắt buộc, gồm 6–20 chữ cái ASCII hoặc chữ số.
- `password` dài 8–72 ký tự, có chữ hoa ASCII, chữ thường ASCII và số, tối đa 72 byte UTF-8.
- Thành công: `201 Created`
- Email đã tồn tại: `409 EMAIL_ALREADY_REGISTERED`
- Request không hợp lệ: `400 VALIDATION_ERROR`

### `POST /api/v1/auth/login`

```json
{
  "email": "khach@example.com",
  "password": "MatKhau123",
  "rememberMe": true
}
```

- Thành công: `200 OK`, đặt cookie `access_token` và `refresh_token` HttpOnly, `SameSite=Lax`. JWT access có hạn 15 phút; refresh có hạn tối đa 7 ngày từ lúc đăng nhập.
- Email không được trống và tối đa 100 ký tự; đăng nhập không kiểm tra định dạng email.
- `rememberMe` tùy chọn, mặc định `false`. Nếu `false`, hai cookie là cookie phiên; nếu `true`, cookie có thời hạn. Việc khôi phục cookie phiên sau khi đóng trình duyệt phụ thuộc trình duyệt.
- Sai thông tin đăng nhập: `401 INVALID_CREDENTIALS` (không tiết lộ email có tồn tại hay không).
- Tài khoản không hoạt động: `403 ACCOUNT_INACTIVE`.

Response thành công có dạng:

```json
{
  "statusCode": 200,
  "message": "Đăng nhập thành công",
  "data": {
    "id": 123,
    "email": "khach@example.com",
    "hoTen": "Nguyễn Văn A",
    "vaiTro": "KHACH_HANG"
  }
}
```

### `POST /api/v1/auth/refresh`

Gửi cookie `refresh_token` và CSRF. Thành công trả `204` và hai cookie mới; refresh token được thay mỗi lần sử dụng, không gia hạn quá 7 ngày tính từ lúc đăng nhập. Token hết hạn, bị thu hồi hoặc không hợp lệ trả `401 REFRESH_TOKEN_INVALID`. Nếu token đã dùng bị gửi lại, toàn bộ nhóm phiên đó bị thu hồi.

### `POST /api/v1/auth/logout`

Gửi CSRF và cookie; thành công trả `204`, thu hồi nhóm refresh token và xóa hai cookie.

### `GET /api/v1/auth/me`

Yêu cầu access token hợp lệ trong cookie `access_token` hoặc header Bearer. Trả thông tin cá nhân gồm `id`, `email`, `hoTen`, `soDienThoai`, `ngaySinh`, `gioiTinh`, `diaChi`, `anhDaiDien`, `vaiTro`, `cmndPassport`, `quocTich`; hai trường cuối chỉ có giá trị cho khách hàng. Access token hết hạn hoặc không có sẽ nhận `401`.

### `PUT /api/v1/auth/me`

Cập nhật hồ sơ của tài khoản đang đăng nhập. Các trường hồ sơ cơ bản được gửi theo dạng thay thế; các trường tùy chọn gửi `null` nếu muốn xoá giá trị. Hai trường khách hàng có cách xử lý riêng như bên dưới. Email, vai trò và ảnh đại diện không được thay đổi qua API này.

```json
{
  "hoTen": "Nguyễn Văn A",
  "soDienThoai": "+84901234567",
  "ngaySinh": "1995-04-20",
  "gioiTinh": "Nam",
  "diaChi": "Đà Nẵng",
  "cmndPassport": "123456789",
  "quocTich": "Việt Nam"
}
```

- Thành công: `200 OK`, trả hồ sơ đã cập nhật.
- Với khách hàng, `cmndPassport` nếu có phải gồm 6–20 chữ cái ASCII hoặc chữ số; gửi chuỗi rỗng để xóa. `quocTich` không được trống và tối đa 50 ký tự. Nếu bỏ qua hoặc gửi `null` cho hai trường này, giá trị cũ được giữ nguyên. Với vai trò khác, hai trường không được cập nhật.
- Không có hoặc token không hợp lệ: `401 UNAUTHORIZED`.
- Request không hợp lệ: `400 VALIDATION_ERROR`.
- Cần gửi cookie và header CSRF như các request `POST`.

### `POST /api/v1/auth/change-password`

Yêu cầu đăng nhập và CSRF token hợp lệ. Mật khẩu hiện tại phải đúng; mật khẩu mới dài 8–72 ký tự, có chữ hoa ASCII, chữ thường ASCII và số, tối đa 72 byte UTF-8 (giới hạn BCrypt).

```json
{
  "currentPassword": "MatKhauCu123",
  "newPassword": "MatKhauMoi456"
}
```

- Thành công: `200 OK`, message `Đổi mật khẩu thành công`.
- Mật khẩu hiện tại không đúng: `400 CURRENT_PASSWORD_INVALID`.
- Mật khẩu mới trùng mật khẩu hiện tại: `400 PASSWORD_UNCHANGED`.
- Thu hồi refresh token của tài khoản. Access token đã phát hành vẫn có thể hợp lệ đến hết hạn; TTL là 15 phút và khi xác thực có thể có độ lệch đồng hồ.

### Khôi phục mật khẩu qua email

Xác nhận database có bảng `xac_thuc_token` và `gioi_han_quen_mat_khau` trong schema V1. Cấu hình `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` và `APP_FRONTEND_URL` trong môi trường BE; SMTP yêu cầu STARTTLS. Khi thử nghiệm dùng Mailtrap Sandbox; khi triển khai cần địa chỉ gửi được nhà cung cấp xác minh. Không chia sẻ thông tin SMTP.

Cả ba endpoint công khai nhưng vẫn yêu cầu cookie và header CSRF.

#### `POST /api/v1/auth/forgot-password`

Body: `{"email":"khach@example.com"}`. Trả `200` với thông báo chung kể cả khi tài khoản không tồn tại hoặc không hoạt động. Tài khoản đang hoạt động nhận mã sáu chữ số hiệu lực 15 phút, kể cả khi chưa có mật khẩu; yêu cầu mới thu hồi mã cũ. Không gửi email được trả `503 MAIL_UNAVAILABLE`.

Mỗi email tối đa một yêu cầu trong 60 giây và mỗi địa chỉ IP tối đa 10 yêu cầu trong một cửa sổ cố định 15 phút tính từ yêu cầu đầu tiên; lần vượt giới hạn trả `429 PASSWORD_RESET_RATE_LIMITED` trước khi gửi email. Do cửa sổ IP cố định, số yêu cầu trong khoảng 15 phút bất kỳ có thể vượt 10 khi đi qua ranh giới hai cửa sổ. Giới hạn được áp dụng cả với email không tồn tại, lưu mã băm email/IP trong MySQL và dùng chung giữa các instance; mỗi phút dọn tối đa 10.000 bản ghi hết hạn. BE dùng địa chỉ kết nối trực tiếp, không tin các header IP do client gửi. Khi qua ingress hoặc reverse proxy, nhiều người có thể cùng bị tính vào IP proxy; xem cảnh báo triển khai trong `README-K8S.md`.

#### `POST /api/v1/auth/verify-reset-code`

Body: `{"email":"khach@example.com","code":"012345"}`. Mã hợp lệ trả `200` và cookie `password_reset` HttpOnly, chỉ dùng để đặt lại mật khẩu, hết hạn theo thời hạn còn lại của mã. Mã sai, hết hạn hoặc đã dùng trả `400 PASSWORD_RESET_INVALID`; sau năm lần nhập sai, mã bị vô hiệu.

#### `POST /api/v1/auth/reset-password`

Body: `{"email":"khach@example.com","newPassword":"MatKhauMoi456"}`, gửi kèm cookie `password_reset`. Mật khẩu cần 8–72 ký tự, có chữ hoa, chữ thường, số và tối đa 72 byte UTF-8. Thành công trả `200`, thu hồi mã khôi phục còn lại và các refresh token khác phiên hiện tại hợp lệ cùng tài khoản; nếu không có phiên hiện tại hợp lệ thì thu hồi tất cả. Quyền đặt lại không hợp lệ, hết hạn hoặc đã dùng trả `400 PASSWORD_RESET_INVALID`. Access token đã cấp vẫn có thể hợp lệ tới khi hết hạn.

## Giới hạn đã biết của phiên bản tạm

- Refresh token yêu cầu bảng `phien_lam_moi`; xác nhận schema database đã được chuẩn bị phù hợp trước khi sử dụng.
- Đổi mật khẩu, khóa tài khoản hoặc đổi quyền không thu hồi access token đã phát hành; TTL trong token là 15 phút và khi xác thực có thể có độ lệch đồng hồ.
- Lỗi SMTP khi khôi phục mật khẩu có thể làm lộ sự khác biệt giữa tài khoản phù hợp và không phù hợp. Cần xử lý trước khi triển khai production.
- CSRF vẫn bật. FE phải gọi endpoint CSRF và gửi header tương ứng cho các request thay đổi dữ liệu.
- Báo cáo, thống kê, quản lý nhân viên, vé, tin tức và điểm đến ghi mới yêu cầu vai trò `ADMIN` hoặc `NHAN_VIEN`; tạo đặt chỗ yêu cầu đăng nhập. Tìm chuyến bay, thông tin công khai và đọc điểm đến là API công khai.
- Các API quản lý khách hàng `/api/v1/khach-hang/**` yêu cầu vai trò `ADMIN` hoặc `NHAN_VIEN`; request thay đổi dữ liệu phải có CSRF token hợp lệ.
- Tài khoản mẫu trong `data.sql` dùng hash SHA-1 cũ; không thể đăng nhập qua cơ chế BCrypt mới. Tạo tài khoản mới để kiểm thử.
- Ứng dụng yêu cầu đặt `JWT_SECRET` dài tối thiểu 32 byte. Trên HTTPS cần đặt `COOKIE_SECURE=true`; dev HTTP dùng `false`.

Lỗi trả theo `application/problem+json` với `code` và `details` theo quy ước chung của backend.
