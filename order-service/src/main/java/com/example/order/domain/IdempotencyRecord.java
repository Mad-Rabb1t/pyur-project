package com.example.order.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "idempotency_keys")
public class IdempotencyRecord {

    @Id
    @Column(name = "key", nullable = false)
    private String key;

    @Column(name = "payload_hash", nullable = false)
    private String payloadHash;

    @Column(name = "order_id", nullable = false)
    private UUID orderId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected IdempotencyRecord() {
    }

    public IdempotencyRecord(String key, String payloadHash, UUID orderId) {
        this.key = key;
        this.payloadHash = payloadHash;
        this.orderId = orderId;
    }

    @PrePersist
    void prePersist() {
        createdAt = Instant.now();
    }

    public String getPayloadHash() {
        return payloadHash;
    }

    public UUID getOrderId() {
        return orderId;
    }
}
