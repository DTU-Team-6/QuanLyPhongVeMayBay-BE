package com.team6.quanlyvemaybay.service;

import com.team6.quanlyvemaybay.dto.auth.ResetPasswordRequest;
import com.team6.quanlyvemaybay.dto.auth.VerifyResetCodeRequest;
import com.team6.quanlyvemaybay.entity.NguoiDung;
import com.team6.quanlyvemaybay.entity.XacThucToken;
import com.team6.quanlyvemaybay.exception.BusinessException;
import com.team6.quanlyvemaybay.repository.NguoiDungRepository;
import com.team6.quanlyvemaybay.repository.XacThucTokenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PasswordResetServiceTest {
    private static final Instant NOW = Instant.parse("2026-11-19T00:00:00Z");
    private static final String CODE = "012345";
    @Mock private NguoiDungRepository users;
    @Mock private XacThucTokenRepository tokens;
    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    @Mock private PhienLamMoiService sessions;
    @Mock private JavaMailSender mail;
    private PasswordResetService service;

    @BeforeEach
    void setUp() {
        service = new PasswordResetService(users, tokens, encoder, sessions, Optional.of(mail),
                Clock.fixed(NOW, ZoneOffset.UTC), "sender@example.com", "smtp.example.com");
    }

    @Test
    void requestStoresHashAndSendsExpiringCode() {
        NguoiDung user = user();
        when(users.findByEmailForUpdate("user@example.com")).thenReturn(Optional.of(user));
        service.requestReset(" User@example.com ");

        ArgumentCaptor<XacThucToken> stored = ArgumentCaptor.forClass(XacThucToken.class);
        ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(tokens).saveAndFlush(stored.capture());
        verify(mail).send(sent.capture());
        String text = sent.getValue().getText();
        String code = text.split("\\n\\n")[1];
        assertTrue(code.matches("[0-9]{6}"));
        assertTrue(encoder.matches(code, stored.getValue().getTokenHash()));
        assertEquals(NOW.plusSeconds(900), stored.getValue().getHetHan());
        assertFalse(text.contains("https://"));
        verify(tokens).thuHoiTheoNguoiDung(42L, XacThucToken.Loai.QUEN_MAT_KHAU);
    }

    @Test
    void nonexistentAndOAuthOnlyUsersAreNotSentMail() {
        when(users.findByEmailForUpdate("missing@example.com")).thenReturn(Optional.empty());
        NguoiDung oauth = user();
        oauth.setMatKhau(null);
        when(users.findByEmailForUpdate("oauth@example.com")).thenReturn(Optional.of(oauth));
        service.requestReset("missing@example.com");
        service.requestReset("oauth@example.com");
        verifyNoInteractions(tokens, mail);
    }

    @Test
    void mailFailureIsReported() {
        when(users.findByEmailForUpdate("user@example.com")).thenReturn(Optional.of(user()));
        doThrow(new MailSendException("failed")).when(mail).send(any(SimpleMailMessage.class));
        BusinessException error = assertThrows(BusinessException.class, () -> service.requestReset("user@example.com"));
        assertEquals("MAIL_UNAVAILABLE", error.getCode());
    }

    @Test
    void validCodeGrantsOneTimeResetWithoutChangingPassword() {
        NguoiDung user = user();
        XacThucToken token = token(NOW.plusSeconds(60));
        when(users.findByEmailForUpdate("user@example.com")).thenReturn(Optional.of(user));
        when(tokens.findFirstByUserIdAndLoaiTokenAndDaSuDungFalseOrderByIdDesc(42L, XacThucToken.Loai.QUEN_MAT_KHAU))
                .thenReturn(Optional.of(token));
        var result = service.verifyCode(new VerifyResetCodeRequest("user@example.com", CODE)).orElseThrow();
        assertTrue(result.grant().matches("[A-Za-z0-9_-]{43}"));
        assertEquals(NOW.plusSeconds(60), result.hetHan());
        assertNotEquals(result.grant(), token.getTokenHash());
        assertEquals("old-hash", user.getMatKhau());
        assertTrue(service.verifyCode(new VerifyResetCodeRequest("user@example.com", CODE)).isEmpty());
        when(tokens.suDungNeuHopLe(eq(token.getTokenHash()), eq(42L), eq(XacThucToken.Loai.QUEN_MAT_KHAU), eq(NOW)))
                .thenReturn(1, 0);
        assertTrue(service.reset(new ResetPasswordRequest("user@example.com", "Newpass123"), result.grant(), "current"));
        assertTrue(encoder.matches("Newpass123", user.getMatKhau()));
        verify(tokens).thuHoiTheoNguoiDung(42L, XacThucToken.Loai.QUEN_MAT_KHAU);
        verify(sessions).thuHoiNguoiDungNgoaiPhienHienTai(42L, "current");
        assertFalse(service.reset(new ResetPasswordRequest("user@example.com", "Newpass123"), result.grant(), "current"));
    }

    @Test
    void expiredCodeCannotChangePassword() {
        NguoiDung user = user();
        when(users.findByEmailForUpdate("user@example.com")).thenReturn(Optional.of(user));
        when(tokens.findFirstByUserIdAndLoaiTokenAndDaSuDungFalseOrderByIdDesc(42L, XacThucToken.Loai.QUEN_MAT_KHAU))
                .thenReturn(Optional.of(token(NOW)));
        assertTrue(service.verifyCode(new VerifyResetCodeRequest("user@example.com", CODE)).isEmpty());
        verify(users, never()).save(any());
        verifyNoInteractions(sessions);
    }

    @Test
    void fiveWrongCodesInvalidateTheCode() {
        NguoiDung user = user();
        XacThucToken token = token(NOW.plusSeconds(60));
        when(users.findByEmailForUpdate("user@example.com")).thenReturn(Optional.of(user));
        when(tokens.findFirstByUserIdAndLoaiTokenAndDaSuDungFalseOrderByIdDesc(42L, XacThucToken.Loai.QUEN_MAT_KHAU))
                .thenReturn(Optional.of(token));
        for (int i = 0; i < 5; i++) {
            assertTrue(service.verifyCode(new VerifyResetCodeRequest("user@example.com", "999999")).isEmpty());
        }
        assertEquals(5, token.getSoLanThu());
        assertTrue(token.isDaSuDung());
        verify(users, never()).save(any());
        verifyNoInteractions(sessions);
    }

    @Test
    void resetRequiresAnUnexpiredGrantForTheSpecifiedAccount() {
        assertFalse(service.reset(new ResetPasswordRequest("user@example.com", "Newpass123"), null, null));
        NguoiDung other = user();
        other.setId(43L);
        when(users.findByEmailForUpdate("other@example.com")).thenReturn(Optional.of(other));
        assertFalse(service.reset(new ResetPasswordRequest("other@example.com", "Newpass123"), "A".repeat(43), null));
        verify(tokens).suDungNeuHopLe(anyString(), eq(43L), eq(XacThucToken.Loai.QUEN_MAT_KHAU), eq(NOW));
        verify(users, never()).save(any());
        verifyNoInteractions(sessions);
    }

    private XacThucToken token(Instant expires) {
        return new XacThucToken(42L, encoder.encode(CODE), XacThucToken.Loai.QUEN_MAT_KHAU, expires);
    }

    private NguoiDung user() {
        NguoiDung user = new NguoiDung();
        user.setId(42L);
        user.setTaiKhoanEmail("user@example.com");
        user.setMatKhau("old-hash");
        user.setTrangThai((byte) 1);
        return user;
    }
}
