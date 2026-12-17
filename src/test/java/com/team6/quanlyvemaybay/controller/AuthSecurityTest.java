package com.team6.quanlyvemaybay.controller;

import com.team6.quanlyvemaybay.dto.auth.AuthUserResponse;
import com.team6.quanlyvemaybay.dto.auth.PersonalInfoResponse;
import com.team6.quanlyvemaybay.dto.auth.AvatarUpdateResponse;
import com.team6.quanlyvemaybay.dto.auth.AvatarUploadSignatureResponse;
import com.team6.quanlyvemaybay.entity.enums.GioiTinh;
import com.team6.quanlyvemaybay.entity.enums.VaiTro;
import com.team6.quanlyvemaybay.exception.GlobalExceptionHandler;
import com.team6.quanlyvemaybay.service.AuthService;
import com.team6.quanlyvemaybay.service.CloudinaryAvatarService;
import com.team6.quanlyvemaybay.service.ChuyenBayService;
import com.team6.quanlyvemaybay.service.GioiHanQuenMatKhauService;
import com.team6.quanlyvemaybay.service.PhienLamMoiService;
import com.team6.quanlyvemaybay.service.PasswordResetService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {AuthController.class, PasswordResetController.class, ChuyenBayController.class})
@Import({com.team6.quanlyvemaybay.config.SecurityConfig.class, GlobalExceptionHandler.class})
class AuthSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private CloudinaryAvatarService cloudinaryAvatarService;

    @MockitoBean
    private PhienLamMoiService phienLamMoiService;

    @MockitoBean
    private PasswordResetService passwordResetService;

    @MockitoBean
    private GioiHanQuenMatKhauService gioiHanQuenMatKhauService;

    @MockitoBean
    private java.time.Clock clock;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private ChuyenBayService chuyenBayService;

    @BeforeEach
    void setUp() {
        when(gioiHanQuenMatKhauService.choPhep(any(), any())).thenReturn(true);
    }

    @Test
    void staleAccessCookieDoesNotBlockPublicFlightsOrCsrf() throws Exception {
        when(chuyenBayService.getTopCheapFlights(10)).thenReturn(java.util.List.of());

        mockMvc.perform(get("/api/v1/flights/top-cheap")
                        .cookie(new Cookie("access_token", "expired-token")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray());
        mockMvc.perform(get("/api/v1/auth/csrf")
                        .cookie(new Cookie("access_token", "expired-token")))
                .andExpect(status().isNoContent());
        verifyNoInteractions(jwtDecoder);
    }

    @Test
    void staleAccessCookieDoesNotBlockLoggingInAgain() throws Exception {
        when(authService.login(any())).thenReturn(new AuthService.LoginResult(
                new AuthUserResponse(42L, "user@example.com", "Nguyễn Văn A", VaiTro.KHACH_HANG),
                new PhienLamMoiService.KetQua("refresh-token", "new-access-token",
                        java.time.Instant.parse("2030-01-01T00:00:00Z"), false)
        ));

        mockMvc.perform(post("/api/v1/auth/login")
                        .cookie(new Cookie("access_token", "expired-token"), new Cookie("XSRF-TOKEN", "csrf-value"))
                        .header("X-XSRF-TOKEN", "csrf-value")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"user@example.com","password":"password-123"}
                                """))
                .andExpect(status().isOk())
                .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.containsString("access_token=new-access-token")));
        verifyNoInteractions(jwtDecoder);
    }

    @Test
    void logoutClearsBothCookiesEvenWithExpiredToken() throws Exception {
        var result = mockMvc.perform(post("/api/v1/auth/logout")
                        .cookie(new Cookie("access_token", "expired-token"), new Cookie("XSRF-TOKEN", "csrf-value"))
                        .header("X-XSRF-TOKEN", "csrf-value"))
                .andExpect(status().isNoContent())
                .andReturn();

        org.assertj.core.api.Assertions.assertThat(result.getResponse().getHeaders("Set-Cookie"))
                .hasSize(2)
                .allSatisfy(cookie -> org.assertj.core.api.Assertions.assertThat(cookie)
                        .contains("Max-Age=0", "Path=/", "HttpOnly", "SameSite=Lax"))
                .anySatisfy(cookie -> org.assertj.core.api.Assertions.assertThat(cookie).startsWith("access_token="))
                .anySatisfy(cookie -> org.assertj.core.api.Assertions.assertThat(cookie).startsWith("refresh_token="));
        verifyNoInteractions(jwtDecoder);
    }

    @Test
    void logoutStillRequiresCsrfToken() throws Exception {
        mockMvc.perform(post("/api/v1/auth/logout"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void refreshRequiresCsrfEvenWhenAccessTokenHasExpired() throws Exception {
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(new Cookie("access_token", "expired-token")))
                .andExpect(status().isForbidden());
    }

    @Test
    void refreshIgnoresExpiredAccessCookieAndRotatesCookies() throws Exception {
        when(phienLamMoiService.lamMoi("refresh-token")).thenReturn(
                new PhienLamMoiService.KetQua("new-refresh", "new-access",
                        java.time.Instant.parse("2030-01-01T00:00:00Z"), false));
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .cookie(new Cookie("access_token", "expired-token"),
                                new Cookie("refresh_token", "refresh-token"),
                                new Cookie("XSRF-TOKEN", "csrf-value"))
                        .header("X-XSRF-TOKEN", "csrf-value"))
                .andExpect(status().isNoContent())
                .andExpect(header().string("Set-Cookie",
                        org.hamcrest.Matchers.containsString("access_token=new-access")));
        verifyNoInteractions(jwtDecoder);
    }

    @Test
    void staleAccessCookieStillCannotReadPrivateProfile() throws Exception {
        when(jwtDecoder.decode("expired-token")).thenThrow(new BadJwtException("Token expired"));

        mockMvc.perform(get("/api/v1/auth/me")
                        .cookie(new Cookie("access_token", "expired-token")))
                .andExpect(status().isUnauthorized());
    }
    @Test
    void csrfEndpointSetsReadableCsrfCookie() throws Exception {
        mockMvc.perform(get("/api/v1/auth/csrf"))
                .andExpect(status().isNoContent())
                .andExpect(header().string("Set-Cookie",
                        org.hamcrest.Matchers.containsString("XSRF-TOKEN=")));
    }

    @Test
    void postLoginWithoutCsrfTokenIsRejectedAsProblemJson() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"user@example.com","password":"password-123"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"))
                .andExpect(jsonPath("$.details").isArray());
    }

    @Test
    void registrationValidatesIdentityAndAsciiPasswordRequirements() throws Exception {
        when(authService.register(any())).thenReturn(
                new AuthUserResponse(42L, "user@example.com", "Nguyễn Văn A", VaiTro.KHACH_HANG));

        for (String document : new String[]{"123456", "A".repeat(20)}) {
            mockMvc.perform(post("/api/v1/auth/register")
                            .cookie(new Cookie("XSRF-TOKEN", "csrf-value"))
                            .header("X-XSRF-TOKEN", "csrf-value")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"email":"user@example.com","password":"Password1",
                                     "hoTen":"Nguyễn Văn A","cmndPassport":"%s"}
                                    """.formatted(document)))
                    .andExpect(status().isCreated());
        }

        for (String document : new String[]{"", "12345", "AB 1234", "A".repeat(21)}) {
            mockMvc.perform(post("/api/v1/auth/register")
                            .cookie(new Cookie("XSRF-TOKEN", "csrf-value"))
                            .header("X-XSRF-TOKEN", "csrf-value")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"email":"user@example.com","password":"Password1",
                                     "hoTen":"Nguyễn Văn A","cmndPassport":"%s"}
                                    """.formatted(document)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.details[?(@.field == 'cmndPassport')]").isNotEmpty());
        }

        for (String password : new String[]{"password1", "PASSWORD1", "éÉ123456"}) {
            mockMvc.perform(post("/api/v1/auth/register")
                            .cookie(new Cookie("XSRF-TOKEN", "csrf-value"))
                            .header("X-XSRF-TOKEN", "csrf-value")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"email":"user@example.com","password":"%s",
                                     "hoTen":"Nguyễn Văn A","cmndPassport":"ABC123"}
                                    """.formatted(password)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.details[?(@.field == 'password')]").isNotEmpty());
        }
    }

    @Test
    void passwordRecoveryAllowsAnonymousWithCsrfAndIgnoresExpiredAccessCookie() throws Exception {
        when(clock.instant()).thenReturn(java.time.Instant.parse("2026-11-19T00:00:00Z"));
        when(passwordResetService.verifyCode(any())).thenReturn(java.util.Optional.of(
                new PasswordResetService.KetQuaXacNhan("A".repeat(43), java.time.Instant.parse("2026-11-19T00:01:00Z"))));
        when(passwordResetService.reset(any(), nullable(String.class), nullable(String.class))).thenReturn(true);
        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .cookie(new Cookie("access_token", "expired-token"), new Cookie("XSRF-TOKEN", "csrf-value"))
                        .header("X-XSRF-TOKEN", "csrf-value")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"user@example.com\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/auth/verify-reset-code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"user@example.com\",\"code\":\"012345\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/auth/verify-reset-code")
                        .cookie(new Cookie("access_token", "expired-token"), new Cookie("XSRF-TOKEN", "csrf-value"))
                        .header("X-XSRF-TOKEN", "csrf-value")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"user@example.com\",\"code\":\"012345\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("password_reset="),
                        org.hamcrest.Matchers.containsString("HttpOnly"),
                        org.hamcrest.Matchers.containsString("Max-Age=60"),
                        org.hamcrest.Matchers.containsString("SameSite=Lax"))));
        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"user@example.com\",\"newPassword\":\"Newpass123\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .cookie(new Cookie("XSRF-TOKEN", "csrf-value"), new Cookie("password_reset", "A".repeat(43)))
                        .header("X-XSRF-TOKEN", "csrf-value")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"user@example.com\",\"newPassword\":\"Newpass123\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.containsString("Max-Age=0")));
        verifyNoInteractions(jwtDecoder);
    }

    @Test
    void incorrectCodeDoesNotGrantPasswordReset() throws Exception {
        when(passwordResetService.verifyCode(any())).thenReturn(java.util.Optional.empty());
        mockMvc.perform(post("/api/v1/auth/verify-reset-code")
                        .cookie(new Cookie("XSRF-TOKEN", "csrf-value"))
                        .header("X-XSRF-TOKEN", "csrf-value")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"user@example.com\",\"code\":\"999999\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PASSWORD_RESET_INVALID"))
                .andExpect(header().doesNotExist("Set-Cookie"));
    }

    @Test
    void passwordRecoveryRejectsRateLimitedRequestsBeforeSendingEmail() throws Exception {
        when(gioiHanQuenMatKhauService.choPhep(any(), any())).thenReturn(false);
        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .cookie(new Cookie("XSRF-TOKEN", "csrf-value"))
                        .header("X-XSRF-TOKEN", "csrf-value")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"user@example.com\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("PASSWORD_RESET_RATE_LIMITED"))
                .andExpect(jsonPath("$.details").isArray());
        verify(gioiHanQuenMatKhauService).choPhep("user@example.com", "127.0.0.1");
        verifyNoInteractions(passwordResetService);
    }

    @Test
    void loginWithCsrfTokenSetsHttpOnlyAccessCookie() throws Exception {
        when(authService.login(any())).thenReturn(new AuthService.LoginResult(
                new AuthUserResponse(42L, "user@example.com", "Nguyễn Văn A", VaiTro.KHACH_HANG),
                new PhienLamMoiService.KetQua("refresh-token", "signed-access-token",
                        java.time.Instant.parse("2030-01-01T00:00:00Z"), false)
        ));

        mockMvc.perform(post("/api/v1/auth/login")
                        .cookie(new Cookie("XSRF-TOKEN", "csrf-value"))
                        .header("X-XSRF-TOKEN", "csrf-value")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"user@example.com","password":"password-123"}
                                """))
                .andExpect(status().isOk())
                .andExpect(header().string("Set-Cookie",
                        org.hamcrest.Matchers.containsString("access_token=signed-access-token")))
                .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.containsString("HttpOnly")));
    }

    @Test
    void loginAcceptsLegacyEmailWithoutFormatValidation() throws Exception {
        when(authService.login(any())).thenReturn(new AuthService.LoginResult(
                new AuthUserResponse(42L, "legacy", "Nguyễn Văn A", VaiTro.KHACH_HANG),
                new PhienLamMoiService.KetQua("refresh-token", "access-token",
                        java.time.Instant.parse("2030-01-01T00:00:00Z"), false)));

        mockMvc.perform(post("/api/v1/auth/login")
                        .cookie(new Cookie("XSRF-TOKEN", "csrf-value"))
                        .header("X-XSRF-TOKEN", "csrf-value")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"legacy\",\"password\":\"password-123\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void loginStillRejectsBlankOrOverlongEmail() throws Exception {
        for (String email : new String[] {" ", "a".repeat(101)}) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .cookie(new Cookie("XSRF-TOKEN", "csrf-value"))
                            .header("X-XSRF-TOKEN", "csrf-value")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + email + "\",\"password\":\"password-123\"}"))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(authService);
    }

    @Test
    void customerTokenCannotAccessStaffReports() throws Exception {
        when(jwtDecoder.decode("customer-token")).thenReturn(Jwt.withTokenValue("customer-token")
                .header("alg", "HS256")
                .subject("42")
                .claim("role", VaiTro.KHACH_HANG.name())
                .build());

        mockMvc.perform(get("/api/v1/reports")
                        .cookie(new Cookie("access_token", "customer-token")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void missingAccessTokenCannotReadCurrentUser() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void changePasswordRequiresAuthenticationAndCsrf() throws Exception {
        mockMvc.perform(post("/api/v1/auth/change-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword":"old-password","newPassword":"new-password"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void authenticatedUserCanUpdateOwnProfileWithCsrf() throws Exception {
        when(jwtDecoder.decode("customer-token")).thenReturn(Jwt.withTokenValue("customer-token")
                .header("alg", "HS256")
                .subject("42")
                .claim("role", VaiTro.KHACH_HANG.name())
                .build());
        when(authService.updatePersonalInfo(anyLong(), any())).thenReturn(
                new PersonalInfoResponse(
                        42L, "user@example.com", "Nguyễn Văn B", "+84901234567",
                        null, GioiTinh.Khac,
                        "Đà Nẵng", null, VaiTro.KHACH_HANG, "123456789", "Việt Nam"
                )
        );

        mockMvc.perform(MockMvcRequestBuilders.put("/api/v1/auth/me")
                        .cookie(new Cookie("access_token", "customer-token"))
                        .cookie(new Cookie("XSRF-TOKEN", "csrf-value"))
                        .header("X-XSRF-TOKEN", "csrf-value")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"hoTen":"Nguyễn Văn B","soDienThoai":"+84901234567",
                                 "ngaySinh":null,"gioiTinh":"Khac","diaChi":"Đà Nẵng",
                                 "cmndPassport":"123456789","quocTich":"Việt Nam"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hoTen").value("Nguyễn Văn B"))
                .andExpect(jsonPath("$.data.email").value("user@example.com"))
                .andExpect(jsonPath("$.data.cmndPassport").value("123456789"))
                .andExpect(jsonPath("$.data.quocTich").value("Việt Nam"));
    }

    @Test
    void updatePersonalInfoRequiresAuthenticationEvenWithCsrf() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.put("/api/v1/auth/me")
                        .cookie(new Cookie("XSRF-TOKEN", "csrf-value"))
                        .header("X-XSRF-TOKEN", "csrf-value")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"hoTen":"Nguyễn Văn B","soDienThoai":null,
                                 "ngaySinh":null,"gioiTinh":"Khac","diaChi":null}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void updatePersonalInfoRejectsInvalidCustomerFields() throws Exception {
        when(jwtDecoder.decode("customer-token")).thenReturn(Jwt.withTokenValue("customer-token")
                .header("alg", "HS256")
                .subject("42")
                .claim("role", VaiTro.KHACH_HANG.name())
                .build());

        mockMvc.perform(MockMvcRequestBuilders.put("/api/v1/auth/me")
                        .cookie(new Cookie("access_token", "customer-token"))
                        .cookie(new Cookie("XSRF-TOKEN", "csrf-value"))
                        .header("X-XSRF-TOKEN", "csrf-value")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"hoTen":"Nguyễn Văn B","gioiTinh":"Khac",
                                 "cmndPassport":"123456789012345678901","quocTich":"   "}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details[?(@.field == 'cmndPassport')]").isNotEmpty())
                .andExpect(jsonPath("$.details[?(@.field == 'quocTich')]").isNotEmpty());
    }

    @Test
    void profileIdentityIsOptionalButMustHaveValidFormatWhenProvided() throws Exception {
        when(jwtDecoder.decode("customer-token")).thenReturn(Jwt.withTokenValue("customer-token")
                .header("alg", "HS256")
                .subject("42")
                .claim("role", VaiTro.KHACH_HANG.name())
                .build());
        when(authService.updatePersonalInfo(anyLong(), any())).thenReturn(
                new PersonalInfoResponse(42L, "user@example.com", "Nguyễn Văn B", null,
                        null, GioiTinh.Khac, null, null, VaiTro.KHACH_HANG, null, "Việt Nam"));

        for (String document : new String[]{"", "ABC123", "A".repeat(20)}) {
            mockMvc.perform(MockMvcRequestBuilders.put("/api/v1/auth/me")
                            .cookie(new Cookie("access_token", "customer-token"), new Cookie("XSRF-TOKEN", "csrf-value"))
                            .header("X-XSRF-TOKEN", "csrf-value")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"hoTen":"Nguyễn Văn B","gioiTinh":"Khac","cmndPassport":"%s"}
                                    """.formatted(document)))
                    .andExpect(status().isOk());
        }
        for (String document : new String[]{"12345", "AB 1234", "A".repeat(21)}) {
            mockMvc.perform(MockMvcRequestBuilders.put("/api/v1/auth/me")
                            .cookie(new Cookie("access_token", "customer-token"), new Cookie("XSRF-TOKEN", "csrf-value"))
                            .header("X-XSRF-TOKEN", "csrf-value")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"hoTen":"Nguyễn Văn B","gioiTinh":"Khac","cmndPassport":"%s"}
                                    """.formatted(document)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.details[?(@.field == 'cmndPassport')]").isNotEmpty());
        }
    }

    @Test
    void avatarEndpointsRequireAuthenticationAndCsrf() throws Exception {
        mockMvc.perform(post("/api/v1/auth/avatar/upload-signature")
                        .cookie(new Cookie("XSRF-TOKEN", "csrf-value"))
                        .header("X-XSRF-TOKEN", "csrf-value"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/avatar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"publicId":"avatar_42_0123456789abcdef0123456789abcdef"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void authenticatedUserCanRequestAvatarUploadSignatureWithCsrf() throws Exception {
        when(jwtDecoder.decode("customer-token")).thenReturn(Jwt.withTokenValue("customer-token")
                .header("alg", "HS256")
                .subject("42")
                .claim("role", VaiTro.KHACH_HANG.name())
                .build());
        when(cloudinaryAvatarService.createUploadSignature(42L)).thenReturn(new AvatarUploadSignatureResponse(
                "cloud", "api-key", "https://api.cloudinary.com/v1_1/cloud/image/upload",
                123L, "avatar_42_0123456789abcdef0123456789abcdef",
                "signed-value", "avatar-preset", "jpg,png,webp", 5 * 1024 * 1024
        ));

        mockMvc.perform(post("/api/v1/auth/avatar/upload-signature")
                        .cookie(new Cookie("access_token", "customer-token"))
                        .cookie(new Cookie("XSRF-TOKEN", "csrf-value"))
                        .header("X-XSRF-TOKEN", "csrf-value"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.publicId").value("avatar_42_0123456789abcdef0123456789abcdef"))
                .andExpect(jsonPath("$.data.maxFileSize").value(5 * 1024 * 1024));
    }

    @Test
    void authenticatedUserCanSaveAvatarWithCsrf() throws Exception {
        when(jwtDecoder.decode("customer-token")).thenReturn(Jwt.withTokenValue("customer-token")
                .header("alg", "HS256")
                .subject("42")
                .claim("role", VaiTro.KHACH_HANG.name())
                .build());
        when(cloudinaryAvatarService.updateAvatar(anyLong(),
                org.mockito.ArgumentMatchers.eq("avatar_42_0123456789abcdef0123456789abcdef")))
                .thenReturn(new AvatarUpdateResponse(
                        new PersonalInfoResponse(
                                42L, "user@example.com", "Nguyễn Văn A", null, null, GioiTinh.Khac,
                                null, "https://res.cloudinary.com/cloud/image/upload/avatar.jpg",
                                VaiTro.KHACH_HANG, null, "Việt Nam"
                        ),
                        AvatarUpdateResponse.OldAvatarCleanupStatus.NOT_REQUIRED
                ));

        mockMvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/avatar")
                        .cookie(new Cookie("access_token", "customer-token"))
                        .cookie(new Cookie("XSRF-TOKEN", "csrf-value"))
                        .header("X-XSRF-TOKEN", "csrf-value")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"publicId":"avatar_42_0123456789abcdef0123456789abcdef"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.profile.anhDaiDien")
                        .value("https://res.cloudinary.com/cloud/image/upload/avatar.jpg"))
                .andExpect(jsonPath("$.data.oldAvatarCleanupStatus").value("NOT_REQUIRED"));
    }

    @Test
    void authenticatedUserCanChangePasswordWithCsrf() throws Exception {
        when(jwtDecoder.decode("customer-token")).thenReturn(Jwt.withTokenValue("customer-token")
                .header("alg", "HS256")
                .subject("42")
                .claim("role", VaiTro.KHACH_HANG.name())
                .build());

        mockMvc.perform(post("/api/v1/auth/change-password")
                        .cookie(new Cookie("access_token", "customer-token"))
                        .cookie(new Cookie("XSRF-TOKEN", "csrf-value"))
                        .header("X-XSRF-TOKEN", "csrf-value")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword":"old-password","newPassword":"éÉ123456"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[?(@.field == 'newPassword')]").isNotEmpty());
        verifyNoInteractions(authService);

        mockMvc.perform(post("/api/v1/auth/change-password")
                        .cookie(new Cookie("access_token", "customer-token"))
                        .cookie(new Cookie("XSRF-TOKEN", "csrf-value"))
                        .header("X-XSRF-TOKEN", "csrf-value")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword":"old-password","newPassword":"NewPassword1"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Đổi mật khẩu thành công"));
    }
}
