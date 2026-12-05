package com.jack.fraudscreening.integration;

import com.jack.common.integration.ConsumerIntegrationTest;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Starts this application against real PostgreSQL and RabbitMQ, with its own tables. */
@SpringBootTest(properties = {"inbox.max-attempts=3", "inbox.retry-delay=300ms", "inbox.poll-interval=100ms"})
public abstract class BaseIntegrationTest extends ConsumerIntegrationTest {

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = postgres("fraud");
}
