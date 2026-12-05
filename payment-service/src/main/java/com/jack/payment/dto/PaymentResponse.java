package com.jack.payment.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.jack.payment.entity.Payment;
import com.jack.payment.enums.FraudDecision;
import com.jack.payment.enums.ScreeningStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record PaymentResponse(
        UUID id,
        String sourceAccount,
        Destination destination,
        MoneyDto amount,
        String reference,
        LocalDate requestedExecutionDate,
        FraudScreening fraudScreening,
        Instant createdAt) {

    public record Destination(String name, String accountNumber) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record FraudScreening(
            ScreeningStatus status,
            FraudDecision decision,
            Instant screenedAt) {
    }

    public static PaymentResponse from(Payment payment) {
        return new PaymentResponse(
                payment.getId(),
                payment.getSourceAccount(),
                new Destination(payment.getDestinationName(), payment.getDestinationAccount()),
                MoneyDto.from(payment.getAmount()),
                payment.getReference(),
                payment.getExecutionDate(),
                new FraudScreening(
                        payment.getScreeningStatus(),
                        payment.getFraudDecision(),
                        payment.getScreenedAt()),
                payment.getCreatedAt());
    }
}
