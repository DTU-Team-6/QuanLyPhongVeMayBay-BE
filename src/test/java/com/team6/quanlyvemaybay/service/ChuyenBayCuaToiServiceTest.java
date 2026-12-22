package com.team6.quanlyvemaybay.service;

import com.team6.quanlyvemaybay.dto.flight.TraCuuChuyenBayCuaToiRequest;
import com.team6.quanlyvemaybay.entity.ChuyenBay;
import com.team6.quanlyvemaybay.entity.DatCho;
import com.team6.quanlyvemaybay.entity.HangHangKhong;
import com.team6.quanlyvemaybay.entity.HangVeChuyenBay;
import com.team6.quanlyvemaybay.entity.SanBay;
import com.team6.quanlyvemaybay.entity.VeMayBay;
import com.team6.quanlyvemaybay.entity.enums.LoaiKhoang;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiChuyenBay;
import com.team6.quanlyvemaybay.exception.BusinessException;
import com.team6.quanlyvemaybay.exception.ResourceNotFoundException;
import com.team6.quanlyvemaybay.repository.DatChoRepository;
import com.team6.quanlyvemaybay.repository.VeMayBayRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ChuyenBayCuaToiServiceTest {
    private final DatChoRepository datChoRepository = mock(DatChoRepository.class);
    private final VeMayBayRepository veMayBayRepository = mock(VeMayBayRepository.class);
    private final GioiHanTraCuuService gioiHan = mock(GioiHanTraCuuService.class);
    private final ChuyenBayCuaToiService service = new ChuyenBayCuaToiService(
            datChoRepository, veMayBayRepository, gioiHan);

    @Test
    void maEmailVaSoDienThoaiSaiTraCungMotLoi() {
        DatCho datCho = datCho();
        when(datChoRepository.findByMaDatCho("ABC123")).thenReturn(Optional.of(datCho));
        when(datChoRepository.findByMaDatCho("SAI123")).thenReturn(Optional.empty());
        when(veMayBayRepository.findByMaVe("SAI123")).thenReturn(Optional.empty());

        ResourceNotFoundException saiMa = assertThrows(ResourceNotFoundException.class,
                () -> service.traCuu(new TraCuuChuyenBayCuaToiRequest(
                        "SAI123", "nguoidat@example.com", "0912345678"), "127.0.0.1"));
        ResourceNotFoundException saiEmail = assertThrows(ResourceNotFoundException.class,
                () -> service.traCuu(new TraCuuChuyenBayCuaToiRequest(
                        "ABC123", "sai@example.com", "0912345678"), "127.0.0.1"));
        ResourceNotFoundException saiSo = assertThrows(ResourceNotFoundException.class,
                () -> service.traCuu(new TraCuuChuyenBayCuaToiRequest(
                        "ABC123", "nguoidat@example.com", "0900000000"), "127.0.0.1"));

        assertEquals(saiMa.getCode(), saiEmail.getCode());
        assertEquals(saiMa.getCode(), saiSo.getCode());
        assertEquals(saiMa.getMessage(), saiEmail.getMessage());
        assertEquals(saiMa.getMessage(), saiSo.getMessage());
    }

    @Test
    void dungBaThongTinCuaCungDatChoTraDanhSachChuyenBay() {
        DatCho datCho = datCho();
        datCho.setSoDienThoaiNguoiDat("0912 345 678");
        when(datChoRepository.findByMaDatCho("ABC123")).thenReturn(Optional.of(datCho));
        when(veMayBayRepository.findByDatChoId(1L)).thenReturn(List.of());

        var result = service.traCuu(new TraCuuChuyenBayCuaToiRequest(
                " abc123 ", "NGUOIDAT@example.com", "0912345678"), "127.0.0.1");

        assertEquals(List.of(), result.chuyenBay());
    }

    @Test
    void traCuuBangMaVeTraThongTinChuyenBayKhongCoPii() {
        DatCho datCho = datCho();
        VeMayBay ve = ve(datCho, "VE1234ABCD");
        when(veMayBayRepository.findByMaVe("VE1234ABCD")).thenReturn(Optional.of(ve));
        when(veMayBayRepository.findByDatChoId(1L)).thenReturn(List.of(ve));

        var result = service.traCuu(new TraCuuChuyenBayCuaToiRequest(
                null, "nguoidat@example.com", "0912345678", " ve1234abcd "), "127.0.0.1");

        assertEquals(1, result.chuyenBay().size());
        var item = result.chuyenBay().getFirst();
        assertEquals("VN236", item.maChuyenBay());
        assertEquals(120L, item.thoiLuongPhut());
        assertEquals("PHO_THONG", item.loaiKhoang());
        assertEquals(10, item.hanhLyXachTayKg());
        assertEquals(23, item.hanhLyKyGuiKg());
    }

    @Test
    void danMaVeVaoOMaDatChoVanTraCuuDuoc() {
        DatCho datCho = datCho();
        VeMayBay ve = ve(datCho, "VE9999ZZZZ");
        when(datChoRepository.findByMaDatCho("VE9999ZZZZ")).thenReturn(Optional.empty());
        when(veMayBayRepository.findByMaVe("VE9999ZZZZ")).thenReturn(Optional.of(ve));
        when(veMayBayRepository.findByDatChoId(1L)).thenReturn(List.of(ve));

        var result = service.traCuu(new TraCuuChuyenBayCuaToiRequest(
                "VE9999ZZZZ", "nguoidat@example.com", "0912 345 678"), "127.0.0.1");

        assertEquals(1, result.chuyenBay().size());
        assertEquals("VN236", result.chuyenBay().getFirst().maChuyenBay());
    }

    @Test
    void thieuCaMaDatChoVaMaVeTraLoi400() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.traCuu(new TraCuuChuyenBayCuaToiRequest(
                        "   ", "nguoidat@example.com", "0912345678", ""), "127.0.0.1"));
        assertEquals("INVALID_LOOKUP_CODE", ex.getCode());
    }

    @Test
    void maVeVaMaDatChoKhongCungMotDonTraLoiChung() {
        DatCho datCho = datCho();
        VeMayBay ve = ve(datCho, "VE1111AAAA");
        when(veMayBayRepository.findByMaVe("VE1111AAAA")).thenReturn(Optional.of(ve));

        ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class,
                () -> service.traCuu(new TraCuuChuyenBayCuaToiRequest(
                        "KHAC99", "nguoidat@example.com", "0912345678", "VE1111AAAA"), "127.0.0.1"));
        assertEquals("BOOKING_LOOKUP_FAILED", ex.getCode());
    }

    private DatCho datCho() {
        DatCho datCho = new DatCho();
        datCho.setId(1L);
        datCho.setMaDatCho("ABC123");
        datCho.setEmailNguoiDat("nguoidat@example.com");
        datCho.setSoDienThoaiNguoiDat("0912345678");
        return datCho;
    }

    private VeMayBay ve(DatCho datCho, String maVe) {
        HangHangKhong hang = new HangHangKhong();
        hang.setMaHang("VN");
        hang.setTenHang("Vietnam Airlines");

        ChuyenBay cb = new ChuyenBay();
        cb.setId(10L);
        cb.setMaChuyenBay("VN236");
        cb.setHangHangKhong(hang);
        cb.setSanBayDi(new SanBay("DAD", "Đà Nẵng", "Đà Nẵng", "Việt Nam"));
        cb.setSanBayDen(new SanBay("SGN", "Tân Sơn Nhất", "TP Hồ Chí Minh", "Việt Nam"));
        cb.setThoiGianKhoiHanh(LocalDateTime.of(2026, 12, 20, 8, 0));
        cb.setThoiGianHaCanh(LocalDateTime.of(2026, 12, 20, 10, 0));
        cb.setTrangThai(TrangThaiChuyenBay.DUNG_GIO);

        HangVeChuyenBay hv = new HangVeChuyenBay();
        hv.setChuyenBay(cb);
        hv.setLoaiKhoang(LoaiKhoang.PHO_THONG);
        hv.setHanhLyXachTayKg(10);
        hv.setHanhLyKyGuiKg(23);

        VeMayBay ve = new VeMayBay();
        ve.setId(5L);
        ve.setMaVe(maVe);
        ve.setDatCho(datCho);
        ve.setHangVe(hv);
        return ve;
    }
}
