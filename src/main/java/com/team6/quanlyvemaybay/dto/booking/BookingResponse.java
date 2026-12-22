package com.team6.quanlyvemaybay.dto.booking;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.math.BigDecimal;
import java.time.Instant;

public record BookingResponse(Long id, String maDatCho, BigDecimal tongGiaBan, String trangThai, int soHanhKhach,
                              @JsonFormat(shape = JsonFormat.Shape.STRING) Instant hetHanGiuCho) {}
