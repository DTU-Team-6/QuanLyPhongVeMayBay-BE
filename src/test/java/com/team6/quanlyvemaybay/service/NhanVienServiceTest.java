package com.team6.quanlyvemaybay.service;

import com.team6.quanlyvemaybay.dto.nhanvien.SuaNhanVienRequest;
import com.team6.quanlyvemaybay.entity.NguoiDung;
import com.team6.quanlyvemaybay.entity.NhanVien;
import com.team6.quanlyvemaybay.entity.enums.GioiTinh;
import com.team6.quanlyvemaybay.entity.enums.VaiTro;
import com.team6.quanlyvemaybay.exception.BusinessException;
import com.team6.quanlyvemaybay.repository.NguoiDungRepository;
import com.team6.quanlyvemaybay.repository.NhanVienRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NhanVienServiceTest {
    @Mock NguoiDungRepository nguoiDungRepository;
    @Mock NhanVienRepository nhanVienRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock PhienLamMoiService phienLamMoiService;
    @InjectMocks NhanVienService service;

    private NhanVien nhanVien(Long id, VaiTro vaiTro) {
        NguoiDung user = new NguoiDung();
        user.setId(id);
        user.setVaiTro(vaiTro);
        user.setHoTen("Nhan vien");
        user.setTaiKhoanEmail("user@example.test");
        NhanVien employee = new NhanVien();
        employee.setNguoiDung(user);
        employee.setMaNhanVien("NV1");
        return employee;
    }

    private SuaNhanVienRequest request(VaiTro vaiTro) {
        return new SuaNhanVienRequest("Nhan vien", LocalDate.of(1990, 1, 1), GioiTinh.Nam,
                "user@example.test", "0901234567", vaiTro);
    }

    @Test
    void khongDuocTuKhoaHayTuDoiVaiTro() {
        assertEquals("CANNOT_DEACTIVATE_SELF",
                assertThrows(BusinessException.class, () -> service.xoaNhanVien(1L, 1L)).getCode());
        when(nguoiDungRepository.khoaAdminDangHoatDong()).thenReturn(List.of(1L, 2L));
        when(nhanVienRepository.findWithNguoiDungById(1L)).thenReturn(Optional.of(nhanVien(1L, VaiTro.ADMIN)));
        assertEquals("CANNOT_CHANGE_OWN_ROLE",
                assertThrows(BusinessException.class, () -> service.suaNhanVien(1L, request(VaiTro.NHAN_VIEN), 1L)).getCode());
        verifyNoInteractions(phienLamMoiService);
    }

    @Test
    void khongDuocKhoaHayHaQuyenAdminCuoi() {
        when(nguoiDungRepository.khoaAdminDangHoatDong()).thenReturn(List.of(1L));
        when(nhanVienRepository.findWithNguoiDungById(1L)).thenReturn(Optional.of(nhanVien(1L, VaiTro.ADMIN)));
        assertEquals("LAST_ACTIVE_ADMIN",
                assertThrows(BusinessException.class, () -> service.xoaNhanVien(1L, 2L)).getCode());
        assertEquals("LAST_ACTIVE_ADMIN",
                assertThrows(BusinessException.class, () -> service.suaNhanVien(1L, request(VaiTro.NHAN_VIEN), 2L)).getCode());
        verifyNoInteractions(phienLamMoiService);
    }

    @Test
    void thayDoiVaiTroThuHoiPhienNhungCapNhatThongTinKhongThuHoi() {
        when(nguoiDungRepository.khoaAdminDangHoatDong()).thenReturn(List.of(1L, 2L));
        when(nhanVienRepository.findWithNguoiDungById(1L)).thenReturn(Optional.of(nhanVien(1L, VaiTro.ADMIN)));
        service.suaNhanVien(1L, request(VaiTro.ADMIN), 2L);
        verifyNoInteractions(phienLamMoiService);
        service.suaNhanVien(1L, request(VaiTro.NHAN_VIEN), 2L);
        verify(phienLamMoiService).thuHoiNguoiDung(1L);
    }

    @Test
    void khoaTaiKhoanThuHoiPhien() {
        when(nguoiDungRepository.khoaAdminDangHoatDong()).thenReturn(List.of(2L));
        when(nhanVienRepository.findWithNguoiDungById(1L)).thenReturn(Optional.of(nhanVien(1L, VaiTro.NHAN_VIEN)));
        when(nguoiDungRepository.ngungHoatDongNeuDangHoatDong(1L)).thenReturn(1);
        service.xoaNhanVien(1L, 2L);
        verify(phienLamMoiService).thuHoiNguoiDung(1L);
    }
}
