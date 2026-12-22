package com.team6.quanlyvemaybay.service;

import com.team6.quanlyvemaybay.config.PaymentProperties;
import com.team6.quanlyvemaybay.dto.payment.CloseReconciliationRequest;
import com.team6.quanlyvemaybay.dto.payment.PaymentUrlResponse;
import com.team6.quanlyvemaybay.entity.DatCho;
import com.team6.quanlyvemaybay.entity.ThanhToan;
import com.team6.quanlyvemaybay.entity.VeMayBay;
import com.team6.quanlyvemaybay.entity.enums.PhuongThucThanhToan;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiDatCho;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiThanhToan;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiVe;
import com.team6.quanlyvemaybay.exception.BusinessException;
import com.team6.quanlyvemaybay.repository.DatChoRepository;
import com.team6.quanlyvemaybay.repository.ThanhToanRepository;
import com.team6.quanlyvemaybay.repository.ThanhToanRepository.PaymentReference;
import com.team6.quanlyvemaybay.repository.VeMayBayRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;

@ExtendWith(MockitoExtension.class)
class VnPayServiceTest {
    private static final String TEST_SECRET = "vn-pay-test-key";
    private static final String MERCHANT = "MERCHANT";
    private static final String REFERENCE = "VNP-TEST";
    private final PaymentProperties properties = new PaymentProperties();

    @Mock private ThanhToanRepository payments;
    @Mock private DatChoRepository bookings;
    @Mock private VeMayBayRepository tickets;
    @Mock private GiuChoService giuChoService;
    private VnPayService service;

    @BeforeEach
    void setUp() {
        properties.getVnpay().setHashSecret(TEST_SECRET);
        properties.getVnpay().setTmnCode(MERCHANT);
        service = new VnPayService(properties, payments, bookings, tickets, giuChoService);
    }

    @Test
    void khongTuBatMoPhongKhiDungMaMerchantMau() {
        properties.getVnpay().setTmnCode("DTUTEAM6");

        assertThatThrownBy(() -> service.createPaymentUrl(booking(), null, null, null))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getCode()).isEqualTo("PAYMENT_GATEWAY_NOT_CONFIGURED"));
        verifyNoInteractions(payments);
    }

    @Test
    void duongDanMoPhongCuKhongDungDuocSauKhiTatMoPhong() {
        properties.getVnpay().setSimulationEnabled(true);
        PaymentUrlResponse checkout = service.createPaymentUrl(booking(), null, null, "http://localhost/result");
        Map<String, String> query = new HashMap<>();
        for (String parameter : URI.create(checkout.paymentUrl()).getRawQuery().split("&")) {
            String[] pair = parameter.split("=", 2);
            query.put(pair[0], pair[1]);
        }
        properties.getVnpay().setSimulationEnabled(false);

        assertThatThrownBy(() -> service.handleCallback(query)).isInstanceOf(BusinessException.class);
        verifyNoInteractions(bookings, tickets);
    }

    @Test
    void moPhongKhongThanhToanChoDonHetHan() {
        properties.getVnpay().setSimulationEnabled(true);
        DatCho booking = booking();
        PaymentUrlResponse checkout = service.createPaymentUrl(booking, null, null, "http://localhost/result");
        String reference = checkout.maGiaoDich();
        ThanhToan payment = new ThanhToan(reference, booking, PhuongThucThanhToan.VNPAY,
                booking.getTongGiaBan(), TrangThaiThanhToan.CHO_XU_LY);
        when(payments.findByMaGiaoDich(reference)).thenReturn(Optional.of(payment));
        stubPaymentLock(booking, payment);
        doThrow(new BusinessException(org.springframework.http.HttpStatus.CONFLICT, "BOOKING_EXPIRED", "Đơn đã hết hạn"))
                .when(giuChoService).kiemTraConHan(booking);
        Map<String, String> query = new HashMap<>();
        for (String item : URI.create(checkout.paymentUrl()).getRawQuery().split("&")) {
            String[] pair = item.split("=", 2);
            query.put(pair[0], pair[1]);
        }

        Jwt jwt = Jwt.withTokenValue("test").header("alg", "none").subject("1").claim("role", "ADMIN").build();
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
        try {
            assertThat(service.handleCallback(query).trangThai()).isEqualTo(TrangThaiThanhToan.CHO_XU_LY);
            verifyNoInteractions(bookings, tickets);
            assertThatThrownBy(() -> service.confirmSimulation(query)).isInstanceOfSatisfying(BusinessException.class,
                    error -> assertThat(error.getCode()).isEqualTo("BOOKING_EXPIRED"));
        } finally {
            SecurityContextHolder.clearContext();
        }
        assertThat(payment.getTrangThai()).isEqualTo(TrangThaiThanhToan.CHO_XU_LY);
        verifyNoInteractions(tickets);
    }

    @Test
    void haiLanMoThanhToanDungCungMaVaKhongGiaHan() {
        DatCho booking = booking();
        ThanhToan payment = new ThanhToan(REFERENCE, booking, PhuongThucThanhToan.VNPAY,
                booking.getTongGiaBan(), TrangThaiThanhToan.CHO_XU_LY);
        payment.setThoiGianThanhToan(LocalDateTime.now(VnPayService.VNP_ZONE).minusMinutes(2));
        when(payments.findBlockingPayments(booking.getId())).thenReturn(List.of(payment));

        var first = service.createPaymentUrl(booking, null, "127.0.0.1", null);
        var second = service.createPaymentUrl(booking, null, "127.0.0.1", null);

        assertThat(first.maGiaoDich()).isEqualTo(REFERENCE);
        assertThat(second.paymentUrl()).isEqualTo(first.paymentUrl());
        verify(payments, never()).save(any());
    }

    @Test
    void khongMoGiaoDichMoiKhiLinkCuHetHanNhungChuaDoiSoat() {
        DatCho booking = booking();
        ThanhToan payment = new ThanhToan(REFERENCE, booking, PhuongThucThanhToan.VNPAY,
                booking.getTongGiaBan(), TrangThaiThanhToan.CHO_XU_LY);
        payment.setThoiGianThanhToan(LocalDateTime.now(VnPayService.VNP_ZONE).minusMinutes(16));
        when(payments.findBlockingPayments(booking.getId())).thenReturn(List.of(payment));

        assertThatThrownBy(() -> service.createPaymentUrl(booking, null, null, null))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getCode()).isEqualTo("PAYMENT_IN_PROGRESS"));
        verify(payments, never()).save(any());
    }

    @Test
    void ipnDenMuonSauHuyLuuKhoanDaThuDeDoiSoat() {
        DatCho booking = booking();
        booking.setTrangThai(TrangThaiDatCho.DA_HUY);
        ThanhToan payment = new ThanhToan(REFERENCE, booking, PhuongThucThanhToan.VNPAY,
                booking.getTongGiaBan(), TrangThaiThanhToan.THAT_BAI);
        stubPaymentLock(booking, payment);
        when(payments.findByMaGiaoDich(REFERENCE)).thenReturn(Optional.of(payment));
        Map<String, String> callback = signedResponse("00", "20000000");

        service.handleIpn(callback);

        assertThat(booking.getTrangThai()).isEqualTo(TrangThaiDatCho.DA_HUY);
        assertThat(payment.getTrangThai()).isEqualTo(TrangThaiThanhToan.THANH_CONG);
        assertThat(payment.getMaGiaoDichDoiTac()).isEqualTo("10001");
        assertThat(service.handleCallback(callback).canDoiSoat()).isTrue();
    }

    @Test
    void truyVanChiMoKhoaNeuKetQuaHetHanDaXacThuc() throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        String resultFields = String.join("|", "RESPONSE", "querydr", "91", "Not found", MERCHANT,
                REFERENCE, "", "", "", "", "", "", "", "", "");
        String proof = VnPayService.hmacSHA512(TEST_SECRET, resultFields);
        var reply = mapper.createObjectNode()
                .put("vnp_ResponseId", "RESPONSE")
                .put("vnp_Command", "querydr")
                .put("vnp_ResponseCode", "91")
                .put("vnp_Message", "Not found")
                .put("vnp_TmnCode", MERCHANT)
                .put("vnp_TxnRef", REFERENCE)
                .put("vnp_SecureHash", proof);

        assertThat(VnPayQueryClient.readVerifiedResult(reply, REFERENCE, MERCHANT, TEST_SECRET))
                .contains(new VnPayQueryClient.Result(VnPayQueryClient.Outcome.NOT_FOUND, null, null, null));
        reply.put("vnp_TxnRef", "VNP-OTHER");
        assertThatThrownBy(() -> VnPayQueryClient.readVerifiedResult(reply, REFERENCE, MERCHANT, TEST_SECRET))
                .isInstanceOf(IOException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"04", "07"})
    void ipnBatThuongDuocDuaVaoDoiSoatVaKhongTaoLinkMoi(String status) {
        DatCho booking = booking();
        ThanhToan payment = new ThanhToan(REFERENCE, booking, PhuongThucThanhToan.VNPAY,
                booking.getTongGiaBan(), TrangThaiThanhToan.CHO_XU_LY);
        stubPaymentLock(booking, payment);
        when(payments.findByMaGiaoDich(REFERENCE)).thenReturn(Optional.of(payment));
        when(payments.findBlockingPayments(booking.getId())).thenReturn(List.of(payment));
        Map<String, String> callback = signedResponse(status, "20000000");

        service.handleIpn(callback);
        service.reconcile(REFERENCE, new VnPayQueryClient.Result(VnPayQueryClient.Outcome.NOT_FOUND, null, null, null));

        assertThat(service.handleCallback(callback).canDoiSoat()).isTrue();
        assertThat(payment.getMaGiaoDichDoiTac()).isEqualTo("10001");
        assertThat(payment.getTrangThai()).isEqualTo(TrangThaiThanhToan.CHO_XU_LY);
        assertThat(booking.getTrangThai()).isEqualTo(TrangThaiDatCho.CHO_THANH_TOAN);
        assertThatThrownBy(() -> service.createPaymentUrl(booking, null, "127.0.0.1", null))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getCode()).isEqualTo("PAYMENT_IN_PROGRESS"));
        verifyNoInteractions(tickets);
    }

    @Test
    void truyVanGiaoDichDaoLuuDauDoiSoat() {
        DatCho booking = booking();
        ThanhToan payment = new ThanhToan(REFERENCE, booking, PhuongThucThanhToan.VNPAY,
                booking.getTongGiaBan(), TrangThaiThanhToan.CHO_XU_LY);
        stubPaymentLock(booking, payment);

        service.reconcile(REFERENCE, new VnPayQueryClient.Result(VnPayQueryClient.Outcome.REVIEW, null, "10001", "04"));

        assertThat(DoiSoatThanhToanService.canDoiSoat(payment)).isTrue();
        assertThat(payment.getGhiChu()).contains("giao dịch đảo");
        assertThat(payment.getTrangThai()).isEqualTo(TrangThaiThanhToan.CHO_XU_LY);
    }

    @Test
    void ketQuaVnPayLapLaiGiuCaDongVaKetQuaMoiMoLai() {
        DatCho booking = booking();
        ThanhToan payment = new ThanhToan(REFERENCE, booking, PhuongThucThanhToan.VNPAY,
                booking.getTongGiaBan(), TrangThaiThanhToan.CHO_XU_LY);
        stubPaymentLock(booking, payment);
        var original = new VnPayQueryClient.Result(VnPayQueryClient.Outcome.REVIEW, null, "10001", "04");
        service.reconcile(REFERENCE, original);
        var reconciliation = new DoiSoatThanhToanService(payments, bookings);
        var auth = UsernamePasswordAuthenticationToken.authenticated("admin", null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        SecurityContextHolder.getContext().setAuthentication(auth);
        try {
            reconciliation.dongCa(REFERENCE, new CloseReconciliationRequest(
                    CloseReconciliationRequest.KetQua.KHONG_THU_TIEN, "REVIEW-04", "Đã xác minh"));
        } finally {
            SecurityContextHolder.clearContext();
        }
        String ghiChuDongCa = payment.getGhiChu();

        service.reconcile(REFERENCE, original);
        service.handleIpn(signedResponse("04", "20000000"));

        assertThat(payment.getTrangThai()).isEqualTo(TrangThaiThanhToan.THAT_BAI);
        assertThat(payment.getGhiChu()).isEqualTo(ghiChuDongCa);
        assertThat(DoiSoatThanhToanService.canDoiSoat(payment)).isFalse();

        service.reconcile(REFERENCE, new VnPayQueryClient.Result(VnPayQueryClient.Outcome.REVIEW, null, "10001", "07"));

        assertThat(payment.getTrangThai()).isEqualTo(TrangThaiThanhToan.CHO_XU_LY);
        assertThat(payment.getGhiChu()).contains("REVIEW-04", "bất thường (07)");
        assertThat(DoiSoatThanhToanService.canDoiSoat(payment)).isTrue();
    }

    @Test
    void phanHoiMauThuanKhongXoaLichSuCaDaMoLai() {
        DatCho booking = booking();
        ThanhToan payment = new ThanhToan(REFERENCE, booking, PhuongThucThanhToan.VNPAY,
                booking.getTongGiaBan(), TrangThaiThanhToan.THAT_BAI);
        payment.setGhiChu("DA_DOI_SOAT: KHONG_THU_TIEN REVIEW-01\nCa đối soát đã được xác nhận.");
        stubPaymentLock(booking, payment);

        service.reconcile(REFERENCE, new VnPayQueryClient.Result(VnPayQueryClient.Outcome.REVIEW, null, "10001", "04"));
        service.reconcile(REFERENCE, new VnPayQueryClient.Result(VnPayQueryClient.Outcome.FAILED, null, "10001", null));

        assertThat(DoiSoatThanhToanService.canDoiSoat(payment)).isTrue();
        assertThat(payment.getTrangThai()).isEqualTo(TrangThaiThanhToan.CHO_XU_LY);
        assertThat(payment.getGhiChu()).contains("REVIEW-01");
    }

    @Test
    void trangQuayVeChiDocConIpnGhiNhanGiaoDichVaGiuVeDaHuy() {
        DatCho booking = booking();
        ThanhToan payment = new ThanhToan(REFERENCE, booking, PhuongThucThanhToan.VNPAY,
                booking.getTongGiaBan(), TrangThaiThanhToan.CHO_XU_LY);
        when(payments.findByMaGiaoDich(REFERENCE)).thenReturn(Optional.of(payment));
        Map<String, String> result = signedResponse("00", "20000000");

        assertThat(service.handleCallback(result).trangThai()).isEqualTo(TrangThaiThanhToan.CHO_XU_LY);
        verifyNoInteractions(bookings, tickets);

        stubPaymentLock(booking, payment);
        VeMayBay active = new VeMayBay();
        active.setTongGia(booking.getTongGiaBan());
        VeMayBay cancelled = new VeMayBay();
        cancelled.setTrangThai(TrangThaiVe.DA_HUY);
        when(tickets.findAllForUpdate(booking.getId())).thenReturn(List.of(active, cancelled));

        service.handleIpn(result);

        assertThat(booking.getTrangThai()).isEqualTo(TrangThaiDatCho.DA_THANH_TOAN);
        assertThat(service.handleCallback(result).trangThai()).isEqualTo(TrangThaiThanhToan.THANH_CONG);
        assertThat(active.getTrangThai()).isEqualTo(TrangThaiVe.DA_THANH_TOAN);
        assertThat(cancelled.getTrangThai()).isEqualTo(TrangThaiVe.DA_HUY);
        assertThatThrownBy(() -> service.handleIpn(result)).isInstanceOfSatisfying(BusinessException.class,
                error -> assertThat(error.getCode()).isEqualTo("PAYMENT_ALREADY_RECORDED"));
    }

    @Test
    void ipnKhongGhiNhanThanhCongKhiSoTienSai() {
        DatCho booking = booking();
        ThanhToan payment = new ThanhToan(REFERENCE, booking, PhuongThucThanhToan.VNPAY,
                booking.getTongGiaBan(), TrangThaiThanhToan.CHO_XU_LY);
        stubPaymentLock(booking, payment);

        assertThatThrownBy(() -> service.handleIpn(signedResponse("00", "1")))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getCode()).isEqualTo("INVALID_AMOUNT"));
        assertThat(payment.getTrangThai()).isEqualTo(TrangThaiThanhToan.CHO_XU_LY);
        verifyNoInteractions(tickets);
    }

    @Test
    void ipnCoTrangThaiGiaoDichLoiKhongDanhDauDonDaThanhToan() {
        DatCho booking = booking();
        ThanhToan payment = new ThanhToan(REFERENCE, booking, PhuongThucThanhToan.VNPAY,
                booking.getTongGiaBan(), TrangThaiThanhToan.CHO_XU_LY);
        stubPaymentLock(booking, payment);

        service.handleIpn(signedResponse("02", "20000000"));

        assertThat(booking.getTrangThai()).isEqualTo(TrangThaiDatCho.CHO_THANH_TOAN);
        assertThat(payment.getTrangThai()).isEqualTo(TrangThaiThanhToan.THAT_BAI);
        verifyNoInteractions(tickets);
    }

    private void stubPaymentLock(DatCho booking, ThanhToan payment) {
        PaymentReference reference = mock(PaymentReference.class);
        when(reference.getId()).thenReturn(2L);
        when(reference.getDatChoId()).thenReturn(booking.getId());
        when(payments.findReferenceByMaGiaoDich(payment.getMaGiaoDich())).thenReturn(Optional.of(reference));
        when(bookings.findForUpdate(booking.getId())).thenReturn(Optional.of(booking));
        when(payments.findForUpdate(2L)).thenReturn(Optional.of(payment));
    }

    private static DatCho booking() {
        DatCho booking = new DatCho();
        booking.setId(1L);
        booking.setMaDatCho("PNRTEST");
        booking.setTongGiaBan(new BigDecimal("200000"));
        return booking;
    }

    private static Map<String, String> signedResponse(String transactionStatus, String amount) {
        Map<String, String> query = new TreeMap<>(Map.of(
                "vnp_Amount", amount,
                "vnp_ResponseCode", "00",
                "vnp_TmnCode", MERCHANT,
                "vnp_TransactionNo", "10001",
                "vnp_TransactionStatus", transactionStatus,
                "vnp_TxnRef", REFERENCE));
        String payload = query.entrySet().stream()
                .map(entry -> entry.getKey() + "=" + entry.getValue())
                .collect(Collectors.joining("&"));
        query.put("vnp_SecureHash", VnPayService.hmacSHA512(TEST_SECRET, payload));
        return query;
    }
}
