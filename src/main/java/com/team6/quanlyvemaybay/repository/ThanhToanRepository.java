package com.team6.quanlyvemaybay.repository;

import com.team6.quanlyvemaybay.entity.ThanhToan;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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

    boolean existsByDatChoId(Long datChoId);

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

    String PENDING_EXTERNAL_PAYMENT = """
            t.trangThai = com.team6.quanlyvemaybay.entity.enums.TrangThaiThanhToan.CHO_XU_LY
            and (
                (t.phuongThuc = com.team6.quanlyvemaybay.entity.enums.PhuongThucThanhToan.VNPAY
                    and t.maGiaoDich not like 'VNPSIM%')
                or (t.phuongThuc = com.team6.quanlyvemaybay.entity.enums.PhuongThucThanhToan.PAYPAL
                    and (t.ghiChu like 'PAYPAL_CAPTURE_PENDING:%' or t.ghiChu like 'PayPal đang xử lý capture %'
                         or t.ghiChu like 'CAN_DOI_SOAT:%'))
            )
            """;

    String BLOCKING_PAYMENT = "(" + PENDING_EXTERNAL_PAYMENT + """
            or (t.trangThai = com.team6.quanlyvemaybay.entity.enums.TrangThaiThanhToan.THANH_CONG
                and t.ghiChu like 'CAN_DOI_SOAT:%')
            )
            """;

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from ThanhToan t where t.datCho.id = :datChoId and " + BLOCKING_PAYMENT + " order by t.id")
    List<ThanhToan> findBlockingPayments(@Param("datChoId") Long datChoId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select t from ThanhToan t
            where t.datCho.id = :datChoId and t.id <> :paymentId
              and t.trangThai = com.team6.quanlyvemaybay.entity.enums.TrangThaiThanhToan.THANH_CONG
              and (t.ghiChu is null or t.ghiChu not like 'CAN_DOI_SOAT:%')
            """)
    List<ThanhToan> findOtherSettledPayments(@Param("datChoId") Long datChoId, @Param("paymentId") Long paymentId);

    interface PendingPayment {
        Long getId();
        Long getDatChoId();
        String getMaGiaoDich();
        String getMaGiaoDichDoiTac();
        com.team6.quanlyvemaybay.entity.enums.PhuongThucThanhToan getPhuongThuc();
        LocalDateTime getThoiGianThanhToan();
    }

    @Query("""
            select t.id as id, t.datCho.id as datChoId, t.maGiaoDich as maGiaoDich,
                   t.maGiaoDichDoiTac as maGiaoDichDoiTac, t.phuongThuc as phuongThuc,
                   t.thoiGianThanhToan as thoiGianThanhToan
            from ThanhToan t where t.id > :afterId
              and (t.phuongThuc = com.team6.quanlyvemaybay.entity.enums.PhuongThucThanhToan.PAYPAL
                   or t.thoiGianThanhToan <= :before)
              and
            """ + PENDING_EXTERNAL_PAYMENT + " order by t.id")
    List<PendingPayment> findPendingForReconciliation(@Param("afterId") long afterId,
                                                      @Param("before") LocalDateTime before, Pageable limit);

    Page<ThanhToan> findByGhiChuStartingWithOrderByThoiGianThanhToanDescIdDesc(String prefix, Pageable pageable);
}
