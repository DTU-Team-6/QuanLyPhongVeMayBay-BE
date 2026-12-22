# API quản lý khách hàng

Các API quản lý khách hàng dành cho `ADMIN` và `NHAN_VIEN`. Tất cả request thay đổi dữ liệu phải gửi cookie `XSRF-TOKEN` cùng header `X-XSRF-TOKEN`; JWT có thể được gửi trong cookie `access_token` như các API auth hiện tại.

Các endpoint dùng tiền tố `/api/v1/khach-hang`. API không trả mật khẩu hoặc hash mật khẩu.

## Danh sách khách hàng

`GET /api/v1/khach-hang?keyword=nguyen&page=0&size=10`

- `keyword` tùy chọn. Nếu không truyền `tieuChi`, tìm theo email, họ tên, số điện thoại hoặc số giấy tờ như trước.
- `tieuChi` tùy chọn: `EMAIL` chỉ tìm theo email, `HO_TEN` chỉ tìm theo họ tên. Khi `keyword` trống, trả danh sách không lọc.
- `page` bắt đầu từ 0, mặc định `0`.
- `size` từ 1 đến 100, mặc định `10`.
- Danh sách bao gồm cả khách hàng đã ngừng hoạt động; xem trường `trangThai`.
- `KhachHangFilterMysqlTest` chỉ chạy khi đặt `CUSTOMER_FILTER_TEST_DATABASE_URL`, `CUSTOMER_FILTER_TEST_DATABASE_USER`, `CUSTOMER_FILTER_TEST_DATABASE_PASSWORD` và URL trỏ tới database MySQL cục bộ riêng `customer_filter_isolated_test` đã có schema. Test dùng transaction rollback, không dùng database dev.

## Chi tiết khách hàng

`GET /api/v1/khach-hang/{id}`

Trả hồ sơ khách hàng, gồm email, thông tin cá nhân, giấy tờ, quốc tịch, hạng, điểm tích lũy và trạng thái tài khoản.

## Thêm khách hàng

`POST /api/v1/khach-hang`

```json
{
  "email": "khach@example.com",
  "matKhau": "MatKhau123",
  "hoTen": "Nguyễn Văn A",
  "soDienThoai": "+84901234567",
  "ngaySinh": "1995-04-20",
  "gioiTinh": "Nam",
  "diaChi": "Đà Nẵng",
  "cmndPassport": "012345678901",
  "quocTich": "Việt Nam",
  "xepHang": "Member",
  "diemTichLuy": 0
}
```

- Bắt buộc: `email`, `hoTen`.
- `soDienThoai` tùy chọn, tối đa 20 ký tự; có thể bắt đầu bằng `+`, theo sau là chữ số và có thể chứa khoảng trắng. Không nhận chuỗi chỉ gồm khoảng trắng.
- `cmndPassport` tùy chọn; sau khi bỏ khoảng trắng đầu/cuối, giá trị không rỗng phải gồm 6–20 chữ cái ASCII hoặc chữ số.
- `soDienThoai` được bỏ dấu cách trước khi lưu; dữ liệu đã lưu trước đó không được tự động chuyển đổi.
- `matKhau` tùy chọn. Nếu bỏ qua, khách được tạo để phục vụ bán tại quầy và chưa thể đăng nhập. Nếu có, mật khẩu được băm BCrypt.
- Nếu bỏ qua, `gioiTinh`, `quocTich`, `xepHang`, `diemTichLuy` mặc định lần lượt là `Khac`, `Việt Nam`, `Member`, `0`.
- `xepHang` nhận một trong `Member`, `Silver`, `Gold`, `Diamond`; điểm tích lũy không âm.
- Thành công: `201 Created`.
- Email đã tồn tại: `409 EMAIL_ALREADY_REGISTERED`.

## Cập nhật khách hàng

`PUT /api/v1/khach-hang/{id}`

Body là thông tin thay thế đầy đủ. Các trường bắt buộc: `email`, `hoTen`, `gioiTinh`, `quocTich`, `xepHang`, `diemTichLuy`. Các trường liên hệ và giấy tờ có thể gửi `null` để xóa giá trị. Mật khẩu không được cập nhật qua API này.

Quy tắc `soDienThoai` và `cmndPassport` giống khi thêm khách hàng.

```json
{
  "email": "khach@example.com",
  "hoTen": "Nguyễn Văn A",
  "soDienThoai": "+84901234567",
  "ngaySinh": "1995-04-20",
  "gioiTinh": "Nam",
  "diaChi": "Đà Nẵng",
  "cmndPassport": "012345678901",
  "quocTich": "Việt Nam",
  "xepHang": "Silver",
  "diemTichLuy": 250
}
```

- Thành công: `200 OK`.
- Không tìm thấy khách hàng: `404 CUSTOMER_NOT_FOUND`.
- Email đã tồn tại hoặc khách hàng đã ngừng hoạt động: `409`.

## Ngừng hoạt động khách hàng

`DELETE /api/v1/khach-hang/{id}`

Đây là xóa mềm: hệ thống đặt `nguoi_dung.trang_thai` thành `0`, không xóa dữ liệu để giữ lịch sử đặt chỗ. Khách hàng đã ngừng hoạt động không thể đăng nhập; yêu cầu ngừng hoạt động lặp lại trả `409 CUSTOMER_ALREADY_INACTIVE`.

Refresh token bị thu hồi, nhưng access token đã cấp chưa bị thu hồi ngay. Hiện chưa có API hoặc giao diện kích hoạt lại; chủ DB hoặc người được ủy quyền cần xác minh yêu cầu, tài khoản và database đích trước khi cập nhật trạng thái bằng SQL theo quy trình vận hành. Không tự sửa dữ liệu trên database dùng chung; phiên refresh đã thu hồi không được khôi phục.

- Thành công: `200 OK`, dữ liệu trả về có `id` và `trangThai: 0`.
- Không tìm thấy khách hàng: `404 CUSTOMER_NOT_FOUND`.

Lỗi validation trả theo `application/problem+json` với `code` và mảng `details` theo quy ước chung.
