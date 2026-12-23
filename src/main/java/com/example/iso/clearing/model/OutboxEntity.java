/**
 * 
 */
package com.example.iso.clearing.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/**
 * 
 */
@Entity
@Table(name = "payment_outbox")
public class OutboxEntity {

    @Id
    @Column(name = "id", length = 36, columnDefinition = "CHAR(36)")
    private String id = UUID.randomUUID().toString();

    @Column(name = "aggregate_type", nullable = false, length = 32)
    private String aggregateType;

    @Column(name = "aggregate_id", nullable = false, length = 64)
    private String aggregateId;

    @Column(name = "event_type", nullable = false, length = 64)
    private String eventType;

    @Column(name = "payload", nullable = false, columnDefinition = "LONGTEXT")
    private String payload;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public OutboxEntity() {}

    public OutboxEntity(String aggregateType, String aggregateId, String eventType, String payload) {
        this.aggregateType = aggregateType;
        this.aggregateId = aggregateId;
        this.eventType = eventType;
        this.payload = payload;
    }

    public String getId() { return id; }
    public String getAggregateId() { return aggregateId; }
    public String getPayload() { return payload; }
}