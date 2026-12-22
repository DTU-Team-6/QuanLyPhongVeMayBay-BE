package com.team6.quanlyvemaybay.controller;

import com.team6.quanlyvemaybay.dto.booking.BookingDetailResponse;
import com.team6.quanlyvemaybay.dto.booking.BookingRequest;
import com.team6.quanlyvemaybay.dto.booking.BookingResponse;
import com.team6.quanlyvemaybay.dto.booking.RoundTripBookingRequest;
import com.team6.quanlyvemaybay.dto.booking.RoundTripBookingResponse;
import com.team6.quanlyvemaybay.dto.common.ApiResponse;
import com.team6.quanlyvemaybay.service.DatChoService;
import com.team6.quanlyvemaybay.service.GopKhuHoiService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/dat-cho")
public class DatChoController {

    private final DatChoService service;
    private final GopKhuHoiService gopKhuHoiService;

    public DatChoController(DatChoService service, GopKhuHoiService gopKhuHoiService) {
        this.service = service;
        this.gopKhuHoiService = gopKhuHoiService;
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<BookingDetailResponse>> getDetail(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(service.getDetail(id), "Lấy chi tiết đặt chỗ thành công"));
    }

    @GetMapping("/ma/{maDatCho}")
    public ResponseEntity<ApiResponse<BookingDetailResponse>> getDetailByCode(@PathVariable String maDatCho) {
        return ResponseEntity.ok(ApiResponse.ok(service.getDetailByCode(maDatCho), "Lấy chi tiết đặt chỗ thành công"));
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

    public record GopKhuHoiRequest(@NotNull @Positive Long donThuNhat, @NotNull @Positive Long donThuHai) {}

    @PostMapping("/khu-hoi/gop")
    public ApiResponse<BookingResponse> mergeRoundTrip(@Valid @RequestBody GopKhuHoiRequest request) {
        return ApiResponse.ok(gopKhuHoiService.gopKhuHoi(request.donThuNhat(), request.donThuHai()),
                "Đã gộp hai chiều vào một mã đặt chỗ");
    }
}
