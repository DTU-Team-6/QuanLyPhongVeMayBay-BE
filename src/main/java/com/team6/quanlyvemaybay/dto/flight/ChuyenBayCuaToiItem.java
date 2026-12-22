package com.team6.quanlyvemaybay.dto.flight;

import com.team6.quanlyvemaybay.entity.enums.TrangThaiChuyenBay;

public record ChuyenBayCuaToiItem(
        Long chuyenBayId,
        String maChuyenBay,
        String tenHangHangKhong,
        AirportSummaryDto sanBayDi,
        AirportSummaryDto sanBayDen,
        FlightTimeDto thoiGianKhoiHanh,
        FlightTimeDto thoiGianHaCanh,
        TrangThaiChuyenBay trangThaiChuyenBay,
        Long thoiLuongPhut,
        String loaiKhoang,
        Integer hanhLyXachTayKg,
        Integer hanhLyKyGuiKg
) {
    public ChuyenBayCuaToiItem(
            Long chuyenBayId,
            String maChuyenBay,
            String tenHangHangKhong,
            AirportSummaryDto sanBayDi,
            AirportSummaryDto sanBayDen,
            FlightTimeDto thoiGianKhoiHanh,
            FlightTimeDto thoiGianHaCanh,
            TrangThaiChuyenBay trangThaiChuyenBay
    ) {
        this(chuyenBayId, maChuyenBay, tenHangHangKhong, sanBayDi, sanBayDen,
                thoiGianKhoiHanh, thoiGianHaCanh, trangThaiChuyenBay, null, null, null, null);
    }
}
