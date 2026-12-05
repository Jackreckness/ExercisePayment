package com.jack.payment.unittest;

import static org.assertj.core.api.Assertions.assertThat;

import com.jack.payment.dto.MoneyDto;
import com.jack.payment.dto.PaymentRequest;
import com.jack.payment.dto.Violation;
import com.jack.payment.validation.PaymentValidator;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PaymentValidatorTest {

    private static final ZoneId AUCKLAND = ZoneId.of("Pacific/Auckland");

    /** 12:30 am on 5 December in Auckland, while it is still 4 December in UTC. */
    private static final Clock JUST_AFTER_MIDNIGHT_NZ = Clock.fixed(Instant.parse("2026-12-04T11:30:00Z"), AUCKLAND);
    private static final LocalDate TODAY_NZ = LocalDate.of(2026, 12, 5);

    private final PaymentValidator validator = new PaymentValidator(Set.of("NZD", "AUD", "USD"), JUST_AFTER_MIDNIGHT_NZ);

    @Test
    @DisplayName("Validate a valid request returns no violations")
    void Validate_ValidRequest_ReturnsNoViolations() {
        assertThat(validator.validate(request("125.50", "NZD", TODAY_NZ))).isEmpty();
    }

    @Test
    @DisplayName("Validate an unsupported currency returns a currency violation")
    void Validate_UnsupportedCurrency_ReturnsCurrencyViolation() {
        assertThat(fields(validator.validate(request("125.50", "EUR", TODAY_NZ)))).containsExactly("amount.currency");
    }

    @Test
    @DisplayName("Validate the same source and destination returns an account violation")
    void Validate_SameSourceAndDestination_ReturnsAccountViolation() {
        PaymentRequest toSelf = new PaymentRequest("02-0500-0123456-00",
                new PaymentRequest.Destination("Me", "02-0500-0123456-00"),
                new MoneyDto(new BigDecimal("10.00"), "NZD"), "savings", TODAY_NZ);

        assertThat(fields(validator.validate(toSelf))).containsExactly("destination.accountNumber");
    }

    private static PaymentRequest request(String amount, String currency, LocalDate executionDate) {
        return new PaymentRequest("02-0500-0123456-00",
                new PaymentRequest.Destination("John Well", "12-3140-0456789-001"),
                new MoneyDto(new BigDecimal(amount), currency), "Invoice 1042", executionDate);
    }

    private static List<String> fields(List<Violation> violations) {
        return violations.stream().map(Violation::field).toList();
    }
}
