package com.jack.common.config;

import org.springframework.amqp.core.Declarables;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.autoconfigure.AutoConfiguration;

/**
 * Auto-configured in every app that uses this library. Each app declares the whole
 * topology when it connects; declaring is idempotent, so the queues exist before any
 * event is published to them.
 */
@AutoConfiguration
public class MessagingConfig {

    @Bean
    public Declarables paymentEventTopology() {
        return Topology.declarables();
    }
}
