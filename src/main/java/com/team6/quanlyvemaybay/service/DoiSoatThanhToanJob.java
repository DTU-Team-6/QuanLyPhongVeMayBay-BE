package com.team6.quanlyvemaybay.service;

import com.team6.quanlyvemaybay.entity.enums.PhuongThucThanhToan;
import com.team6.quanlyvemaybay.repository.ThanhToanRepository;
import com.team6.quanlyvemaybay.repository.ThanhToanRepository.PendingPayment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Component
@ConditionalOnProperty(prefix = "app.payment", name = "reconciliation-enabled", matchIfMissing = true)
class DoiSoatThanhToanJob {
    private static final Logger LOGGER = LoggerFactory.getLogger(DoiSoatThanhToanJob.class);
    private static final int BATCH_SIZE = 20;
    private final ThanhToanRepository repository;
    private final VnPayQueryClient vnPayQueryClient;
    private final VnPayService vnPayService;
    private final PayPalService payPalService;
    private long lastId;

    DoiSoatThanhToanJob(ThanhToanRepository repository, VnPayQueryClient vnPayQueryClient,
                       VnPayService vnPayService, PayPalService payPalService) {
        this.repository = repository;
        this.vnPayQueryClient = vnPayQueryClient;
        this.vnPayService = vnPayService;
        this.payPalService = payPalService;
    }

    @Scheduled(initialDelay = 60000, fixedDelay = 60000)
    void capNhatGiaoDichDangCho() {
        LocalDateTime before = LocalDateTime.now(VnPayService.VNP_ZONE)
                .minusMinutes(VnPayService.PAYMENT_VALID_MINUTES + 1);
        List<PendingPayment> pending = repository.findPendingForReconciliation(lastId, before, PageRequest.of(0, BATCH_SIZE));
        lastId = pending.size() < BATCH_SIZE ? 0 : pending.getLast().getId();
        for (PendingPayment payment : pending) {
            try {
                if (payment.getPhuongThuc() == PhuongThucThanhToan.VNPAY) {
                    vnPayQueryClient.queryExpired(payment.getMaGiaoDich(), payment.getThoiGianThanhToan())
                            .ifPresent(result -> vnPayService.reconcile(payment.getMaGiaoDich(), result));
                } else {
                    payPalService.captureOrder(payment.getMaGiaoDichDoiTac());
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception exception) {
                LOGGER.warn("Chưa đối soát được giao dịch {}. Sẽ thử lại ở lần kế tiếp.",
                        payment.getMaGiaoDich(), exception);
            }
        }
    }
}
