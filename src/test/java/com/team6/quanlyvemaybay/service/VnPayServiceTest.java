package com.team6.quanlyvemaybay.service;

import com.team6.quanlyvemaybay.config.PaymentProperties;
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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.net.URI;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VnPayServiceTest {
    private static final String TEST_SECRET = "vn-pay-test-key";
    private static final String MERCHANT = "MERCHANT";
    private static final String REFERENCE = "VNP-TEST";
    private final PaymentProperties properties = new PaymentProperties();

    @Mock private ThanhToanRepository payments;
    @Mock private DatChoRepository bookings;
    @Mock private VeMayBayRepository tickets;
    private VnPayService service;

    @BeforeEach
    void setUp() {
        properties.getVnpay().setHashSecret(TEST_SECRET);
        properties.getVnpay().setTmnCode(MERCHANT);
        service = new VnPayService(properties, payments, bookings, tickets);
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
        when(payments.findReferenceByMaGiaoDich(REFERENCE)).thenReturn(Optional.of(reference));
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
