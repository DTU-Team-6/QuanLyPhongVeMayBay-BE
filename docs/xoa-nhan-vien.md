# API xóa mềm nhân viên

`DELETE /api/v1/nhan-vien/{id}` không có body. Thành công trả HTTP 200 với `id`, `maNhanVien`, `trangThai: 0`. Bản ghi ở `nhan_vien` và `nguoi_dung` vẫn tồn tại; `nguoi_dung.trang_thai` đổi từ `1` sang `0`. ID không tồn tại trả 404; đã ngừng hoạt động trả 409; ID không hợp lệ trả 400. Lỗi dùng RFC 9457 với `code` và `details`.

SRS mô tả thao tác xóa sau khi quản trị viên xác nhận; theo quy định nhóm và yêu cầu chức năng, Backend thực hiện xóa mềm. Việc hiển thị bước xác nhận thuộc giao diện, không nằm trong API này.

Endpoint yêu cầu đăng nhập với vai trò `ADMIN`. Với yêu cầu DELETE dùng cookie xác thực, FE phải gửi cookie `XSRF-TOKEN` và header `X-XSRF-TOKEN` tương ứng.

Không thể tự ngừng hoạt động (`400 CANNOT_DEACTIVATE_SELF`) hoặc ngừng hoạt động quản trị viên hoạt động cuối cùng (`409 LAST_ACTIVE_ADMIN`). Khi ngừng hoạt động thành công, refresh token của tài khoản bị thu hồi; access token đã cấp chưa bị thu hồi ngay.

Hiện chưa có API hoặc giao diện kích hoạt lại. Chủ DB hoặc người được ủy quyền phải xác minh yêu cầu và tài khoản, xác nhận database đích rồi cập nhật trạng thái bằng SQL theo quy trình vận hành; không tự sửa dữ liệu trên database dùng chung. Phiên refresh đã thu hồi không được khôi phục.
