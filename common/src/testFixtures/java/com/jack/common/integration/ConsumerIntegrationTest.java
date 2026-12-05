package com.jack.common.integration;

import com.jack.common.config.Topology;
import com.jack.common.event.PaymentSubmittedEvent;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import tools.jackson.databind.json.JsonMapper;

/**
 * Base for a consumer's integration tests. 
 */
public abstract class ConsumerIntegrationTest {

    @ServiceConnection
    protected static final RabbitMQContainer RABBIT = TestContainers.rabbit();

    static {
        RABBIT.start();
    }

    @Autowired
    protected RabbitTemplate rabbit;

    @Autowired
    protected JdbcClient jdbc;

    @Autowired
    protected JsonMapper json;

    /** A started Postgres with the tables of the given database folder. */
    protected static PostgreSQLContainer postgres(String database) {
        PostgreSQLContainer postgres = TestContainers.postgres(database);
        postgres.start();
        return postgres;
    }

    protected static PaymentSubmittedEvent event(String amount, String payeeName) {
        return event(UUID.randomUUID(), amount, payeeName);
    }

    protected static PaymentSubmittedEvent event(UUID paymentId, String amount, String payeeName) {
        return new PaymentSubmittedEvent(UUID.randomUUID(), paymentId, "02-0500-0123456-00", payeeName,
                "12-3140-0456789-001", new BigDecimal(amount), "NZD", "Invoice 1042",
                LocalDate.now().plusDays(1), Instant.now());
    }

    protected void publish(PaymentSubmittedEvent event) {
        MessageBuilder message = MessageBuilder.withBody(json.writeValueAsBytes(event));
        message.setMessageId(event.eventId().toString());
        rabbit.send(Topology.EXCHANGE, Topology.PAYMENT_SUBMITTED_KEY, message.build());
    }

    protected String inboxStatus(PaymentSubmittedEvent event) {
        return jdbc.sql("select status from inbox_event where event_id = ?")
                .param(event.eventId()).query(String.class).optional().orElse("NOT RECEIVED");
    }
}
