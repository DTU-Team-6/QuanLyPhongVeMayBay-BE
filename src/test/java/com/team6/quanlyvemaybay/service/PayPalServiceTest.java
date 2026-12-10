package com.team6.quanlyvemaybay.service;

import com.team6.quanlyvemaybay.config.PaymentProperties;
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
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PayPalServiceTest {
    private static final String ORDER_ID = "PAYPAL-SIM-TEST";
    @Mock private ThanhToanRepository payments;
    @Mock private DatChoRepository bookings;
    @Mock private VeMayBayRepository tickets;
    private PayPalService service;

    @BeforeEach
    void setUp() {
        PaymentProperties properties = new PaymentProperties();
        properties.getPaypal().setSimulationEnabled(true);
        service = new PayPalService(properties, payments, bookings, tickets);
    }

    @Test
    void xacNhanPayPalChiCapNhatVeConHieuLuc() {
        DatCho booking = stubCheckout("200000", "200000");
        VeMayBay active = new VeMayBay();
        active.setTongGia(booking.getTongGiaBan());
        VeMayBay cancelled = new VeMayBay();
        cancelled.setTrangThai(TrangThaiVe.DA_HUY);
        when(tickets.findAllForUpdate(booking.getId())).thenReturn(List.of(active, cancelled));

        assertThat(service.captureOrder(ORDER_ID).trangThai()).isEqualTo(TrangThaiThanhToan.THANH_CONG);
        assertThat(booking.getTrangThai()).isEqualTo(TrangThaiDatCho.DA_THANH_TOAN);
        assertThat(active.getTrangThai()).isEqualTo(TrangThaiVe.DA_THANH_TOAN);
        assertThat(cancelled.getTrangThai()).isEqualTo(TrangThaiVe.DA_HUY);
    }

    @Test
    void khongCaptureGiaoDichPayPalCuSauKhiTongTienThayDoi() {
        DatCho booking = stubCheckout("200000", "400000");

        assertThatThrownBy(() -> service.captureOrder(ORDER_ID)).isInstanceOfSatisfying(BusinessException.class,
                error -> assertThat(error.getCode()).isEqualTo("BOOKING_AMOUNT_CHANGED"));
        assertThat(booking.getTrangThai()).isEqualTo(TrangThaiDatCho.CHO_THANH_TOAN);
        verifyNoInteractions(tickets);
    }

    private DatCho stubCheckout(String bookingAmount, String paymentAmount) {
        DatCho booking = new DatCho();
        booking.setId(1L);
        booking.setMaDatCho("PNRTEST");
        booking.setTongGiaBan(new BigDecimal(bookingAmount));
        ThanhToan payment = new ThanhToan("PP-TEST", booking, PhuongThucThanhToan.PAYPAL,
                new BigDecimal(paymentAmount), TrangThaiThanhToan.CHO_XU_LY);
        payment.setMaGiaoDichDoiTac(ORDER_ID);

        PaymentReference reference = mock(PaymentReference.class);
        when(reference.getDatChoId()).thenReturn(booking.getId());
        when(reference.getId()).thenReturn(2L);
        when(payments.findPayPalReferenceByMaDoiTac(ORDER_ID)).thenReturn(Optional.of(reference));
        when(bookings.findForUpdate(booking.getId())).thenReturn(Optional.of(booking));
        when(payments.findForUpdate(2L)).thenReturn(Optional.of(payment));
        return booking;
    }
}
