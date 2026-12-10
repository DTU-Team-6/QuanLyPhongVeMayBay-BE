package com.team6.quanlyvemaybay.service;

import com.team6.quanlyvemaybay.dto.auth.ResetPasswordRequest;
import com.team6.quanlyvemaybay.dto.auth.VerifyResetCodeRequest;
import com.team6.quanlyvemaybay.entity.NguoiDung;
import com.team6.quanlyvemaybay.entity.XacThucToken;
import com.team6.quanlyvemaybay.exception.BusinessException;
import com.team6.quanlyvemaybay.repository.NguoiDungRepository;
import com.team6.quanlyvemaybay.repository.XacThucTokenRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;

@Service
public class PasswordResetService {
    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);
    private static final XacThucToken.Loai RESET = XacThucToken.Loai.QUEN_MAT_KHAU;
    private final NguoiDungRepository nguoiDungRepository;
    private final XacThucTokenRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final PhienLamMoiService phienLamMoiService;
    private final Optional<JavaMailSender> mailSender;
    private final Clock clock;
    private final String mailFrom;
    private final String mailHost;
    private final SecureRandom random = new SecureRandom();

    public PasswordResetService(NguoiDungRepository nguoiDungRepository, XacThucTokenRepository tokenRepository,
                                PasswordEncoder passwordEncoder, PhienLamMoiService phienLamMoiService,
                                Optional<JavaMailSender> mailSender, Clock clock,
                                @Value("${app.auth.mail-from:}") String mailFrom,
                                @Value("${spring.mail.host:}") String mailHost) {
        this.nguoiDungRepository = nguoiDungRepository;
        this.tokenRepository = tokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.phienLamMoiService = phienLamMoiService;
        this.mailSender = mailSender;
        this.clock = clock;
        this.mailFrom = mailFrom;
        this.mailHost = mailHost;
    }

    @Transactional
    public void requestReset(String email) {
        if (mailHost.isBlank() || mailFrom.isBlank() || mailSender.isEmpty()) {
            throw mailUnavailable();
        }
        NguoiDung user = nguoiDungRepository.findByEmailForUpdate(email.strip().toLowerCase(Locale.ROOT))
                .orElse(null);
        if (user == null || user.getMatKhau() == null || user.getMatKhau().isBlank()
                || !Byte.valueOf((byte) 1).equals(user.getTrangThai())) {
            return;
        }

        String code = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
        tokenRepository.thuHoiTheoNguoiDung(user.getId(), RESET);
        tokenRepository.saveAndFlush(new XacThucToken(user.getId(), passwordEncoder.encode(code), RESET,
                Instant.now(clock).plus(Duration.ofMinutes(15))));
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(mailFrom);
        message.setTo(user.getTaiKhoanEmail());
        message.setSubject("Đặt lại mật khẩu Vân Việt");
        message.setText("Bạn đã yêu cầu đặt lại mật khẩu. Mã chỉ dùng một lần và hết hạn sau 15 phút:\n\n"
                + code
                + "\n\nNếu bạn không yêu cầu, hãy bỏ qua email này.");
        try {
            mailSender.orElseThrow(this::mailUnavailable).send(message);
        } catch (MailException exception) {
            log.error("Không thể gửi email khôi phục mật khẩu: {}", exception.getClass().getSimpleName());
            throw mailUnavailable();
        }
    }

    @Transactional
    public Optional<KetQuaXacNhan> verifyCode(VerifyResetCodeRequest request) {
        NguoiDung user = nguoiDungRepository.findByEmailForUpdate(request.email().strip().toLowerCase(Locale.ROOT))
                .orElse(null);
        if (user == null) return Optional.empty();
        if (!Byte.valueOf((byte) 1).equals(user.getTrangThai())
                || user.getMatKhau() == null || user.getMatKhau().isBlank()) {
            return Optional.empty();
        }
        XacThucToken token = tokenRepository
                .findFirstByUserIdAndLoaiTokenAndDaSuDungFalseOrderByIdDesc(user.getId(), RESET)
                .orElse(null);
        if (token == null || token.isDaSuDung() || !token.getHetHan().isAfter(Instant.now(clock))
                || !token.getTokenHash().startsWith("$2")) {
            return Optional.empty();
        }
        if (!passwordEncoder.matches(request.code(), token.getTokenHash())) {
            token.ghiNhanSai();
            return Optional.empty();
        }
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String grant = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        token.capNhatMaBam(hashGrant(grant));
        return Optional.of(new KetQuaXacNhan(grant, token.getHetHan()));
    }

    @Transactional
    public boolean reset(ResetPasswordRequest request, String grant, String refreshToken) {
        if (request.newPassword().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "PASSWORD_TOO_LONG",
                    "Mật khẩu không được vượt quá 72 byte khi mã hóa.");
        }
        if (grant == null || !grant.matches("[A-Za-z0-9_-]{43}")) return false;
        NguoiDung user = nguoiDungRepository.findByEmailForUpdate(request.email().strip().toLowerCase(Locale.ROOT))
                .orElse(null);
        if (user == null || !Byte.valueOf((byte) 1).equals(user.getTrangThai())
                || user.getMatKhau() == null || user.getMatKhau().isBlank()) {
            return false;
        }
        if (tokenRepository.suDungNeuHopLe(hashGrant(grant), user.getId(), RESET, Instant.now(clock)) != 1) {
            return false;
        }
        if (passwordEncoder.matches(request.newPassword(), user.getMatKhau())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "PASSWORD_UNCHANGED",
                    "Mật khẩu mới phải khác mật khẩu hiện tại.");
        }
        user.setMatKhau(passwordEncoder.encode(request.newPassword()));
        nguoiDungRepository.save(user);
        tokenRepository.thuHoiTheoNguoiDung(user.getId(), RESET);
        phienLamMoiService.thuHoiNguoiDungNgoaiPhienHienTai(user.getId(), refreshToken);
        return true;
    }

    private String hashGrant(String grant) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(("password-reset-verified:" + grant).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Không hỗ trợ SHA-256.", exception);
        }
    }

    public record KetQuaXacNhan(String grant, Instant hetHan) {}

    private BusinessException mailUnavailable() {
        return new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "MAIL_UNAVAILABLE",
                "Không thể gửi email lúc này. Vui lòng thử lại sau.");
    }
}
