package com.team6.quanlyvemaybay.service;

import com.team6.quanlyvemaybay.config.PaymentProperties;
import com.team6.quanlyvemaybay.dto.payment.PaymentCallbackResponse;
import com.team6.quanlyvemaybay.dto.payment.PaymentUrlResponse;
import com.team6.quanlyvemaybay.entity.DatCho;
import com.team6.quanlyvemaybay.entity.ThanhToan;
import com.team6.quanlyvemaybay.entity.VeMayBay;
import com.team6.quanlyvemaybay.entity.enums.PhuongThucThanhToan;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiDatCho;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiThanhToan;
import com.team6.quanlyvemaybay.exception.BusinessException;
import com.team6.quanlyvemaybay.exception.ResourceNotFoundException;
import com.team6.quanlyvemaybay.repository.DatChoRepository;
import com.team6.quanlyvemaybay.repository.ThanhToanRepository;
import com.team6.quanlyvemaybay.repository.VeMayBayRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Service xử lý tích hợp cổng thanh toán PayPal Sandbox (REST API v2).
 * Chỉ ghi nhận thanh toán thành công khi PayPal xác nhận capture COMPLETED,
 * hoặc khi chế độ mô phỏng được bật rõ ràng bằng PAYPAL_SIMULATION_ENABLED=true.
 */
@Service
public class PayPalService {

    private static final Logger log = LoggerFactory.getLogger(PayPalService.class);
    private static final String SIMULATED_ORDER_PREFIX = "PAYPAL-SIM-";
    private static final String LEGACY_SIMULATED_ORDER_PREFIX = "PAYPAL-ORDER-";
    private static final Pattern USD_QUOTE = Pattern.compile("(?:\\[PAYPAL_USD=| VND ~ )(\\d+(?:\\.\\d{1,2})?)(?:\\]| USD\\))");

    private final PaymentProperties paymentProperties;
    private final ThanhToanRepository thanhToanRepository;
    private final DatChoRepository datChoRepository;
    private final VeMayBayRepository veMayBayRepository;
    private final GiuChoService giuChoService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public PayPalService(PaymentProperties paymentProperties,
                         ThanhToanRepository thanhToanRepository,
                         DatChoRepository datChoRepository,
                         VeMayBayRepository veMayBayRepository, GiuChoService giuChoService) {
        this.paymentProperties = paymentProperties;
        this.thanhToanRepository = thanhToanRepository;
        this.datChoRepository = datChoRepository;
        this.veMayBayRepository = veMayBayRepository;
        this.giuChoService = giuChoService;
    }

    @Transactional
    public PaymentUrlResponse createOrder(DatCho datCho, String customReturnUrl, String customCancelUrl) {
        if (datCho.getTrangThai() == TrangThaiDatCho.DA_THANH_TOAN) {
            throw new BusinessException(HttpStatus.CONFLICT, "ALREADY_PAID", "Đơn đặt chỗ này đã được thanh toán");
        }
        if (datCho.getTrangThai() == TrangThaiDatCho.DA_HUY) {
            throw new BusinessException(HttpStatus.CONFLICT, "BOOKING_CANCELLED", "Đơn đặt chỗ này đã bị hủy");
        }
        if (!thanhToanRepository.findBlockingPayments(datCho.getId()).isEmpty()) {
            throw DoiSoatThanhToanService.paymentInProgress();
        }

        BigDecimal rate = paymentProperties.getPaypal().getExchangeRateUsd();
        if (rate == null || rate.compareTo(BigDecimal.ZERO) <= 0) {
            rate = new BigDecimal("25400");
        }
        BigDecimal usdAmount = datCho.getTongGiaBan().divide(rate, 2, RoundingMode.HALF_UP);

        PaymentProperties.PayPalProperties ppConfig = paymentProperties.getPaypal();
        boolean simulate = ppConfig.isSimulationEnabled();
        if (!simulate && (isBlank(ppConfig.getClientId()) || isBlank(ppConfig.getClientSecret()))) {
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_GATEWAY_NOT_CONFIGURED",
                    "Cổng thanh toán PayPal chưa được cấu hình");
        }

        String maGiaoDich = "PP" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
        String returnUrl = (customReturnUrl != null && !customReturnUrl.isBlank()) ? customReturnUrl : ppConfig.getReturnUrl();
        String cancelUrl = (customCancelUrl != null && !customCancelUrl.isBlank()) ? customCancelUrl : ppConfig.getCancelUrl();

        String paypalOrderId;
        String approvalUrl = null;

        if (simulate) {
            // Mô phỏng: chuyển thẳng về trang kết quả để FE gọi capture, không đi qua PayPal.
            paypalOrderId = SIMULATED_ORDER_PREFIX + maGiaoDich;
            String separator = returnUrl.contains("?") ? "&" : "?";
            approvalUrl = returnUrl + separator + "token=" + URLEncoder.encode(paypalOrderId, StandardCharsets.UTF_8);
        } else {
            try {
                String accessToken = getAccessToken(ppConfig);
                JsonNode orderResponse = callCreateOrderApi(ppConfig, accessToken, maGiaoDich, usdAmount, returnUrl, cancelUrl);
                paypalOrderId = orderResponse.path("id").asString(null);
                for (JsonNode link : orderResponse.path("links")) {
                    if ("payer-action".equals(link.path("rel").asString("")) || "approve".equals(link.path("rel").asString(""))) {
                        approvalUrl = link.path("href").asString("");
                        break;
                    }
                }
            } catch (IOException | RuntimeException ex) {
                log.warn("Không tạo được order PayPal: {}", ex.getMessage());
                throw gatewayError();
            }
            if (isBlank(paypalOrderId) || isBlank(approvalUrl)) {
                log.warn("PayPal không trả về order id hoặc link phê duyệt cho giao dịch {}", maGiaoDich);
                throw gatewayError();
            }
        }

        ThanhToan thanhToan = new ThanhToan(
                maGiaoDich,
                datCho,
                PhuongThucThanhToan.PAYPAL,
                datCho.getTongGiaBan(),
                TrangThaiThanhToan.CHO_XU_LY
        );
        thanhToan.setGhiChu(ghiKemBaoGia("Khởi tạo thanh toán PayPal" + (simulate ? " mô phỏng" : ""), usdAmount));
        thanhToan.setMaGiaoDichDoiTac(paypalOrderId);
        thanhToanRepository.save(thanhToan);

        return new PaymentUrlResponse(
                approvalUrl,
                maGiaoDich,
                datCho.getId(),
                datCho.getMaDatCho(),
                datCho.getTongGiaBan(),
                usdAmount,
                PhuongThucThanhToan.PAYPAL
        );
    }

    @Transactional
    public void prepareCapture(String orderId) {
        ThanhToan payment = lockPayment(orderId);
        DatChoService.kiemTraChuDon(payment.getDatCho());
        if (payment.getTrangThai() != TrangThaiThanhToan.CHO_XU_LY
                || DoiSoatThanhToanService.choXacNhanPayPal(payment)
                || isSimulatedOrderId(isBlank(payment.getMaGiaoDichDoiTac()) ? orderId : payment.getMaGiaoDichDoiTac())) {
            return;
        }
        kiemTraTruocKhiCapture(payment);
        payment.setGhiChu(ghiKemBaoGia(DoiSoatThanhToanService.PAYPAL_CAPTURE_PENDING
                + " Chờ xác nhận kết quả capture", baoGiaUsd(payment)));
    }

    @Transactional
    public PaymentCallbackResponse captureOrder(String orderId) {
        ThanhToan thanhToan = lockPayment(orderId);
        DatCho datCho = thanhToan.getDatCho();

        // Idempotency: nếu đã thành công rồi thì trả về luôn
        if (thanhToan.getTrangThai() == TrangThaiThanhToan.THANH_CONG) {
            return DoiSoatThanhToanService.toResponse(thanhToan, "Giao dịch PayPal đã hoàn tất trước đó");
        }
        if (thanhToan.getTrangThai() != TrangThaiThanhToan.CHO_XU_LY) {
            return DoiSoatThanhToanService.toResponse(thanhToan, "Giao dịch PayPal không còn chờ thanh toán.");
        }

        PaymentProperties.PayPalProperties ppConfig = paymentProperties.getPaypal();
        BigDecimal expectedUsd = baoGiaUsd(thanhToan);
        boolean isSuccess;
        String captureId = orderId;
        // Luôn gọi PayPal bằng order id đã lưu, kể cả khi FE gửi mã giao dịch nội bộ.
        String paypalOrderId = !isBlank(thanhToan.getMaGiaoDichDoiTac()) ? thanhToan.getMaGiaoDichDoiTac() : orderId;

        if (isSimulatedOrderId(paypalOrderId)) {
            kiemTraTruocKhiCapture(thanhToan);
            isSuccess = ppConfig.isSimulationEnabled();
            if (isSuccess) {
                captureId = "SIM-CAP-" + thanhToan.getMaGiaoDich();
            }
        } else {
            if (!DoiSoatThanhToanService.choXacNhanPayPal(thanhToan)) {
                return pendingResponse(thanhToan);
            }
            if (isBlank(ppConfig.getClientId()) || isBlank(ppConfig.getClientSecret())) {
                throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_GATEWAY_NOT_CONFIGURED",
                        "Cổng thanh toán PayPal chưa được cấu hình");
            }
            JsonNode captureResponse;
            String accessToken;
            try {
                accessToken = getAccessToken(ppConfig);
            } catch (IOException | RuntimeException ex) {
                log.warn("Không lấy được access token PayPal: {}", ex.getMessage());
                throw gatewayError();
            }
            boolean captureAttempted = false;
            try {
                captureResponse = callGetOrderApi(ppConfig, accessToken, paypalOrderId);
                JsonNode unit = captureResponse.path("purchase_units").path(0);
                if ("APPROVED".equals(captureResponse.path("status").asString(""))
                        && unit.path("payments").path("captures").isEmpty()) {
                    try {
                        giuChoService.kiemTraConHan(datCho);
                        kiemTraTruocKhiCapture(thanhToan);
                    } catch (BusinessException exception) {
                        DoiSoatThanhToanService.danhDauChoDoiSoat(thanhToan, paypalOrderId,
                                ghiKemBaoGia("PayPal đã được duyệt và chưa có capture. " + exception.getMessage(), expectedUsd));
                        return pendingResponse(thanhToan);
                    }
                    if (!thanhToan.getMaGiaoDich().equals(unit.path("reference_id").asString(""))
                            || !duSoTienUsd(unit.path("amount"), expectedUsd)) {
                        DoiSoatThanhToanService.danhDauChoDoiSoat(thanhToan, paypalOrderId,
                                ghiKemBaoGia("Chưa thu tiền. Đơn PayPal không khớp mã giao dịch hoặc báo giá đã lưu.", expectedUsd));
                        return pendingResponse(thanhToan);
                    }
                    captureAttempted = true;
                    captureResponse = captureOrFetchCapturedOrder(ppConfig, accessToken, paypalOrderId);
                }
            } catch (PayPalApiException ex) {
                if (!captureAttempted || !ex.isOrderRejected()) {
                    log.warn("PayPal trả lỗi HTTP {} khi capture order {}", ex.getStatusCode(), paypalOrderId);
                    return pendingResponse(thanhToan);
                }
                // PayPal từ chối order (chưa được khách phê duyệt, không tồn tại...): chắc chắn chưa thu tiền.
                captureResponse = null;
                thanhToan.setGhiChu("PayPal từ chối capture: " + ex.getIssue());
            } catch (IOException | RuntimeException ex) {
                // Không biết chắc PayPal đã thu tiền hay chưa: giữ CHO_XU_LY để có thể xác nhận lại.
                log.warn("Không xác minh được capture PayPal cho order {}: {}", paypalOrderId, ex.getMessage());
                return pendingResponse(thanhToan);
            }

            if (captureResponse == null) {
                isSuccess = false;
            } else {
                JsonNode purchaseUnit = captureResponse.path("purchase_units").path(0);
                JsonNode captures = purchaseUnit.path("payments").path("captures");
                JsonNode capture = captures.path(0);
                String orderStatus = captureResponse.path("status").asString("");
                String captureStatus = capture.path("status").asString("");
                captureId = capture.path("id").asString(paypalOrderId);

                if ("COMPLETED".equals(captureStatus)) {
                    JsonNode amount = capture.path("amount");
                    if (!"COMPLETED".equals(orderStatus) || captures.size() != 1
                            || !thanhToan.getMaGiaoDich().equals(purchaseUnit.path("reference_id").asString(""))
                            || !duSoTienUsd(amount, expectedUsd)) {
                        String reported = amount.path("value").asString("?") + " " + amount.path("currency_code").asString("?");
                        String expected = expectedUsd == null ? "không có báo giá lưu" : expectedUsd.toPlainString() + " USD";
                        DoiSoatThanhToanService.ghiNhanTienBatThuong(thanhToan, paypalOrderId,
                                "Capture " + captureId + " báo đã thu " + reported + ". Dự kiến " + expected
                                        + ". Cần kiểm tra số tiền và thông tin giao dịch.");
                        return DoiSoatThanhToanService.toResponse(thanhToan, "Giao dịch PayPal cần đối soát");
                    }
                    isSuccess = true;
                } else {
                    isSuccess = false;
                }
                if (capture.isMissingNode() && switch (orderStatus) {
                    case "CREATED", "SAVED", "PAYER_ACTION_REQUIRED" -> true;
                    default -> false;
                }) {
                    thanhToan.setTrangThai(TrangThaiThanhToan.THAT_BAI);
                    thanhToan.setGhiChu("PayPal xác nhận đơn chưa được người mua phê duyệt");
                    thanhToan.setThoiGianThanhToan(LocalDateTime.now());
                    return DoiSoatThanhToanService.toResponse(thanhToan,
                            "Bạn chưa phê duyệt thanh toán trên PayPal. Vui lòng tạo giao dịch mới nếu muốn tiếp tục.");
                }
                if ("PENDING".equalsIgnoreCase(captureStatus)
                        || (captureStatus.isBlank() && !"VOIDED".equalsIgnoreCase(orderStatus))) {
                    return pendingResponse(thanhToan);
                }
            }
        }

        if (isSuccess) {
            DoiSoatThanhToanService.ghiNhanTienDaThu(thanhToan, veMayBayRepository.findAllForUpdate(datCho.getId()),
                    paypalOrderId, ghiKemBaoGia("PayPal thanh toán thành công. Capture ID: " + captureId, expectedUsd));
            return DoiSoatThanhToanService.toResponse(thanhToan, "Thanh toán qua PayPal thành công");
        } else {
            thanhToan.setTrangThai(TrangThaiThanhToan.THAT_BAI);
            if (thanhToan.getGhiChu() == null || !thanhToan.getGhiChu().startsWith("PayPal từ chối capture")) {
                thanhToan.setGhiChu("PayPal không xác nhận giao dịch thành công");
            }
            thanhToan.setThoiGianThanhToan(LocalDateTime.now());
            thanhToanRepository.save(thanhToan);

            return new PaymentCallbackResponse(
                    thanhToan.getMaGiaoDich(),
                    datCho.getMaDatCho(),
                    thanhToan.getSoTien(),
                    PhuongThucThanhToan.PAYPAL,
                    TrangThaiThanhToan.THAT_BAI,
                    captureId,
                    "Giao dịch PayPal thất bại",
                    thanhToan.getThoiGianThanhToan()
            );
        }
    }

    private ThanhToan lockPayment(String orderId) {
        if (isBlank(orderId)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "MISSING_ORDER_ID", "Mã đơn hàng PayPal không được để trống");
        }
        var reference = thanhToanRepository.findPayPalReferenceByMaDoiTac(orderId)
                .or(() -> thanhToanRepository.findReferenceByMaGiaoDich(orderId))
                .orElseThrow(PayPalService::paymentNotFound);
        datChoRepository.findForUpdate(reference.getDatChoId()).orElseThrow(PayPalService::paymentNotFound);
        return thanhToanRepository.findForUpdate(reference.getId())
                .filter(payment -> payment.getPhuongThuc() == PhuongThucThanhToan.PAYPAL)
                .orElseThrow(PayPalService::paymentNotFound);
    }

    private void kiemTraTruocKhiCapture(ThanhToan payment) {
        DatCho booking = payment.getDatCho();
        if (booking.getTrangThai() == TrangThaiDatCho.DA_HUY) {
            throw new BusinessException(HttpStatus.CONFLICT, "BOOKING_CANCELLED", "Đơn đặt chỗ đã bị hủy");
        }
        if (booking.getTrangThai() == TrangThaiDatCho.DA_THANH_TOAN) {
            throw new BusinessException(HttpStatus.CONFLICT, "ALREADY_PAID", "Đơn đặt chỗ đã được thanh toán");
        }
        if (payment.getSoTien().compareTo(booking.getTongGiaBan()) != 0) {
            throw new BusinessException(HttpStatus.CONFLICT, "BOOKING_AMOUNT_CHANGED",
                    "Tổng tiền đơn đã thay đổi. Vui lòng tạo giao dịch mới.");
        }
        if (thanhToanRepository.findBlockingPayments(booking.getId()).stream()
                .anyMatch(other -> !other.getMaGiaoDich().equals(payment.getMaGiaoDich()))) {
            throw DoiSoatThanhToanService.paymentInProgress();
        }
        if (!DoiSoatThanhToanService.choXacNhanPayPal(payment)) {
            giuChoService.kiemTraConHan(booking);
        }
        List<VeMayBay> tickets = veMayBayRepository.findAllForUpdate(booking.getId());
        giuChoService.kiemTraChuyenBayConMo(tickets);
        VeMayBayService.kiemTraTongTienSauHuy(booking, tickets);
    }

    private static PaymentCallbackResponse pendingResponse(ThanhToan payment) {
        return DoiSoatThanhToanService.toResponse(payment, "PayPal đang xử lý giao dịch, vui lòng kiểm tra lại sau");
    }

    private static String ghiKemBaoGia(String note, BigDecimal usd) {
        return usd == null ? note : note + " [PAYPAL_USD=" + usd.toPlainString() + "]";
    }

    private static BigDecimal baoGiaUsd(ThanhToan payment) {
        if (payment.getGhiChu() == null) {
            return null;
        }
        var quote = USD_QUOTE.matcher(payment.getGhiChu());
        return quote.find() ? new BigDecimal(quote.group(1)) : null;
    }

    private static boolean duSoTienUsd(JsonNode amount, BigDecimal expectedUsd) {
        if (expectedUsd == null || !"USD".equals(amount.path("currency_code").asString(""))) {
            return false;
        }
        try {
            return expectedUsd.compareTo(new BigDecimal(amount.path("value").asString(""))) == 0;
        } catch (NumberFormatException exception) {
            return false;
        }
    }

    private String getAccessToken(PaymentProperties.PayPalProperties config) throws IOException {
        URI uri = URI.create(config.getBaseUrl() + "/v1/oauth2/token");
        HttpURLConnection conn = (HttpURLConnection) uri.toURL().openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(5000);
        conn.setReadTimeout(5000);
        conn.setDoOutput(true);

        String auth = config.getClientId() + ":" + config.getClientSecret();
        String encodedAuth = Base64.getEncoder().encodeToString(auth.getBytes(StandardCharsets.UTF_8));
        conn.setRequestProperty("Authorization", "Basic " + encodedAuth);
        conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");

        try (OutputStream os = conn.getOutputStream()) {
            os.write("grant_type=client_credentials".getBytes(StandardCharsets.UTF_8));
        }

        String accessToken = readJson(conn).path("access_token").asString("");
        if (accessToken.isBlank()) {
            throw new IOException("PayPal không trả về access token");
        }
        return accessToken;
    }

    private JsonNode callCreateOrderApi(PaymentProperties.PayPalProperties config, String token,
                                        String maGiaoDich, BigDecimal usdAmount,
                                        String returnUrl, String cancelUrl) throws IOException {
        URI uri = URI.create(config.getBaseUrl() + "/v2/checkout/orders");
        HttpURLConnection conn = (HttpURLConnection) uri.toURL().openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(5000);
        conn.setReadTimeout(5000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Authorization", "Bearer " + token);
        conn.setRequestProperty("Content-Type", "application/json");

        String payload = String.format(Locale.US, """
                {
                  "intent": "CAPTURE",
                  "purchase_units": [
                    {
                      "reference_id": "%s",
                      "amount": {
                        "currency_code": "USD",
                        "value": "%.2f"
                      }
                    }
                  ],
                  "application_context": {
                    "return_url": "%s",
                    "cancel_url": "%s"
                  }
                }
                """, maGiaoDich, usdAmount, returnUrl, cancelUrl);

        try (OutputStream os = conn.getOutputStream()) {
            os.write(payload.getBytes(StandardCharsets.UTF_8));
        }

        return readJson(conn);
    }

    /**
     * Capture order; nếu PayPal báo order đã được capture trước đó (ví dụ lần gọi trước bị timeout)
     * thì đọc lại order để lấy trạng thái capture thật.
     */
    private JsonNode captureOrFetchCapturedOrder(PaymentProperties.PayPalProperties config, String token,
                                                 String orderId) throws IOException {
        try {
            return callCaptureApi(config, token, orderId);
        } catch (PayPalApiException ex) {
            if (ex.getStatusCode() == 422 && "ORDER_ALREADY_CAPTURED".equals(ex.getIssue())) {
                return callGetOrderApi(config, token, orderId);
            }
            throw ex;
        }
    }

    private JsonNode callCaptureApi(PaymentProperties.PayPalProperties config, String token, String orderId) throws IOException {
        URI uri = URI.create(config.getBaseUrl() + "/v2/checkout/orders/"
                + URLEncoder.encode(orderId, StandardCharsets.UTF_8) + "/capture");
        HttpURLConnection conn = (HttpURLConnection) uri.toURL().openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(5000);
        conn.setReadTimeout(5000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Authorization", "Bearer " + token);
        conn.setRequestProperty("Content-Type", "application/json");
        // Header giúp PayPal trả kết quả cũ thay vì capture lần hai khi gọi lại cùng order.
        conn.setRequestProperty("PayPal-Request-Id", "capture-" + orderId);
        conn.setRequestProperty("Prefer", "return=representation");

        try (OutputStream os = conn.getOutputStream()) {
            os.write("{}".getBytes(StandardCharsets.UTF_8));
        }

        return readJson(conn);
    }

    private JsonNode callGetOrderApi(PaymentProperties.PayPalProperties config, String token, String orderId) throws IOException {
        URI uri = URI.create(config.getBaseUrl() + "/v2/checkout/orders/"
                + URLEncoder.encode(orderId, StandardCharsets.UTF_8));
        HttpURLConnection conn = (HttpURLConnection) uri.toURL().openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(5000);
        conn.setReadTimeout(5000);
        conn.setRequestProperty("Authorization", "Bearer " + token);

        return readJson(conn);
    }

    private JsonNode readJson(HttpURLConnection conn) throws IOException {
        int status = conn.getResponseCode();
        if (status >= 400) {
            String issue = "HTTP_" + status;
            try (InputStream errorStream = conn.getErrorStream()) {
                if (errorStream != null) {
                    JsonNode error = objectMapper.readTree(errorStream);
                    issue = error.path("details").path(0).path("issue").asString(error.path("name").asString(issue));
                }
            } catch (IOException | JacksonException ignored) {
                // Giữ mã HTTP làm issue khi body lỗi không phải JSON.
            }
            throw new PayPalApiException(status, issue);
        }
        try (InputStream body = conn.getInputStream()) {
            return objectMapper.readTree(body);
        }
    }

    private static boolean isSimulatedOrderId(String orderId) {
        return orderId.startsWith(SIMULATED_ORDER_PREFIX) || orderId.startsWith(LEGACY_SIMULATED_ORDER_PREFIX);
    }

    private static ResourceNotFoundException paymentNotFound() {
        return new ResourceNotFoundException("PAYMENT_NOT_FOUND", "Không tìm thấy giao dịch thanh toán PayPal.");
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static BusinessException gatewayError() {
        return new BusinessException(HttpStatus.BAD_GATEWAY, "PAYMENT_GATEWAY_ERROR",
                "Không xác nhận được giao dịch với PayPal, vui lòng thử lại sau");
    }

    /** Lỗi HTTP do PayPal trả về, kèm mã issue trong body lỗi. */
    private static final class PayPalApiException extends IOException {
        private final int statusCode;
        private final String issue;

        private PayPalApiException(int statusCode, String issue) {
            super("PayPal HTTP " + statusCode + ": " + issue);
            this.statusCode = statusCode;
            this.issue = issue;
        }

        int getStatusCode() {
            return statusCode;
        }

        String getIssue() {
            return issue;
        }

        /** Chỉ kết thúc giao dịch khi PayPal xác nhận lý do từ chối cụ thể. */
        boolean isOrderRejected() {
            return statusCode == 422 && switch (issue) {
                case "INSTRUMENT_DECLINED", "PAYER_CANNOT_PAY", "ORDER_EXPIRED", "ORDER_NOT_APPROVED" -> true;
                default -> false;
            };
        }
    }
}
