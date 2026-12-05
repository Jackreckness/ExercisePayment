package com.jack.fraudscreening.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The fake fraud provider used for local runs instead of calling the vendor.
 *
 * @param enabled     answer provider calls locally; false in any deployed environment
 * @param failureRate share of calls (0 to 1) answered with a vendor error
 * @param delayRate   share of calls (0 to 1) that time out
 */
@ConfigurationProperties("fraud.fake")
public record FakeFraudProviderProperties(boolean enabled, double failureRate, double delayRate) {
}
