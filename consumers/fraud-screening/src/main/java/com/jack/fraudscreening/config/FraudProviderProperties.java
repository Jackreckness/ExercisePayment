package com.jack.fraudscreening.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Where the provider is and how long to wait for it. Point baseUrl at the real vendor in a deployed environment. */
@ConfigurationProperties("fraud.provider")
public record FraudProviderProperties(String baseUrl, String apiKey, Duration connectTimeout, Duration readTimeout) {
}
