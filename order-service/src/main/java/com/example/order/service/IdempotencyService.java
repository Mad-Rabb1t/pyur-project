package com.example.order.service;

import com.example.order.domain.IdempotencyRecord;
import com.example.order.exception.IdempotencyConflictException;
import com.example.order.repository.IdempotencyRecordRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
@Transactional
public class IdempotencyService {

    private static final Logger log = LoggerFactory.getLogger(IdempotencyService.class);

    private final IdempotencyRecordRepository repository;

    public IdempotencyService(IdempotencyRecordRepository repository) {
        this.repository = repository;
    }

    public Optional<UUID> resolve(String key, String payloadHash) {
        return repository.findById(key)
                .map(record -> {
                    if (!record.getPayloadHash().equals(payloadHash)) {
                        log.warn("Idempotency conflict detected for reused key");
                        throw new IdempotencyConflictException();
                    }
                    log.info("Resolved idempotency replay orderId={}", record.getOrderId());
                    return record.getOrderId();
                });
    }

    public Optional<UUID> record(String key, String payloadHash, UUID orderId) {
        try {
            repository.saveAndFlush(new IdempotencyRecord(key, payloadHash, orderId));
            log.info("Recorded idempotency key for orderId={}", orderId);
            return Optional.empty();
        } catch (DataIntegrityViolationException e) {
            log.warn("Idempotency record race detected for orderId={}, resolving stored record", orderId);
            return resolve(key, payloadHash);
        }
    }
}
