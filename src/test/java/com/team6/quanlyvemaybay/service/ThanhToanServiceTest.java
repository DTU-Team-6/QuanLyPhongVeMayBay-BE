package com.team6.quanlyvemaybay.service;

import com.team6.quanlyvemaybay.dto.payment.CreatePaymentUrlRequest;
import com.team6.quanlyvemaybay.entity.ChuyenBay;
import com.team6.quanlyvemaybay.entity.DatCho;
import com.team6.quanlyvemaybay.entity.HangVeChuyenBay;
import com.team6.quanlyvemaybay.entity.ThanhToan;
import com.team6.quanlyvemaybay.entity.VeMayBay;
import com.team6.quanlyvemaybay.entity.enums.PhuongThucThanhToan;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiDatCho;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiThanhToan;
import com.team6.quanlyvemaybay.exception.BusinessException;
import com.team6.quanlyvemaybay.repository.DatChoRepository;
import com.team6.quanlyvemaybay.repository.ThanhToanRepository;
import com.team6.quanlyvemaybay.repository.VeMayBayRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ThanhToanServiceTest {
    @Mock private ThanhToanRepository payments;
    @Mock private DatChoRepository bookings;
    @Mock private VeMayBayRepository tickets;
    @Mock private VnPayService vnPay;
    @Mock private PayPalService paypal;

    private final GiuChoService hold = new GiuChoService(
            Clock.fixed(Instant.parse("2026-12-10T04:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh")), 30);
    private ThanhToanService service;

    @BeforeEach
    void setUp() {
        service = new ThanhToanService(bookings, payments, tickets, vnPay, paypal, hold);
        Jwt jwt = Jwt.withTokenValue("test").header("alg", "none").subject("7")
                .claim("role", "KHACH_HANG").claim("email", "buyer@example.com").build();
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_KHACH_HANG"))));
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void khongTaoGiaoDichKhiDonHetHan() {
        DatCho booking = booking(30);
        when(bookings.findForUpdate(booking.getId())).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> service.createPaymentUrl(
                new CreatePaymentUrlRequest(booking.getId(), PhuongThucThanhToan.VNPAY, null, null), "127.0.0.1"))
                .isInstanceOfSatisfying(BusinessException.class,
                        exception -> assertThat(exception.getCode()).isEqualTo("BOOKING_EXPIRED"));
        verifyNoInteractions(vnPay, paypal);
    }

    @Test
    void khongTaoGiaoDichKhiChuyenBayDaKhoiHanh() {
        DatCho booking = booking(10);
        ChuyenBay flight = new ChuyenBay();
        flight.setThoiGianKhoiHanh(hold.gioHienTai().minusMinutes(1));
        HangVeChuyenBay fare = new HangVeChuyenBay();
        fare.setChuyenBay(flight);
        VeMayBay ticket = new VeMayBay();
        ticket.setHangVe(fare);
        when(bookings.findForUpdate(booking.getId())).thenReturn(Optional.of(booking));
        when(tickets.findAllForUpdate(booking.getId())).thenReturn(List.of(ticket));

        assertThatThrownBy(() -> service.createPaymentUrl(
                new CreatePaymentUrlRequest(booking.getId(), PhuongThucThanhToan.VNPAY, null, null), "127.0.0.1"))
                .isInstanceOfSatisfying(BusinessException.class,
                        exception -> assertThat(exception.getCode()).isEqualTo("BOOKING_FLIGHT_UNAVAILABLE"));
        verifyNoInteractions(vnPay, paypal);
    }

    @Test
    void tuChoiLocLichSuKhiKhoangNgayBiDao() {
        assertThatThrownBy(() -> service.getHistory(
                LocalDate.of(2026, 12, 11), LocalDate.of(2026, 12, 10), null, false, 0, 10))
                .isInstanceOfSatisfying(BusinessException.class,
                        exception -> assertThat(exception.getCode()).isEqualTo("INVALID_DATE_RANGE"));
        verifyNoInteractions(bookings, payments, tickets);
    }

    @Test
    void lichSuLayGiaoDichDaThanhToanDonBoQuaKhoanDoiSoat() {
        DatCho booking = booking(10);
        booking.setTrangThai(TrangThaiDatCho.DA_THANH_TOAN);
        when(bookings.findHistoryByCustomer(7L, null, null, null, null, PageRequest.of(0, 10)))
                .thenReturn(new PageImpl<>(List.of(booking)));
        ThanhToan late = new ThanhToan("LATE", booking, PhuongThucThanhToan.VNPAY,
                booking.getTongGiaBan(), TrangThaiThanhToan.THANH_CONG);
        late.setGhiChu(DoiSoatThanhToanService.CAN_DOI_SOAT + " Khoản thu đến muộn");
        ThanhToan paid = new ThanhToan("PAID", booking, PhuongThucThanhToan.PAYPAL,
                booking.getTongGiaBan(), TrangThaiThanhToan.THANH_CONG);
        when(payments.findByDatChoIdOrderByThoiGianThanhToanDesc(booking.getId())).thenReturn(List.of(late, paid));

        var history = service.getHistory(null, null, null, false, 0, 10).content().getFirst();

        assertThat(history.phuongThucThanhToan()).isEqualTo("PAYPAL");
        assertThat(history.maGiaoDich()).isEqualTo("PAID");
    }

    @Test
    void locDonConHanTheoMocGiuChoTruocKhiPhanTrang() {
        DatCho booking = booking(10);
        when(bookings.findHistoryByCustomer(7L, null, null, TrangThaiDatCho.CHO_THANH_TOAN,
                hold.mocHetHan(), PageRequest.of(0, 1))).thenReturn(new PageImpl<>(List.of(booking)));

        assertThat(service.getHistory(null, null, null, true, 0, 1).content())
                .singleElement().satisfies(item -> assertThat(item.datChoId()).isEqualTo(booking.getId()));
    }

    @Test
    void layDonChoThanhToanTheoIdKhongPhuThuocTrangLichSu() {
        DatCho booking = booking(10);
        booking.setId(81L);
        when(bookings.findById(81L)).thenReturn(Optional.of(booking));

        assertThat(service.getPendingBooking(81L).datChoId()).isEqualTo(81L);
    }

    @Test
    void truyVanDonChoThanhToanVanKiemTraChuDon() {
        DatCho booking = booking(10);
        booking.setKhachHangId(15L);
        when(bookings.findById(booking.getId())).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> service.getPendingBooking(booking.getId()))
                .isInstanceOfSatisfying(BusinessException.class,
                        exception -> assertThat(exception.getCode()).isEqualTo("ACCESS_DENIED"));
        verifyNoInteractions(payments, tickets);
    }

    private DatCho booking(long ageInMinutes) {
        DatCho booking = new DatCho();
        booking.setId(1L);
        booking.setKhachHangId(7L);
        booking.setNgayDat(hold.gioHienTai().minusMinutes(ageInMinutes));
        booking.setTongGiaBan(new BigDecimal("200000"));
        return booking;
    }
}
