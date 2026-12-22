package com.team6.quanlyvemaybay.service;

import com.team6.quanlyvemaybay.dto.booking.BookingRequest;
import com.team6.quanlyvemaybay.dto.booking.PassengerRequest;
import com.team6.quanlyvemaybay.dto.booking.RoundTripBookingRequest;
import com.team6.quanlyvemaybay.entity.ChuyenBay;
import com.team6.quanlyvemaybay.entity.DatCho;
import com.team6.quanlyvemaybay.entity.HangVeChuyenBay;
import com.team6.quanlyvemaybay.entity.HanhKhach;
import com.team6.quanlyvemaybay.entity.NguoiDung;
import com.team6.quanlyvemaybay.entity.NhanVien;
import com.team6.quanlyvemaybay.entity.SanBay;
import com.team6.quanlyvemaybay.entity.enums.GioiTinh;
import com.team6.quanlyvemaybay.entity.enums.LoaiHanhKhach;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiDatCho;
import com.team6.quanlyvemaybay.exception.BusinessException;
import com.team6.quanlyvemaybay.repository.DatChoRepository;
import com.team6.quanlyvemaybay.repository.HangVeChuyenBayRepository;
import com.team6.quanlyvemaybay.repository.HanhKhachRepository;
import com.team6.quanlyvemaybay.repository.NguoiDungRepository;
import com.team6.quanlyvemaybay.repository.NhanVienRepository;
import com.team6.quanlyvemaybay.repository.VeMayBayRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.SimpleTransactionStatus;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.HashMap;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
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
    @Mock private NguoiDungRepository accounts;

    private final GiuChoService hold = new GiuChoService(
            Clock.fixed(Instant.parse("2026-12-10T04:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh")), 30);
    private DatChoService service;

    @BeforeEach
    void setUp() {
        service = new DatChoService(fares, bookings, passengers, tickets, cancellation, employees, hold, accounts,
                new ObjectMapper());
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
                1, 0, 0, List.of(passenger)), null);

        ArgumentCaptor<DatCho> saved = ArgumentCaptor.forClass(DatCho.class);
        verify(bookings).save(saved.capture());
        assertThat(saved.getValue().getKhachHangId()).isNull();
        assertThat(saved.getValue().getNhanVien()).isSameAs(employee);
    }

    @Test
    void datMotChieuThuLaiTraVeDonCuVaTuChoiThongTinDaDoi() {
        signIn(1L, "KHACH_HANG");
        when(accounts.findForUpdate(1L)).thenReturn(Optional.of(new NguoiDung()));
        when(fares.findById(71L)).thenReturn(Optional.of(fare(71L, "HAN", "SGN", 1)));
        when(fares.reserveSeats(71L, 1)).thenReturn(1);
        when(bookings.save(any())).thenAnswer(invocation -> {
            DatCho booking = invocation.getArgument(0);
            booking.setId(3L);
            return booking;
        });
        when(passengers.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        UUID key = UUID.randomUUID();
        BookingRequest request = bookingRequest(71L);
        var created = service.create(request, key);
        var booking = ArgumentCaptor.forClass(DatCho.class);
        var passenger = ArgumentCaptor.forClass(HanhKhach.class);
        verify(bookings).save(booking.capture());
        verify(passengers).save(passenger.capture());
        when(bookings.findByMaDatCho(created.maDatCho())).thenReturn(Optional.of(booking.getValue()));
        when(tickets.existsByDatChoIdAndHangVeId(3L, 71L)).thenReturn(true);
        when(passengers.findByDatChoIdOrderById(3L)).thenReturn(List.of(passenger.getValue()));

        assertThat(service.create(request, key)).isEqualTo(created);
        assertThatThrownBy(() -> service.create(bookingRequest(72L), key))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getCode()).isEqualTo("BOOKING_REQUEST_CONFLICT"));
        verify(fares).reserveSeats(71L, 1);
        verify(bookings).save(any());
    }

    @Test
    void datKhuHoiGiuHaiChieuCungHanVaLayKhoaTheoIdHangVe() {
        signIn(1L, "KHACH_HANG");
        when(accounts.findForUpdate(1L)).thenReturn(Optional.of(new NguoiDung()));
        when(fares.findById(72L)).thenReturn(Optional.of(fare(72L, "HAN", "SGN", 1)));
        when(fares.findById(71L)).thenReturn(Optional.of(fare(71L, "SGN", "HAN", 2)));
        when(fares.reserveSeats(71L, 1)).thenReturn(1);
        when(fares.reserveSeats(72L, 1)).thenReturn(1);
        var saved = new HashMap<String, DatCho>();
        when(bookings.findByMaDatCho(any())).thenAnswer(invocation -> Optional.ofNullable(saved.get(invocation.getArgument(0))));
        when(bookings.save(any())).thenAnswer(invocation -> {
            DatCho booking = invocation.getArgument(0);
            booking.setId((long) saved.size() + 1);
            saved.put(booking.getMaDatCho(), booking);
            return booking;
        });
        when(passengers.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        UUID maYeuCau = UUID.randomUUID();
        var request = new RoundTripBookingRequest(bookingRequest(72L), 71L, maYeuCau);
        var response = service.createRoundTrip(request);
        assertThat(service.createRoundTrip(request)).isEqualTo(response);
        assertThatThrownBy(() -> service.createRoundTrip(new RoundTripBookingRequest(bookingRequest(72L), 73L, maYeuCau)))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getCode()).isEqualTo("BOOKING_REQUEST_CONFLICT"));

        var reservationOrder = inOrder(accounts, fares);
        reservationOrder.verify(accounts).findForUpdate(1L);
        reservationOrder.verify(fares).reserveSeats(71L, 1);
        reservationOrder.verify(fares).reserveSeats(72L, 1);
        verify(fares).reserveSeats(71L, 1);
        verify(fares).reserveSeats(72L, 1);
        verify(bookings, times(2)).save(any());
        assertThat(response.bookingDi().maDatCho()).hasSize(10).isNotEqualTo(response.bookingVe().maDatCho());
        assertThat(response.bookingDi().tongGiaBan()).isEqualByComparingTo("720000");
        assertThat(response.bookingVe().tongGiaBan()).isEqualByComparingTo("710000");
        assertThat(response.bookingDi().hetHanGiuCho()).isEqualTo(Instant.parse("2026-12-10T04:30:00Z"));
        assertThat(response.bookingVe().hetHanGiuCho()).isEqualTo(response.bookingDi().hetHanGiuCho());
    }

    @Test
    void datKhuHoiThanhToanChungTaoMotDonVaHaiVeChoMotHanhKhach() {
        signIn(1L, "KHACH_HANG");
        when(accounts.findForUpdate(1L)).thenReturn(Optional.of(new NguoiDung()));
        when(fares.findById(72L)).thenReturn(Optional.of(fare(72L, "HAN", "SGN", 1)));
        when(fares.findById(71L)).thenReturn(Optional.of(fare(71L, "SGN", "HAN", 2)));
        when(fares.reserveSeats(71L, 1)).thenReturn(1);
        when(fares.reserveSeats(72L, 1)).thenReturn(1);
        when(bookings.save(any())).thenAnswer(invocation -> {
            DatCho booking = invocation.getArgument(0);
            booking.setId(3L);
            return booking;
        });
        when(passengers.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var request = new RoundTripBookingRequest(bookingRequest(72L), 71L, UUID.randomUUID());
        var response = service.createCombinedRoundTrip(request);

        var booking = ArgumentCaptor.forClass(DatCho.class);
        var ticket = ArgumentCaptor.forClass(com.team6.quanlyvemaybay.entity.VeMayBay.class);
        verify(bookings).save(booking.capture());
        verify(passengers).save(any());
        verify(tickets, times(2)).save(ticket.capture());
        assertThat(booking.getValue().getLoaiChuyenBay().name()).isEqualTo("KHU_HOI");
        assertThat(ticket.getAllValues()).extracting(ve -> ve.getChieuBay().name())
                .containsExactly("CHIEU_DI", "CHIEU_VE");
        assertThat(ticket.getAllValues()).allMatch(ve -> ve.getDatCho() == booking.getValue());
        assertThat(response.tongGiaBan()).isEqualByComparingTo("1430000");
        assertThat(response.soHanhKhach()).isEqualTo(1);
    }

    @Test
    void quayLuiGiaoDichKhiChieuVeHetCho() {
        signIn(1L, "KHACH_HANG");
        when(accounts.findForUpdate(1L)).thenReturn(Optional.of(new NguoiDung()));
        when(fares.findById(71L)).thenReturn(Optional.of(fare(71L, "HAN", "SGN", 1)));
        when(fares.findById(72L)).thenReturn(Optional.of(fare(72L, "SGN", "HAN", 2)));
        when(fares.reserveSeats(71L, 1)).thenReturn(1);
        when(fares.reserveSeats(72L, 1)).thenReturn(0);
        when(bookings.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(passengers.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        var transactionManager = mock(PlatformTransactionManager.class);
        var transaction = new SimpleTransactionStatus();
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(transaction);
        var factory = new ProxyFactory(service);
        var interceptor = new TransactionInterceptor();
        interceptor.setTransactionManager(transactionManager);
        interceptor.setTransactionAttributeSource(new AnnotationTransactionAttributeSource());
        factory.addAdvice(interceptor);
        var transactionalService = (DatChoService) factory.getProxy();

        var request = new RoundTripBookingRequest(bookingRequest(71L), 72L, UUID.randomUUID());
        assertThatThrownBy(() -> transactionalService.createRoundTrip(request))
                .isInstanceOfSatisfying(BusinessException.class, error -> assertThat(error.getCode()).isEqualTo("HET_CHO"));
        var writes = inOrder(bookings, fares, transactionManager);
        writes.verify(fares).reserveSeats(71L, 1);
        writes.verify(bookings).save(any());
        writes.verify(fares).reserveSeats(72L, 1);
        writes.verify(transactionManager).rollback(transaction);
        verify(transactionManager, never()).commit(transaction);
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

    private HangVeChuyenBay fare(long id, String from, String to, long inDays) {
        ChuyenBay flight = new ChuyenBay();
        flight.setSanBayDi(new SanBay(from, from, from, "VN"));
        flight.setSanBayDen(new SanBay(to, to, to, "VN"));
        flight.setThoiGianKhoiHanh(hold.gioHienTai().plusDays(inDays));
        flight.setThoiGianHaCanh(flight.getThoiGianKhoiHanh().plusHours(2));
        HangVeChuyenBay fare = new HangVeChuyenBay();
        fare.setId(id);
        fare.setChuyenBay(flight);
        fare.setGiaBan(BigDecimal.valueOf(id * 10000));
        fare.setThuePhi(BigDecimal.ZERO);
        return fare;
    }

    private static BookingRequest bookingRequest(long fare) {
        PassengerRequest passenger = new PassengerRequest("Nguyễn An", LocalDate.of(1990, 1, 1),
                GioiTinh.Nam, null, null, "TEST-PASS", LoaiHanhKhach.NGUOI_LON);
        return new BookingRequest(fare, "contact@example.com", "0123456789", "Nguyễn An", 1, 0, 0, List.of(passenger));
    }

    private static void signIn(Long id, String role) {
        Jwt jwt = Jwt.withTokenValue("test").header("alg", "none").subject(id.toString())
                .claim("role", role).claim("email", "contact@example.com").build();
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }
}
