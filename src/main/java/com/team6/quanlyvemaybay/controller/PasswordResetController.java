package com.team6.quanlyvemaybay.controller;

import com.team6.quanlyvemaybay.dto.auth.ForgotPasswordRequest;
import com.team6.quanlyvemaybay.dto.auth.ResetPasswordRequest;
import com.team6.quanlyvemaybay.dto.auth.VerifyResetCodeRequest;
import com.team6.quanlyvemaybay.dto.common.ApiResponse;
import com.team6.quanlyvemaybay.exception.BusinessException;
import com.team6.quanlyvemaybay.service.GioiHanQuenMatKhauService;
import com.team6.quanlyvemaybay.service.PasswordResetService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

@RestController
@RequestMapping("/api/v1/auth")
public class PasswordResetController {
    private final PasswordResetService service;
    private final GioiHanQuenMatKhauService gioiHan;
    private final boolean cookieSecure;
    private final Clock clock;

    public PasswordResetController(PasswordResetService service, GioiHanQuenMatKhauService gioiHan,
            @Value("${app.auth.cookie-secure:false}") boolean cookieSecure, Clock clock) {
        this.service = service;
        this.gioiHan = gioiHan;
        this.cookieSecure = cookieSecure;
        this.clock = clock;
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<Void>> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request, HttpServletRequest servletRequest) {
        if (!gioiHan.choPhep(request.email(), servletRequest.getRemoteAddr())) {
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, "PASSWORD_RESET_RATE_LIMITED",
                    "Đã gửi quá nhiều yêu cầu. Vui lòng thử lại sau.");
        }
        service.requestReset(request.email());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, resetCookie("", Duration.ZERO).toString())
                .body(ApiResponse.ok(null,
                        "Nếu tài khoản phù hợp tồn tại, hướng dẫn đặt lại mật khẩu sẽ được gửi qua email."));
    }

    @PostMapping("/verify-reset-code")
    public ResponseEntity<ApiResponse<Void>> verifyResetCode(@Valid @RequestBody VerifyResetCodeRequest request) {
        PasswordResetService.KetQuaXacNhan result = service.verifyCode(request)
                .orElseThrow(this::invalidCode);
        Duration remaining = Duration.between(Instant.now(clock), result.hetHan());
        if (remaining.toSeconds() <= 0) throw invalidCode();
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, resetCookie(result.grant(), remaining).toString())
                .body(ApiResponse.ok(null, "Xác nhận mã thành công."));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(@Valid @RequestBody ResetPasswordRequest request,
            @CookieValue(name = "password_reset", required = false) String grant,
            @CookieValue(name = "refresh_token", required = false) String refreshToken) {
        if (!service.reset(request, grant, refreshToken)) {
            throw invalidCode();
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, resetCookie("", Duration.ZERO).toString())
                .body(ApiResponse.ok(null, "Đặt lại mật khẩu thành công."));
    }

    private ResponseCookie resetCookie(String value, Duration maxAge) {
        return ResponseCookie.from("password_reset", value)
                .httpOnly(true).secure(cookieSecure).sameSite("Lax").path("/api/v1/auth")
                .maxAge(maxAge).build();
    }

    private BusinessException invalidCode() {
        return new BusinessException(HttpStatus.BAD_REQUEST, "PASSWORD_RESET_INVALID",
                "Mã khôi phục không hợp lệ hoặc đã hết hạn.");
    }
}
