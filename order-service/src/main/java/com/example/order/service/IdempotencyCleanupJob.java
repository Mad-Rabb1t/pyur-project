package com.example.order.service;

import com.example.order.repository.IdempotencyRecordRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

@Component
public class IdempotencyCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(IdempotencyCleanupJob.class);

    private final IdempotencyRecordRepository repository;
    private final Duration expiresAfter;

    public IdempotencyCleanupJob(
            IdempotencyRecordRepository repository,
            @Value("${idempotency.cleanup.expires-after}") Duration expiresAfter) {
        this.repository = repository;
        this.expiresAfter = expiresAfter;
    }

    @Scheduled(cron = "${idempotency.cleanup.cron}")
    @Transactional
    public void deleteExpiredKeys() {
        Instant cutoff = Instant.now().minus(expiresAfter);
        int deleted = repository.deleteExpired(cutoff);
        log.info("Deleted expired idempotency keys count={} cutoff={}", deleted, cutoff);
    }
}
