/**
 * 
 */
package com.example.iso.clearing.model;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * 
 */

@Entity
@Table(name = "idempotency_record")
public class IdempotencyRecord {

    @Id
    @Column(name = "idempotency_key", length = 64)
    private String idempotencyKey;

    @Column(name = "payment_id", nullable = false, length = 64)
    private String paymentId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public IdempotencyRecord() {}

    public IdempotencyRecord(String idempotencyKey, String paymentId) {
        this.idempotencyKey = idempotencyKey;
        this.paymentId = paymentId;
    }

    public String getIdempotencyKey() { return idempotencyKey; }
    public String getPaymentId() { return paymentId; }
}