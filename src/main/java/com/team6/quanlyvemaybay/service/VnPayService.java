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
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class VnPayService {
    private static final DateTimeFormatter VNP_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    static final ZoneId VNP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    static final int PAYMENT_VALID_MINUTES = 15;
    private static final String SIMULATION_PREFIX = "VNPSIM";

    private final PaymentProperties paymentProperties;
    private final ThanhToanRepository thanhToanRepository;
    private final DatChoRepository datChoRepository;
    private final VeMayBayRepository veMayBayRepository;
    private final GiuChoService giuChoService;

    public VnPayService(PaymentProperties paymentProperties,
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
    public PaymentUrlResponse createPaymentUrl(DatCho datCho, String bankCode, String clientIp, String customReturnUrl) {
        if (datCho.getTrangThai() == TrangThaiDatCho.DA_THANH_TOAN) {
            throw new BusinessException(HttpStatus.CONFLICT, "ALREADY_PAID", "Đơn đặt chỗ này đã được thanh toán");
        }
        if (datCho.getTrangThai() == TrangThaiDatCho.DA_HUY) {
            throw new BusinessException(HttpStatus.CONFLICT, "BOOKING_CANCELLED", "Đơn đặt chỗ này đã bị hủy");
        }

        PaymentProperties.VnPayProperties config = paymentProperties.getVnpay();
        boolean simulate = config.isSimulationEnabled();
        String secret = requireSecret();
        if (!simulate) {
            requireMerchant();
        }
        LocalDateTime now = LocalDateTime.now(VNP_ZONE).withNano(0);
        List<ThanhToan> blocking = thanhToanRepository.findBlockingPayments(datCho.getId());
        ThanhToan current = blocking.isEmpty() ? null : blocking.getFirst();
        if (current != null && (blocking.size() != 1 || simulate
                || current.getPhuongThuc() != PhuongThucThanhToan.VNPAY
                || current.getTrangThai() != TrangThaiThanhToan.CHO_XU_LY
                || DoiSoatThanhToanService.canDoiSoat(current)
                || !current.getThoiGianThanhToan().plusMinutes(PAYMENT_VALID_MINUTES).isAfter(now)
                || current.getSoTien().compareTo(datCho.getTongGiaBan()) != 0)) {
            throw DoiSoatThanhToanService.paymentInProgress();
        }
        String reference = current != null ? current.getMaGiaoDich() : (simulate ? SIMULATION_PREFIX : "VNP")
                + UUID.randomUUID().toString().replace("-", "");
        String returnUrl = StringUtils.hasText(customReturnUrl) ? customReturnUrl : config.getReturnUrl();

        String paymentUrl;
        if (simulate) {
            // Mã mô phỏng riêng của ứng dụng không dùng được để xác nhận IPN từ VNPay.
            String separator = returnUrl.contains("?") ? "&" : "?";
            paymentUrl = returnUrl + separator + "vnp_TxnRef=" + reference
                    + "&vnp_SimToken=" + simulationToken(secret, reference);
        } else {
            LocalDateTime created = current == null ? now : current.getThoiGianThanhToan();
            Map<String, String> params = new HashMap<>();
            params.put("vnp_Version", "2.1.0");
            params.put("vnp_Command", "pay");
            params.put("vnp_TmnCode", config.getTmnCode());
            params.put("vnp_Amount", datCho.getTongGiaBan().movePointRight(2).toBigIntegerExact().toString());
            params.put("vnp_CurrCode", "VND");
            params.put("vnp_TxnRef", reference);
            params.put("vnp_OrderInfo", "Thanh toan ve may bay " + datCho.getMaDatCho());
            params.put("vnp_OrderType", "other");
            params.put("vnp_Locale", "vn");
            params.put("vnp_ReturnUrl", returnUrl);
            params.put("vnp_IpAddr", StringUtils.hasText(clientIp) ? clientIp : "127.0.0.1");
            params.put("vnp_CreateDate", created.format(VNP_DATE_FORMAT));
            params.put("vnp_ExpireDate", created.plusMinutes(PAYMENT_VALID_MINUTES).format(VNP_DATE_FORMAT));
            if (StringUtils.hasText(bankCode)) {
                params.put("vnp_BankCode", bankCode.trim().toUpperCase(Locale.ROOT));
            }
            String query = encodeParams(params);
            paymentUrl = config.getPayUrl() + "?" + query + "&vnp_SecureHash=" + hmacSHA512(secret, query);
        }

        if (current == null) {
            ThanhToan payment = new ThanhToan(reference, datCho, PhuongThucThanhToan.VNPAY,
                    datCho.getTongGiaBan(), TrangThaiThanhToan.CHO_XU_LY);
            payment.setThoiGianThanhToan(now);
            payment.setGhiChu(simulate ? "Giao dịch VNPay mô phỏng" : "Khởi tạo thanh toán VNPay");
            thanhToanRepository.save(payment);
        }
        return new PaymentUrlResponse(paymentUrl, reference, datCho.getId(), datCho.getMaDatCho(),
                datCho.getTongGiaBan(), null, PhuongThucThanhToan.VNPAY);
    }

    @Transactional(readOnly = true)
    public PaymentCallbackResponse handleCallback(Map<String, String> params) {
        String reference = params.getOrDefault("vnp_TxnRef", "");
        if (reference.startsWith(SIMULATION_PREFIX)) {
            verifySimulation(reference, params);
            ThanhToan payment = findVnPayPayment(reference);
            DatChoService.kiemTraChuDon(payment.getDatCho());
            return toResponse(payment);
        }

        verifyGatewaySignature(params);
        ThanhToan payment = findVnPayPayment(reference);
        verifyAmount(payment, params.get("vnp_Amount"));
        return toResponse(payment);
    }

    @Transactional
    public PaymentCallbackResponse confirmSimulation(Map<String, String> params) {
        String reference = params.getOrDefault("vnp_TxnRef", "");
        verifySimulation(reference, params);
        ThanhToan payment = lockPayment(reference);
        DatCho booking = payment.getDatCho();
        DatChoService.kiemTraChuDon(booking);
        if (payment.getTrangThai() == TrangThaiThanhToan.CHO_XU_LY) {
            if (booking.getTrangThai() != TrangThaiDatCho.CHO_THANH_TOAN) {
                throw new BusinessException(HttpStatus.CONFLICT, "BOOKING_NOT_PAYABLE",
                        "Đơn đặt chỗ không còn chờ thanh toán.");
            }
            giuChoService.kiemTraConHan(booking);
            if (!thanhToanRepository.findBlockingPayments(booking.getId()).isEmpty()) {
                throw DoiSoatThanhToanService.paymentInProgress();
            }
            List<VeMayBay> tickets = veMayBayRepository.findAllForUpdate(booking.getId());
            giuChoService.kiemTraChuyenBayConMo(tickets);
            VeMayBayService.kiemTraTongTienSauHuy(booking, tickets);
            DoiSoatThanhToanService.ghiNhanTienDaThu(payment, tickets, "SIM-" + reference,
                    "Thanh toán VNPay mô phỏng thành công");
        }
        return toResponse(payment);
    }

    private ThanhToan findVnPayPayment(String reference) {
        return thanhToanRepository.findByMaGiaoDich(reference)
                .filter(t -> t.getPhuongThuc() == PhuongThucThanhToan.VNPAY)
                .orElseThrow(VnPayService::paymentNotFound);
    }

    private void verifySimulation(String reference, Map<String, String> params) {
        if (!reference.startsWith(SIMULATION_PREFIX) || !paymentProperties.getVnpay().isSimulationEnabled()
                || !signatureMatches(simulationToken(requireSecret(), reference), params.get("vnp_SimToken"))) {
            throw invalidSignature();
        }
    }

    @Transactional
    public void handleIpn(Map<String, String> params) {
        verifyGatewaySignature(params);
        String reference = params.getOrDefault("vnp_TxnRef", "");
        if (reference.startsWith(SIMULATION_PREFIX)) {
            throw invalidSignature();
        }
        ThanhToan payment = lockPayment(reference);
        String responseCode = params.get("vnp_ResponseCode");
        String transactionStatus = params.get("vnp_TransactionStatus");
        if (!StringUtils.hasText(responseCode) || !StringUtils.hasText(transactionStatus)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "MISSING_PAYMENT_STATUS", "Thiếu trạng thái giao dịch VNPay.");
        }

        String partnerId = params.get("vnp_TransactionNo");
        if ("04".equals(transactionStatus) || "07".equals(transactionStatus) || "07".equals(responseCode)) {
            danhDauBatThuong(payment, partnerId, "04".equals(transactionStatus) ? "04" : "07");
            return;
        }

        verifyAmount(payment, params.get("vnp_Amount"));
        boolean paid = "00".equals(responseCode) && "00".equals(transactionStatus);
        if (payment.getTrangThai() != TrangThaiThanhToan.CHO_XU_LY
                && !(paid && payment.getTrangThai() == TrangThaiThanhToan.THAT_BAI)) {
            throw new BusinessException(HttpStatus.CONFLICT, "PAYMENT_ALREADY_RECORDED",
                    "Kết quả giao dịch đã được ghi nhận.");
        }
        if (paid || "02".equals(transactionStatus)) {
            recordResult(payment, paid, partnerId, paid ? "Thanh toán qua VNPay thành công"
                    : "Thanh toán VNPay không thành công (mã " + responseCode + ")");
        }
    }

    @Transactional
    public void reconcile(String reference, VnPayQueryClient.Result outcome) {
        ThanhToan payment = lockPayment(reference);
        if (outcome.outcome() == VnPayQueryClient.Outcome.REVIEW) {
            danhDauBatThuong(payment, outcome.partnerId(), outcome.reviewCode());
            return;
        }
        if (outcome.outcome() == VnPayQueryClient.Outcome.NOT_FOUND && DoiSoatThanhToanService.canDoiSoat(payment)) {
            // Kết quả không tìm thấy không đủ để bỏ dấu của một giao dịch đã báo bất thường.
            return;
        }
        boolean paid = outcome.outcome() == VnPayQueryClient.Outcome.PAID;
        if (paid) {
            verifyAmount(payment, outcome.amount());
        }
        if (payment.getTrangThai() == TrangThaiThanhToan.CHO_XU_LY
                || (paid && payment.getTrangThai() == TrangThaiThanhToan.THAT_BAI)) {
            recordResult(payment, paid, outcome.partnerId(), paid
                    ? "Đã xác nhận khoản thu bằng truy vấn VNPay"
                    : "VNPay xác nhận giao dịch đã hết hạn hoặc thất bại");
        }
    }

    private static void danhDauBatThuong(ThanhToan payment, String partnerId, String code) {
        String reason = "04".equals(code) ? "VNPay báo giao dịch đảo (04)."
                : "VNPay báo giao dịch cần kiểm tra bất thường (07).";
        if (payment.getTrangThai() == TrangThaiThanhToan.DA_HOAN_TIEN
                || DoiSoatThanhToanService.daDongCaVoiLyDo(payment, partnerId, reason)) {
            return;
        }
        if (payment.getTrangThai() == TrangThaiThanhToan.THAT_BAI) {
            payment.setTrangThai(TrangThaiThanhToan.CHO_XU_LY);
        }
        DoiSoatThanhToanService.danhDauChoDoiSoat(payment, partnerId, reason);
    }

    private ThanhToan lockPayment(String reference) {
        var ids = thanhToanRepository.findReferenceByMaGiaoDich(reference).orElseThrow(VnPayService::paymentNotFound);
        datChoRepository.findForUpdate(ids.getDatChoId()).orElseThrow(VnPayService::paymentNotFound);
        return thanhToanRepository.findForUpdate(ids.getId())
                .filter(t -> t.getPhuongThuc() == PhuongThucThanhToan.VNPAY)
                .orElseThrow(VnPayService::paymentNotFound);
    }

    private void recordResult(ThanhToan payment, boolean paid, String partnerReference, String message) {
        DatCho booking = payment.getDatCho();
        if (paid) {
            DoiSoatThanhToanService.ghiNhanTienDaThu(payment, veMayBayRepository.findAllForUpdate(booking.getId()),
                    partnerReference, message);
            return;
        }

        if (DoiSoatThanhToanService.canDoiSoat(payment) && DoiSoatThanhToanService.daTungDongCa(payment)) {
            return;
        }

        payment.setTrangThai(TrangThaiThanhToan.THAT_BAI);
        payment.setMaGiaoDichDoiTac(partnerReference);
        payment.setGhiChu(message);
        payment.setThoiGianThanhToan(LocalDateTime.now());
    }

    private void verifyGatewaySignature(Map<String, String> params) {
        Map<String, String> signedFields = new HashMap<>(params);
        String signature = signedFields.remove("vnp_SecureHash");
        signedFields.remove("vnp_SecureHashType");
        if (!signatureMatches(hmacSHA512(requireSecret(), encodeParams(signedFields)), signature)
                || !requireMerchant().equals(params.get("vnp_TmnCode"))) {
            throw invalidSignature();
        }
    }

    private static void verifyAmount(ThanhToan payment, String amount) {
        try {
            if (StringUtils.hasText(amount)
                    && payment.getSoTien().movePointRight(2).compareTo(BigDecimal.valueOf(Long.parseLong(amount))) == 0) {
                return;
            }
        } catch (NumberFormatException ignored) {
        }
        throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_AMOUNT", "Số tiền VNPay không khớp với giao dịch gốc.");
    }

    private String requireSecret() {
        String secret = paymentProperties.getVnpay().getHashSecret();
        if (!StringUtils.hasText(secret)) {
            throw gatewayNotConfigured();
        }
        return secret;
    }

    private String requireMerchant() {
        String merchant = paymentProperties.getVnpay().getTmnCode();
        if (!StringUtils.hasText(merchant) || "DTUTEAM6".equalsIgnoreCase(merchant)) {
            throw gatewayNotConfigured();
        }
        return merchant;
    }

    private static BusinessException gatewayNotConfigured() {
        return new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_GATEWAY_NOT_CONFIGURED",
                "Cổng thanh toán VNPay chưa được cấu hình.");
    }

    private static ResourceNotFoundException paymentNotFound() {
        return new ResourceNotFoundException("PAYMENT_NOT_FOUND", "Không tìm thấy giao dịch VNPay.");
    }

    private static BusinessException invalidSignature() {
        return new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_CHECKSUM", "Không xác thực được kết quả VNPay.");
    }

    private static PaymentCallbackResponse toResponse(ThanhToan payment) {
        String message = switch (payment.getTrangThai()) {
            case CHO_XU_LY -> "VNPay đang xác nhận giao dịch. Vui lòng kiểm tra lại sau.";
            case THANH_CONG -> "Thanh toán qua VNPay thành công";
            default -> "Giao dịch VNPay không thành công";
        };
        return DoiSoatThanhToanService.toResponse(payment, message);
    }

    private static String encodeParams(Map<String, String> params) {
        return params.entrySet().stream()
                .filter(entry -> StringUtils.hasText(entry.getValue()))
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> entry.getKey() + "=" + URLEncoder.encode(entry.getValue(), StandardCharsets.US_ASCII))
                .collect(Collectors.joining("&"));
    }

    private static String simulationToken(String key, String reference) {
        return hmacSHA512(key, "vn-pay-simulation:" + reference);
    }

    private static boolean signatureMatches(String expected, String actual) {
        return actual != null && MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII),
                actual.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.US_ASCII));
    }

    public static String hmacSHA512(String key, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA512");
            mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.GeneralSecurityException ex) {
            throw new IllegalStateException("Lỗi khi tính toán HMAC-SHA512", ex);
        }
    }
}
