package com.team6.quanlyvemaybay.dto.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record VerifyResetCodeRequest(
        @NotBlank(message = "Email không được để trống")
        @Email(message = "Email không đúng định dạng")
        @Size(max = 100, message = "Email không vượt quá 100 ký tự")
        String email,

        @NotBlank(message = "Mã khôi phục không được để trống")
        @Pattern(regexp = "[0-9]{6}", message = "Mã khôi phục phải gồm 6 chữ số")
        String code
) {
}
