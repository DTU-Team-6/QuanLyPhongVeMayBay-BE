package com.team6.quanlyvemaybay.service;

import com.team6.quanlyvemaybay.repository.DatChoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@ConditionalOnProperty(prefix = "app.booking", name = "expiration-enabled", matchIfMissing = true)
class GiuChoHetHanJob {
    private static final Logger LOGGER = LoggerFactory.getLogger(GiuChoHetHanJob.class);
    private static final int BATCH_SIZE = 50;

    private final DatChoRepository datChoRepository;
    private final DatChoService datChoService;
    private final GiuChoService giuChoService;
    private long lastId;

    GiuChoHetHanJob(DatChoRepository datChoRepository, DatChoService datChoService, GiuChoService giuChoService) {
        this.datChoRepository = datChoRepository;
        this.datChoService = datChoService;
        this.giuChoService = giuChoService;
    }

    @Scheduled(initialDelay = 60000, fixedDelay = 60000)
    void traGheHetHan() {
        List<Long> ids = datChoRepository.findExpiredHoldIds(lastId, giuChoService.mocHetHan(), PageRequest.of(0, BATCH_SIZE));
        lastId = ids.size() < BATCH_SIZE ? 0 : ids.getLast();
        for (Long id : ids) {
            try {
                datChoService.huyDonHetHan(id);
            } catch (RuntimeException exception) {
                LOGGER.warn("Chưa trả được ghế cho đơn đặt chỗ hết hạn {}", id, exception);
            }
        }
    }
}
