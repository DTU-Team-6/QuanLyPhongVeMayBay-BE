# Tiến độ nhánh feature/hoan-thien-dat-ve-thanh-toan-tin-tuc

## Task hiện tại

- Chức năng: sửa 4 lỗi đã thống nhất theo thứ tự ưu tiên:
  1. Thanh toán giả lập luôn thành công.
  2. Hủy vé không có bước xác nhận.
  3. Ảnh tin tức lớn hơn 1 MB bị lỗi.
  4. Giới hạn số khách không thống nhất.
- Nhánh: `feature/hoan-thien-dat-ve-thanh-toan-tin-tuc`
- Cập nhật lần cuối: 2026-12-01, agent Codex

## Đã commit

- Mục 1 – Thanh toán giả lập luôn thành công: đã commit `5112c16`
  (`feat(payment): chi ghi nhan thanh toan khi PayPal xac nhan capture`).
- Mục 3 – Ảnh tin tức lớn hơn 1 MB bị lỗi: đã commit `f5c7b5b`
  (`fix(news): cau hinh multipart 5 MB va xu ly MaxUploadSizeExceededException`).
  - Nguyên nhân: `TinTucController` dự định giới hạn 5 MB (`MAX_IMAGE_BYTES`), nhưng
    `application.yml` không cấu hình `spring.servlet.multipart`, nên mặc định của Spring Boot
    (`max-file-size=1MB`) chặn ảnh > 1 MB ngay ở bước parse multipart, trước khi vào controller.
    FE đã validate 5 MB phía client nên lỗi thực tế xảy ra với ảnh từ 1–5 MB: FE cho qua
    nhưng BE chặn ở 1 MB và trả 500 khó hiểu.
  - `application.yml`: thêm `spring.servlet.multipart.max-file-size` (mặc định `5MB`,
    biến môi trường `UPLOAD_MAX_FILE_SIZE`) và `max-request-size` (mặc định `6MB`,
    biến `UPLOAD_MAX_REQUEST_SIZE`) để khớp đúng ý định 5 MB của controller.
  - `GlobalExceptionHandler`: thêm handler cho `MaxUploadSizeExceededException` trả
    `413 CONTENT_TOO_LARGE` với `code=FILE_TOO_LARGE` và detail "Kích thước ảnh tối đa là 5 MB"
    (khớp message FE đang hiển thị qua `detail`), thay vì rơi vào handler `Exception` chung và
    trả 500. Dùng `CONTENT_TOO_LARGE` thay cho `PAYLOAD_TOO_LARGE` (đã deprecated ở Spring 7).

## Đang dở

- Không còn. Hai mục thuộc BE (mục 1 và mục 3) đã commit xong.
- Mục 2 (xác nhận hủy vé) và mục 4 (giới hạn số khách) là phần FE, xem repo
  `QuanLyPhongVeMayBay-FE` cùng tên nhánh.

## Việc tiếp theo (theo thứ tự)

1. Đẩy nhánh BE lên origin và mở PR vào `develop`.
2. Trước khi mở PR nhớ `git rm` file tiến độ của nhánh.

## Quyết định đã chốt và lưu ý

- Project dùng Spring Boot 4 + Jackson 3 (`tools.jackson.*`); phần lõi/databind khác
  Jackson 2, chỉ annotation vẫn ở `com.fasterxml.jackson.annotation`.
- `secret` PayPal chỉ ở BE, xác nhận thanh toán do BE tự xác minh với PayPal.

## Kết quả build thật

- Mạng trong sandbox bị chặn nên `./gradlew` không tải được wrapper/metadata.
- Biên dịch bằng `javac` với classpath dựng từ cache `~/.gradle` (Jackson 2 + 3 đều có):
  biên dịch toàn bộ 173 file nguồn `src/main/java` thành công, không lỗi,
  `-Xlint:deprecation` không còn cảnh báo cho `PayPalService`.
- Mục 3 (2026-12-01): biên dịch lại toàn bộ `src/main/java` bằng `javac` (classpath từ cache
  `~/.gradle`, đã lọc bỏ `-sources.jar`/`-javadoc.jar`): `EXIT=0`, 0 lỗi; `-Xlint:deprecation`
  không còn cảnh báo cho `GlobalExceptionHandler` sau khi đổi `PAYLOAD_TOO_LARGE` ->
  `CONTENT_TOO_LARGE`.
- Xác minh lại 2026-12-01 (sau khi mục 3 đã commit): `javac` toàn bộ 173 file nguồn
  `EXIT=0`, 0 lỗi; `-Xlint:deprecation` 0 cảnh báo.
- Chưa chạy được `./gradlew build` (cần mạng để Gradle resolve plugin Spring Boot).

## Cập nhật 2026-12-10

- Hủy từng vé trả ghế nếu khách có ghế, cập nhật số khách và tổng tiền, đồng thời đóng đơn khi hết vé. Hủy cả đơn chỉ trả ghế cho các vé còn chờ thanh toán.
- VNPay và PayPal chỉ chuyển vé còn chờ sang đã thanh toán. Đơn đổi tổng tiền cần tạo giao dịch mới. Đơn có link VNPay thật còn hiệu lực cần chờ kết quả hoặc hết hạn trước khi hủy.
- Chế độ VNPay mô phỏng chỉ chạy khi bật cờ cấu hình. Giao dịch VNPay qua cổng được ghi nhận từ IPN, trang khách quay về đọc trạng thái. Cách đăng ký IPN nằm trong README.
- `gradlew.bat build` thành công, 204/204 test đạt. Chưa kiểm tra giao dịch trên cổng VNPay. Các đơn đã sai số liệu trước bản sửa cần đối soát riêng.

### Rà lại giao dịch chờ và đối soát

- VNPay dùng lại mã giao dịch trong thời hạn. Sau khi hết hạn, chờ kết quả truy vấn chính thức trước khi cho hủy hoặc tạo lượt thanh toán mới.
- PayPal lưu yêu cầu capture trước khi gọi cổng. Giao dịch đang xử lý được kiểm tra lại định kỳ và giữ đơn chờ đến khi có kết quả.
- Khoản tiền thu trùng, đến muộn hoặc lệch tổng đơn được lưu để nhân viên đối soát tại `/api/v1/thanh-toan/can-doi-soat`.
- `gradlew.bat build` đạt 210/210 test. Đã kiểm tra luồng PayPal với máy chủ mô phỏng và xác thực phản hồi QueryDr bằng dữ liệu mô phỏng. Chưa chạy trên cổng VNPay/PayPal.

### Quyền quản lý đơn và thời hạn giữ ghế

- Khách hàng xem lịch sử, hủy và khởi tạo thanh toán theo ID chủ đơn. Nhân viên lập đơn tại quầy bằng hồ sơ nhân viên, khách vãng lai giữ thông tin liên hệ trong đơn.
- Đơn bỏ dở hết hạn sau 30 phút mặc định. Tác vụ định kỳ dùng luồng hủy hiện có để trả ghế. Đơn có giao dịch chưa rõ kết quả vẫn chờ cổng đối soát.
- PayPal trả trạng thái chưa duyệt và chưa có capture sẽ bỏ khóa để khách hủy hoặc bắt đầu giao dịch mới. Lịch sử đơn đã thanh toán lấy giao dịch thành công đã ghi vào đơn.
- `gradlew.bat build` đạt 222/222 test. Đã kiểm tra giữ chỗ, quyền theo ID, đơn tại quầy, PayPal chưa duyệt và lịch sử thanh toán. Các tác vụ tự động bị tắt trong kiểm thử để tránh cập nhật dữ liệu dev.

### Chọn đơn và xác nhận khoản thu

- Thêm truy vấn theo ID cho đơn chờ thanh toán, vẫn kiểm tra quyền chủ đơn và thời hạn giữ ghế.
- PayPal đối chiếu báo giá USD đã lưu với đơn trên cổng trước khi capture và với khoản thực thu trước khi xuất vé. Khoản lệch hoặc thiếu báo giá cần được phòng vé đối soát.
- PayPal đã duyệt nhưng không thể thu và VNPay báo đảo hoặc bất thường xuất hiện trong danh sách đối soát. Giữ khóa nếu khoản thu vẫn chưa rõ hoặc cần xử lý trước khi thanh toán lại.
- `gradlew.bat build` đạt 231/231 test. Các kết quả cổng dùng trong kiểm thử là dữ liệu mô phỏng.

### Giữ chỗ khứ hồi

- Một giao dịch database giữ ghế và tạo hai mã đặt chỗ. Chiều về đảo chiều và khởi hành sau thời điểm chiều đi hạ cánh. Hai mã dùng cùng hạn giữ chỗ, thanh toán theo từng mã.
- Trả `hetHanGiuCho` theo ISO 8601 khi đặt chỗ và khi truy vấn đơn chờ thanh toán.
- Đã kiểm tra qua Spring transaction proxy việc rollback khi chiều thứ hai hết ghế, thứ tự giữ ghế và dạng JSON của hạn giữ chỗ.

### Đóng ca đối soát thanh toán

- Quản trị viên ghi nhận kết quả đã xác minh trên cổng. Ca giữ mã xác nhận, người thực hiện, thời điểm và lý do cũ. Trạng thái giao dịch sau khi đóng ca giải phóng khóa của giao dịch đó.
- Khoản thu VNPay được xác nhận sau khi ca từng đóng phải qua đối soát. Phản hồi mâu thuẫn đến sau giữ nguyên lịch sử đóng ca.
- Kiểm thử đạt các ca kiểm tra quyền, ghi nhận hoàn tiền, ngăn đóng khi vé cần xử lý trước và bảo toàn lịch sử đối soát.

### Tạo payload PayPal

- Jackson tạo JSON cho yêu cầu tạo order. Máy chủ PayPal mô phỏng xác nhận URL có ký tự đặc biệt được đọc đúng và báo giá USD giữ nguyên.
- `gradlew.bat build` đạt 240/240 test. Các bài kiểm tra giao dịch dùng cổng mô phỏng.

### Thử lại đặt chỗ và thời điểm máy chủ

- Khách thử lại với cùng `maYeuCau` và cùng dữ liệu nhận lại đúng hai mã đặt chỗ. Khóa theo tài khoản trong giao dịch bảo đảm yêu cầu đồng thời đọc được kết quả đã lưu. Hai mã vẫn dùng ràng buộc duy nhất hiện có của `dat_cho`.
- Thanh toán trả thời điểm máy chủ cùng thời hạn giữ chỗ. Bài kiểm tra xác nhận hai trường JSON có dạng ISO 8601.

### Bỏ qua trạng thái VNPay đã đối soát

- Ca đã đóng giữ nguyên trạng thái khi nhận lại đúng lý do và mã giao dịch VNPay. Tín hiệu mới vẫn đưa giao dịch trở lại danh sách đối soát.
- `gradlew.bat build` đạt 241/241 test, gồm thử lại cùng mã yêu cầu và phiên đối soát nhận phản hồi lặp qua IPN lẫn truy vấn.

### Rà soát lịch giá chuyến bay

- Bổ sung API giá thấp nhất theo ngày, tính tổng giá và thuế, loại chuyến đã qua giờ hoặc đã hủy, kiểm tra đủ ghế và giới hạn tra cứu 31 ngày.
- Kiểm tra API với MariaDB tách riêng. Luồng tích hợp đã qua xác thực, đặt và hủy, VNPay/PayPal mô phỏng, đối soát, chat, báo cáo, tin tức, danh sách vé và xuất PDF.

### Lọc hạng vé và sắp xếp lịch sử giao dịch

- Danh sách chuyến và giá theo ngày cùng nhận hạng vé tùy chọn. Kiểm tra trực tiếp với hai hạng trên cùng chuyến.
- Lịch sử sắp xếp thêm theo ID để ổn định phân trang khi hai đơn có cùng thời điểm. API từ chối khoảng ngày đảo ngược.
- Build backend đạt 243/243 bài kiểm thử. Đã xác nhận hai đơn khứ hồi cùng thời điểm nằm đúng ở hai trang riêng.

### Thử lại đặt vé một chiều

- API đặt vé một chiều nhận UUID yêu cầu và khóa tài khoản trong giao dịch. Gửi lại cùng nội dung trả về đơn cũ, gửi nội dung khác với cùng UUID trả lỗi `BOOKING_REQUEST_CONFLICT`.
- Build backend đạt 244/244 bài kiểm thử. Trên MariaDB thử nghiệm, gửi lại sau khi mất phản hồi và gửi đồng thời chỉ tạo một đơn, giữ ghế một lần và trả ghế khi hủy.

### Lọc đơn còn hạn trên màn hình thanh toán

- API lịch sử hỗ trợ `chiConHanGiuCho=true` để lấy đơn chờ thanh toán còn hạn trước khi phân trang. Lịch sử mặc định tiếp tục trả các trạng thái theo bộ lọc hiện có.
- Build đạt 245/245 bài kiểm thử trên MariaDB. Trình duyệt kiểm tra màn hình thanh toán chỉ hiện đơn còn hạn và lịch sử vẫn giữ các đơn cũ.

### Kiểm tra callback Google OAuth

- Đặt SameSite=Lax rõ ràng cho cookie phiên OAuth. Callback báo riêng khi phiên OAuth hết hạn hoặc người dùng hủy. Nhật ký chỉ ghi mã lỗi và loại lỗi.
- Đạt 247/247 bài kiểm thử. Backend cổng 8080 chuyển đúng đến Google và trả cookie phiên HttpOnly với SameSite=Lax. Chờ xác nhận lần đăng nhập bằng tài khoản Google thật.

### Thanh toán chung cho đơn khứ hồi mới

- API mới tạo một mã khứ hồi với vé chiều đi và chiều về cho từng hành khách. Cả hai hạng vé được giữ trong cùng giao dịch và thứ tự khóa theo ID.
- Trên MariaDB thử nghiệm, VNPay và PayPal mô phỏng đều thu tổng hai chiều trong một giao dịch. Gọi lại giữ ghế một lần và hủy trả ghế cả hai chiều.
- Bổ sung thao tác gộp hai mã khứ hồi cũ còn hạn và chưa có giao dịch. Kiểm tra chủ đơn, hành trình và hành khách. MariaDB thử nghiệm xác nhận không giữ thêm ghế, thanh toán được bằng hai cổng mô phỏng và hủy trả ghế cả hai chiều. Build và 248 bài kiểm thử đạt.

### Xác nhận VNPay mô phỏng

- Callback GET chỉ đọc trạng thái. Xác nhận mô phỏng dùng POST có CSRF, kiểm tra chủ đơn và hạn giữ chỗ. Luồng VNPay kết nối cổng vẫn ghi nhận theo IPN.
- Thử trên MariaDB với đơn khứ hồi. Mở lại đường dẫn vẫn chờ thanh toán, xác nhận hai lần chỉ ghi nhận một giao dịch.

### Quyền thêm điểm đến và xuất báo cáo Excel

- API thêm điểm đến chỉ nhận vai trò ADMIN. Danh mục vẫn mở cho khách.
- Xuất tệp Excel có sheet báo cáo và sheet đối chiếu tùy chọn, dùng cùng nguồn số liệu báo cáo.
- Đạt 250 bài kiểm thử trên MariaDB thử nghiệm. Kiểm tra API với ba vai trò và mở tệp Excel để đối chiếu ngày, doanh thu. Backend local cổng 8080 đã chạy với bản mới.
