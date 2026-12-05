package com.jack.common.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * The contract with downstream consumers. It carries everything they need so none of
 * them has to call back into this service. The inbox dedupes on eventId; each
 * consumer's effect is keyed on paymentId.
 */
public record PaymentSubmittedEvent(
        UUID eventId,
        UUID paymentId,
        String sourceAccount,
        String destinationName,
        String destinationAccount,
        BigDecimal amount,
        String currency,
        String reference,
        LocalDate executionDate,
        Instant occurredAt) {

    public static final String TYPE = "PaymentSubmitted";
}
