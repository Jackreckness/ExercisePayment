package com.jack.payment.integration;

import com.jack.common.integration.TestContainers;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;

/** The real PostgreSQL and RabbitMQ for the payment service's tests. */
@TestConfiguration(proxyBeanMethods = false)
public class Containers {

    public static final PostgreSQLContainer POSTGRES = TestContainers.postgres("payments");
    public static final RabbitMQContainer RABBIT = TestContainers.rabbit();

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return POSTGRES;
    }

    @Bean
    @ServiceConnection
    RabbitMQContainer rabbit() {
        return RABBIT;
    }
}
