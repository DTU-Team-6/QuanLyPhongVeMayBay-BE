package com.team6.quanlyvemaybay.repository;

import com.team6.quanlyvemaybay.entity.NguoiDung;
import com.team6.quanlyvemaybay.entity.enums.VaiTro;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.List;

public interface NguoiDungRepository extends JpaRepository<NguoiDung, Long> {
    Optional<NguoiDung> findByTaiKhoanEmail(String taiKhoanEmail);
    Optional<NguoiDung> findByTaiKhoanEmailIgnoreCase(String taiKhoanEmail);
    @Query("select nd.id from NguoiDung nd where lower(nd.taiKhoanEmail) = lower(:email)")
    Optional<Long> findIdByEmailIgnoreCase(@Param("email") String email);
    @Query(value = "SELECT * FROM nguoi_dung WHERE LOWER(tai_khoan_email) = LOWER(:email) FOR UPDATE", nativeQuery = true)
    Optional<NguoiDung> findByEmailForUpdate(@Param("email") String email);

    @Query(value = "SELECT * FROM nguoi_dung WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<NguoiDung> findByIdForUpdate(@Param("id") Long id);
    @Query(value = "SELECT id FROM nguoi_dung WHERE vai_tro = 'ADMIN' AND trang_thai = 1 ORDER BY id FOR UPDATE", nativeQuery = true)
    List<Long> khoaAdminDangHoatDong();
    Optional<NguoiDung> findFirstByVaiTroAndTrangThaiOrderByIdAsc(VaiTro vaiTro, Byte trangThai);
    boolean existsByTaiKhoanEmailIgnoreCase(String taiKhoanEmail);
    boolean existsByTaiKhoanEmailIgnoreCaseAndIdNot(String taiKhoanEmail, Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select nd from NguoiDung nd where nd.id = :id")
    Optional<NguoiDung> findForUpdate(@Param("id") Long id);

    @Modifying
    @Query("update NguoiDung nd set nd.trangThai = 0 where nd.id = :id and nd.trangThai = 1")
    int ngungHoatDongNeuDangHoatDong(@Param("id") Long id);
}
