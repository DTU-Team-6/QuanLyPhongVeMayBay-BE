package com.team6.quanlyvemaybay.service;

import com.team6.quanlyvemaybay.dto.booking.BookingRequest;
import com.team6.quanlyvemaybay.dto.booking.PassengerRequest;
import com.team6.quanlyvemaybay.entity.ChuyenBay;
import com.team6.quanlyvemaybay.entity.DatCho;
import com.team6.quanlyvemaybay.entity.HangVeChuyenBay;
import com.team6.quanlyvemaybay.entity.HanhKhach;
import com.team6.quanlyvemaybay.entity.enums.GioiTinh;
import com.team6.quanlyvemaybay.entity.enums.LoaiHanhKhach;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiChuyenBay;
import com.team6.quanlyvemaybay.repository.DatChoRepository;
import com.team6.quanlyvemaybay.repository.HangVeChuyenBayRepository;
import com.team6.quanlyvemaybay.repository.HanhKhachRepository;
import com.team6.quanlyvemaybay.repository.VeMayBayRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.times;

class DatChoPhoneTest {
    @Test
    void taoDatChoLuuSoDienThoaiKhongCoDauCach() {
        var hangVeRepo = mock(HangVeChuyenBayRepository.class);
        var datChoRepo = mock(DatChoRepository.class);
        var hanhKhachRepo = mock(HanhKhachRepository.class);
        var veMayBayRepo = mock(VeMayBayRepository.class);
        var hangVe = mock(HangVeChuyenBay.class);
        var chuyenBay = mock(ChuyenBay.class);
        when(hangVeRepo.findById(1L)).thenReturn(Optional.of(hangVe));
        when(hangVe.getChuyenBay()).thenReturn(chuyenBay);
        when(chuyenBay.getTrangThai()).thenReturn(TrangThaiChuyenBay.DUNG_GIO);
        when(chuyenBay.getThoiGianKhoiHanh()).thenReturn(LocalDateTime.now().plusYears(1));
        when(hangVe.getId()).thenReturn(1L);
        when(hangVeRepo.reserveSeats(1L, 2)).thenReturn(1);
        when(hangVe.getGiaBan()).thenReturn(BigDecimal.TEN);
        when(hangVe.getThuePhi()).thenReturn(BigDecimal.ONE);
        when(datChoRepo.save(any(DatCho.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(hanhKhachRepo.save(any(HanhKhach.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var passengers = List.of(
                new PassengerRequest("Người lớn", LocalDate.now().minusYears(30), GioiTinh.Nam, null,
                        "+84 901 234 567", "ABC123", LoaiHanhKhach.NGUOI_LON),
                new PassengerRequest("Trẻ em", LocalDate.now().minusYears(6), GioiTinh.Nu, null,
                        null, null, LoaiHanhKhach.TRE_EM));
        new DatChoService(hangVeRepo, datChoRepo, hanhKhachRepo, veMayBayRepo).create(
                new BookingRequest(1L, "test@example.com", "098 765 4321", "Người đặt", 1, 1, 0, passengers));

        var datCho = ArgumentCaptor.forClass(DatCho.class);
        verify(datChoRepo).save(datCho.capture());
        assertEquals("0987654321", datCho.getValue().getSoDienThoaiNguoiDat());
        var hanhKhach = ArgumentCaptor.forClass(HanhKhach.class);
        verify(hanhKhachRepo, times(2)).save(hanhKhach.capture());
        assertEquals("+84901234567", hanhKhach.getAllValues().getFirst().getSoDienThoai());
        assertNull(hanhKhach.getAllValues().getLast().getSoDienThoai());
    }
}
