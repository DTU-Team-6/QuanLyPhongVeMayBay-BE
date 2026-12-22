package com.team6.quanlyvemaybay.repository;

import com.team6.quanlyvemaybay.entity.HangVeChuyenBay;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiChuyenBay;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiHang;
import com.team6.quanlyvemaybay.entity.enums.LoaiKhoang;
import com.team6.quanlyvemaybay.repository.projection.FlightOccupancyRow;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Repository truy vấn hạng vé, giá bán và thống kê công suất ghế theo từng chuyến bay.
 */
public interface HangVeChuyenBayRepository extends JpaRepository<HangVeChuyenBay, Long> {

    @Modifying
    @Query("UPDATE HangVeChuyenBay hv SET hv.soGheTrong = hv.soGheTrong - :soLuong "
            + "WHERE hv.id = :id AND hv.soGheTrong >= :soLuong")
    int reserveSeats(@Param("id") Long id, @Param("soLuong") int soLuong);

    @Modifying
    @Query("UPDATE HangVeChuyenBay hv SET hv.soGheTrong = hv.soGheTrong + :soLuong "
            + "WHERE hv.id = :id")
    int releaseSeats(@Param("id") Long id, @Param("soLuong") int soLuong);

    @Query("""
            SELECT hv FROM HangVeChuyenBay hv
            JOIN FETCH hv.chuyenBay cb
            JOIN FETCH cb.hangHangKhong h
            JOIN FETCH cb.sanBayDi di
            JOIN FETCH cb.sanBayDen den
            WHERE di.maSanBay = :maDi AND den.maSanBay = :maDen
              AND cb.thoiGianKhoiHanh >= :tu AND cb.thoiGianKhoiHanh < :denGio
              AND cb.trangThai <> :trangThaiHuy AND h.trangThai = :trangThaiHang
              AND hv.soGheTrong >= :soCho
              AND (:maHang IS NULL OR h.maHang = :maHang)
              AND (:loaiKhoang IS NULL OR hv.loaiKhoang = :loaiKhoang)
            ORDER BY cb.thoiGianKhoiHanh ASC, hv.giaBan ASC
            """)
    List<HangVeChuyenBay> findForSearch(
            @Param("maDi") String maDi, @Param("maDen") String maDen,
            @Param("tu") LocalDateTime tu, @Param("denGio") LocalDateTime denGio,
            @Param("trangThaiHuy") TrangThaiChuyenBay trangThaiHuy,
            @Param("trangThaiHang") TrangThaiHang trangThaiHang,
            @Param("soCho") int soCho, @Param("maHang") String maHang, @Param("loaiKhoang") LoaiKhoang loaiKhoang);

    interface GiaTheoNgay {
        LocalDate getNgay();
        BigDecimal getGia();
    }

    @Query(value = """
            SELECT DATE(cb.thoi_gian_khoi_hanh) AS ngay, MIN(hv.gia_ban + hv.thue_phi) AS gia
            FROM hang_ve_chuyen_bay hv
            JOIN chuyen_bay cb ON cb.id = hv.chuyen_bay_id
            JOIN hang_hang_khong h ON h.ma_hang = cb.ma_hang
            WHERE cb.ma_san_bay_di = :maDi AND cb.ma_san_bay_den = :maDen
              AND cb.thoi_gian_khoi_hanh >= :tu AND cb.thoi_gian_khoi_hanh < :denGio
              AND cb.thoi_gian_khoi_hanh > :hienTai
              AND cb.trang_thai <> 'DA_HUY' AND h.trang_thai = 'HOAT_DONG'
              AND hv.so_ghe_trong >= :soCho
              AND (:loaiKhoang IS NULL OR hv.loai_khoang = :loaiKhoang)
            GROUP BY DATE(cb.thoi_gian_khoi_hanh)
            ORDER BY ngay
            """, nativeQuery = true)
    List<GiaTheoNgay> findMinPricesByDate(@Param("maDi") String maDi, @Param("maDen") String maDen,
                                         @Param("tu") LocalDateTime tu, @Param("denGio") LocalDateTime denGio,
                                         @Param("hienTai") LocalDateTime hienTai, @Param("soCho") int soCho,
                                         @Param("loaiKhoang") String loaiKhoang);

    @Query("""
            SELECT hv FROM HangVeChuyenBay hv
            JOIN FETCH hv.chuyenBay cb
            JOIN FETCH cb.hangHangKhong h
            JOIN FETCH cb.sanBayDi
            JOIN FETCH cb.sanBayDen
            WHERE cb.id = :id
            """)
    List<HangVeChuyenBay> findByFlightIdWithDetails(@Param("id") Long id);

    /**
     * Lấy danh sách hạng vé rẻ nhất của các chuyến bay còn khả dụng và chưa cất cánh,
     * sắp xếp tăng dần theo tổng giá vé (giá bán + thuế phí).
     */
    @Query("""
            SELECT hv
            FROM HangVeChuyenBay hv
            JOIN FETCH hv.chuyenBay cb
            JOIN FETCH cb.hangHangKhong hhk
            JOIN FETCH cb.sanBayDi sbDi
            JOIN FETCH cb.sanBayDen sbDen
            WHERE cb.trangThai <> :trangThaiHuy
              AND hhk.trangThai = :trangThaiHangHoatDong
              AND cb.thoiGianKhoiHanh > :thoiDiemHienTai
              AND hv.soGheTrong > 0
              AND (hv.giaBan + hv.thuePhi) = (
                  SELECT MIN(hv2.giaBan + hv2.thuePhi)
                  FROM HangVeChuyenBay hv2
                  WHERE hv2.chuyenBay.id = cb.id
                    AND hv2.soGheTrong > 0
              )
            ORDER BY (hv.giaBan + hv.thuePhi) ASC, hv.giaBan ASC, cb.thoiGianKhoiHanh ASC, hv.id ASC
            """)
    List<HangVeChuyenBay> findTopCheapestAvailableFlights(
            @Param("trangThaiHuy") TrangThaiChuyenBay trangThaiHuy,
            @Param("trangThaiHangHoatDong") TrangThaiHang trangThaiHangHoatDong,
            @Param("thoiDiemHienTai") LocalDateTime thoiDiemHienTai,
            Pageable pageable
    );

    @Query("""
            SELECT YEAR(cb.thoiGianKhoiHanh) AS nam,
                   MONTH(cb.thoiGianKhoiHanh) AS thang,
                   DAY(cb.thoiGianKhoiHanh) AS ngay,
                   COUNT(DISTINCT cb.id) AS soChuyenBay,
                   SUM(hv.tongSoGhe) AS tongSoGhe,
                   SUM(hv.soGheTrong) AS soGheTrong
            FROM HangVeChuyenBay hv
            JOIN hv.chuyenBay cb
            JOIN cb.hangHangKhong hhk
            WHERE cb.thoiGianKhoiHanh >= :startDateTime
              AND cb.thoiGianKhoiHanh < :endExclusive
              AND cb.trangThai <> :trangThaiHuy
              AND (:maHang IS NULL OR hhk.maHang = :maHang)
            GROUP BY YEAR(cb.thoiGianKhoiHanh), MONTH(cb.thoiGianKhoiHanh), DAY(cb.thoiGianKhoiHanh)
            ORDER BY YEAR(cb.thoiGianKhoiHanh) ASC, MONTH(cb.thoiGianKhoiHanh) ASC, DAY(cb.thoiGianKhoiHanh) ASC
            """)
    List<FlightOccupancyRow> aggregateOccupancyByDay(
            @Param("startDateTime") LocalDateTime startDateTime,
            @Param("endExclusive") LocalDateTime endExclusive,
            @Param("trangThaiHuy") TrangThaiChuyenBay trangThaiHuy,
            @Param("maHang") String maHang
    );

    @Query("""
            SELECT YEAR(cb.thoiGianKhoiHanh) AS nam,
                   MONTH(cb.thoiGianKhoiHanh) AS thang,
                   COUNT(DISTINCT cb.id) AS soChuyenBay,
                   SUM(hv.tongSoGhe) AS tongSoGhe,
                   SUM(hv.soGheTrong) AS soGheTrong
            FROM HangVeChuyenBay hv
            JOIN hv.chuyenBay cb
            JOIN cb.hangHangKhong hhk
            WHERE cb.thoiGianKhoiHanh >= :startDateTime
              AND cb.thoiGianKhoiHanh < :endExclusive
              AND cb.trangThai <> :trangThaiHuy
              AND (:maHang IS NULL OR hhk.maHang = :maHang)
            GROUP BY YEAR(cb.thoiGianKhoiHanh), MONTH(cb.thoiGianKhoiHanh)
            ORDER BY YEAR(cb.thoiGianKhoiHanh) ASC, MONTH(cb.thoiGianKhoiHanh) ASC
            """)
    List<FlightOccupancyRow> aggregateOccupancyByMonth(
            @Param("startDateTime") LocalDateTime startDateTime,
            @Param("endExclusive") LocalDateTime endExclusive,
            @Param("trangThaiHuy") TrangThaiChuyenBay trangThaiHuy,
            @Param("maHang") String maHang
    );

    @Query("""
            SELECT YEAR(cb.thoiGianKhoiHanh) AS nam,
                   COUNT(DISTINCT cb.id) AS soChuyenBay,
                   SUM(hv.tongSoGhe) AS tongSoGhe,
                   SUM(hv.soGheTrong) AS soGheTrong
            FROM HangVeChuyenBay hv
            JOIN hv.chuyenBay cb
            JOIN cb.hangHangKhong hhk
            WHERE cb.thoiGianKhoiHanh >= :startDateTime
              AND cb.thoiGianKhoiHanh < :endExclusive
              AND cb.trangThai <> :trangThaiHuy
              AND (:maHang IS NULL OR hhk.maHang = :maHang)
            GROUP BY YEAR(cb.thoiGianKhoiHanh)
            ORDER BY YEAR(cb.thoiGianKhoiHanh) ASC
            """)
    List<FlightOccupancyRow> aggregateOccupancyByYear(
            @Param("startDateTime") LocalDateTime startDateTime,
            @Param("endExclusive") LocalDateTime endExclusive,
            @Param("trangThaiHuy") TrangThaiChuyenBay trangThaiHuy,
            @Param("maHang") String maHang
    );
}
