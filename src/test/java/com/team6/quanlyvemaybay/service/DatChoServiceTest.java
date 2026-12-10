package com.team6.quanlyvemaybay.service;

import com.team6.quanlyvemaybay.dto.booking.BookingRequest;
import com.team6.quanlyvemaybay.dto.booking.PassengerRequest;
import com.team6.quanlyvemaybay.entity.ChuyenBay;
import com.team6.quanlyvemaybay.entity.DatCho;
import com.team6.quanlyvemaybay.entity.HangVeChuyenBay;
import com.team6.quanlyvemaybay.entity.NhanVien;
import com.team6.quanlyvemaybay.entity.enums.GioiTinh;
import com.team6.quanlyvemaybay.entity.enums.LoaiHanhKhach;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiDatCho;
import com.team6.quanlyvemaybay.exception.BusinessException;
import com.team6.quanlyvemaybay.repository.DatChoRepository;
import com.team6.quanlyvemaybay.repository.HangVeChuyenBayRepository;
import com.team6.quanlyvemaybay.repository.HanhKhachRepository;
import com.team6.quanlyvemaybay.repository.NhanVienRepository;
import com.team6.quanlyvemaybay.repository.VeMayBayRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DatChoServiceTest {
    @Mock private HangVeChuyenBayRepository fares;
    @Mock private DatChoRepository bookings;
    @Mock private HanhKhachRepository passengers;
    @Mock private VeMayBayRepository tickets;
    @Mock private XoaVeService cancellation;
    @Mock private NhanVienRepository employees;

    private final GiuChoService hold = new GiuChoService(
            Clock.fixed(Instant.parse("2026-12-10T04:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh")), 30);
    private DatChoService service;

    @BeforeEach
    void setUp() {
        service = new DatChoService(fares, bookings, passengers, tickets, cancellation, employees, hold);
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void thieuQuyenKhiChiTrungEmailLienHe() {
        signIn(2L, "KHACH_HANG");
        DatCho booking = booking(0);
        booking.setKhachHangId(1L);
        booking.setEmailNguoiDat("contact@example.com");
        when(bookings.findForUpdate(booking.getId())).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> service.cancel(booking.getId())).isInstanceOfSatisfying(BusinessException.class,
                exception -> assertThat(exception.getCode()).isEqualTo("ACCESS_DENIED"));
        verifyNoInteractions(cancellation);
    }

    @Test
    void nhanVienLapDonChoKhachVangLaiBangHoSoNhanVien() {
        signIn(9L, "NHAN_VIEN");
        NhanVien employee = new NhanVien();
        employee.setNguoiDungId(9L);
        when(employees.findById(9L)).thenReturn(Optional.of(employee));
        ChuyenBay flight = new ChuyenBay();
        flight.setThoiGianKhoiHanh(hold.gioHienTai().plusDays(1));
        HangVeChuyenBay fare = new HangVeChuyenBay();
        fare.setId(7L);
        fare.setChuyenBay(flight);
        fare.setGiaBan(new BigDecimal("200000"));
        fare.setThuePhi(BigDecimal.ZERO);
        when(fares.findById(7L)).thenReturn(Optional.of(fare));
        when(fares.reserveSeats(7L, 1)).thenReturn(1);
        when(bookings.save(any())).thenAnswer(invocation -> {
            DatCho saved = invocation.getArgument(0);
            saved.setId(3L);
            return saved;
        });
        when(passengers.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        PassengerRequest passenger = new PassengerRequest("Nguyễn An", LocalDate.of(1990, 1, 1),
                GioiTinh.Nam, null, null, "TEST-PASS", LoaiHanhKhach.NGUOI_LON);

        service.create(new BookingRequest(7L, "contact@example.com", "0123456789", "Nguyễn An",
                1, 0, 0, List.of(passenger)));

        ArgumentCaptor<DatCho> saved = ArgumentCaptor.forClass(DatCho.class);
        verify(bookings).save(saved.capture());
        assertThat(saved.getValue().getKhachHangId()).isNull();
        assertThat(saved.getValue().getNhanVien()).isSameAs(employee);
    }

    @Test
    void traGheDungMotLanKhiHetHanGiuCho() {
        DatCho booking = booking(30);
        when(bookings.findForUpdate(booking.getId())).thenReturn(Optional.of(booking));

        service.huyDonHetHan(booking.getId());
        service.huyDonHetHan(booking.getId());

        assertThat(booking.getTrangThai()).isEqualTo(TrangThaiDatCho.DA_HUY);
        verify(cancellation).huyVeTrongDon(booking.getId());
    }

    @Test
    void khongHuyDonConHanHoacDaThanhToan() {
        DatCho booking = booking(29);
        when(bookings.findForUpdate(booking.getId())).thenReturn(Optional.of(booking));

        service.huyDonHetHan(booking.getId());
        booking.setNgayDat(hold.gioHienTai().minusMinutes(31));
        booking.setTrangThai(TrangThaiDatCho.DA_THANH_TOAN);
        service.huyDonHetHan(booking.getId());

        assertThat(booking.getTrangThai()).isEqualTo(TrangThaiDatCho.DA_THANH_TOAN);
        verifyNoInteractions(cancellation);
    }

    @Test
    void khongTraGheHetHanKhiCongDangXacNhanGiaoDich() {
        DatCho booking = booking(45);
        when(bookings.findForUpdate(booking.getId())).thenReturn(Optional.of(booking));
        doThrow(DoiSoatThanhToanService.paymentInProgress()).when(cancellation).huyVeTrongDon(booking.getId());

        service.huyDonHetHan(booking.getId());

        assertThat(booking.getTrangThai()).isEqualTo(TrangThaiDatCho.CHO_THANH_TOAN);
    }

    private DatCho booking(long ageInMinutes) {
        DatCho booking = new DatCho();
        booking.setId(3L);
        booking.setNgayDat(hold.gioHienTai().minusMinutes(ageInMinutes));
        return booking;
    }

    private static void signIn(Long id, String role) {
        Jwt jwt = Jwt.withTokenValue("test").header("alg", "none").subject(id.toString())
                .claim("role", role).claim("email", "contact@example.com").build();
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }
}
