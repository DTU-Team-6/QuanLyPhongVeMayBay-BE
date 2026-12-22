package com.team6.quanlyvemaybay.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.team6.quanlyvemaybay.entity.SanBay;

/** Repository quản lý danh mục sân bay. */
public interface SanBayRepository extends JpaRepository<SanBay, String> {

    /** Khoá sân bay trước khi kiểm tra trùng để tuần tự hoá thao tác thêm điểm đến cùng sân bay. */
    @Query(value = "SELECT * FROM san_bay WHERE ma_san_bay = :maSanBay FOR UPDATE", nativeQuery = true)
    Optional<SanBay> findByIdForUpdate(@Param("maSanBay") String maSanBay);
}
