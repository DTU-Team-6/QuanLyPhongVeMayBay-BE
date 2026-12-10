package com.team6.quanlyvemaybay.service;

import com.team6.quanlyvemaybay.dto.common.PageResponse;
import com.team6.quanlyvemaybay.dto.payment.CloseReconciliationRequest;
import com.team6.quanlyvemaybay.dto.payment.PaymentCallbackResponse;
import com.team6.quanlyvemaybay.entity.DatCho;
import com.team6.quanlyvemaybay.entity.ThanhToan;
import com.team6.quanlyvemaybay.entity.VeMayBay;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiDatCho;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiThanhToan;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiVe;
import com.team6.quanlyvemaybay.exception.BusinessException;
import com.team6.quanlyvemaybay.exception.ResourceNotFoundException;
import com.team6.quanlyvemaybay.repository.DatChoRepository;
import com.team6.quanlyvemaybay.repository.ThanhToanRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Service
public class DoiSoatThanhToanService {
    static final String CAN_DOI_SOAT = "CAN_DOI_SOAT:";
    static final String PAYPAL_CAPTURE_PENDING = "PAYPAL_CAPTURE_PENDING:";
    private static final String DA_DOI_SOAT = "DA_DOI_SOAT:";
    private static final String LICH_SU = "\nCa đã đóng trước đó:\n";
    private static final String CA_DOI_SOAT = "\nCa đối soát:\n";
    private final ThanhToanRepository repository;
    private final DatChoRepository datChoRepository;

    public DoiSoatThanhToanService(ThanhToanRepository repository, DatChoRepository datChoRepository) {
        this.repository = repository;
        this.datChoRepository = datChoRepository;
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
        if (daTungDongCa(payment)) {
            reason = "Cổng báo khoản thu sau khi phòng vé đã đóng ca";
        } else if (booking.getTrangThai() == TrangThaiDatCho.DA_HUY) {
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
        payment.setGhiChu(reason == null ? description
                : CAN_DOI_SOAT + " " + reason + ". " + description + lichSuDongCa(payment));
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
        payment.setGhiChu(CAN_DOI_SOAT + " " + reason + lichSuDongCa(payment));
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
        } else if (daDongCa(payment)) {
            description = payment.getTrangThai() == TrangThaiThanhToan.DA_HOAN_TIEN
                    ? "Phòng vé đã ghi nhận khoản hoàn tiền."
                    : "Phòng vé đã xác nhận giao dịch chưa thu tiền.";
        }
        return response(payment, description, needsReview);
    }

    static boolean canDoiSoat(ThanhToan payment) {
        return payment.getGhiChu() != null && payment.getGhiChu().startsWith(CAN_DOI_SOAT);
    }

    private static boolean daDongCa(ThanhToan payment) {
        return payment.getGhiChu() != null && payment.getGhiChu().startsWith(DA_DOI_SOAT);
    }

    static boolean daDongCaVoiLyDo(ThanhToan payment, String partnerId, String lyDo) {
        if (!daDongCa(payment) || (StringUtils.hasText(partnerId)
                && !Objects.equals(partnerId, payment.getMaGiaoDichDoiTac()))) {
            return false;
        }
        String note = payment.getGhiChu();
        int start = note.indexOf(CA_DOI_SOAT);
        if (start < 0) return false;
        String previousReason = note.substring(start + CA_DOI_SOAT.length()).lines().findFirst().orElse("");
        return previousReason.equals(CAN_DOI_SOAT + " " + lyDo);
    }

    static boolean daTungDongCa(ThanhToan payment) {
        return !lichSuDongCa(payment).isEmpty();
    }

    private static String lichSuDongCa(ThanhToan payment) {
        String note = payment.getGhiChu();
        if (note == null) return "";
        if (daDongCa(payment)) return LICH_SU + note;
        int start = note.indexOf(LICH_SU);
        return start < 0 ? "" : note.substring(start);
    }

    @Transactional(readOnly = true)
    public PageResponse<PaymentCallbackResponse> danhSachCanDoiSoat(int page, int size) {
        return PageResponse.of(repository.findByGhiChuStartingWithOrderByThoiGianThanhToanDescIdDesc(
                        CAN_DOI_SOAT, PageRequest.of(Math.max(0, page), Math.clamp(size, 1, 100)))
                .map(payment -> response(payment, payment.getGhiChu().substring(CAN_DOI_SOAT.length()).strip(), true)));
    }

    @Transactional
    public PaymentCallbackResponse dongCa(String maGiaoDich, CloseReconciliationRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()
                || auth.getAuthorities().stream().noneMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()))) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Chỉ quản trị viên được đóng ca đối soát.");
        }
        var ids = repository.findReferenceByMaGiaoDich(maGiaoDich).orElseThrow(DoiSoatThanhToanService::paymentNotFound);
        DatCho booking = datChoRepository.findForUpdate(ids.getDatChoId()).orElseThrow(DoiSoatThanhToanService::paymentNotFound);
        ThanhToan payment = repository.findForUpdate(ids.getId()).orElseThrow(DoiSoatThanhToanService::paymentNotFound);
        boolean refunded = request.ketQua() == CloseReconciliationRequest.KetQua.DA_HOAN_TIEN;
        TrangThaiThanhToan target = refunded ? TrangThaiThanhToan.DA_HOAN_TIEN : TrangThaiThanhToan.THAT_BAI;
        String evidence = DA_DOI_SOAT + " " + request.ketQua() + " " + request.maXacNhan().strip();

        if (daDongCa(payment) && payment.getTrangThai() == target && payment.getGhiChu().startsWith(evidence + "\n")) {
            return toResponse(payment, "");
        }
        if (!canDoiSoat(payment)) {
            throw new BusinessException(HttpStatus.CONFLICT, "RECONCILIATION_NOT_OPEN", "Ca đối soát đã đổi trạng thái.");
        }
        if (!refunded && payment.getTrangThai() != TrangThaiThanhToan.CHO_XU_LY) {
            throw new BusinessException(HttpStatus.CONFLICT, "PAYMENT_ALREADY_CAPTURED",
                    "Giao dịch đã ghi nhận khoản thu. Cần xác nhận hoàn tiền trước khi đóng đối soát.");
        }
        if (refunded && payment.getTrangThai() == TrangThaiThanhToan.THANH_CONG
                && booking.getTrangThai() == TrangThaiDatCho.DA_THANH_TOAN
                && repository.findOtherSettledPayments(booking.getId(), payment.getId()).isEmpty()) {
            throw new BusinessException(HttpStatus.CONFLICT, "REFUND_REQUIRES_TICKET_REVIEW",
                    "Khoản thu này có thể là giao dịch duy nhất thanh toán cho vé đã xuất. Cần xử lý vé trước khi đóng ca.");
        }

        String detail = StringUtils.hasText(request.ghiChu()) ? "\nGhi chú: " + request.ghiChu().strip() : "";
        payment.setGhiChu(evidence + "\nNgười ghi nhận: " + auth.getName() + "\nThời điểm: " + LocalDateTime.now()
                + CA_DOI_SOAT + payment.getGhiChu() + detail);
        payment.setTrangThai(target);
        return toResponse(payment, "");
    }

    private static ResourceNotFoundException paymentNotFound() {
        return new ResourceNotFoundException("PAYMENT_NOT_FOUND", "Không tìm thấy giao dịch thanh toán.");
    }

    private static PaymentCallbackResponse response(ThanhToan payment, String description, boolean needsReview) {
        return new PaymentCallbackResponse(payment.getMaGiaoDich(), payment.getDatCho().getMaDatCho(),
                payment.getSoTien(), payment.getPhuongThuc(), payment.getTrangThai(), payment.getMaGiaoDichDoiTac(),
                description, payment.getThoiGianThanhToan(), needsReview);
    }
}
