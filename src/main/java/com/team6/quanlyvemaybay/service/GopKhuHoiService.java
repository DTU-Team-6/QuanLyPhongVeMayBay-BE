package com.team6.quanlyvemaybay.service;

import com.team6.quanlyvemaybay.dto.booking.BookingResponse;
import com.team6.quanlyvemaybay.dto.booking.PassengerRequest;
import com.team6.quanlyvemaybay.entity.DatCho;
import com.team6.quanlyvemaybay.entity.HanhKhach;
import com.team6.quanlyvemaybay.entity.VeMayBay;
import com.team6.quanlyvemaybay.entity.enums.ChieuBay;
import com.team6.quanlyvemaybay.entity.enums.LoaiChuyenBay;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiDatCho;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiVe;
import com.team6.quanlyvemaybay.exception.BusinessException;
import com.team6.quanlyvemaybay.exception.ResourceNotFoundException;
import com.team6.quanlyvemaybay.repository.DatChoRepository;
import com.team6.quanlyvemaybay.repository.HanhKhachRepository;
import com.team6.quanlyvemaybay.repository.ThanhToanRepository;
import com.team6.quanlyvemaybay.repository.VeMayBayRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;

@Service
public class GopKhuHoiService {
    private final DatChoRepository datChoRepository;
    private final HanhKhachRepository hanhKhachRepository;
    private final VeMayBayRepository veMayBayRepository;
    private final ThanhToanRepository thanhToanRepository;
    private final GiuChoService giuChoService;
    private final DatChoService datChoService;

    public GopKhuHoiService(DatChoRepository datChoRepository, HanhKhachRepository hanhKhachRepository,
                          VeMayBayRepository veMayBayRepository, ThanhToanRepository thanhToanRepository,
                          GiuChoService giuChoService, DatChoService datChoService) {
        this.datChoRepository = datChoRepository;
        this.hanhKhachRepository = hanhKhachRepository;
        this.veMayBayRepository = veMayBayRepository;
        this.thanhToanRepository = thanhToanRepository;
        this.giuChoService = giuChoService;
        this.datChoService = datChoService;
    }

    @Transactional
    public BookingResponse gopKhuHoi(Long idThuNhat, Long idThuHai) {
        if (idThuNhat.equals(idThuHai)) throw khongTheGop();

        // Khóa hai đơn theo ID để đồng bộ với thanh toán, sửa vé và hủy giữ chỗ.
        DatCho first = layDonChoGop(Math.min(idThuNhat, idThuHai));
        DatCho second = layDonChoGop(Math.max(idThuNhat, idThuHai));
        if (!Objects.equals(first.getKhachHangId(), second.getKhachHangId())
                || !Objects.equals(first.getNhanVien(), second.getNhanVien())
                || !first.getNgayDat().equals(second.getNgayDat())
                || !first.getEmailNguoiDat().equals(second.getEmailNguoiDat())
                || !first.getSoDienThoaiNguoiDat().equals(second.getSoDienThoaiNguoiDat())
                || !first.getHoTenNguoiDat().equals(second.getHoTenNguoiDat())) {
            throw khongTheGop();
        }
        if (thanhToanRepository.existsByDatChoId(first.getId())
                || thanhToanRepository.existsByDatChoId(second.getId())) {
            throw new BusinessException(HttpStatus.CONFLICT, "BOOKING_MERGE_HAS_PAYMENT",
                    "Một trong hai đơn đã có giao dịch. Hãy kiểm tra trạng thái giao dịch trước khi thanh toán lại.");
        }

        List<VeMayBay> firstTickets = layVeChoGop(first);
        List<VeMayBay> secondTickets = layVeChoGop(second);
        boolean firstIsOutbound = firstTickets.getFirst().getHangVe().getChuyenBay().getThoiGianKhoiHanh()
                .isBefore(secondTickets.getFirst().getHangVe().getChuyenBay().getThoiGianKhoiHanh());
        DatCho outbound = firstIsOutbound ? first : second;
        DatCho inbound = firstIsOutbound ? second : first;
        List<VeMayBay> outboundTickets = firstIsOutbound ? firstTickets : secondTickets;
        List<VeMayBay> inboundTickets = firstIsOutbound ? secondTickets : firstTickets;
        DatChoService.kiemTraChangKhuHoi(outboundTickets.getFirst().getHangVe(), inboundTickets.getFirst().getHangVe());

        List<HanhKhach> outboundPassengers = hanhKhachRepository.findByDatChoIdOrderById(outbound.getId());
        List<HanhKhach> inboundPassengers = hanhKhachRepository.findByDatChoIdOrderById(inbound.getId());
        if (outbound.getSoNguoiLon() != inbound.getSoNguoiLon()
                || outbound.getSoTreEm() != inbound.getSoTreEm()
                || outbound.getSoEmBe() != inbound.getSoEmBe()
                || !outboundPassengers.stream().map(GopKhuHoiService::thongTin).toList()
                        .equals(inboundPassengers.stream().map(GopKhuHoiService::thongTin).toList())
                || !duVeChoHanhKhach(outboundTickets, outboundPassengers)
                || !duVeChoHanhKhach(inboundTickets, inboundPassengers)) {
            throw khongTheGop();
        }

        var passengerIds = new HashMap<Long, Long>();
        for (int i = 0; i < inboundPassengers.size(); i++) {
            passengerIds.put(inboundPassengers.get(i).getId(), outboundPassengers.get(i).getId());
        }
        for (VeMayBay ticket : inboundTickets) {
            ticket.setDatCho(outbound);
            ticket.setHanhKhachId(passengerIds.get(ticket.getHanhKhachId()));
            ticket.setChieuBay(ChieuBay.CHIEU_VE);
        }
        outbound.setLoaiChuyenBay(LoaiChuyenBay.KHU_HOI);
        outbound.setTongGiaBan(outbound.getTongGiaBan().add(inbound.getTongGiaBan()));
        outbound.setTongGiaGoc(outbound.getTongGiaGoc().add(inbound.getTongGiaGoc()));
        // Vé đã chuyển sang mã chính, nên chỉ đóng mã cũ và giữ nguyên số ghế.
        inbound.setTrangThai(TrangThaiDatCho.DA_HUY);
        return datChoService.phanHoiDatCho(outbound, outboundPassengers.size());
    }

    private DatCho layDonChoGop(Long id) {
        DatCho booking = datChoRepository.findForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("BOOKING_NOT_FOUND", "Không tìm thấy mã đặt chỗ."));
        DatChoService.kiemTraChuDon(booking);
        if (booking.getTrangThai() != TrangThaiDatCho.CHO_THANH_TOAN
                || booking.getLoaiChuyenBay() != LoaiChuyenBay.MOT_CHIEU) {
            throw khongTheGop();
        }
        giuChoService.kiemTraConHan(booking);
        return booking;
    }

    private List<VeMayBay> layVeChoGop(DatCho booking) {
        var tickets = veMayBayRepository.findAllForUpdate(booking.getId());
        if (tickets.isEmpty()
                || tickets.stream().anyMatch(ve -> ve.getTrangThai() != TrangThaiVe.CHO_THANH_TOAN
                    || ve.getChieuBay() != ChieuBay.CHIEU_DI
                    || !ve.getHangVe().getId().equals(tickets.getFirst().getHangVe().getId()))
                || tickets.stream().map(VeMayBay::getTongGia).reduce(BigDecimal.ZERO, BigDecimal::add)
                        .compareTo(booking.getTongGiaBan()) != 0) {
            throw khongTheGop();
        }
        giuChoService.kiemTraChuyenBayConMo(tickets);
        return tickets;
    }

    private static boolean duVeChoHanhKhach(List<VeMayBay> tickets, List<HanhKhach> passengers) {
        return tickets.stream().map(VeMayBay::getHanhKhachId).sorted().toList()
                .equals(passengers.stream().map(HanhKhach::getId).toList());
    }

    private static PassengerRequest thongTin(HanhKhach hk) {
        return new PassengerRequest(hk.getHoTen(), hk.getNgaySinh(), hk.getGioiTinh(), hk.getEmail(),
                hk.getSoDienThoai(), hk.getCmndPassport(), hk.getLoaiHanhKhach());
    }

    private static BusinessException khongTheGop() {
        return new BusinessException(HttpStatus.CONFLICT, "BOOKINGS_NOT_MERGEABLE",
                "Chỉ có thể gộp hai chiều cùng lượt đặt, cùng hành khách và đang chờ thanh toán.");
    }
}
