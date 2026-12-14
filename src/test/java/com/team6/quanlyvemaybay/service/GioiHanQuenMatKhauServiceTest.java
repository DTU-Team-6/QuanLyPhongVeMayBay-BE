package com.team6.quanlyvemaybay.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GioiHanQuenMatKhauServiceTest {
    @Mock private JdbcTemplate jdbc;
    private GioiHanQuenMatKhauService service;

    @BeforeEach
    void setUp() {
        service = new GioiHanQuenMatKhauService(jdbc);
    }

    @Test
    void allowsTenthIpRequestButRejectsEleventh() {
        when(jdbc.queryForObject(anyString(), eq(Integer.class), anyString(), anyString()))
                .thenReturn(10, 1, 11);

        assertTrue(service.choPhep("first@example.com", "192.0.2.1"));
        assertFalse(service.choPhep("second@example.com", "192.0.2.1"));
        verify(jdbc, times(3)).queryForObject(anyString(), eq(Integer.class), anyString(), anyString());
    }

    @Test
    void rejectsRepeatedEmailAcrossIpsAndNormalizesItsCase() {
        when(jdbc.queryForObject(anyString(), eq(Integer.class), anyString(), anyString()))
                .thenReturn(1, 1, 1, 2);

        assertTrue(service.choPhep(" User@Example.com ", "192.0.2.1"));
        assertFalse(service.choPhep("user@example.com", "192.0.2.2"));

        ArgumentCaptor<String> emailHashes = ArgumentCaptor.forClass(String.class);
        verify(jdbc, times(2)).queryForObject(anyString(), eq(Integer.class), eq("EMAIL"), emailHashes.capture());
        assertEquals(emailHashes.getAllValues().get(0), emailHashes.getAllValues().get(1));
    }
}
