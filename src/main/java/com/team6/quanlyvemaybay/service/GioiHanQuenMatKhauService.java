package com.team6.quanlyvemaybay.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Objects;

@Service
public class GioiHanQuenMatKhauService {
    private final JdbcTemplate jdbc;

    public GioiHanQuenMatKhauService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean choPhep(String email, String ip) {
        if (email == null || email.isBlank() || ip == null || ip.isBlank()) {
            throw new IllegalArgumentException("Email và địa chỉ IP không được để trống.");
        }
        if (!ghiNhan("IP", bam(ip), 10, 900)) {
            return false;
        }
        return ghiNhan("EMAIL", bam(email.strip().toLowerCase(Locale.ROOT)), 1, 60);
    }

    private boolean ghiNhan(String loai, String khoa, int gioiHan, int soGiay) {
        jdbc.update("""
                INSERT INTO gioi_han_quen_mat_khau (loai, khoa_bam, so_lan, het_han)
                VALUES (?, ?, 1, TIMESTAMPADD(SECOND, ?, UTC_TIMESTAMP(6)))
                ON DUPLICATE KEY UPDATE
                    so_lan = IF(het_han <= UTC_TIMESTAMP(6), 1, LEAST(so_lan + 1, ?)),
                    het_han = IF(het_han <= UTC_TIMESTAMP(6),
                        TIMESTAMPADD(SECOND, ?, UTC_TIMESTAMP(6)), het_han)
                """, loai, khoa, soGiay, gioiHan + 1, soGiay);
        // Đọc hiện hành thay vì snapshot REPEATABLE READ sau khi yêu cầu khác cập nhật cùng email.
        Integer soLan = jdbc.queryForObject("""
                SELECT so_lan FROM gioi_han_quen_mat_khau WHERE loai = ? AND khoa_bam = ? FOR UPDATE
                """, Integer.class, loai, khoa);
        return Objects.requireNonNull(soLan, "Không đọc được giới hạn quên mật khẩu.") <= gioiHan;
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    public void xoaGioiHanHetHan() {
        for (int i = 0; i < 20; i++) {
            if (jdbc.update("DELETE FROM gioi_han_quen_mat_khau WHERE het_han <= UTC_TIMESTAMP(6) LIMIT 500") < 500) {
                break;
            }
        }
    }

    private String bam(String giaTri) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(giaTri.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Không hỗ trợ SHA-256.", exception);
        }
    }
}
