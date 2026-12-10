package com.team6.quanlyvemaybay.service;

import com.team6.quanlyvemaybay.entity.DatCho;
import com.team6.quanlyvemaybay.entity.VeMayBay;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiChuyenBay;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiVe;
import com.team6.quanlyvemaybay.exception.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class GiuChoService {
    private final Clock clock;
    private final long soPhutGiuCho;

    public GiuChoService(Clock clock, @Value("${app.booking.hold-minutes:30}") long soPhutGiuCho) {
        if (soPhutGiuCho < 1) {
            throw new IllegalArgumentException("Thời hạn giữ chỗ phải lớn hơn 0 phút.");
        }
        this.clock = clock;
        this.soPhutGiuCho = soPhutGiuCho;
    }

    LocalDateTime gioHienTai() {
        return LocalDateTime.now(clock);
    }

    Instant thoiDiemHienTai() {
        return clock.instant();
    }

    LocalDateTime mocHetHan() {
        return gioHienTai().minusMinutes(soPhutGiuCho);
    }

    boolean daHetHan(DatCho datCho) {
        return !datCho.getNgayDat().isAfter(mocHetHan());
    }

    Instant thoiDiemHetHan(DatCho datCho) {
        return datCho.getNgayDat().plusMinutes(soPhutGiuCho).atZone(clock.getZone()).toInstant();
    }

    void kiemTraConHan(DatCho datCho) {
        if (daHetHan(datCho)) {
            throw new BusinessException(HttpStatus.CONFLICT, "BOOKING_EXPIRED",
                    "Đơn đã hết thời hạn giữ chỗ. Vui lòng đặt vé lại.");
        }
    }

    void kiemTraChuyenBayConMo(List<VeMayBay> tickets) {
        LocalDateTime now = gioHienTai();
        boolean unavailable = tickets.stream()
                .filter(ve -> ve.getTrangThai() == TrangThaiVe.CHO_THANH_TOAN)
                .map(ve -> ve.getHangVe().getChuyenBay())
                .anyMatch(flight -> flight.getTrangThai() == TrangThaiChuyenBay.DA_HUY
                        || !flight.getThoiGianKhoiHanh().isAfter(now));
        if (unavailable) {
            throw new BusinessException(HttpStatus.CONFLICT, "BOOKING_FLIGHT_UNAVAILABLE",
                    "Đơn có chuyến bay đã khởi hành hoặc đã bị hủy.");
        }
    }
}
