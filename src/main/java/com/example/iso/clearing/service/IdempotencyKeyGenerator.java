/**
 * 
 */
package com.example.iso.clearing.service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

import org.springframework.stereotype.Component;

/**
 * 
 */
@Component
public class IdempotencyKeyGenerator {
	
	public String computeSha256(String debtorIban, String creditorIban,
			BigDecimal amount, String currency, String endToEndId) {
		try {
			String raw = String.join("|", 
					debtorIban.trim(),
					creditorIban.trim(),
					amount.stripTrailingZeros().toPlainString(),
					currency.trim().toUpperCase(),
					endToEndId.trim());
			
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			return HexFormat.of().formatHex(digest.digest(raw.getBytes(StandardCharsets.UTF_8)));
		} catch (Exception e) {
			throw new IllegalStateException("Failed to compute SHA-256 idempotency key", e);
		}
	}

}
