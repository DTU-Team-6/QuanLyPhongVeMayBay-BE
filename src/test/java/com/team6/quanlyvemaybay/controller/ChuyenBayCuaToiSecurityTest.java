package com.team6.quanlyvemaybay.controller;

import com.team6.quanlyvemaybay.config.SecurityConfig;
import com.team6.quanlyvemaybay.dto.flight.ChuyenBayCuaToiResponse;
import com.team6.quanlyvemaybay.exception.GlobalExceptionHandler;
import com.team6.quanlyvemaybay.service.ChuyenBayCuaToiService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ChuyenBayCuaToiController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class ChuyenBayCuaToiSecurityTest {
    @Autowired MockMvc mvc;
    @MockitoBean ChuyenBayCuaToiService service;
    @MockitoBean JwtDecoder jwtDecoder;

    @Test
    void khachVangLaiTraCuuBangMaVeKhongCanDangNhap() throws Exception {
        when(service.traCuu(any(), anyString())).thenReturn(new ChuyenBayCuaToiResponse(List.of()));

        mvc.perform(post("/api/v1/chuyen-bay/cua-toi/tra-cuu")
                        .cookie(new Cookie("XSRF-TOKEN", "csrf-value"))
                        .header("X-XSRF-TOKEN", "csrf-value")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"maVe":"VE1234ABCD","email":"khach@example.com","soDienThoai":"0912345678"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.chuyenBay").isArray());
    }

    @Test
    void cookieAccessTokenHetHanKhongChanTraCuuCongKhai() throws Exception {
        when(jwtDecoder.decode("expired-token")).thenThrow(new BadJwtException("Token expired"));
        when(service.traCuu(any(), anyString())).thenReturn(new ChuyenBayCuaToiResponse(List.of()));

        mvc.perform(post("/api/v1/chuyen-bay/cua-toi/tra-cuu")
                        .cookie(new Cookie("access_token", "expired-token"), new Cookie("XSRF-TOKEN", "csrf-value"))
                        .header("X-XSRF-TOKEN", "csrf-value")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"maDatCho":"MH002","email":"khach@example.com","soDienThoai":"0912345678"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200));
    }

    @Test
    void thieuCsrfVanBiTuChoi403() throws Exception {
        mvc.perform(post("/api/v1/chuyen-bay/cua-toi/tra-cuu")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"maDatCho":"MH002","email":"khach@example.com","soDienThoai":"0912345678"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }
}
