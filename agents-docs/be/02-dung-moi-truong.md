# BE – Dựng môi trường từ đầu

## Database dùng chung

- Nhóm dùng TiDB Cloud Starter, database dùng chung `quanlyvemaybay_test`. Schema và dữ liệu được chia sẻ; không chạy test ghi/xoá trên database này.
- Kết nối TiDB qua TLS xác minh danh tính. Mỗi thành viên dùng tài khoản riêng với quyền dữ liệu cần thiết; áp dụng migration cần tài khoản migrator được chủ DB cấp và có đủ quyền. Nhận thông tin kết nối qua kênh riêng, không đưa mật khẩu vào chat nhóm hoặc repo.
- MySQL cục bộ là môi trường riêng, không phải database dùng chung. `application.yml` vẫn mặc định kết nối MySQL local nếu không ghi đè URL.

## Chuẩn bị và chạy BE

1. Cài JDK 21, kiểm tra `java -version`. Trên macOS có thể dùng Temurin 21 và `export JAVA_HOME=$(/usr/libexec/java_home -v 21)`.
2. Clone repo, checkout nhánh phù hợp và sao chép `.env.example` thành `.env` nếu chưa có. Không commit `.env`; Spring Boot không tự đọc file này.
3. Trong `.env`, điền `DB_USERNAME`, `DB_PASSWORD` theo tài khoản TiDB riêng. Dùng URL TLS mẫu trong `.env.example`, thay host và tên database bằng giá trị được chủ DB cung cấp:

   ```dotenv
   SPRING_DATASOURCE_URL='jdbc:mysql://<tidb-host>:4000/<ten-database>?sslMode=VERIFY_IDENTITY&connectionTimeZone=Asia/Ho_Chi_Minh&characterEncoding=UTF-8'
   ```

   Nếu TLS handshake thất bại, kiểm tra cấu hình chứng chỉ và phiên bản TLS; có thể cần thêm `enabledTLSProtocols=TLSv1.2,TLSv1.3` vào URL. Không đưa mật khẩu vào URL. Không để `SPRING_DATASOURCE_URL` rỗng; khi dùng MySQL local thì bỏ biến này khỏi môi trường.
4. Đặt `JWT_SECRET` ngẫu nhiên riêng cho môi trường, dài tối thiểu 32 byte; đặt `COOKIE_SECURE=false` cho HTTP local và `APP_FRONTEND_URL` trùng origin FE. Không ghi secret thật vào file mẫu.
5. Trên macOS/Linux, trước khi nạp, bảo đảm `.env` có cú pháp shell hợp lệ: bỏ dòng `SPRING_DATASOURCE_URL` không có dấu `=`, dùng URL như trên, và bỏ các dòng `FLYWAY_USER=`/`FLYWAY_PASSWORD=` rỗng khi chạy bằng tài khoản thường. Chỉ nạp file tin cậy, đặt giá trị có ký tự đặc biệt trong dấu nháy phù hợp:

   ```bash
   set -a
   . ./.env
   set +a
   unset FLYWAY_USER FLYWAY_PASSWORD SPRING_FLYWAY_USER SPRING_FLYWAY_PASSWORD
   ./gradlew bootRun
   ```

   Chỉ dùng `unset` như trên khi chạy bằng tài khoản thường, không dùng khi chủ DB đang áp dụng migration bằng tài khoản migrator. Mở terminal mới phải nạp lại `.env`. Thành công khi log có `Started QuanlyvemaybayApplication`.
6. Flyway kiểm tra migration khi BE khởi động; tài khoản thành viên không có quyền DDL. Nếu có migration chưa được áp dụng, dừng và báo chủ DB; việc áp dụng cần tài khoản migrator. Xem quy trình và xử lý lỗi trong `03-database.md`.

Không chạy trực tiếp `schema.sql` trên database có dữ liệu: file chứa lệnh `DROP TABLE`. Không tự baseline database không rỗng hoặc sửa lịch sử Flyway.

## Chạy BE để FE kiểm thử tài khoản

- Chọn phiên bản BE có đăng ký, đăng nhập, API hồ sơ và đổi mật khẩu, cùng phiên bản FE tương thích. Code chưa được đẩy hoặc merge thì thành viên khác chưa thể lấy từ nhánh tích hợp.
- FE sao chép `.env.example` của FE, đặt `VITE_API_BASE_URL=http://localhost:8080`, chạy `npm install` và `npm run dev`. Kiểm thử đăng ký, đăng nhập, hồ sơ và đổi mật khẩu bằng dữ liệu giả được nhóm cho phép. Không tự ghi/xoá dữ liệu của người khác.
- Đăng nhập Google/Facebook cần bật `APP_OAUTH2_ENABLED` và cấu hình thông tin OAuth; avatar cần cấu hình Cloudinary và signed upload preset. Xem `docs/auth-api.md`; không đưa secret OAuth/Cloudinary vào FE.
- Nếu lỗi 401, kiểm tra đăng nhập hoặc phiên; 403 có thể do thiếu CSRF/quyền; lỗi CORS cần đối chiếu `APP_FRONTEND_URL` với origin FE. Không tắt CSRF.

## Windows

1. Cài JDK 21 và Git; mở PowerShell mới, kiểm tra `java -version`.
2. PowerShell không nạp file `.env` bằng cú pháp Bash. Đặt biến trong phiên PowerShell, dùng thông tin cá nhân được cấp và không ghi mật khẩu vào repo:

   ```powershell
   $env:SPRING_DATASOURCE_URL = 'jdbc:mysql://<tidb-host>:4000/<ten-database>?sslMode=VERIFY_IDENTITY&connectionTimeZone=Asia/Ho_Chi_Minh&characterEncoding=UTF-8'
   $env:DB_USERNAME = '<tài-khoản-riêng>'
   $env:DB_PASSWORD = '<mật-khẩu>'
   $env:JWT_SECRET = '<chuỗi-ngẫu-nhiên-riêng-dài-tối-thiểu-32-byte>'
   $env:COOKIE_SECURE = 'false'
   $env:APP_FRONTEND_URL = 'http://localhost:5173'
   .\gradlew bootRun
   ```

   Các biến chỉ tồn tại trong phiên hiện tại. Không lưu lệnh có mật khẩu vào file dùng chung; nếu terminal lưu lịch sử, đặt mật khẩu qua cơ chế nhập bí mật phù hợp.
3. Git Bash có thể dùng hướng dẫn macOS/Linux. Để dùng MySQL cục bộ riêng, cần cài MySQL Server và cấu hình kết nối tương ứng; không tự tạo hoặc xoá database dùng chung.

## Docker cho test (Testcontainers)

Testcontainers + MySQL là hướng đã chốt cho test nhưng **chưa triển khai** (task riêng, xem `07-chua-chot.md`). Không đổi cấu hình database test hiện có trong task khác.

## Lỗi thường gặp

| Lỗi | Nguyên nhân hoặc cách xử lý |
|---|---|
| `Access denied` / `1044` | Kiểm tra tài khoản, database đích và quyền được cấp; liên hệ chủ DB. Không gửi mật khẩu trong log. |
| TLS handshake thất bại | Kiểm tra hostname, chứng chỉ và phiên bản TLS theo hướng dẫn TiDB. Không tắt xác minh TLS để vượt lỗi. |
| `ALTER` / `CREATE command denied` khi Flyway chạy | Có thể có migration chưa được áp dụng và tài khoản thiếu quyền DDL; dừng, báo chủ DB và kiểm tra lịch sử/schema trước khi chạy lại. |
| `non-empty schema ... without schema history` | Database đã có bảng nhưng chưa có lịch sử Flyway. Dừng và báo chủ DB; không tự baseline. |
| `Validate failed` hoặc `Detected failed migration` | Dừng, giữ log đã che secret và liên hệ chủ DB. DDL có thể đã áp dụng một phần; không tự sửa hoặc xoá lịch sử Flyway. |
| `contextLoads() FAILED` khi `./gradlew build` | Kiểm tra cấu hình database test hiện có; không chuyển test ghi sang database dùng chung. |
| `No matching toolchains found ... Java 21` | Cài JDK 21 rồi chạy lại với cấu hình toolchain phù hợp. |

Agent **không tự chạy** `DROP DATABASE`, `DROP USER` hay xoá dữ liệu. Nếu cần database rỗng, xác định môi trường và xin xác nhận trước.
