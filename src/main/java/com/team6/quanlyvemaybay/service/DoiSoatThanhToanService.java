package com.team6.quanlyvemaybay.service;

import com.team6.quanlyvemaybay.dto.common.PageResponse;
import com.team6.quanlyvemaybay.dto.payment.PaymentCallbackResponse;
import com.team6.quanlyvemaybay.entity.DatCho;
import com.team6.quanlyvemaybay.entity.ThanhToan;
import com.team6.quanlyvemaybay.entity.VeMayBay;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiDatCho;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiThanhToan;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiVe;
import com.team6.quanlyvemaybay.exception.BusinessException;
import com.team6.quanlyvemaybay.repository.ThanhToanRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class DoiSoatThanhToanService {
    static final String CAN_DOI_SOAT = "CAN_DOI_SOAT:";
    static final String PAYPAL_CAPTURE_PENDING = "PAYPAL_CAPTURE_PENDING:";
    private final ThanhToanRepository repository;

    public DoiSoatThanhToanService(ThanhToanRepository repository) {
        this.repository = repository;
    }

    void kiemTraKhongCoGiaoDichDangCho(Long datChoId) {
        if (!repository.findBlockingPayments(datChoId).isEmpty()) {
            throw paymentInProgress();
        }
    }

    static BusinessException paymentInProgress() {
        return new BusinessException(HttpStatus.CONFLICT, "PAYMENT_IN_PROGRESS",
                "Cổng thanh toán còn giao dịch chưa có kết quả. Vui lòng thử lại sau khi giao dịch được xác nhận.");
    }

    // Các luồng gọi giữ khóa đặt chỗ và giao dịch trước khi ghi nhận khoản đã thu.
    static void ghiNhanTienDaThu(ThanhToan payment, List<VeMayBay> tickets, String partnerId, String description) {
        DatCho booking = payment.getDatCho();
        String reason = null;
        if (booking.getTrangThai() == TrangThaiDatCho.DA_HUY) {
            reason = "Đơn đã hủy";
        } else if (booking.getTrangThai() == TrangThaiDatCho.DA_THANH_TOAN) {
            reason = "Đơn đã được thanh toán bằng giao dịch khác";
        } else if (payment.getSoTien().compareTo(booking.getTongGiaBan()) != 0
                || !VeMayBayService.tongTienSauHuyHopLe(booking, tickets)) {
            reason = "Số tiền đã thu không khớp giá trị còn lại của đơn";
        } else {
            booking.setTrangThai(TrangThaiDatCho.DA_THANH_TOAN);
            tickets.stream().filter(ticket -> ticket.getTrangThai() == TrangThaiVe.CHO_THANH_TOAN)
                    .forEach(ticket -> ticket.setTrangThai(TrangThaiVe.DA_THANH_TOAN));
        }

        payment.setTrangThai(TrangThaiThanhToan.THANH_CONG);
        payment.setMaGiaoDichDoiTac(partnerId);
        payment.setGhiChu(reason == null ? description : CAN_DOI_SOAT + " " + reason + ". " + description);
        payment.setThoiGianThanhToan(LocalDateTime.now());
    }

    static boolean choXacNhanPayPal(ThanhToan payment) {
        String note = payment.getGhiChu();
        return payment.getTrangThai() == TrangThaiThanhToan.CHO_XU_LY && note != null
                && (note.startsWith(PAYPAL_CAPTURE_PENDING) || note.startsWith("PayPal đang xử lý capture ")
                    || canDoiSoat(payment));
    }

    static void danhDauChoDoiSoat(ThanhToan payment, String partnerId, String reason) {
        if (StringUtils.hasText(partnerId)) {
            payment.setMaGiaoDichDoiTac(partnerId);
        }
        payment.setGhiChu(CAN_DOI_SOAT + " " + reason);
    }

    static void ghiNhanTienBatThuong(ThanhToan payment, String partnerId, String reason) {
        danhDauChoDoiSoat(payment, partnerId, reason);
        payment.setTrangThai(TrangThaiThanhToan.THANH_CONG);
        payment.setThoiGianThanhToan(LocalDateTime.now());
    }

    static PaymentCallbackResponse toResponse(ThanhToan payment, String description) {
        boolean needsReview = canDoiSoat(payment);
        if (needsReview) {
            description = payment.getTrangThai() == TrangThaiThanhToan.THANH_CONG
                    ? "Cổng thanh toán đã thu tiền. Phòng vé đang đối soát giao dịch này."
                    : "Phòng vé đang kiểm tra kết quả với cổng thanh toán.";
        }
        return response(payment, description, needsReview);
    }

    static boolean canDoiSoat(ThanhToan payment) {
        return payment.getGhiChu() != null && payment.getGhiChu().startsWith(CAN_DOI_SOAT);
    }

    @Transactional(readOnly = true)
    public PageResponse<PaymentCallbackResponse> danhSachCanDoiSoat(int page, int size) {
        return PageResponse.of(repository.findByGhiChuStartingWithOrderByThoiGianThanhToanDescIdDesc(
                        CAN_DOI_SOAT, PageRequest.of(Math.max(0, page), Math.clamp(size, 1, 100)))
                .map(payment -> response(payment, payment.getGhiChu().substring(CAN_DOI_SOAT.length()).strip(), true)));
    }

    private static PaymentCallbackResponse response(ThanhToan payment, String description, boolean needsReview) {
        return new PaymentCallbackResponse(payment.getMaGiaoDich(), payment.getDatCho().getMaDatCho(),
                payment.getSoTien(), payment.getPhuongThuc(), payment.getTrangThai(), payment.getMaGiaoDichDoiTac(),
                description, payment.getThoiGianThanhToan(), needsReview);
    }
}
