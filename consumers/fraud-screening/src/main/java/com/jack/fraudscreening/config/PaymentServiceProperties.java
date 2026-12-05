package com.jack.fraudscreening.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Where the payment service is and how long to wait for it. */
@ConfigurationProperties("payment-service")
public record PaymentServiceProperties(String baseUrl, Duration connectTimeout, Duration readTimeout) {
}
