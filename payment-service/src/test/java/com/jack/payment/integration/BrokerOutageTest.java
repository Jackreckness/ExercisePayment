package com.jack.payment.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.jack.common.config.Topology;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class BrokerOutageTest extends BaseIntegrationTest {

    @AfterEach
    void makeSureTheBrokerIsBackForOtherTests() throws Exception {
        Containers.RABBIT.execInContainer("rabbitmqctl", "start_app");
    }

    @Test
    @DisplayName("Submit payment with the broker down publishes when it returns")
    void SubmitPayment_BrokerDown_PublishesWhenBrokerReturns() throws Exception {
        // Stop the broker so the outbox table fills up with unpublished events. The app keeps running and accepting requests.
        Containers.RABBIT.execInContainer("rabbitmqctl", "stop_app");

        Response accepted = submit(newKey(), payment("125.50", "NZD"));
        assertThat(accepted.status()).isEqualTo(201);
        String id = accepted.id();

        await()
                .during(Duration.ofSeconds(2))
                .atMost(Duration.ofSeconds(5))
                .until(() -> unpublishedEventsFor(id) == 1);

        // Start the broker again so the outbox processor can publish the event.
        Containers.RABBIT.execInContainer("rabbitmqctl", "start_app");

        await()
                .atMost(Duration.ofSeconds(60))
                .until(() -> unpublishedEventsFor(id) == 0);
        assertThat(takeFrom(Topology.LEDGER_QUEUE, eventIdOf(id)).get("paymentId").asString()).isEqualTo(id);
    }

    private long unpublishedEventsFor(String paymentId) {
        return jdbc.sql("select count(*) from outbox_event where payment_id = ? and published_at is null")
                .param(UUID.fromString(paymentId)).query(Long.class).single();
    }
}
