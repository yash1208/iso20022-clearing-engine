/**
 * 
 */
package com.example.iso.clearing.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * 
 */

@Entity
@Table(name = "payment_instruction")
public class PaymentEntity {

    @Id
    @Column(name = "payment_id", length = 64)
    private String paymentId;

    @Column(name = "end_to_end_id", nullable = false, unique = true, length = 64)
    private String endToEndId;

    @Column(name = "debtor_iban", nullable = false, length = 34)
    private String debtorIban;

    @Column(name = "creditor_iban", nullable = false, length = 34)
    private String creditorIban;

    @Column(name = "instructed_amount", nullable = false, precision = 18, scale = 4)
    private BigDecimal instructedAmount;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private PaymentStatus status;

    @Column(name = "pacs008_xml", columnDefinition = "LONGTEXT")
    private String pacs008Xml;

    @Column(name = "pacs002_status", length = 16)
    private String pacs002Status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public PaymentEntity() {}

    public PaymentEntity(String paymentId, String endToEndId, String debtorIban,
                         String creditorIban, BigDecimal instructedAmount,
                         String currency, PaymentStatus status) {
        this.paymentId = paymentId;
        this.endToEndId = endToEndId;
        this.debtorIban = debtorIban;
        this.creditorIban = creditorIban;
        this.instructedAmount = instructedAmount;
        this.currency = currency;
        this.status = status;
    }

    public String getPaymentId() { return paymentId; }
    public String getEndToEndId() { return endToEndId; }
    public String getDebtorIban() { return debtorIban; }
    public String getCreditorIban() { return creditorIban; }
    public BigDecimal getInstructedAmount() { return instructedAmount; }
    public String getCurrency() { return currency; }
    public PaymentStatus getStatus() { return status; }
    public void setStatus(PaymentStatus status) {
        this.status = status;
        this.updatedAt = Instant.now();
    }
    public String getPacs008Xml() { return pacs008Xml; }
    public void setPacs008Xml(String pacs008Xml) { this.pacs008Xml = pacs008Xml; }
    public String getPacs002Status() { return pacs002Status; }
    public void setPacs002Status(String pacs002Status) { this.pacs002Status = pacs002Status; }
}