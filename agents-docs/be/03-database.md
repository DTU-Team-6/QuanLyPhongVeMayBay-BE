# BE – Quy tắc về database (quan trọng nhất)

- Flyway quản lý schema qua `src/main/resources/db/migration/`: `V1__khoi_tao.sql` là cấu trúc khởi tạo và các thay đổi tiếp theo dùng migration mới. Database dùng chung `quanlyvemaybay_test` có mốc lịch sử `BASELINE` version 1; mốc này không tự xác minh schema hoặc backfill dữ liệu. Không chạy lại `schema.sql` trên database có dữ liệu vì file này chứa lệnh xoá bảng.
  - Muốn đổi schema thì thêm file mới, **đặt version theo thời gian** để hai người thêm cùng lúc không trùng số: `V<yyyyMMdd>_<HHmm>__<mo_ta>.sql` (hai dấu gạch dưới trước phần mô tả), ví dụ `V20261110_1030__them_bang_khuyen_mai.sql`.
  - Không đổi tên, sửa hay xoá migration đã chạy hoặc đã merge.
  - Nếu file của mình có thời gian nhỏ hơn một file đã được chạy ở nhánh khác, đổi tên file (chưa merge) sang thời gian mới.
  - **Trước khi tạo migration:** kiểm tra schema hiện tại, rồi báo người dùng các thay đổi schema và file migration dự kiến, đợi đồng ý mới thực hiện.
- Migration cũng dùng cho thay đổi dữ liệu bắt buộc, có kiểm soát và cần áp dụng theo phiên bản, ví dụ backfill dữ liệu cũ hoặc cập nhật danh mục cần thiết cho ứng dụng.
- Thêm/sửa dữ liệu nghiệp vụ thông thường qua API không cần migration; dữ liệu giả để kiểm thử cũng không mặc định đưa vào migration dùng chung.
- `spring.jpa.hibernate.ddl-auto` luôn là `none`. Không để Hibernate tự tạo hay sửa bảng.
- Tên bảng/cột: `snake_case` tiếng Việt không dấu (`dat_cho`, `hanh_khach`, `gia_ban`). Khoá chính tên `id`, khoá ngoại dạng `<bảng>_id`.
- Ánh xạ JPA:
  - `nguoi` là lớp cha, `khach_hang` và `nhan_vien` là lớp con dùng `@Inheritance(strategy = InheritanceType.JOINED)`. Cột phân biệt là `loai`: khai báo `@DiscriminatorColumn(name = "loai")` trên lớp cha `Nguoi`, và `@DiscriminatorValue` ở mỗi lớp con với giá trị khớp cột `loai` trong SQL.
  - Enum dùng `@Enumerated(EnumType.STRING)`, giá trị khớp đúng `ENUM` trong SQL.
  - Tiền dùng `BigDecimal` (`DECIMAL(15,2)`). Thời gian: xem mục "Múi giờ và thời gian" bên dưới.
  - `dat_cho.phien_ban` ánh xạ `@Version` (khoá lạc quan).
  - `ve` có khoá ngoại ghép `(chuyen_bay_id, khoang_id)` tới `gia_chuyen_bay`.
- Chống bán trùng ghế: ràng buộc `UNIQUE(chuyen_bay_id, ghe_id)` trên `ve` là lớp bảo vệ cuối. Khi huỷ vé phải đặt `ghe_id = NULL`. Ghế phải thuộc máy bay của chuyến, kiểm tra ở tầng service.
- Không xoá cứng dữ liệu nghiệp vụ: nhân viên dùng `trang_thai`, đặt chỗ/vé dùng `DA_HUY`.
- `V1` có bảng refresh token lưu **hash**, hỗ trợ rotation, revoke và phát hiện reuse; thay đổi tiếp theo phải dùng migration mới, xem `07-chua-chot.md`.
- Tài liệu thiết kế: ERD/EER nằm ở `docs/database/` (nếu chưa có thì hỏi nhóm, đừng tự suy diễn).

## Áp dụng migration trên TiDB dùng chung

- Mỗi thành viên dùng tài khoản riêng; tài khoản ứng dụng chỉ có quyền dữ liệu cần thiết. Để **áp dụng migration vào database**, dùng tài khoản **migrator** được chủ DB cấp và có đủ quyền cho migration đó; không dùng tài khoản ứng dụng thông thường. Việc tạo file migration trong repo không tự áp dụng migration vào database.
- Migration mới được tạo cùng code liên quan và thông báo cho chủ DB. Sau khi merge, chủ DB xác nhận database đích, sao lưu và kiểm tra quyền, pull code mới rồi chạy BE một lần với `FLYWAY_USER` và `FLYWAY_PASSWORD` của tài khoản migrator chỉ trong phiên terminal. Khi migration thành công, chủ DB báo nhóm pull và chạy BE. Kiểm tra tài khoản thường có thể chạy Flyway ở trạng thái không còn migration chờ; không mặc định quyền đọc luôn đủ.
- Với Bash, sau khi nạp `.env` tin cậy, chủ DB hoặc người được uỷ quyền có thể đặt tạm thông tin Flyway như sau:

  ```bash
  unset SPRING_FLYWAY_USER SPRING_FLYWAY_PASSWORD SPRING_FLYWAY_BASELINE_ON_MIGRATE
  export FLYWAY_USER='<tài-khoản-migrator>'
  read -r -s -p 'Mật khẩu migrator: ' FLYWAY_PASSWORD; echo
  export FLYWAY_PASSWORD
  ./gradlew bootRun
  unset FLYWAY_USER FLYWAY_PASSWORD
  ```

  Với Zsh dùng `read -rs 'FLYWAY_PASSWORD?Mật khẩu migrator: '; echo`. Không ghi thông tin migrator vào repo, chat nhóm hoặc `.env` dùng thường xuyên. Nếu terminal đã nạp `FLYWAY_USER` hoặc `FLYWAY_PASSWORD` từ `.env`, phải bỏ chúng trước khi chạy bằng tài khoản thường. Khi không đặt hai biến này, Flyway dùng `DB_USERNAME` và `DB_PASSWORD`; không nhầm tài khoản ứng dụng với migrator.
- `baseline-on-migrate` đang tắt. Nếu gặp schema không rỗng chưa có lịch sử, dừng và báo chủ DB; không tự baseline hay sửa tay `flyway_schema_history`. Database rỗng cần tài khoản migrator có quyền DDL để chạy `V1`; xác minh sự tương thích TiDB và kết quả trên database cô lập trước.
- Khi migration lỗi hoặc validate/checksum thất bại, dừng chạy lại, giữ log đã che thông tin nhạy cảm và báo chủ DB. DDL có thể đã áp dụng một phần; sao lưu, đối chiếu schema và xác định phương án khôi phục trước mọi thao tác. Không tự xoá dữ liệu hoặc dòng lịch sử Flyway.
- TiDB có giới hạn tương thích MySQL: kiểm thử migration trên môi trường cô lập cùng loại và phiên bản trước khi áp dụng; không giả định `CREATE TABLE ... SELECT` hoặc cú pháp MySQL bất kỳ luôn được hỗ trợ.

## Khoá dòng trên TiDB

- Với `PESSIMISTIC_WRITE`, Hibernate có thể sinh `FOR UPDATE OF <alias>` không tương thích TiDB. Khi cần khoá đọc-rồi-ghi, dùng native query `FOR UPDATE` thuần trong `@Transactional` và kiểm thử đồng thời.
- Với native query `JOIN`, chỉ chọn cột của entity đích; truy cập quan hệ `LAZY` trong transaction. Các repository `NguoiDung`, `PhienLamMoi`, `SanBay` và `VeMayBay` đang dùng cách này.

## Múi giờ và thời gian (đã chốt)

- Giờ bay lưu theo **UTC**, ánh xạ kiểu `Instant`.
- Lưu **ZoneId riêng** cho sân bay đi và sân bay đến (múi giờ IANA, ví dụ `Asia/Ho_Chi_Minh`). Nơi lưu (cột ở bảng sân bay hay bảng chuyến bay) quyết định sau khi kiểm tra schema hiện tại.
- API trả mỗi mốc giờ gồm `dateTime` (ISO 8601 có offset) và `timeZone` (IANA ZoneId).
- Schema hiện tại có thể đang dùng kiểu cột thời gian khác và chưa có cột múi giờ. Nếu cần đổi, kiểm tra schema hiện tại, báo migration dự kiến, rồi tạo migration mới.
- `dateTime` trong API là giờ địa phương của sân bay kèm offset; `timeZone` là ZoneId IANA tương ứng. Xem quyết định chi tiết ở `07-chua-chot.md`.
