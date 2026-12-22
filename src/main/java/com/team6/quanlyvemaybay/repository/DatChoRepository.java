package com.team6.quanlyvemaybay.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import java.util.Optional;

import com.team6.quanlyvemaybay.entity.DatCho;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiDatCho;
import com.team6.quanlyvemaybay.repository.projection.StaffAggregationRow;
import com.team6.quanlyvemaybay.repository.projection.TimeAggregationRow;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Repository truy vấn thống kê và báo cáo tổng hợp trên bảng dat_cho.
 */
public interface DatChoRepository extends JpaRepository<DatCho, Long> {

    java.util.Optional<DatCho> findByMaDatCho(String maDatCho);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select dc from DatCho dc where dc.id = :id")
    Optional<DatCho> findForUpdate(@Param("id") Long id);

    @Query("""
            select dc.id from DatCho dc
            where dc.id > :afterId and dc.ngayDat <= :cutoff
              and dc.trangThai = com.team6.quanlyvemaybay.entity.enums.TrangThaiDatCho.CHO_THANH_TOAN
              and not exists (select t.id from ThanhToan t where t.datCho = dc and
            """ + ThanhToanRepository.BLOCKING_PAYMENT + ") order by dc.id")
    List<Long> findExpiredHoldIds(@Param("afterId") long afterId, @Param("cutoff") LocalDateTime cutoff,
                                  Pageable pageable);

    @Query("""
            SELECT dc FROM DatCho dc
            WHERE (:tuNgay IS NULL OR dc.ngayDat >= :tuNgay)
              AND (:denNgay IS NULL OR dc.ngayDat < :denNgay)
              AND (:trangThai IS NULL OR dc.trangThai = :trangThai)
              AND (:mocHetHan IS NULL OR dc.ngayDat > :mocHetHan)
            ORDER BY dc.ngayDat DESC, dc.id DESC
            """)
    org.springframework.data.domain.Page<DatCho> findHistory(
            @Param("tuNgay") LocalDateTime tuNgay,
            @Param("denNgay") LocalDateTime denNgay,
            @Param("trangThai") TrangThaiDatCho trangThai,
            @Param("mocHetHan") LocalDateTime mocHetHan,
            org.springframework.data.domain.Pageable pageable
    );

    @Query("""
            SELECT dc FROM DatCho dc
            WHERE dc.khachHangId = :khachHangId
              AND (:tuNgay IS NULL OR dc.ngayDat >= :tuNgay)
              AND (:denNgay IS NULL OR dc.ngayDat < :denNgay)
              AND (:trangThai IS NULL OR dc.trangThai = :trangThai)
              AND (:mocHetHan IS NULL OR dc.ngayDat > :mocHetHan)
            ORDER BY dc.ngayDat DESC, dc.id DESC
            """)
    org.springframework.data.domain.Page<DatCho> findHistoryByCustomer(
            @Param("khachHangId") Long khachHangId,
            @Param("tuNgay") LocalDateTime tuNgay,
            @Param("denNgay") LocalDateTime denNgay,
            @Param("trangThai") TrangThaiDatCho trangThai,
            @Param("mocHetHan") LocalDateTime mocHetHan,
            org.springframework.data.domain.Pageable pageable
    );

    @Query("""
            SELECT nv.nguoiDungId AS nhanVienId,
                   COALESCE(nv.maNhanVien, 'ONLINE') AS maNhanVien,
                   COALESCE(nd.hoTen, 'Khách tự đặt Online') AS hoTenNhanVien,
                   COUNT(dc.id) AS soDonDatCho,
                   SUM(dc.tongGiaGoc) AS tongGiaGoc,
                   SUM(dc.tongGiaBan) AS doanhThu
            FROM DatCho dc
            LEFT JOIN dc.nhanVien nv
            LEFT JOIN nv.nguoiDung nd
            WHERE dc.ngayDat >= :startDateTime
              AND dc.ngayDat < :endExclusive
              AND dc.trangThai = :trangThai
              AND (:nhanVienId IS NULL OR nv.nguoiDungId = :nhanVienId)
              AND (:maHang IS NULL OR EXISTS (
                  SELECT 1 FROM VeMayBay vf
                  WHERE vf.datCho = dc
                    AND vf.hangVe.chuyenBay.hangHangKhong.maHang = :maHang
              ))
            GROUP BY nv.nguoiDungId, nv.maNhanVien, nd.hoTen
            ORDER BY SUM(dc.tongGiaBan) DESC
            """)
    List<StaffAggregationRow> aggregateByStaff(
            @Param("startDateTime") LocalDateTime startDateTime,
            @Param("endExclusive") LocalDateTime endExclusive,
            @Param("trangThai") TrangThaiDatCho trangThai,
            @Param("nhanVienId") Long nhanVienId,
            @Param("maHang") String maHang
    );

    @Query("""
            SELECT YEAR(dc.ngayDat) AS nam,
                   MONTH(dc.ngayDat) AS thang,
                   DAY(dc.ngayDat) AS ngay,
                   COUNT(dc.id) AS soDonDatCho,
                   SUM(dc.tongGiaGoc) AS tongGiaGoc,
                   SUM(dc.tongGiaBan) AS doanhThu
            FROM DatCho dc
            LEFT JOIN dc.nhanVien nv
            WHERE dc.ngayDat >= :startDateTime
              AND dc.ngayDat < :endExclusive
              AND dc.trangThai = :trangThai
              AND (:nhanVienId IS NULL OR nv.nguoiDungId = :nhanVienId)
              AND (:maHang IS NULL OR EXISTS (
                  SELECT 1 FROM VeMayBay vf
                  WHERE vf.datCho = dc
                    AND vf.hangVe.chuyenBay.hangHangKhong.maHang = :maHang
              ))
            GROUP BY YEAR(dc.ngayDat), MONTH(dc.ngayDat), DAY(dc.ngayDat)
            ORDER BY YEAR(dc.ngayDat) ASC, MONTH(dc.ngayDat) ASC, DAY(dc.ngayDat) ASC
            """)
    List<TimeAggregationRow> aggregateByDay(
            @Param("startDateTime") LocalDateTime startDateTime,
            @Param("endExclusive") LocalDateTime endExclusive,
            @Param("trangThai") TrangThaiDatCho trangThai,
            @Param("nhanVienId") Long nhanVienId,
            @Param("maHang") String maHang
    );

    @Query("""
            SELECT YEAR(dc.ngayDat) AS nam,
                   MONTH(dc.ngayDat) AS thang,
                   COUNT(dc.id) AS soDonDatCho,
                   SUM(dc.tongGiaGoc) AS tongGiaGoc,
                   SUM(dc.tongGiaBan) AS doanhThu
            FROM DatCho dc
            LEFT JOIN dc.nhanVien nv
            WHERE dc.ngayDat >= :startDateTime
              AND dc.ngayDat < :endExclusive
              AND dc.trangThai = :trangThai
              AND (:nhanVienId IS NULL OR nv.nguoiDungId = :nhanVienId)
              AND (:maHang IS NULL OR EXISTS (
                  SELECT 1 FROM VeMayBay vf
                  WHERE vf.datCho = dc
                    AND vf.hangVe.chuyenBay.hangHangKhong.maHang = :maHang
              ))
            GROUP BY YEAR(dc.ngayDat), MONTH(dc.ngayDat)
            ORDER BY YEAR(dc.ngayDat) ASC, MONTH(dc.ngayDat) ASC
            """)
    List<TimeAggregationRow> aggregateByMonth(
            @Param("startDateTime") LocalDateTime startDateTime,
            @Param("endExclusive") LocalDateTime endExclusive,
            @Param("trangThai") TrangThaiDatCho trangThai,
            @Param("nhanVienId") Long nhanVienId,
            @Param("maHang") String maHang
    );

    @Query("""
            SELECT YEAR(dc.ngayDat) AS nam,
                   COUNT(dc.id) AS soDonDatCho,
                   SUM(dc.tongGiaGoc) AS tongGiaGoc,
                   SUM(dc.tongGiaBan) AS doanhThu
            FROM DatCho dc
            LEFT JOIN dc.nhanVien nv
            WHERE dc.ngayDat >= :startDateTime
              AND dc.ngayDat < :endExclusive
              AND dc.trangThai = :trangThai
              AND (:nhanVienId IS NULL OR nv.nguoiDungId = :nhanVienId)
              AND (:maHang IS NULL OR EXISTS (
                  SELECT 1 FROM VeMayBay vf
                  WHERE vf.datCho = dc
                    AND vf.hangVe.chuyenBay.hangHangKhong.maHang = :maHang
              ))
            GROUP BY YEAR(dc.ngayDat)
            ORDER BY YEAR(dc.ngayDat) ASC
            """)
    List<TimeAggregationRow> aggregateByYear(
            @Param("startDateTime") LocalDateTime startDateTime,
            @Param("endExclusive") LocalDateTime endExclusive,
            @Param("trangThai") TrangThaiDatCho trangThai,
            @Param("nhanVienId") Long nhanVienId,
            @Param("maHang") String maHang
    );
}
