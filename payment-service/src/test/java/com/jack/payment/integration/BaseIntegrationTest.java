package com.jack.payment.integration;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Runs the payment service over HTTP against real PostgreSQL and RabbitMQ. The three
 * consumers are separate applications and are not running here, so published events
 * stay on their queues where a test can look at them.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "payment.outbox.poll-interval=100ms")
@Import(Containers.class)
public abstract class BaseIntegrationTest {

    private final HttpClient http = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    private int port;

    @Autowired
    protected JsonMapper json;

    @Autowired
    protected JdbcClient jdbc;

    @Autowired
    protected RabbitTemplate rabbit;

    protected record Response(int status, JsonNode body, String location) {

        public String id() {
            return body.get("id").asString();
        }
    }

    protected Response submit(String idempotencyKey, String body) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/payments"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (idempotencyKey != null) {
            request.header("Idempotency-Key", idempotencyKey);
        }
        return send(request.build());
    }

    protected Response fetch(String id) {
        return send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/payments/" + id)).GET().build());
    }

    protected Response recordScreening(String id, String body) {
        return send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/payments/" + id + "/screening"))
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(body))
                .build());
    }

    private Response send(HttpRequest request) {
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            return new Response(response.statusCode(),
                    response.body().isEmpty() ? null : json.readTree(response.body()),
                    response.headers().firstValue("Location").orElse(null));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    protected static String newKey() {
        return UUID.randomUUID().toString();
    }

    protected static String payment(String amount, String currency) {
        return """
                {
                  "sourceAccount": "02-0500-0123456-00",
                  "destination": {"name": "John Well", "accountNumber": "12-3140-0456789-001"},
                  "amount": {"value": "%s", "currency": "%s"},
                  "reference": "Invoice 1042",
                  "requestedExecutionDate": "%s"
                }
                """.formatted(amount, currency, LocalDate.now().plusDays(1));
    }

    protected long count(String table, String column, Object value) {
        return jdbc.sql("select count(*) from " + table + " where " + column + " = ?")
                .param(value)
                .query(Long.class)
                .single();
    }

    protected long eventsFor(String paymentId) {
        return count("outbox_event", "payment_id", UUID.fromString(paymentId));
    }

    protected UUID eventIdOf(String paymentId) {
        return jdbc.sql("select event_id from outbox_event where payment_id = ?")
                .param(UUID.fromString(paymentId)).query(UUID.class).single();
    }

    protected JsonNode takeFrom(String queue, UUID eventId) {
        for (int i = 0; i < 200; i++) {
            Message message = rabbit.receive(queue, 5000);
            if (message == null) {
                break;
            }
            if (eventId.toString().equals(message.getMessageProperties().getMessageId())) {
                return json.readTree(message.getBody());
            }
        }
        throw new AssertionError("event " + eventId + " did not arrive on " + queue);
    }
}
