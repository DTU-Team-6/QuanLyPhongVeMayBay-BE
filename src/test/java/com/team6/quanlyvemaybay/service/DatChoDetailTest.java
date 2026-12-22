package com.team6.quanlyvemaybay.service;

import com.team6.quanlyvemaybay.entity.ChuyenBay;
import com.team6.quanlyvemaybay.entity.DatCho;
import com.team6.quanlyvemaybay.entity.HangHangKhong;
import com.team6.quanlyvemaybay.entity.HangVeChuyenBay;
import com.team6.quanlyvemaybay.entity.HanhKhach;
import com.team6.quanlyvemaybay.entity.SanBay;
import com.team6.quanlyvemaybay.entity.ThanhToan;
import com.team6.quanlyvemaybay.entity.VeMayBay;
import com.team6.quanlyvemaybay.entity.enums.ChieuBay;
import com.team6.quanlyvemaybay.entity.enums.GioiTinh;
import com.team6.quanlyvemaybay.entity.enums.LoaiChuyenBay;
import com.team6.quanlyvemaybay.entity.enums.LoaiHanhKhach;
import com.team6.quanlyvemaybay.entity.enums.LoaiKhoang;
import com.team6.quanlyvemaybay.entity.enums.PhuongThucThanhToan;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiChuyenBay;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiDatCho;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiThanhToan;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiVe;
import com.team6.quanlyvemaybay.exception.BusinessException;
import com.team6.quanlyvemaybay.repository.DatChoRepository;
import com.team6.quanlyvemaybay.repository.HangVeChuyenBayRepository;
import com.team6.quanlyvemaybay.repository.HanhKhachRepository;
import com.team6.quanlyvemaybay.repository.NguoiDungRepository;
import com.team6.quanlyvemaybay.repository.NhanVienRepository;
import com.team6.quanlyvemaybay.repository.ThanhToanRepository;
import com.team6.quanlyvemaybay.repository.VeMayBayRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DatChoDetailTest {
    @Mock private HangVeChuyenBayRepository fares;
    @Mock private DatChoRepository bookings;
    @Mock private HanhKhachRepository passengers;
    @Mock private VeMayBayRepository tickets;
    @Mock private XoaVeService cancellation;
    @Mock private NhanVienRepository employees;
    @Mock private NguoiDungRepository accounts;
    @Mock private ThanhToanRepository payments;

    private final GiuChoService hold = new GiuChoService(
            Clock.fixed(Instant.parse("2026-12-10T04:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh")), 30);
    private DatChoService service;

    @BeforeEach
    void setUp() {
        service = new DatChoService(fares, bookings, passengers, tickets, cancellation, employees,
                hold, accounts, new ObjectMapper(), payments);
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void chuDonXemDuocChiTietVeVaThanhToan() {
        signIn(10L, "KHACH_HANG");
        DatCho dc = booking(10L);
        HanhKhach hk = passenger(dc.getId());
        VeMayBay veVe = ticket(2L, dc, hk.getId(), ChieuBay.CHIEU_VE, "VE0002", "VN237");
        VeMayBay veDi = ticket(1L, dc, hk.getId(), ChieuBay.CHIEU_DI, "VE0001", "VN236");
        ThanhToan tt = new ThanhToan("TXN1", dc, PhuongThucThanhToan.VNPAY,
                new BigDecimal("3000000"), TrangThaiThanhToan.THANH_CONG);
        tt.setMaGiaoDichDoiTac("VNP999");

        when(bookings.findById(dc.getId())).thenReturn(Optional.of(dc));
        when(passengers.findByDatChoIdOrderById(dc.getId())).thenReturn(List.of(hk));
        when(tickets.findByDatChoId(dc.getId())).thenReturn(List.of(veVe, veDi));
        when(payments.findByDatChoIdOrderByThoiGianThanhToanDesc(dc.getId())).thenReturn(List.of(tt));

        var detail = service.getDetail(dc.getId());

        assertThat(detail.maDatCho()).isEqualTo("MH002");
        assertThat(detail.tongGiaBan()).isEqualByComparingTo("3000000");
        assertThat(detail.ve()).extracting(v -> v.maVe()).containsExactly("VE0001", "VE0002");
        assertThat(detail.ve().getFirst().thoiLuongPhut()).isEqualTo(120L);
        assertThat(detail.ve().getFirst().hanhKhach().hoTen()).isEqualTo("Nguyễn Văn A");
        assertThat(detail.thanhToan()).hasSize(1);
        assertThat(detail.thanhToan().getFirst().maGiaoDich()).isEqualTo("TXN1");
    }

    @Test
    void khachHangKhacKhongXemDuocChiTietDonCuaNguoiKhac() {
        signIn(99L, "KHACH_HANG");
        DatCho dc = booking(10L);
        when(bookings.findByMaDatCho("MH002")).thenReturn(Optional.of(dc));

        assertThatThrownBy(() -> service.getDetailByCode("mh002"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo("ACCESS_DENIED"));
    }

    private DatCho booking(Long customerId) {
        DatCho dc = new DatCho();
        dc.setId(5L);
        dc.setMaDatCho("MH002");
        dc.setKhachHangId(customerId);
        dc.setLoaiChuyenBay(LoaiChuyenBay.KHU_HOI);
        dc.setTrangThai(TrangThaiDatCho.DA_THANH_TOAN);
        dc.setHoTenNguoiDat("Nguyễn Văn A");
        dc.setEmailNguoiDat("a@example.com");
        dc.setSoDienThoaiNguoiDat("0912345678");
        dc.setSoNguoiLon(1);
        dc.setSoTreEm(0);
        dc.setSoEmBe(0);
        dc.setNgayDat(LocalDateTime.of(2026, 12, 10, 9, 0));
        dc.setTongGiaGoc(new BigDecimal("2000000"));
        dc.setTongGiaBan(new BigDecimal("3000000"));
        return dc;
    }

    private HanhKhach passenger(Long datChoId) {
        HanhKhach hk = new HanhKhach();
        hk.setId(7L);
        hk.setDatChoId(datChoId);
        hk.setHoTen("Nguyễn Văn A");
        hk.setNgaySinh(LocalDate.of(1995, 5, 1));
        hk.setGioiTinh(GioiTinh.Nam);
        hk.setEmail("a@example.com");
        hk.setSoDienThoai("0912345678");
        hk.setCmndPassport("048095001234");
        hk.setLoaiHanhKhach(LoaiHanhKhach.NGUOI_LON);
        return hk;
    }

    private VeMayBay ticket(Long id, DatCho dc, Long hkId, ChieuBay chieu, String maVe, String maCb) {
        HangHangKhong hang = new HangHangKhong();
        hang.setMaHang("VN");
        hang.setTenHang("Vietnam Airlines");

        ChuyenBay cb = new ChuyenBay();
        cb.setId(id + 100);
        cb.setMaChuyenBay(maCb);
        cb.setHangHangKhong(hang);
        cb.setSanBayDi(new SanBay("DAD", "Sân bay Đà Nẵng", "Đà Nẵng", "Việt Nam"));
        cb.setSanBayDen(new SanBay("SGN", "Sân bay Tân Sơn Nhất", "TP Hồ Chí Minh", "Việt Nam"));
        cb.setThoiGianKhoiHanh(LocalDateTime.of(2026, 12, 20, 8, 0));
        cb.setThoiGianHaCanh(LocalDateTime.of(2026, 12, 20, 10, 0));
        cb.setTrangThai(TrangThaiChuyenBay.DUNG_GIO);

        HangVeChuyenBay hv = new HangVeChuyenBay();
        hv.setChuyenBay(cb);
        hv.setLoaiKhoang(LoaiKhoang.PHO_THONG);
        hv.setHanhLyXachTayKg(10);
        hv.setHanhLyKyGuiKg(23);

        VeMayBay ve = new VeMayBay();
        ve.setId(id);
        ve.setMaVe(maVe);
        ve.setDatCho(dc);
        ve.setHanhKhachId(hkId);
        ve.setHoTenNguoiDi("Nguyễn Văn A");
        ve.setEmailThanhToan("a@example.com");
        ve.setHangVe(hv);
        ve.setChieuBay(chieu);
        ve.setGiaGoc(new BigDecimal("1000000"));
        ve.setGiaBan(new BigDecimal("1300000"));
        ve.setThuePhi(new BigDecimal("200000"));
        ve.setCuocHanhLy(BigDecimal.ZERO);
        ve.setTongGia(new BigDecimal("1500000"));
        ve.setDaInVe(false);
        ve.setTrangThai(TrangThaiVe.DA_THANH_TOAN);
        return ve;
    }

    private static void signIn(Long id, String role) {
        Jwt jwt = Jwt.withTokenValue("test").header("alg", "none").subject(id.toString())
                .claim("role", role).claim("email", "a@example.com").build();
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }
}
