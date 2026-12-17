package com.team6.quanlyvemaybay.dto.khachhang;

import com.team6.quanlyvemaybay.entity.enums.GioiTinh;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record CapNhatKhachHangRequest(
        @NotBlank(message = "Email không được để trống")
        @Email(message = "Email không đúng định dạng")
        @Size(max = 100, message = "Email không vượt quá 100 ký tự")
        String email,

        @NotBlank(message = "Họ tên không được để trống")
        @Size(max = 100, message = "Họ tên không vượt quá 100 ký tự")
        String hoTen,

        @Size(max = 20, message = "Số điện thoại không vượt quá 20 ký tự")
        @Pattern(regexp = "^\\+?[0-9][0-9 ]{7,19}$", message = "Số điện thoại không đúng định dạng")
        String soDienThoai,

        @Past(message = "Ngày sinh phải ở trong quá khứ")
        LocalDate ngaySinh,

        @NotNull(message = "Giới tính không được để trống")
        GioiTinh gioiTinh,

        @Size(max = 255, message = "Địa chỉ không vượt quá 255 ký tự")
        String diaChi,

        @Size(max = 20, message = "CCCD / Hộ chiếu không vượt quá 20 ký tự")
        @Pattern(regexp = "^\\s*(?:[A-Za-z0-9]{6,20})?\\s*$",
                message = "CCCD / Hộ chiếu gồm 6–20 chữ và số, không có khoảng trắng hay ký tự đặc biệt")
        String cmndPassport,

        @NotBlank(message = "Quốc tịch không được để trống")
        @Size(max = 50, message = "Quốc tịch không vượt quá 50 ký tự")
        String quocTich,

        @NotBlank(message = "Hạng khách hàng không được để trống")
        @Pattern(regexp = "Member|Silver|Gold|Diamond", message = "Hạng khách hàng không hợp lệ")
        String xepHang,

        @NotNull(message = "Điểm tích lũy không được để trống")
        @Min(value = 0, message = "Điểm tích lũy không được âm")
        Integer diemTichLuy
) {
}
