package com.team6.quanlyvemaybay.controller;

import com.team6.quanlyvemaybay.dto.auth.ForgotPasswordRequest;
import com.team6.quanlyvemaybay.dto.auth.ResetPasswordRequest;
import com.team6.quanlyvemaybay.dto.common.ApiResponse;
import com.team6.quanlyvemaybay.exception.BusinessException;
import com.team6.quanlyvemaybay.service.GioiHanQuenMatKhauService;
import com.team6.quanlyvemaybay.service.PasswordResetService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class PasswordResetController {
    private final PasswordResetService service;
    private final GioiHanQuenMatKhauService gioiHan;

    public PasswordResetController(PasswordResetService service, GioiHanQuenMatKhauService gioiHan) {
        this.service = service;
        this.gioiHan = gioiHan;
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<Void>> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request, HttpServletRequest servletRequest) {
        if (!gioiHan.choPhep(request.email(), servletRequest.getRemoteAddr())) {
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, "PASSWORD_RESET_RATE_LIMITED",
                    "Đã gửi quá nhiều yêu cầu. Vui lòng thử lại sau.");
        }
        service.requestReset(request.email());
        return ResponseEntity.ok(ApiResponse.ok(null,
                "Nếu tài khoản phù hợp tồn tại, hướng dẫn đặt lại mật khẩu sẽ được gửi qua email."));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(@Valid @RequestBody ResetPasswordRequest request,
            @CookieValue(name = "refresh_token", required = false) String refreshToken) {
        if (!service.reset(request, refreshToken)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "PASSWORD_RESET_INVALID",
                    "Mã khôi phục không hợp lệ hoặc đã hết hạn.");
        }
        return ResponseEntity.ok(ApiResponse.ok(null, "Đặt lại mật khẩu thành công."));
    }
}
