package com.team6.quanlyvemaybay.service;

import com.team6.quanlyvemaybay.entity.DatCho;
import com.team6.quanlyvemaybay.entity.HangVeChuyenBay;
import com.team6.quanlyvemaybay.entity.HanhKhach;
import com.team6.quanlyvemaybay.entity.VeMayBay;
import com.team6.quanlyvemaybay.entity.enums.LoaiHanhKhach;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiDatCho;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiVe;
import com.team6.quanlyvemaybay.exception.BusinessException;
import com.team6.quanlyvemaybay.repository.DatChoRepository;
import com.team6.quanlyvemaybay.repository.HangVeChuyenBayRepository;
import com.team6.quanlyvemaybay.repository.HanhKhachRepository;
import com.team6.quanlyvemaybay.repository.VeMayBayRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class XoaVeServiceTest {
    @Mock private VeMayBayRepository veRepository;
    @Mock private DatChoRepository datChoRepository;
    @Mock private HanhKhachRepository hanhKhachRepository;
    @Mock private HangVeChuyenBayRepository hangVeRepository;
    @Mock private DoiSoatThanhToanService doiSoatService;
    @InjectMocks private XoaVeService service;

    @Test
    void huyMotVeGiaiPhongGheVaTinhLaiTongTien() {
        DatCho booking = booking();
        VeMayBay removed = ticket(10L, "800000");
        VeMayBay remaining = ticket(11L, "900000");
        stubBooking(booking, removed, remaining);

        service.xoaVe(10L);

        assertThat(removed.getTrangThai()).isEqualTo(TrangThaiVe.DA_HUY);
        assertThat(removed.getSoGhe()).isNull();
        assertThat(remaining.getTrangThai()).isEqualTo(TrangThaiVe.CHO_THANH_TOAN);
        assertThat(booking.getTrangThai()).isEqualTo(TrangThaiDatCho.CHO_THANH_TOAN);
        assertThat(booking.getSoNguoiLon()).isEqualTo(1);
        assertThat(booking.getTongGiaBan()).isEqualByComparingTo("900000");
        assertThat(booking.getTongGiaGoc()).isEqualByComparingTo("500000");
        verify(hangVeRepository).releaseSeats(7L, 1);
    }

    @Test
    void huyVeCuoiDongDonVaKhongTraGheLanHai() {
        DatCho booking = booking();
        VeMayBay last = ticket(10L, "800000");
        VeMayBay cancelled = ticket(11L, "900000");
        cancelled.setTrangThai(TrangThaiVe.DA_HUY);
        stubBooking(booking, last, cancelled);

        service.xoaVe(10L);
        assertThatThrownBy(() -> service.xoaVe(10L)).isInstanceOfSatisfying(BusinessException.class,
                error -> assertThat(error.getCode()).isEqualTo("TICKET_ALREADY_CANCELLED"));

        assertThat(booking.getTrangThai()).isEqualTo(TrangThaiDatCho.DA_HUY);
        assertThat(booking.getTongGiaBan()).isEqualByComparingTo(BigDecimal.ZERO);
        verify(hangVeRepository).releaseSeats(7L, 1);
    }

    @Test
    void huyCaDonChiTraGheChoNhungVeConChoThanhToan() {
        VeMayBay pending = ticket(10L, "800000");
        VeMayBay cancelled = ticket(11L, "900000");
        cancelled.setTrangThai(TrangThaiVe.DA_HUY);
        when(veRepository.findAllForUpdate(1L)).thenReturn(List.of(pending, cancelled));
        when(hanhKhachRepository.findAllById(List.of(10L))).thenReturn(List.of(adult(10L)));

        service.huyVeTrongDon(1L);

        assertThat(pending.getTrangThai()).isEqualTo(TrangThaiVe.DA_HUY);
        verify(hangVeRepository).releaseSeats(7L, 1);
    }

    @Test
    void huyEmBeKhongTraGhe() {
        DatCho booking = booking();
        VeMayBay infantTicket = ticket(10L, "0");
        VeMayBay adultTicket = ticket(11L, "900000");
        stubBooking(booking, infantTicket, adultTicket);
        HanhKhach infant = adult(10L);
        infant.setLoaiHanhKhach(LoaiHanhKhach.EM_BE);
        when(hanhKhachRepository.findAllById(List.of(10L, 11L))).thenReturn(List.of(infant, adult(11L)));

        service.xoaVe(10L);

        assertThat(booking.getSoEmBe()).isZero();
        assertThat(infantTicket.getTrangThai()).isEqualTo(TrangThaiVe.DA_HUY);
        verifyNoInteractions(hangVeRepository);
    }

    private void stubBooking(DatCho booking, VeMayBay first, VeMayBay second) {
        when(veRepository.findDatChoId(first.getId())).thenReturn(Optional.of(booking.getId()));
        when(datChoRepository.findForUpdate(booking.getId())).thenReturn(Optional.of(booking));
        when(veRepository.findAllForUpdate(booking.getId())).thenReturn(List.of(first, second));
        when(hanhKhachRepository.findAllById(List.of(first.getId(), second.getId())))
                .thenReturn(List.of(adult(first.getId()), adult(second.getId())));
    }

    private static DatCho booking() {
        DatCho booking = new DatCho();
        booking.setId(1L);
        booking.setSoNguoiLon(2);
        booking.setTongGiaBan(new BigDecimal("1700000"));
        return booking;
    }

    private static VeMayBay ticket(Long id, String amount) {
        VeMayBay ticket = new VeMayBay();
        ticket.setId(id);
        ticket.setHanhKhachId(id);
        ticket.setSoGhe("12A");
        ticket.setTongGia(new BigDecimal(amount));
        ticket.setGiaGoc(new BigDecimal("500000"));
        HangVeChuyenBay fare = new HangVeChuyenBay();
        fare.setId(7L);
        ticket.setHangVe(fare);
        return ticket;
    }

    private static HanhKhach adult(Long id) {
        HanhKhach passenger = new HanhKhach();
        passenger.setId(id);
        passenger.setLoaiHanhKhach(LoaiHanhKhach.NGUOI_LON);
        return passenger;
    }
}
