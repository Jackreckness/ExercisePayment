package com.jack.notification.integration;

import com.jack.common.integration.ConsumerIntegrationTest;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Starts this application against real PostgreSQL and RabbitMQ, with its own tables. */
@SpringBootTest(properties = "inbox.poll-interval=100ms")
public abstract class BaseIntegrationTest extends ConsumerIntegrationTest {

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = postgres("notification");
}
