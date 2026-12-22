package com.team6.quanlyvemaybay.service;

import com.team6.quanlyvemaybay.dto.booking.BookingDetailResponse;
import com.team6.quanlyvemaybay.dto.booking.BookingRequest;
import com.team6.quanlyvemaybay.dto.booking.BookingResponse;
import com.team6.quanlyvemaybay.dto.booking.PassengerRequest;
import com.team6.quanlyvemaybay.dto.booking.RoundTripBookingRequest;
import com.team6.quanlyvemaybay.dto.booking.RoundTripBookingResponse;
import com.team6.quanlyvemaybay.dto.common.ErrorDetail;
import com.team6.quanlyvemaybay.entity.ChuyenBay;
import com.team6.quanlyvemaybay.entity.DatCho;
import com.team6.quanlyvemaybay.entity.HangVeChuyenBay;
import com.team6.quanlyvemaybay.entity.HanhKhach;
import com.team6.quanlyvemaybay.entity.ThanhToan;
import com.team6.quanlyvemaybay.entity.VeMayBay;
import com.team6.quanlyvemaybay.entity.enums.ChieuBay;
import com.team6.quanlyvemaybay.entity.enums.LoaiHanhKhach;
import com.team6.quanlyvemaybay.entity.enums.LoaiChuyenBay;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiChuyenBay;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiDatCho;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiHang;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiVe;
import com.team6.quanlyvemaybay.exception.BusinessException;
import com.team6.quanlyvemaybay.exception.ResourceNotFoundException;
import com.team6.quanlyvemaybay.repository.DatChoRepository;
import com.team6.quanlyvemaybay.repository.HangVeChuyenBayRepository;
import com.team6.quanlyvemaybay.repository.HanhKhachRepository;
import com.team6.quanlyvemaybay.repository.NhanVienRepository;
import com.team6.quanlyvemaybay.repository.NguoiDungRepository;
import com.team6.quanlyvemaybay.repository.ThanhToanRepository;
import com.team6.quanlyvemaybay.repository.VeMayBayRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Service xử lý đặt chỗ và lưu thông tin hành khách.
 */
@Service
public class DatChoService {
    private static final int DO_DAI_MA_DAT_CHO = 10;
    private static final BigInteger SO_MA_DAT_CHO = BigInteger.valueOf(36).pow(DO_DAI_MA_DAT_CHO);

    private final HangVeChuyenBayRepository hangVeRepo;
    private final DatChoRepository datChoRepo;
    private final HanhKhachRepository hanhKhachRepo;
    private final VeMayBayRepository veMayBayRepo;
    private final XoaVeService xoaVeService;
    private final NhanVienRepository nhanVienRepo;
    private final GiuChoService giuChoService;
    private final NguoiDungRepository nguoiDungRepo;
    private final ObjectMapper objectMapper;
    private final ThanhToanRepository thanhToanRepo;

    public DatChoService(HangVeChuyenBayRepository hangVeRepo,
                         DatChoRepository datChoRepo,
                         HanhKhachRepository hanhKhachRepo,
                         VeMayBayRepository veMayBayRepo,
                         XoaVeService xoaVeService,
                         NhanVienRepository nhanVienRepo,
                         GiuChoService giuChoService,
                         NguoiDungRepository nguoiDungRepo,
                         ObjectMapper objectMapper) {
        this(hangVeRepo, datChoRepo, hanhKhachRepo, veMayBayRepo, xoaVeService, nhanVienRepo,
                giuChoService, nguoiDungRepo, objectMapper, null);
    }

    @Autowired
    public DatChoService(HangVeChuyenBayRepository hangVeRepo,
                         DatChoRepository datChoRepo,
                         HanhKhachRepository hanhKhachRepo,
                         VeMayBayRepository veMayBayRepo,
                         XoaVeService xoaVeService,
                         NhanVienRepository nhanVienRepo,
                         GiuChoService giuChoService,
                         NguoiDungRepository nguoiDungRepo,
                         ObjectMapper objectMapper,
                         ThanhToanRepository thanhToanRepo) {
        this.hangVeRepo = hangVeRepo;
        this.datChoRepo = datChoRepo;
        this.hanhKhachRepo = hanhKhachRepo;
        this.veMayBayRepo = veMayBayRepo;
        this.xoaVeService = xoaVeService;
        this.nhanVienRepo = nhanVienRepo;
        this.giuChoService = giuChoService;
        this.nguoiDungRepo = nguoiDungRepo;
        this.objectMapper = objectMapper;
        this.thanhToanRepo = thanhToanRepo;
    }

    @Transactional(readOnly = true)
    public BookingDetailResponse getDetail(Long datChoId) {
        if (datChoId == null || datChoId <= 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_BOOKING_ID", "ID đặt chỗ không hợp lệ.");
        }
        DatCho dc = datChoRepo.findById(datChoId)
                .orElseThrow(() -> new ResourceNotFoundException("BOOKING_NOT_FOUND", "Không tìm thấy đơn đặt chỗ."));
        kiemTraChuDon(dc);
        return buildDetailResponse(dc);
    }

    @Transactional(readOnly = true)
    public BookingDetailResponse getDetailByCode(String maDatCho) {
        String code = maDatCho == null ? "" : maDatCho.strip().toUpperCase(Locale.ROOT);
        if (code.isEmpty() || code.length() > 10) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_BOOKING_CODE", "Mã đặt chỗ không hợp lệ.");
        }
        DatCho dc = datChoRepo.findByMaDatCho(code)
                .orElseThrow(() -> new ResourceNotFoundException("BOOKING_NOT_FOUND", "Không tìm thấy đơn đặt chỗ."));
        kiemTraChuDon(dc);
        return buildDetailResponse(dc);
    }

    private BookingDetailResponse buildDetailResponse(DatCho dc) {
        Map<Long, HanhKhach> passengerById = hanhKhachRepo.findByDatChoIdOrderById(dc.getId()).stream()
                .collect(Collectors.toMap(HanhKhach::getId, hk -> hk, (a, b) -> a));

        List<BookingDetailResponse.TicketDetailItem> tickets = veMayBayRepo.findByDatChoId(dc.getId()).stream()
                .sorted(Comparator.comparing((VeMayBay v) -> v.getChieuBay() == ChieuBay.CHIEU_DI ? 0 : 1)
                        .thenComparing(VeMayBay::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(ve -> toTicketDetail(ve, passengerById.get(ve.getHanhKhachId())))
                .toList();

        List<ThanhToan> rawPayments = thanhToanRepo == null
                ? List.of()
                : thanhToanRepo.findByDatChoIdOrderByThoiGianThanhToanDesc(dc.getId());
        List<BookingDetailResponse.PaymentDetailItem> payments = rawPayments.stream()
                .map(t -> new BookingDetailResponse.PaymentDetailItem(
                        t.getMaGiaoDich(),
                        t.getMaGiaoDichDoiTac(),
                        t.getPhuongThuc() == null ? null : t.getPhuongThuc().name(),
                        t.getSoTien(),
                        t.getTrangThai() == null ? null : t.getTrangThai().name(),
                        t.getThoiGianThanhToan()
                ))
                .toList();

        return new BookingDetailResponse(
                dc.getId(),
                dc.getMaDatCho(),
                dc.getLoaiChuyenBay() == null ? null : dc.getLoaiChuyenBay().name(),
                dc.getTrangThai() == null ? null : dc.getTrangThai().name(),
                dc.getNgayDat(),
                dc.getTrangThai() == TrangThaiDatCho.CHO_THANH_TOAN ? giuChoService.thoiDiemHetHan(dc) : null,
                giuChoService.thoiDiemHienTai(),
                dc.getHoTenNguoiDat(),
                dc.getEmailNguoiDat(),
                dc.getSoDienThoaiNguoiDat(),
                dc.getSoNguoiLon(),
                dc.getSoTreEm(),
                dc.getSoEmBe(),
                dc.getTongGiaBan(),
                tickets,
                payments
        );
    }

    private BookingDetailResponse.TicketDetailItem toTicketDetail(VeMayBay ve, HanhKhach hk) {
        HangVeChuyenBay hv = ve.getHangVe();
        ChuyenBay cb = hv == null ? null : hv.getChuyenBay();
        ZonedDateTime khoiHanh = cb == null || cb.getThoiGianKhoiHanh() == null
                ? null : cb.getThoiGianKhoiHanh().atZone(ChuyenBayCuaToiService.muiGio(cb.getSanBayDi()));
        ZonedDateTime haCanh = cb == null || cb.getThoiGianHaCanh() == null
                ? null : cb.getThoiGianHaCanh().atZone(ChuyenBayCuaToiService.muiGio(cb.getSanBayDen()));
        Long thoiLuongPhut = khoiHanh != null && haCanh != null
                ? Math.max(0, Duration.between(khoiHanh.toInstant(), haCanh.toInstant()).toMinutes())
                : null;

        String tenHanhKhach = ve.getHoTenNguoiDi() != null && !ve.getHoTenNguoiDi().isBlank()
                ? ve.getHoTenNguoiDi()
                : (hk == null ? null : hk.getHoTen());
        String emailHanhKhach = ve.getEmailThanhToan() != null && !ve.getEmailThanhToan().isBlank()
                ? ve.getEmailThanhToan()
                : (hk == null ? null : hk.getEmail());

        BookingDetailResponse.PassengerDetailItem passenger = new BookingDetailResponse.PassengerDetailItem(
                ve.getHanhKhachId(),
                tenHanhKhach,
                hk == null || hk.getLoaiHanhKhach() == null ? null : hk.getLoaiHanhKhach().name(),
                hk == null ? null : hk.getNgaySinh(),
                hk == null || hk.getGioiTinh() == null ? null : hk.getGioiTinh().name(),
                emailHanhKhach,
                hk == null ? null : hk.getSoDienThoai(),
                hk == null ? null : hk.getCmndPassport()
        );

        return new BookingDetailResponse.TicketDetailItem(
                ve.getId(),
                ve.getMaVe(),
                ve.getChieuBay() == null ? null : ve.getChieuBay().name(),
                ve.getTrangThai() == null ? null : ve.getTrangThai().name(),
                ve.getSoGhe(),
                ve.getDaInVe(),
                cb == null ? null : cb.getId(),
                cb == null ? null : cb.getMaChuyenBay(),
                cb == null || cb.getHangHangKhong() == null ? null : cb.getHangHangKhong().getMaHang(),
                cb == null || cb.getHangHangKhong() == null ? null : cb.getHangHangKhong().getTenHang(),
                cb == null || cb.getSanBayDi() == null ? null : ChuyenBayCuaToiService.toAirport(cb.getSanBayDi()),
                cb == null || cb.getSanBayDen() == null ? null : ChuyenBayCuaToiService.toAirport(cb.getSanBayDen()),
                khoiHanh == null ? null : ChuyenBayCuaToiService.toFlightTime(khoiHanh),
                haCanh == null ? null : ChuyenBayCuaToiService.toFlightTime(haCanh),
                thoiLuongPhut,
                cb == null || cb.getTrangThai() == null ? null : cb.getTrangThai().name(),
                hv == null || hv.getLoaiKhoang() == null ? null : hv.getLoaiKhoang().name(),
                hv == null ? null : hv.getHanhLyXachTayKg(),
                hv == null ? null : hv.getHanhLyKyGuiKg(),
                ve.getGoiHanhLyId(),
                ve.getCuocHanhLy(),
                ve.getGiaBan(),
                ve.getThuePhi(),
                ve.getTongGia(),
                passenger
        );
    }

    @Transactional
    public BookingResponse create(BookingRequest req, UUID maYeuCau) {
        if (maYeuCau == null) {
            String maDatCho = UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
            return taoDon(req, timHangVe(req.hangVeId()), giuChoService.gioHienTai().withNano(0), maDatCho);
        }
        Jwt jwt = jwtHienTai();
        Long taiKhoanId = khoaTaiKhoanDatCho(jwt);
        String maDatCho = taoMaTuYeuCau(taiKhoanId + ":" + maYeuCau + ":MOT_CHIEU");
        DatCho daLuu = datChoRepo.findByMaDatCho(maDatCho).orElse(null);
        if (daLuu != null) {
            if (!cungNguoiDat(daLuu, taiKhoanId, jwt.getClaimAsString("role")) || !trungNoiDungDatCho(daLuu, req)) {
                throw trungMaYeuCau();
            }
            return phanHoiDatCho(daLuu, req.hanhKhach().size());
        }
        return taoDon(req, timHangVe(req.hangVeId()), giuChoService.gioHienTai().withNano(0), maDatCho);
    }

    private boolean trungNoiDungDatCho(DatCho datCho, BookingRequest req) {
        if (!req.emailNguoiDat().equals(datCho.getEmailNguoiDat())
                || !req.soDienThoaiNguoiDat().equals(datCho.getSoDienThoaiNguoiDat())
                || !req.hoTenNguoiDat().equals(datCho.getHoTenNguoiDat())
                || !veMayBayRepo.existsByDatChoIdAndHangVeId(datCho.getId(), req.hangVeId())) {
            return false;
        }
        var hanhKhachDaLuu = hanhKhachRepo.findByDatChoIdOrderById(datCho.getId()).stream()
                .map(hk -> new PassengerRequest(hk.getHoTen(), hk.getNgaySinh(), hk.getGioiTinh(), hk.getEmail(),
                        hk.getSoDienThoai(), hk.getCmndPassport(), hk.getLoaiHanhKhach()))
                .toList();
        return hanhKhachDaLuu.equals(req.hanhKhach())
                && datCho.getSoNguoiLon() == req.soNguoiLon()
                && datCho.getSoTreEm() == req.soTreEm()
                && datCho.getSoEmBe() == req.getEffectiveSoEmBe();
    }

    @Transactional
    public RoundTripBookingResponse createRoundTrip(RoundTripBookingRequest request) {
        BookingRequest outbound = request.chieuDi();
        Jwt jwt = jwtHienTai();
        Long taiKhoanId = khoaTaiKhoanDatCho(jwt);
        String vaiTro = jwt.getClaimAsString("role");
        String khoa = taiKhoanId + ":" + request.maYeuCau();
        // Mã chiều đi tìm lượt đặt đã lưu. Mã chiều về kiểm tra nội dung yêu cầu khi thử lại.
        String maDi = taoMaTuYeuCau(khoa + ":DI");
        String maVe = taoMaTuYeuCau(khoa + ":VE:" + objectMapper.writeValueAsString(request));
        DatCho donDiDaLuu = datChoRepo.findByMaDatCho(maDi).orElse(null);
        DatCho donVeDaLuu = datChoRepo.findByMaDatCho(maVe).orElse(null);
        if (donDiDaLuu != null || donVeDaLuu != null || maDi.equals(maVe)) {
            if (!cungNguoiDat(donDiDaLuu, taiKhoanId, vaiTro) || !cungNguoiDat(donVeDaLuu, taiKhoanId, vaiTro)
                    || maDi.equals(maVe)) {
                throw trungMaYeuCau();
            }
            return new RoundTripBookingResponse(phanHoiDatCho(donDiDaLuu, outbound.hanhKhach().size()),
                    phanHoiDatCho(donVeDaLuu, outbound.hanhKhach().size()));
        }
        HangVeChuyenBay outboundFare = timHangVe(outbound.hangVeId());
        HangVeChuyenBay inboundFare = timHangVe(request.hangVeChieuVeId());
        kiemTraChangKhuHoi(outboundFare, inboundFare);
        BookingRequest inbound = new BookingRequest(inboundFare.getId(), outbound.emailNguoiDat(), outbound.soDienThoaiNguoiDat(),
                outbound.hoTenNguoiDat(), outbound.soNguoiLon(), outbound.soTreEm(), outbound.soEmBe(), outbound.hanhKhach());

        LocalDateTime createdAt = giuChoService.gioHienTai().withNano(0);
        // Lấy khóa các hạng vé theo cùng thứ tự cho các yêu cầu khứ hồi đồng thời.
        if (outboundFare.getId() < inboundFare.getId()) {
            return new RoundTripBookingResponse(taoDon(outbound, outboundFare, createdAt, maDi),
                    taoDon(inbound, inboundFare, createdAt, maVe));
        }
        BookingResponse bookedInbound = taoDon(inbound, inboundFare, createdAt, maVe);
        return new RoundTripBookingResponse(taoDon(outbound, outboundFare, createdAt, maDi), bookedInbound);
    }

    @Transactional
    public BookingResponse createCombinedRoundTrip(RoundTripBookingRequest request) {
        BookingRequest outbound = request.chieuDi();
        Jwt jwt = jwtHienTai();
        Long accountId = khoaTaiKhoanDatCho(jwt);
        String code = taoMaTuYeuCau(accountId + ":" + request.maYeuCau() + ":DI");
        DatCho existing = datChoRepo.findByMaDatCho(code).orElse(null);
        if (existing != null) {
            if (!cungNguoiDat(existing, accountId, jwt.getClaimAsString("role"))
                    || existing.getLoaiChuyenBay() != LoaiChuyenBay.KHU_HOI
                    || !trungNoiDungDatCho(existing, outbound)
                    || !veMayBayRepo.existsByDatChoIdAndHangVeIdAndChieuBay(
                            existing.getId(), outbound.hangVeId(), ChieuBay.CHIEU_DI)
                    || !veMayBayRepo.existsByDatChoIdAndHangVeIdAndChieuBay(
                            existing.getId(), request.hangVeChieuVeId(), ChieuBay.CHIEU_VE)) {
                throw trungMaYeuCau();
            }
            return phanHoiDatCho(existing, outbound.hanhKhach().size());
        }

        HangVeChuyenBay outboundFare = timHangVe(outbound.hangVeId());
        HangVeChuyenBay inboundFare = timHangVe(request.hangVeChieuVeId());
        kiemTraChangKhuHoi(outboundFare, inboundFare);
        return taoDon(outbound, outboundFare, inboundFare, giuChoService.gioHienTai().withNano(0), code);
    }

    static void kiemTraChangKhuHoi(HangVeChuyenBay outboundFare, HangVeChuyenBay inboundFare) {
        ChuyenBay outboundFlight = outboundFare.getChuyenBay();
        ChuyenBay inboundFlight = inboundFare.getChuyenBay();
        if (!outboundFlight.getSanBayDi().getMaSanBay().equals(inboundFlight.getSanBayDen().getMaSanBay())
                || !outboundFlight.getSanBayDen().getMaSanBay().equals(inboundFlight.getSanBayDi().getMaSanBay())
                || inboundFlight.getThoiGianKhoiHanh().isBefore(outboundFlight.getThoiGianHaCanh())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_ROUND_TRIP",
                    "Chiều về phải đảo chiều hành trình và khởi hành sau khi chuyến đi hạ cánh.");
        }
    }

    private Long khoaTaiKhoanDatCho(Jwt jwt) {
        Long id = maTaiKhoan(jwt);
        // Tuần tự hóa các lần đặt lại của cùng tài khoản đến sau khi lần trước đã commit.
        nguoiDungRepo.findForUpdate(id).orElseThrow(DatChoService::khongCoQuyen);
        return id;
    }

    private static BusinessException trungMaYeuCau() {
        return new BusinessException(HttpStatus.CONFLICT, "BOOKING_REQUEST_CONFLICT",
                "Không thể dùng lại lượt đặt với thông tin này. Vui lòng kiểm tra đơn trước khi đặt lại.");
    }

    private static String taoMaTuYeuCau(String duLieu) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(duLieu.getBytes(StandardCharsets.UTF_8));
            String ma = new BigInteger(1, hash).mod(SO_MA_DAT_CHO).toString(36).toUpperCase(Locale.ROOT);
            return "0".repeat(DO_DAI_MA_DAT_CHO - ma.length()) + ma;
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("Không tìm thấy SHA-256", error);
        }
    }

    private static boolean cungNguoiDat(DatCho don, Long taiKhoanId, String vaiTro) {
        if (don == null) return false;
        if ("KHACH_HANG".equals(vaiTro)) return taiKhoanId.equals(don.getKhachHangId());
        if (don.getKhachHangId() != null) return false;
        if (don.getNhanVien() == null) return "ADMIN".equals(vaiTro);
        return ("ADMIN".equals(vaiTro) || "NHAN_VIEN".equals(vaiTro))
                && taiKhoanId.equals(don.getNhanVien().getNguoiDungId());
    }

    private HangVeChuyenBay timHangVe(Long id) {
        return hangVeRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("FARE_NOT_FOUND", "Không tìm thấy hạng vé"));
    }

    private BookingResponse taoDon(BookingRequest req, HangVeChuyenBay hv, LocalDateTime createdAt, String maDatCho) {
        return taoDon(req, hv, null, createdAt, maDatCho);
    }

    private void kiemTraDieuKienDatVe(BookingRequest req, HangVeChuyenBay hv) {
        if (hv.getChuyenBay().getTrangThai() == TrangThaiChuyenBay.DA_HUY) {
            throw new BusinessException(HttpStatus.CONFLICT, "CHUYEN_BAY_DA_HUY", "Chuyến bay đã bị hủy");
        }
        if (hv.getChuyenBay().getHangHangKhong() != null
                && hv.getChuyenBay().getHangHangKhong().getTrangThai() != TrangThaiHang.HOAT_DONG) {
            throw new BusinessException(HttpStatus.CONFLICT, "HANG_NGUNG_HOAT_DONG", "Hãng hàng không hiện đang tạm ngừng khai thác");
        }
        if (!hv.getChuyenBay().getThoiGianKhoiHanh().isAfter(giuChoService.gioHienTai())) {
            throw new BusinessException(HttpStatus.CONFLICT, "CHUYEN_BAY_DA_KHOI_HANH", "Chuyến bay đã khởi hành");
        }

        int effectiveSoEmBe = req.getEffectiveSoEmBe();
        if (effectiveSoEmBe > req.soNguoiLon()) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_PASSENGER_DATA",
                    "Số lượng em bé không được vượt quá số lượng người lớn đi cùng",
                    List.of(new ErrorDetail("soEmBe", "INFANT_EXCEEDS_ADULT",
                            "Mỗi người lớn chỉ được đi kèm tối đa 1 em bé"))
            );
        }
        int totalExpected = req.soNguoiLon() + req.soTreEm() + effectiveSoEmBe;
        if (req.hanhKhach().size() != totalExpected) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "PASSENGER_COUNT_MISMATCH",
                    "Số hành khách không khớp"
            );
        }

        long countNguoiLon = req.hanhKhach().stream().filter(p -> p.loaiHanhKhach() == LoaiHanhKhach.NGUOI_LON).count();
        long countTreEm = req.hanhKhach().stream().filter(p -> p.loaiHanhKhach() == LoaiHanhKhach.TRE_EM).count();
        long countEmBe = req.hanhKhach().stream().filter(p -> p.loaiHanhKhach() == LoaiHanhKhach.EM_BE).count();

        List<ErrorDetail> errors = new ArrayList<>();
        if (countNguoiLon != req.soNguoiLon()) {
            errors.add(new ErrorDetail("soNguoiLon", "COUNT_MISMATCH",
                    "Số lượng người lớn trong danh sách (" + countNguoiLon + ") không khớp với khai báo (" + req.soNguoiLon() + ")"));
        }
        if (countTreEm != req.soTreEm()) {
            errors.add(new ErrorDetail("soTreEm", "COUNT_MISMATCH",
                    "Số lượng trẻ em trong danh sách (" + countTreEm + ") không khớp với khai báo (" + req.soTreEm() + ")"));
        }
        if (countEmBe != effectiveSoEmBe) {
            errors.add(new ErrorDetail("soEmBe", "COUNT_MISMATCH",
                    "Số lượng em bé trong danh sách (" + countEmBe + ") không khớp với khai báo (" + effectiveSoEmBe + ")"));
        }

        LocalDate flightDate = hv.getChuyenBay().getThoiGianKhoiHanh().toLocalDate();
        for (int i = 0; i < req.hanhKhach().size(); i++) {
            PassengerRequest p = req.hanhKhach().get(i);
            LocalDate birthDate = p.ngaySinh();
            if (birthDate.isAfter(flightDate)) {
                errors.add(new ErrorDetail("hanhKhach[" + i + "].ngaySinh", "INVALID_BIRTHDATE",
                        "Ngày sinh của hành khách '" + p.hoTen() + "' không được sau ngày bay (" + flightDate + ")"));
            } else {
                int age = Period.between(birthDate, flightDate).getYears();
                switch (p.loaiHanhKhach()) {
                    case NGUOI_LON -> {
                        if (age < 12) {
                            errors.add(new ErrorDetail("hanhKhach[" + i + "].ngaySinh", "INVALID_AGE",
                                    "Hành khách người lớn '" + p.hoTen() + "' phải từ 12 tuổi trở lên tính đến ngày bay (hiện tại: " + age + " tuổi)"));
                        }
                        if (p.cmndPassport() == null || p.cmndPassport().isBlank()) {
                            errors.add(new ErrorDetail("hanhKhach[" + i + "].cmndPassport", "MISSING_CMND_PASSPORT",
                                    "Hành khách người lớn '" + p.hoTen() + "' bắt buộc phải có CMND/Passport"));
                        }
                    }
                    case TRE_EM -> {
                        if (age < 2 || age >= 12) {
                            errors.add(new ErrorDetail("hanhKhach[" + i + "].ngaySinh", "INVALID_AGE",
                                    "Hành khách trẻ em '" + p.hoTen() + "' phải từ 2 đến dưới 12 tuổi tính đến ngày bay (hiện tại: " + age + " tuổi)"));
                        }
                    }
                    case EM_BE -> {
                        if (age >= 2) {
                            errors.add(new ErrorDetail("hanhKhach[" + i + "].ngaySinh", "INVALID_AGE",
                                    "Hành khách em bé '" + p.hoTen() + "' phải dưới 2 tuổi tính đến ngày bay (hiện tại: " + age + " tuổi)"));
                        }
                    }
                }
            }
        }

        if (!errors.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PASSENGER_DATA", "Thông tin danh sách hành khách không hợp lệ", errors);
        }

    }

    private BookingResponse taoDon(BookingRequest req, HangVeChuyenBay hv, HangVeChuyenBay hvVe,
                                   LocalDateTime createdAt, String maDatCho) {
        DatCho dc = new DatCho();
        ganChuDonVaNhanVien(dc);
        kiemTraDieuKienDatVe(req, hv);
        int seatsToReserve = req.soNguoiLon() + req.soTreEm();
        if (hvVe == null) {
            giuGhe(hv, seatsToReserve);
        } else {
            kiemTraDieuKienDatVe(req, hvVe);
            dc.setLoaiChuyenBay(LoaiChuyenBay.KHU_HOI);
            // Hai lượt đặt cùng giữ chỗ theo thứ tự ID của hạng vé.
            if (hv.getId() < hvVe.getId()) {
                giuGhe(hv, seatsToReserve);
                giuGhe(hvVe, seatsToReserve);
            } else {
                giuGhe(hvVe, seatsToReserve);
                giuGhe(hv, seatsToReserve);
            }
        }

        BigDecimal giaBan = hv.getGiaBan().add(hv.getThuePhi());
        BigDecimal giaGoc = giaGoc(hv);
        if (hvVe != null) {
            giaBan = giaBan.add(hvVe.getGiaBan()).add(hvVe.getThuePhi());
            giaGoc = giaGoc.add(giaGoc(hvVe));
        }

        dc.setMaDatCho(maDatCho);
        dc.setEmailNguoiDat(req.emailNguoiDat());
        dc.setSoDienThoaiNguoiDat(SoDienThoai.chuanHoa(req.soDienThoaiNguoiDat()));
        dc.setHoTenNguoiDat(req.hoTenNguoiDat());
        dc.setSoNguoiLon(req.soNguoiLon());
        dc.setSoTreEm(req.soTreEm());
        dc.setSoEmBe(req.getEffectiveSoEmBe());
        dc.setNgayDat(createdAt);
        dc.setTongGiaGoc(giaGoc.multiply(BigDecimal.valueOf(seatsToReserve)));
        dc.setTongGiaBan(giaBan.multiply(BigDecimal.valueOf(seatsToReserve)));
        dc.setTrangThai(TrangThaiDatCho.CHO_THANH_TOAN);
        dc = datChoRepo.save(dc);

        for (PassengerRequest p : req.hanhKhach()) {
            HanhKhach hk = new HanhKhach();
            hk.setDatChoId(dc.getId());
            hk.setHoTen(p.hoTen());
            hk.setNgaySinh(p.ngaySinh());
            hk.setGioiTinh(p.gioiTinh());
            hk.setEmail(p.email());
            hk.setSoDienThoai(SoDienThoai.chuanHoa(p.soDienThoai()));
            hk.setCmndPassport(p.cmndPassport());
            hk.setLoaiHanhKhach(p.loaiHanhKhach());
            hk = hanhKhachRepo.save(hk);

            taoVe(dc, hk, hv, ChieuBay.CHIEU_DI);
            if (hvVe != null) {
                taoVe(dc, hk, hvVe, ChieuBay.CHIEU_VE);
            }
        }

        return phanHoiDatCho(dc, req.hanhKhach().size());
    }

    private void giuGhe(HangVeChuyenBay hv, int soGhe) {
        if (hangVeRepo.reserveSeats(hv.getId(), soGhe) == 0) {
            throw new BusinessException(HttpStatus.CONFLICT, "HET_CHO", "Chuyến bay không đủ chỗ");
        }
    }

    private static BigDecimal giaGoc(HangVeChuyenBay hv) {
        return hv.getGiaGoc() == null ? BigDecimal.ZERO : hv.getGiaGoc();
    }

    private void taoVe(DatCho dc, HanhKhach hk, HangVeChuyenBay hv, ChieuBay chieuBay) {
        boolean isInfant = hk.getLoaiHanhKhach() == LoaiHanhKhach.EM_BE;
        BigDecimal veGiaGoc = isInfant ? BigDecimal.ZERO : giaGoc(hv);
        BigDecimal veGiaBan = isInfant ? BigDecimal.ZERO : hv.getGiaBan();
        BigDecimal veThuePhi = isInfant ? BigDecimal.ZERO : hv.getThuePhi();

        VeMayBay ve = new VeMayBay();
        ve.setMaVe("VE" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase());
        ve.setDatCho(dc);
        ve.setHanhKhachId(hk.getId());
        ve.setHoTenNguoiDi(hk.getHoTen());
        ve.setEmailThanhToan(dc.getEmailNguoiDat());
        ve.setHangVe(hv);
        ve.setChieuBay(chieuBay);
        ve.setGiaGoc(veGiaGoc);
        ve.setGiaBan(veGiaBan);
        ve.setThuePhi(veThuePhi);
        ve.setCuocHanhLy(BigDecimal.ZERO);
        ve.setTongGia(veGiaBan.add(veThuePhi));
        ve.setDaInVe(false);
        ve.setTrangThai(TrangThaiVe.CHO_THANH_TOAN);
        veMayBayRepo.save(ve);
    }

    BookingResponse phanHoiDatCho(DatCho dc, int soHanhKhach) {
        return new BookingResponse(
                dc.getId(),
                dc.getMaDatCho(),
                dc.getTongGiaBan(),
                dc.getTrangThai().name(),
                soHanhKhach,
                dc.getTrangThai() == TrangThaiDatCho.CHO_THANH_TOAN ? giuChoService.thoiDiemHetHan(dc) : null
        );
    }

    @Transactional
    public BookingResponse cancel(Long datChoId) {
        DatCho dc = datChoRepo.findForUpdate(datChoId)
                .orElseThrow(() -> new ResourceNotFoundException("BOOKING_NOT_FOUND", "Không tìm thấy mã đặt chỗ"));

        kiemTraChuDon(dc);

        if (dc.getTrangThai() == TrangThaiDatCho.DA_HUY) {
            return new BookingResponse(dc.getId(), dc.getMaDatCho(), dc.getTongGiaBan(), dc.getTrangThai().name(),
                    dc.getSoNguoiLon() + dc.getSoTreEm() + dc.getSoEmBe(), null);
        }
        if (dc.getTrangThai() != TrangThaiDatCho.CHO_THANH_TOAN) {
            throw new BusinessException(HttpStatus.CONFLICT, "BOOKING_NOT_CANCELLABLE",
                    "Chỉ có thể hủy đơn đặt chỗ đang ở trạng thái chờ thanh toán");
        }

        huyDonDangCho(dc);

        return new BookingResponse(
                dc.getId(),
                dc.getMaDatCho(),
                dc.getTongGiaBan(),
                dc.getTrangThai().name(),
                dc.getSoNguoiLon() + dc.getSoTreEm() + dc.getSoEmBe(),
                null
        );
    }

    @Transactional
    public void huyDonHetHan(Long id) {
        DatCho dc = datChoRepo.findForUpdate(id).orElse(null);
        if (dc == null || dc.getTrangThai() != TrangThaiDatCho.CHO_THANH_TOAN || !giuChoService.daHetHan(dc)) {
            return;
        }
        try {
            huyDonDangCho(dc);
        } catch (BusinessException exception) {
            if (!"PAYMENT_IN_PROGRESS".equals(exception.getCode())) {
                throw exception;
            }
        }
    }

    private void huyDonDangCho(DatCho dc) {
        xoaVeService.huyVeTrongDon(dc.getId());
        dc.setTrangThai(TrangThaiDatCho.DA_HUY);
    }

    private void ganChuDonVaNhanVien(DatCho dc) {
        Jwt jwt = jwtHienTai();
        Long id = maTaiKhoan(jwt);
        String role = jwt.getClaimAsString("role");
        if ("KHACH_HANG".equals(role)) {
            dc.setKhachHangId(id);
        } else if ("NHAN_VIEN".equals(role)) {
            dc.setNhanVien(nhanVienRepo.findById(id).orElseThrow(() ->
                    new BusinessException(HttpStatus.FORBIDDEN, "STAFF_PROFILE_REQUIRED",
                            "Tài khoản chưa có hồ sơ nhân viên để lập đơn đặt chỗ.")));
        } else if ("ADMIN".equals(role)) {
            nhanVienRepo.findById(id).ifPresent(dc::setNhanVien);
        } else {
            throw khongCoQuyen();
        }
    }

    static void kiemTraChuDon(DatCho dc) {
        Jwt jwt = jwtHienTai();
        String role = jwt.getClaimAsString("role");
        if ("ADMIN".equals(role) || "NHAN_VIEN".equals(role)) {
            return;
        }
        if (!"KHACH_HANG".equals(role) || !maTaiKhoan(jwt).equals(dc.getKhachHangId())) {
            throw khongCoQuyen();
        }
    }

    static Long maTaiKhoan(Jwt jwt) {
        try {
            return Long.valueOf(jwt.getSubject());
        } catch (NumberFormatException exception) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "INVALID_ACCOUNT", "Phiên đăng nhập không hợp lệ.");
        }
    }

    private static Jwt jwtHienTai() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof Jwt jwt) {
            return jwt;
        }
        throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Vui lòng đăng nhập để quản lý đơn đặt chỗ.");
    }

    private static BusinessException khongCoQuyen() {
        return new BusinessException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Bạn không có quyền thao tác trên đơn đặt chỗ này.");
    }
}
