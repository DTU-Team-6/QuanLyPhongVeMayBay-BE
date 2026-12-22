package com.team6.quanlyvemaybay.dto.payment;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record TransactionHistoryDto(
        Long datChoId,
        String maDatCho,
        String tuyenBay,
        LocalDate ngayDat,
        LocalDate ngayBay,
        BigDecimal giaTien,
        String trangThai,
        String phuongThucThanhToan,
        String maGiaoDich,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Instant hetHanGiuCho,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Instant thoiDiemMayChu
) {}
