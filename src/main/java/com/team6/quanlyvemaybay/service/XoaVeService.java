package com.team6.quanlyvemaybay.service;

import com.team6.quanlyvemaybay.dto.ticket.XoaVeResponse;
import com.team6.quanlyvemaybay.entity.DatCho;
import com.team6.quanlyvemaybay.entity.HanhKhach;
import com.team6.quanlyvemaybay.entity.VeMayBay;
import com.team6.quanlyvemaybay.entity.enums.LoaiHanhKhach;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiDatCho;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiVe;
import com.team6.quanlyvemaybay.exception.BusinessException;
import com.team6.quanlyvemaybay.exception.ResourceNotFoundException;
import com.team6.quanlyvemaybay.repository.DatChoRepository;
import com.team6.quanlyvemaybay.repository.HangVeChuyenBayRepository;
import com.team6.quanlyvemaybay.repository.HanhKhachRepository;
import com.team6.quanlyvemaybay.repository.VeMayBayRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class XoaVeService {
    private final VeMayBayRepository repository;
    private final DatChoRepository datChoRepository;
    private final HanhKhachRepository hanhKhachRepository;
    private final HangVeChuyenBayRepository hangVeRepository;
    private final DoiSoatThanhToanService doiSoatService;

    public XoaVeService(VeMayBayRepository repository, DatChoRepository datChoRepository,
                       HanhKhachRepository hanhKhachRepository, HangVeChuyenBayRepository hangVeRepository,
                       DoiSoatThanhToanService doiSoatService) {
        this.repository = repository;
        this.datChoRepository = datChoRepository;
        this.hanhKhachRepository = hanhKhachRepository;
        this.hangVeRepository = hangVeRepository;
        this.doiSoatService = doiSoatService;
    }

    @Transactional
    public XoaVeResponse xoaVe(Long id) {
        Long datChoId = repository.findDatChoId(id).orElseThrow(XoaVeService::ticketNotFound);
        DatCho datCho = datChoRepository.findForUpdate(datChoId).orElseThrow(XoaVeService::ticketNotFound);
        List<VeMayBay> tickets = repository.findAllForUpdate(datChoId);
        VeMayBay ve = tickets.stream().filter(ticket -> id.equals(ticket.getId())).findFirst()
                .orElseThrow(XoaVeService::ticketNotFound);
        if (ve.getTrangThai() == TrangThaiVe.DA_HUY) {
            throw new BusinessException(HttpStatus.CONFLICT, "TICKET_ALREADY_CANCELLED", "Vé đã bị hủy.");
        }
        if (ve.getTrangThai() != TrangThaiVe.CHO_THANH_TOAN
                || datCho.getTrangThai() != TrangThaiDatCho.CHO_THANH_TOAN) {
            throw new BusinessException(HttpStatus.CONFLICT, "TICKET_NOT_CANCELLABLE",
                    "Chỉ có thể hủy vé thuộc đặt chỗ chưa thanh toán.");
        }
        doiSoatService.kiemTraKhongCoGiaoDichDangCho(datChoId);
        Map<Long, HanhKhach> passengers = getPassengers(tickets);
        List<VeMayBay> remaining = tickets.stream()
                .filter(ticket -> ticket != ve && ticket.getTrangThai() != TrangThaiVe.DA_HUY)
                .toList();
        Map<LoaiHanhKhach, Integer> counts = new EnumMap<>(LoaiHanhKhach.class);
        remaining.stream().map(VeMayBay::getHanhKhachId).distinct()
                .forEach(passengerId -> counts.merge(passengers.get(passengerId).getLoaiHanhKhach(), 1, Integer::sum));
        int adults = counts.getOrDefault(LoaiHanhKhach.NGUOI_LON, 0);
        int infants = counts.getOrDefault(LoaiHanhKhach.EM_BE, 0);
        if (!remaining.isEmpty() && (adults == 0 || infants > adults)) {
            throw new BusinessException(HttpStatus.CONFLICT, "TICKET_REQUIRES_ACCOMPANYING_ADULT",
                    "Các hành khách còn lại cần đủ người lớn đi cùng. Hãy hủy vé phụ thuộc trước hoặc hủy cả đơn.");
        }

        huyCacVe(List.of(ve), passengers);
        datCho.setSoNguoiLon(adults);
        datCho.setSoTreEm(counts.getOrDefault(LoaiHanhKhach.TRE_EM, 0));
        datCho.setSoEmBe(infants);
        datCho.setTongGiaGoc(remaining.stream().map(VeMayBay::getGiaGoc).reduce(BigDecimal.ZERO, BigDecimal::add));
        datCho.setTongGiaBan(remaining.stream().map(VeMayBay::getTongGia).reduce(BigDecimal.ZERO, BigDecimal::add));
        if (remaining.isEmpty()) {
            datCho.setTrangThai(TrangThaiDatCho.DA_HUY);
        }
        return new XoaVeResponse(ve.getId(), ve.getMaVe(), TrangThaiVe.DA_HUY);
    }

    void huyVeTrongDon(Long datChoId) {
        doiSoatService.kiemTraKhongCoGiaoDichDangCho(datChoId);
        List<VeMayBay> tickets = repository.findAllForUpdate(datChoId).stream()
                .filter(ticket -> ticket.getTrangThai() == TrangThaiVe.CHO_THANH_TOAN)
                .toList();
        huyCacVe(tickets, getPassengers(tickets));
    }

    private Map<Long, HanhKhach> getPassengers(List<VeMayBay> tickets) {
        return hanhKhachRepository.findAllById(tickets.stream().map(VeMayBay::getHanhKhachId).distinct().toList())
                .stream().collect(Collectors.toMap(HanhKhach::getId, Function.identity()));
    }

    private void huyCacVe(List<VeMayBay> tickets, Map<Long, HanhKhach> passengers) {
        Map<Long, Integer> seatsByFare = new TreeMap<>();
        for (VeMayBay ticket : tickets) {
            if (passengers.get(ticket.getHanhKhachId()).getLoaiHanhKhach() != LoaiHanhKhach.EM_BE) {
                seatsByFare.merge(ticket.getHangVe().getId(), 1, Integer::sum);
            }
            ticket.setTrangThai(TrangThaiVe.DA_HUY);
            ticket.setSoGhe(null);
        }
        seatsByFare.forEach(hangVeRepository::releaseSeats);
    }

    private static ResourceNotFoundException ticketNotFound() {
        return new ResourceNotFoundException("TICKET_NOT_FOUND", "Không tìm thấy vé.");
    }
}
