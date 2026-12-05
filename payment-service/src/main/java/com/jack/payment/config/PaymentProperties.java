package com.jack.payment.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("payment")
public record PaymentProperties(
        @NotEmpty Set<String> supportedCurrencies,
        @NotNull @Valid Outbox outbox) {

    public record Outbox(
            @NotNull Duration pollInterval,
            @Min(1) int batchSize,
            @NotNull Duration confirmTimeout) {
    }
}
