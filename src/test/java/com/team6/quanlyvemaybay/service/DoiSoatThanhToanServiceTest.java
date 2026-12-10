package com.team6.quanlyvemaybay.service;

import com.team6.quanlyvemaybay.dto.payment.CloseReconciliationRequest;
import com.team6.quanlyvemaybay.dto.payment.CloseReconciliationRequest.KetQua;
import com.team6.quanlyvemaybay.entity.DatCho;
import com.team6.quanlyvemaybay.entity.ThanhToan;
import com.team6.quanlyvemaybay.entity.enums.PhuongThucThanhToan;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiDatCho;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiThanhToan;
import com.team6.quanlyvemaybay.exception.BusinessException;
import com.team6.quanlyvemaybay.repository.DatChoRepository;
import com.team6.quanlyvemaybay.repository.ThanhToanRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DoiSoatThanhToanServiceTest {
    @Mock private ThanhToanRepository payments;
    @Mock private DatChoRepository bookings;
    @InjectMocks private DoiSoatThanhToanService service;

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void ghiNhanHoanTienVaXuLyYeuCauLapLai() {
        signIn("ADMIN");
        var payment = payment(TrangThaiThanhToan.THANH_CONG);
        var request = new CloseReconciliationRequest(KetQua.DA_HOAN_TIEN, "REFUND-01", "Đã kiểm tra toàn bộ khoản thu");

        var result = service.dongCa("TX-001", request);
        String audit = payment.getGhiChu();

        assertThat(result.trangThai()).isEqualTo(TrangThaiThanhToan.DA_HOAN_TIEN);
        assertThat(result.canDoiSoat()).isFalse();
        assertThat(audit).startsWith("DA_DOI_SOAT: DA_HOAN_TIEN REFUND-01\n")
                .contains("admin-123", "Đã kiểm tra toàn bộ khoản thu", "Ca cần kiểm tra");
        assertThat(service.dongCa("TX-001", request)).isEqualTo(result);
        assertThat(payment.getGhiChu()).isEqualTo(audit);
        assertThat(payment.getDatCho().getTrangThai()).isEqualTo(TrangThaiDatCho.CHO_THANH_TOAN);
    }

    @Test
    void nhanVienKhongDuocDongCa() {
        signIn("NHAN_VIEN");
        var request = new CloseReconciliationRequest(KetQua.KHONG_THU_TIEN, "REVIEW-01", null);

        assertThatThrownBy(() -> service.dongCa("TX-001", request)).isInstanceOfSatisfying(BusinessException.class,
                error -> assertThat(error.getCode()).isEqualTo("ACCESS_DENIED"));
        verifyNoInteractions(payments, bookings);
    }

    @Test
    void khoanThuDaXacNhanKhongDuocDongBangKetQuaChuaThuTien() {
        signIn("ADMIN");
        var payment = payment(TrangThaiThanhToan.THANH_CONG);
        var request = new CloseReconciliationRequest(KetQua.KHONG_THU_TIEN, "REVIEW-01", null);

        assertThatThrownBy(() -> service.dongCa("TX-001", request)).isInstanceOfSatisfying(BusinessException.class,
                error -> assertThat(error.getCode()).isEqualTo("PAYMENT_ALREADY_CAPTURED"));
        assertThat(DoiSoatThanhToanService.canDoiSoat(payment)).isTrue();
    }

    @Test
    void khoanThuBaoMuonMoLaiDoiSoatVaGiuLichSu() {
        signIn("ADMIN");
        var payment = payment(TrangThaiThanhToan.CHO_XU_LY);
        var request = new CloseReconciliationRequest(KetQua.KHONG_THU_TIEN, "REVIEW-01", null);

        assertThat(service.dongCa("TX-001", request).trangThai()).isEqualTo(TrangThaiThanhToan.THAT_BAI);
        assertThat(DoiSoatThanhToanService.canDoiSoat(payment)).isFalse();
        DoiSoatThanhToanService.danhDauChoDoiSoat(payment, "PARTNER-01", "Cổng báo kiểm tra lại");
        DoiSoatThanhToanService.ghiNhanTienDaThu(payment, List.of(), "PARTNER-01", "Cổng báo đã thu tiền");

        assertThat(payment.getDatCho().getTrangThai()).isEqualTo(TrangThaiDatCho.CHO_THANH_TOAN);
        assertThat(payment.getTrangThai()).isEqualTo(TrangThaiThanhToan.THANH_CONG);
        assertThat(DoiSoatThanhToanService.canDoiSoat(payment)).isTrue();
        assertThat(payment.getGhiChu()).contains("sau khi phòng vé đã đóng ca", "REVIEW-01", "admin-123");
    }

    @Test
    void khongDongHoanTienKhiKhoanThuCoTheLaThanhToanDuyNhatCuaVe() {
        signIn("ADMIN");
        var payment = payment(TrangThaiThanhToan.THANH_CONG);
        payment.getDatCho().setTrangThai(TrangThaiDatCho.DA_THANH_TOAN);
        var request = new CloseReconciliationRequest(KetQua.DA_HOAN_TIEN, "REFUND-01", null);

        assertThatThrownBy(() -> service.dongCa("TX-001", request)).isInstanceOfSatisfying(BusinessException.class,
                error -> assertThat(error.getCode()).isEqualTo("REFUND_REQUIRES_TICKET_REVIEW"));
        assertThat(DoiSoatThanhToanService.canDoiSoat(payment)).isTrue();
    }

    private ThanhToan payment(TrangThaiThanhToan status) {
        var booking = new DatCho();
        booking.setId(3L);
        booking.setMaDatCho("BOOK-001");
        booking.setTongGiaBan(BigDecimal.valueOf(100000));
        var payment = new ThanhToan("TX-001", booking, PhuongThucThanhToan.VNPAY, booking.getTongGiaBan(), status);
        payment.setId(9L);
        payment.setGhiChu(DoiSoatThanhToanService.CAN_DOI_SOAT + " Ca cần kiểm tra");
        var ref = mock(ThanhToanRepository.PaymentReference.class);
        when(ref.getId()).thenReturn(payment.getId());
        when(ref.getDatChoId()).thenReturn(booking.getId());
        when(payments.findReferenceByMaGiaoDich(payment.getMaGiaoDich())).thenReturn(Optional.of(ref));
        when(bookings.findForUpdate(booking.getId())).thenReturn(Optional.of(booking));
        when(payments.findForUpdate(payment.getId())).thenReturn(Optional.of(payment));
        return payment;
    }

    private static void signIn(String role) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                "admin-123", null, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }
}
