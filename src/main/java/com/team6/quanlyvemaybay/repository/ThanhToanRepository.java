package com.team6.quanlyvemaybay.repository;

import com.team6.quanlyvemaybay.entity.ThanhToan;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.time.LocalDateTime;

@Repository
public interface ThanhToanRepository extends JpaRepository<ThanhToan, Long>, JpaSpecificationExecutor<ThanhToan> {

    Optional<ThanhToan> findByMaGiaoDich(String maGiaoDich);

    List<ThanhToan> findByDatChoIdOrderByThoiGianThanhToanDesc(Long datChoId);

    interface PaymentReference {
        Long getId();
        Long getDatChoId();
    }

    @Query("select t.id as id, t.datCho.id as datChoId from ThanhToan t where t.maGiaoDich = :ma")
    Optional<PaymentReference> findReferenceByMaGiaoDich(@Param("ma") String ma);

    @Query("select t.id as id, t.datCho.id as datChoId from ThanhToan t where t.maGiaoDichDoiTac = :ma and t.phuongThuc = com.team6.quanlyvemaybay.entity.enums.PhuongThucThanhToan.PAYPAL")
    Optional<PaymentReference> findPayPalReferenceByMaDoiTac(@Param("ma") String ma);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from ThanhToan t where t.id = :id")
    Optional<ThanhToan> findForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select t from ThanhToan t
            where t.datCho.id = :datChoId
              and t.phuongThuc = com.team6.quanlyvemaybay.entity.enums.PhuongThucThanhToan.VNPAY
              and t.trangThai = com.team6.quanlyvemaybay.entity.enums.TrangThaiThanhToan.CHO_XU_LY
              and t.maGiaoDich not like 'VNPSIM%'
              and t.thoiGianThanhToan > :since
            """)
    List<ThanhToan> findActiveVnPayPayments(@Param("datChoId") Long datChoId, @Param("since") LocalDateTime since);
}
