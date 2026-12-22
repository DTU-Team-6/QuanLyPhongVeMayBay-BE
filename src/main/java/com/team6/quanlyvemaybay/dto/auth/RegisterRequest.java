package com.team6.quanlyvemaybay.dto.auth;

import com.team6.quanlyvemaybay.entity.enums.GioiTinh;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record RegisterRequest(
        @NotBlank(message = "Email không được để trống")
        @Email(message = "Email không đúng định dạng")
        @Size(max = 100, message = "Email không vượt quá 100 ký tự")
        String email,

        @NotBlank(message = "Mật khẩu không được để trống")
        @Size(min = 8, max = 72, message = "Mật khẩu phải có từ 8 đến 72 ký tự")
        @Pattern(regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).{8,72}$",
                message = "Mật khẩu phải có chữ hoa, chữ thường và số")
        String password,

        @NotBlank(message = "Họ tên không được để trống")
        @Size(max = 100, message = "Họ tên không vượt quá 100 ký tự")
        String hoTen,

        @Pattern(regexp = "^\\+?[0-9 ]{8,20}$", message = "Số điện thoại không đúng định dạng")
        String soDienThoai,

        @Past(message = "Ngày sinh phải ở trong quá khứ")
        LocalDate ngaySinh,

        GioiTinh gioiTinh,

        @NotBlank(message = "CCCD / Hộ chiếu không được để trống")
        @Size(max = 20, message = "CCCD / Hộ chiếu không vượt quá 20 ký tự")
        @Pattern(regexp = "^\\s*[A-Za-z0-9]{6,20}\\s*$",
                message = "CCCD / Hộ chiếu gồm 6–20 chữ và số, không có khoảng trắng hay ký tự đặc biệt")
        String cmndPassport,

        @Size(max = 50, message = "Quốc tịch không vượt quá 50 ký tự")
        String quocTich,

        @Size(max = 250, message = "Địa chỉ không vượt quá 250 ký tự")
        String diaChi
) {
    public RegisterRequest(
            String email,
            String password,
            String hoTen,
            String soDienThoai,
            LocalDate ngaySinh,
            GioiTinh gioiTinh,
            String cmndPassport,
            String quocTich
    ) {
        this(email, password, hoTen, soDienThoai, ngaySinh, gioiTinh, cmndPassport, quocTich, null);
    }
}
