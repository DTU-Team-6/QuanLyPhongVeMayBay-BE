package com.team6.quanlyvemaybay.dto.booking;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.team6.quanlyvemaybay.dto.flight.AirportSummaryDto;
import com.team6.quanlyvemaybay.dto.flight.FlightTimeDto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Chi tiết đơn đặt chỗ và danh sách vé đã đặt (không chứa giaGoc / tongGiaGoc).
 */
public record BookingDetailResponse(
        Long datChoId,
        String maDatCho,
        String loaiChuyenBay,
        String trangThai,
        LocalDateTime ngayDat,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Instant hetHanGiuCho,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Instant thoiDiemMayChu,
        String hoTenNguoiDat,
        String emailNguoiDat,
        String soDienThoaiNguoiDat,
        Integer soNguoiLon,
        Integer soTreEm,
        Integer soEmBe,
        BigDecimal tongGiaBan,
        List<TicketDetailItem> ve,
        List<PaymentDetailItem> thanhToan
) {
    public record TicketDetailItem(
            Long veId,
            String maVe,
            String chieuBay,
            String trangThai,
            String soGhe,
            Boolean daInVe,
            Long chuyenBayId,
            String maChuyenBay,
            String maHang,
            String tenHangHangKhong,
            AirportSummaryDto sanBayDi,
            AirportSummaryDto sanBayDen,
            FlightTimeDto thoiGianKhoiHanh,
            FlightTimeDto thoiGianHaCanh,
            Long thoiLuongPhut,
            String trangThaiChuyenBay,
            String loaiKhoang,
            Integer hanhLyXachTayKg,
            Integer hanhLyKyGuiKg,
            Integer goiHanhLyId,
            BigDecimal cuocHanhLy,
            BigDecimal giaBan,
            BigDecimal thuePhi,
            BigDecimal tongGia,
            PassengerDetailItem hanhKhach
    ) {}

    public record PassengerDetailItem(
            Long hanhKhachId,
            String hoTen,
            String loaiHanhKhach,
            LocalDate ngaySinh,
            String gioiTinh,
            String email,
            String soDienThoai,
            String cmndPassport
    ) {}

    public record PaymentDetailItem(
            String maGiaoDich,
            String maGiaoDichDoiTac,
            String phuongThuc,
            BigDecimal soTien,
            String trangThai,
            LocalDateTime thoiGianThanhToan
    ) {}
}
