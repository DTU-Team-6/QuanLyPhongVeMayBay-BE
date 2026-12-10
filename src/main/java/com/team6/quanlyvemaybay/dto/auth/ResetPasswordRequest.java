package com.team6.quanlyvemaybay.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Email;

public record ResetPasswordRequest(
        @NotBlank(message = "Email không được để trống")
        @Email(message = "Email không đúng định dạng")
        @Size(max = 100, message = "Email không vượt quá 100 ký tự")
        String email,

        @NotBlank(message = "Mã khôi phục không được để trống")
        @Pattern(regexp = "[0-9]{6}", message = "Mã khôi phục phải gồm 6 chữ số")
        String code,

        @NotBlank(message = "Mật khẩu mới không được để trống")
        @Size(min = 8, max = 72, message = "Mật khẩu mới phải có từ 8 đến 72 ký tự")
        @Pattern(regexp = "(?s)^(?=.*[a-z])(?=.*[A-Z])(?=.*[0-9]).+$",
                message = "Mật khẩu mới cần chữ hoa, chữ thường và số")
        String newPassword
) {
}
