package com.team6.quanlyvemaybay.controller;

import com.team6.quanlyvemaybay.dto.booking.BookingRequest;
import com.team6.quanlyvemaybay.dto.booking.BookingResponse;
import com.team6.quanlyvemaybay.dto.booking.RoundTripBookingRequest;
import com.team6.quanlyvemaybay.dto.booking.RoundTripBookingResponse;
import com.team6.quanlyvemaybay.dto.common.ApiResponse;
import com.team6.quanlyvemaybay.service.DatChoService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/dat-cho")
public class DatChoController {

    private final DatChoService service;

    public DatChoController(DatChoService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<BookingResponse>> create(@Valid @RequestBody BookingRequest request,
            @RequestParam(required = false) UUID maYeuCau) {
        return ResponseEntity.ok(ApiResponse.ok(service.create(request, maYeuCau), "Tạo đặt chỗ và lưu thông tin hành khách thành công"));
    }

    @PostMapping("/{id}/huy")
    public ResponseEntity<ApiResponse<BookingResponse>> cancel(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(service.cancel(id), "Hủy đặt chỗ thành công"));
    }

    @PostMapping("/khu-hoi")
    public ResponseEntity<ApiResponse<RoundTripBookingResponse>> createRoundTrip(
            @Valid @RequestBody RoundTripBookingRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.createRoundTrip(request), "Tạo đặt chỗ khứ hồi thành công"));
    }

    @PostMapping("/khu-hoi/thanh-toan-chung")
    public ApiResponse<BookingResponse> createCombinedRoundTrip(@Valid @RequestBody RoundTripBookingRequest request) {
        return ApiResponse.ok(service.createCombinedRoundTrip(request), "Tạo đặt chỗ khứ hồi thành công");
    }
}
