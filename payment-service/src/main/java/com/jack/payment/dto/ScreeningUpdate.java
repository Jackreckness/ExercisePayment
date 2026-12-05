package com.jack.payment.dto;

import com.jack.payment.enums.FraudDecision;
import com.jack.payment.enums.ScreeningStatus;
import jakarta.validation.constraints.NotNull;

/**
 * The outcome of fraud screening, sent by the fraud-screening application. Only the
 * decision is kept; the provider's risk score and reasons are not (see the README).
 */
public record ScreeningUpdate(@NotNull ScreeningStatus status, FraudDecision decision) {
}
