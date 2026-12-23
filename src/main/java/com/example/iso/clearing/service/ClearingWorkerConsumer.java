/**
 * 
 */
package com.example.iso.clearing.service;

import java.math.BigDecimal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.example.iso.clearing.iso20022.Iso20022MessageService;
import com.example.iso.clearing.model.PaymentEntity;
import com.example.iso.clearing.model.PaymentStatus;
import com.example.iso.clearing.repository.PaymentRepository;

/**
 * 
 */
@Component
public class ClearingWorkerConsumer {

	private static final Logger log = LoggerFactory.getLogger(ClearingWorkerConsumer.class);
    private static final BigDecimal SIMULATED_LIMIT = new BigDecimal("1000000.00");

    private final PaymentRepository paymentRepository;
    private final Iso20022MessageService isoService;

    public ClearingWorkerConsumer(PaymentRepository paymentRepository,
                                  Iso20022MessageService isoService) {
        this.paymentRepository = paymentRepository;
        this.isoService = isoService;
    }

    @KafkaListener(topics = "${clearing.kafka.topic}", groupId = "${spring.kafka.consumer.group-id}")
    @Transactional
    public void processClearingEvent(String paymentId, Acknowledgment ack) {
        PaymentEntity payment = paymentRepository.findById(paymentId).orElse(null);
        if (payment == null || payment.getStatus() == PaymentStatus.SETTLED
                || payment.getStatus() == PaymentStatus.REJECTED_COMPENSATED) {
            ack.acknowledge(); // Idempotent consumer guard
            return;
        }

        // 1. Transform into pacs.008.001.08 interbank clearing XML
        String pacs008Xml = isoService.buildPacs008(payment);
        payment.setPacs008Xml(pacs008Xml);
        payment.setStatus(PaymentStatus.CLEARING_SENT);

        // 2. Simulate interbank rail response -> pacs.002.001.10
        boolean accepted = payment.getInstructedAmount().compareTo(SIMULATED_LIMIT) <= 0;
        String statusCode = accepted ? "ACSC" : "RJCT";
        String pacs002Xml = isoService.buildPacs002(payment.getPaymentId(), payment.getEndToEndId(), statusCode);

        payment.setPacs002Status(statusCode);
        payment.setStatus(accepted ? PaymentStatus.SETTLED : PaymentStatus.REJECTED_COMPENSATED);
        paymentRepository.save(payment);

        log.info("Cleared paymentId={} status={} pacs002Length={}",
                paymentId, payment.getStatus(), pacs002Xml.length());

        // 3. Manual offset commit only after MySQL transaction completes
        ack.acknowledge();
    }
}
