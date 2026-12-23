/**
 * 
 */
package com.example.iso.clearing.api;

import java.math.BigDecimal;

/**
 * 
 */
public record PaymentRequest(
        String endToEndId,
        String debtorIban,
        String creditorIban,
        BigDecimal amount,
        String currency
) {}