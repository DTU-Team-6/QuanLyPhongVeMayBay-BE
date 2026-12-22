package com.team6.quanlyvemaybay.repository;

import com.team6.quanlyvemaybay.entity.PhienLamMoi;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface PhienLamMoiRepository extends JpaRepository<PhienLamMoi, Long> {
    @Query("select p.nguoiDungId from PhienLamMoi p where p.tokenHash = :hash")
    Optional<Long> findNguoiDungIdByTokenHash(@Param("hash") String hash);
    @Query(value = "SELECT * FROM phien_lam_moi WHERE token_hash = :hash FOR UPDATE", nativeQuery = true)
    Optional<PhienLamMoi> findByTokenHashForUpdate(@Param("hash") String hash);

    @Modifying
    @Query("update PhienLamMoi p set p.daThuHoi = true where p.nhomPhien = :nhom")
    int thuHoiNhom(@Param("nhom") String nhom);

    @Modifying
    @Query("update PhienLamMoi p set p.daThuHoi = true where p.nguoiDungId = :nguoiDungId")
    int thuHoiNguoiDung(@Param("nguoiDungId") Long nguoiDungId);

    @Modifying
    @Query("update PhienLamMoi p set p.daThuHoi = true where p.nguoiDungId = :nguoiDungId and p.nhomPhien <> :nhom")
    int thuHoiNguoiDungNgoaiNhom(@Param("nguoiDungId") Long nguoiDungId, @Param("nhom") String nhom);
}
