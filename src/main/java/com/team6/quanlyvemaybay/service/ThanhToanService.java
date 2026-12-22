package com.team6.quanlyvemaybay.service;

import com.team6.quanlyvemaybay.dto.common.PageResponse;
import com.team6.quanlyvemaybay.dto.payment.CreatePaymentUrlRequest;
import com.team6.quanlyvemaybay.dto.payment.PaymentUrlResponse;
import com.team6.quanlyvemaybay.dto.payment.TransactionHistoryDto;
import com.team6.quanlyvemaybay.entity.DatCho;
import com.team6.quanlyvemaybay.entity.ThanhToan;
import com.team6.quanlyvemaybay.entity.VeMayBay;
import com.team6.quanlyvemaybay.entity.enums.ChieuBay;
import com.team6.quanlyvemaybay.entity.enums.LoaiChuyenBay;
import com.team6.quanlyvemaybay.entity.enums.PhuongThucThanhToan;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiDatCho;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiThanhToan;
import com.team6.quanlyvemaybay.exception.BusinessException;
import com.team6.quanlyvemaybay.exception.ResourceNotFoundException;
import com.team6.quanlyvemaybay.repository.DatChoRepository;
import com.team6.quanlyvemaybay.repository.ThanhToanRepository;
import com.team6.quanlyvemaybay.repository.VeMayBayRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Service điều phối tạo URL thanh toán và xem lịch sử giao dịch.
 */
@Service
public class ThanhToanService {

    private final DatChoRepository datChoRepository;
    private final ThanhToanRepository thanhToanRepository;
    private final VeMayBayRepository veMayBayRepository;
    private final VnPayService vnPayService;
    private final PayPalService payPalService;
    private final GiuChoService giuChoService;

    public ThanhToanService(DatChoRepository datChoRepository,
                            ThanhToanRepository thanhToanRepository,
                            VeMayBayRepository veMayBayRepository,
                            VnPayService vnPayService,
                            PayPalService payPalService, GiuChoService giuChoService) {
        this.datChoRepository = datChoRepository;
        this.thanhToanRepository = thanhToanRepository;
        this.veMayBayRepository = veMayBayRepository;
        this.vnPayService = vnPayService;
        this.payPalService = payPalService;
        this.giuChoService = giuChoService;
    }

    @Transactional
    public PaymentUrlResponse createPaymentUrl(CreatePaymentUrlRequest req, String clientIp) {
        DatCho datCho = datChoRepository.findForUpdate(req.datChoId())
                .orElseThrow(() -> new ResourceNotFoundException("BOOKING_NOT_FOUND", "Không tìm thấy đơn đặt chỗ với ID: " + req.datChoId()));
        DatChoService.kiemTraChuDon(datCho);

        PhuongThucThanhToan phuongThuc = req.phuongThuc() != null ? req.phuongThuc() : PhuongThucThanhToan.VNPAY;
        if (datCho.getTrangThai() == TrangThaiDatCho.CHO_THANH_TOAN) {
            giuChoService.kiemTraConHan(datCho);
            List<VeMayBay> tickets = veMayBayRepository.findAllForUpdate(datCho.getId());
            giuChoService.kiemTraChuyenBayConMo(tickets);
            VeMayBayService.kiemTraTongTienSauHuy(datCho, tickets);
        }

        return switch (phuongThuc) {
            case VNPAY -> vnPayService.createPaymentUrl(datCho, req.bankCode(), clientIp, req.returnUrl());
            case PAYPAL -> payPalService.createOrder(datCho, req.returnUrl(), null);
            default -> throw new BusinessException(HttpStatus.BAD_REQUEST, "UNSUPPORTED_PAYMENT_METHOD",
                    "Phương thức thanh toán '" + phuongThuc + "' chưa được hỗ trợ trực tuyến");
        };
    }

    @Transactional(readOnly = true)
    public TransactionHistoryDto getPendingBooking(Long id) {
        DatCho booking = datChoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("BOOKING_NOT_FOUND", "Không tìm thấy đơn đặt chỗ."));
        DatChoService.kiemTraChuDon(booking);
        if (booking.getTrangThai() != TrangThaiDatCho.CHO_THANH_TOAN) {
            throw new BusinessException(HttpStatus.CONFLICT, "BOOKING_NOT_PAYABLE", "Đơn không còn chờ thanh toán.");
        }
        giuChoService.kiemTraConHan(booking);
        return toHistoryDto(booking);
    }

    @Transactional(readOnly = true)
    public PageResponse<TransactionHistoryDto> getHistory(LocalDate tuNgay, LocalDate denNgay,
                                                           TrangThaiDatCho trangThai, boolean chiConHanGiuCho,
                                                           int page, int size) {
        if (tuNgay != null && denNgay != null && tuNgay.isAfter(denNgay)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_DATE_RANGE",
                    "Ngày bắt đầu không được lớn hơn ngày kết thúc.");
        }
        if (page < 0) page = 0;
        if (size <= 0 || size > 100) size = 10;

        LocalDateTime start = tuNgay != null ? tuNgay.atStartOfDay() : null;
        LocalDateTime end = denNgay != null ? denNgay.plusDays(1).atStartOfDay() : null;

        Pageable pageable = PageRequest.of(page, size);
        if (chiConHanGiuCho && trangThai != null && trangThai != TrangThaiDatCho.CHO_THANH_TOAN) {
            return PageResponse.of(Page.empty(pageable));
        }
        TrangThaiDatCho trangThaiLoc = chiConHanGiuCho ? TrangThaiDatCho.CHO_THANH_TOAN : trangThai;
        LocalDateTime mocHetHan = chiConHanGiuCho ? giuChoService.mocHetHan() : null;

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean isStaffOrAdmin = auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN") || a.getAuthority().equals("ROLE_NHAN_VIEN"));

        Page<DatCho> bookingPage;
        if (isStaffOrAdmin) {
            bookingPage = datChoRepository.findHistory(start, end, trangThaiLoc, mocHetHan, pageable);
        } else if (auth != null && auth.getPrincipal() instanceof Jwt jwt
                && "KHACH_HANG".equals(jwt.getClaimAsString("role"))) {
            bookingPage = datChoRepository.findHistoryByCustomer(
                    DatChoService.maTaiKhoan(jwt), start, end, trangThaiLoc, mocHetHan, pageable);
        } else {
            bookingPage = Page.empty(pageable);
        }

        Page<TransactionHistoryDto> dtoPage = bookingPage.map(this::toHistoryDto);
        return PageResponse.of(dtoPage);
    }

    private TransactionHistoryDto toHistoryDto(DatCho datCho) {
        List<VeMayBay> veList = veMayBayRepository.findByDatChoId(datCho.getId());
        String tuyenBay = "Chuyến bay nội địa";
        LocalDate ngayBay = datCho.getNgayDat().toLocalDate();

        if (!veList.isEmpty()) {
            VeMayBay veDau = veList.stream()
                    .filter(ve -> ve.getChieuBay() == ChieuBay.CHIEU_DI)
                    .findFirst().orElse(veList.getFirst());
            if (veDau.getHangVe() != null && veDau.getHangVe().getChuyenBay() != null) {
                var cb = veDau.getHangVe().getChuyenBay();
                String tenDi = cb.getSanBayDi() != null ? cb.getSanBayDi().getThanhPho() : "Điểm đi";
                String tenDen = cb.getSanBayDen() != null ? cb.getSanBayDen().getThanhPho() : "Điểm đến";
                ngayBay = cb.getThoiGianKhoiHanh().toLocalDate();

                if (datCho.getLoaiChuyenBay() == LoaiChuyenBay.KHU_HOI) {
                    tuyenBay = tenDi + " ⇄ " + tenDen;
                } else {
                    tuyenBay = tenDi + " → " + tenDen;
                }
            }
        }

        List<ThanhToan> thanhToanList = thanhToanRepository.findByDatChoIdOrderByThoiGianThanhToanDesc(datCho.getId());
        ThanhToan payment = thanhToanList.stream()
                .filter(t -> !DoiSoatThanhToanService.canDoiSoat(t))
                .filter(t -> datCho.getTrangThai() != TrangThaiDatCho.DA_THANH_TOAN
                        || t.getTrangThai() == TrangThaiThanhToan.THANH_CONG)
                .findFirst().orElse(null);

        return new TransactionHistoryDto(
                datCho.getId(),
                datCho.getMaDatCho(),
                tuyenBay,
                datCho.getNgayDat().toLocalDate(),
                ngayBay,
                datCho.getTongGiaBan(),
                datCho.getTrangThai().name(),
                payment == null ? null : payment.getPhuongThuc().name(),
                payment == null ? null : payment.getMaGiaoDich(),
                datCho.getTrangThai() == TrangThaiDatCho.CHO_THANH_TOAN ? giuChoService.thoiDiemHetHan(datCho) : null,
                giuChoService.thoiDiemHienTai()
        );
    }
}
