package com.team6.quanlyvemaybay.repository;

import com.team6.quanlyvemaybay.entity.KhachHang;
import com.team6.quanlyvemaybay.entity.NguoiDung;
import com.team6.quanlyvemaybay.entity.enums.VaiTro;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(named = "CUSTOMER_FILTER_TEST_DATABASE_URL", matches = ".+")
@SpringBootTest(properties = "app.jwt.secret=test-only-secret-with-at-least-32-bytes")
class KhachHangFilterMysqlTest {
    @Autowired
    private NguoiDungRepository nguoiDungRepository;
    @Autowired
    private KhachHangRepository khachHangRepository;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        String url = System.getenv("CUSTOMER_FILTER_TEST_DATABASE_URL");
        URI target = URI.create(url.startsWith("jdbc:") ? url.substring(5) : url);
        if (!"mysql".equals(target.getScheme())
                || !("127.0.0.1".equals(target.getHost()) || "localhost".equals(target.getHost()))
                || !"/customer_filter_isolated_test".equals(target.getPath())) {
            throw new IllegalArgumentException("Chỉ chạy test trên MySQL cục bộ với database customer_filter_isolated_test.");
        }
        String user = System.getenv("CUSTOMER_FILTER_TEST_DATABASE_USER");
        String password = System.getenv("CUSTOMER_FILTER_TEST_DATABASE_PASSWORD");
        if (user == null || user.isBlank() || password == null || password.isBlank()) {
            throw new IllegalArgumentException("Cần user và mật khẩu riêng cho database kiểm thử cô lập.");
        }
        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.username", () -> user);
        registry.add("spring.datasource.password", () -> password);
    }

    @Test
    @Transactional
    void locDungTruongVaPhanTrangDongThoiGiuTimKiemCu() {
        String marker = "demo" + UUID.randomUUID().toString().replace("-", "");
        Long emailId = themKhach(marker + "@example.invalid", "Tên khác");
        Long nameId1 = themKhach("a" + UUID.randomUUID() + "@example.invalid", marker + " một");
        Long nameId2 = themKhach("b" + UUID.randomUUID() + "@example.invalid", marker + " hai");

        var email = khachHangRepository.findWithFilters(marker + "@", "EMAIL", PageRequest.of(0, 10));
        assertThat(email.getContent()).extracting(KhachHang::getNguoiDungId).containsExactly(emailId);
        var name = khachHangRepository.findWithFilters(marker, "HO_TEN", PageRequest.of(0, 1));
        assertThat(name.getTotalElements()).isEqualTo(2);
        assertThat(name.getTotalPages()).isEqualTo(2);
        assertThat(name.getContent()).extracting(KhachHang::getNguoiDungId).containsExactly(nameId2);
        var secondPage = khachHangRepository.findWithFilters(marker, "HO_TEN", PageRequest.of(1, 1));
        assertThat(secondPage.getContent()).extracting(KhachHang::getNguoiDungId).containsExactly(nameId1);
        var all = khachHangRepository.findWithFilters(marker, "TAT_CA", PageRequest.of(0, 10));
        assertThat(all.getContent()).extracting(KhachHang::getNguoiDungId)
                .containsExactlyInAnyOrder(emailId, nameId1, nameId2);
        assertThat(khachHangRepository.findWithFilters(null, "EMAIL", PageRequest.of(0, 10)).getTotalElements())
                .isGreaterThanOrEqualTo(3);
    }

    private Long themKhach(String email, String name) {
        NguoiDung user = new NguoiDung();
        user.setTaiKhoanEmail(email);
        user.setHoTen(name);
        user.setVaiTro(VaiTro.KHACH_HANG);
        user = nguoiDungRepository.saveAndFlush(user);
        KhachHang customer = new KhachHang();
        customer.setNguoiDung(user);
        return khachHangRepository.saveAndFlush(customer).getNguoiDungId();
    }
}
