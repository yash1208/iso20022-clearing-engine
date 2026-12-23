/**
 * 
 */
package com.example.iso.clearing.service;

import java.net.Authenticator.RequestorType;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.iso.clearing.api.PaymentRequest;
import com.example.iso.clearing.model.IdempotencyRecord;
import com.example.iso.clearing.model.OutboxEntity;
import com.example.iso.clearing.model.PaymentEntity;
import com.example.iso.clearing.model.PaymentStatus;
import com.example.iso.clearing.repository.IdempotencyRepository;
import com.example.iso.clearing.repository.OutboxRepository;
import com.example.iso.clearing.repository.PaymentRepository;

/**
 * 
 */
@Service
public class PaymentIngressService {

	private final PaymentRepository paymentRepository;
	private final IdempotencyRepository idempotencyRepository;
	private final OutboxRepository outboxRepository;
	private final IdempotencyKeyGenerator keyGenerator;
	
	public PaymentIngressService(PaymentRepository paymentRepository, IdempotencyRepository idempotencyRepository,
			OutboxRepository outboxRepository, IdempotencyKeyGenerator keyGenerator) {
		super();
		this.paymentRepository = paymentRepository;
		this.idempotencyRepository = idempotencyRepository;
		this.outboxRepository = outboxRepository;
		this.keyGenerator = keyGenerator;
	}

	@Transactional
	public String acceptPayment(PaymentRequest req) {
		String idempotencyKey = keyGenerator.computeSha256(req.debtorIban(), req.creditorIban(), req.amount(), req.currency(), req.endToEndId());
		
		if(idempotencyRepository.existsById(idempotencyKey)) {
			throw new DataIntegrityViolationException("Duplicate payment detected: "+req.endToEndId());
		}
		
		String paymentId = "PAY-" + UUID.randomUUID();
		
		idempotencyRepository.save(new IdempotencyRecord(idempotencyKey, paymentId));
		
		PaymentEntity payment = new PaymentEntity(
				paymentId, 
				req.endToEndId(), 
				req.debtorIban(), 
				req.creditorIban(), 
				req.amount(), 
				req.currency().toUpperCase(), 
				PaymentStatus.PENDING_CLEARING);
		
		paymentRepository.save(payment);
		
		outboxRepository.save(new OutboxEntity("Payment", paymentId, "PAYMENT_INITIATED", paymentId));
		return paymentId;
	}
	
	public PaymentEntity getPayment(String paymentId) {
		return paymentRepository.findById(paymentId)
				.orElseThrow(() -> new IllegalArgumentException("Payment not found: "+paymentId));
	}

}
