/**
 * 
 */
package com.example.iso.clearing.api;

import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.iso.clearing.iso20022.Iso20022MessageService;
import com.example.iso.clearing.model.PaymentEntity;
import com.example.iso.clearing.service.PaymentIngressService;

/**
 * 
 */

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {
	
	private final PaymentIngressService ingressService;
	private final Iso20022MessageService isoService;
	
	public PaymentController(PaymentIngressService ingressService, Iso20022MessageService isoService) {
		this.ingressService = ingressService;
		this.isoService = isoService;
	}
	
	@PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity initiateJson(@RequestBody PaymentRequest request){
		return handleSubmission(request);
	}
	
	@PostMapping(value = "/pain001", consumes = MediaType.APPLICATION_XML_VALUE)
	public ResponseEntity initiatePain001(@RequestBody String pain001Xml){
		PaymentRequest req = isoService.parsePain001(pain001Xml);
		return handleSubmission(req);
	}
	
	@GetMapping("/{paymentId}")
	public ResponseEntity<PaymentEntity> getStatus(@PathVariable String paymentId){
		return ResponseEntity.ok(ingressService.getPayment(paymentId));
	}
	
	private ResponseEntity handleSubmission(PaymentRequest req) {
		try {
			String paymentId = ingressService.acceptPayment(req);
			return ResponseEntity.accepted().body(Map.of(
						"paymentId", paymentId,
						"status", "PENDING_CLEARING"
					));
		} catch (DataIntegrityViolationException e) {
			return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
						"error", "DUPLICATE_PAYMENT",
						"message", "Payment already processed for endToEndId= "+req.endToEndId()
					));
		}
	}

}
