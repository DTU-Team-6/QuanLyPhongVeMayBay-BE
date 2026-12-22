package com.team6.quanlyvemaybay.dto.payment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CloseReconciliationRequest(
        @NotNull KetQua ketQua,
        @NotBlank @Pattern(regexp = "[\\p{L}\\p{N} ._/:-]{1,100}") String maXacNhan,
        @Size(max = 250) String ghiChu
) {
    public enum KetQua {
        DA_HOAN_TIEN,
        KHONG_THU_TIEN
    }
}
