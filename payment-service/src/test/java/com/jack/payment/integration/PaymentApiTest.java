package com.jack.payment.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.jack.common.config.Topology;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;

class PaymentApiTest extends BaseIntegrationTest {

    @Test
    @DisplayName("Submit payment with a valid request returns 201 with its location")
    void SubmitPayment_ValidRequest_Returns201WithLocation() {
        Response created = submit(newKey(), payment("125.50", "NZD"));

        assertThat(created.status()).isEqualTo(201);
        assertThat(created.location()).isEqualTo("/payments/" + created.id());
        assertThat(created.body().get("amount").get("value").isString()).isTrue();
        assertThat(created.body().get("amount").get("value").asString()).isEqualTo("125.50");
        assertThat(created.body().get("amount").get("currency").asString()).isEqualTo("NZD");

        Response fetched = fetch(created.id());
        assertThat(fetched.status()).isEqualTo(200);
        assertThat(fetched.body().get("destination").get("name").asString()).isEqualTo("John Well");
    }

    @Test
    @DisplayName("Submit payment with the amount as a JSON number returns it as a string")
    void SubmitPayment_AmountAsJsonNumber_ReturnsAmountAsString() {
        Response created = submit(newKey(), payment("125.50", "NZD").replace("\"125.50\"", "125.50"));

        assertThat(created.status()).isEqualTo(201);
        assertThat(created.body().get("amount").get("value").asString()).isEqualTo("125.50");
    }

    @Test
    @DisplayName("Submit payment retried with the same key returns the original and publishes once")
    void SubmitPayment_RetriedWithSameKey_ReturnsOriginalAndPublishesOnce() {
        String key = newKey();

        Response first = submit(key, payment("125.50", "NZD"));
        Response retry = submit(key, payment("125.50", "NZD"));

        assertThat(first.status()).isEqualTo(201);
        assertThat(retry.status()).isEqualTo(200);
        assertThat(retry.id()).isEqualTo(first.id());
        assertThat(count("payment", "idempotency_key", key)).isEqualTo(1);
        assertThat(eventsFor(first.id())).isEqualTo(1);
    }

    @Test
    @DisplayName("Submit payment with concurrent retries creates one payment")
    void SubmitPayment_ConcurrentRetries_CreatesOnePayment() throws Exception {
        String key = newKey();
        int clients = 8;
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Response>> futures = new ArrayList<>();

        try (ExecutorService pool = Executors.newFixedThreadPool(clients)) {
            Callable<Response> call = () -> {
                start.await();
                return submit(key, payment("125.50", "NZD"));
            };
            for (int i = 0; i < clients; i++) {
                futures.add(pool.submit(call));
            }
            start.countDown();
        }

        List<Response> responses = new ArrayList<>();
        for (Future<Response> future : futures) {
            responses.add(future.get());
        }
        assertThat(responses).extracting(Response::status).containsOnly(200, 201);
        assertThat(responses).extracting(Response::status).containsOnlyOnce(201);
        assertThat(responses).extracting(Response::id).containsOnly(responses.getFirst().id());
        assertThat(count("payment", "idempotency_key", key)).isEqualTo(1);
        assertThat(eventsFor(responses.getFirst().id())).isEqualTo(1);
    }

    @Test
    @DisplayName("Submit payment publishes the event to every consumer's queue")
    void SubmitPayment_Accepted_PublishesToEveryConsumerQueue() {
        String id = submit(newKey(), payment("125.50", "NZD")).id();

        for (String queue : Topology.QUEUES) {
            JsonNode event = takeFrom(queue, eventIdOf(id));
            assertThat(event.get("paymentId").asString()).isEqualTo(id);
            assertThat(event.get("amount").decimalValue()).isEqualByComparingTo(new BigDecimal("125.50"));
            assertThat(event.get("currency").asString()).isEqualTo("NZD");
            assertThat(event.get("sourceAccount").asString()).isEqualTo("02-0500-0123456-00");
        }
    }

    private static final String REVIEW = """
            {"status": "COMPLETED", "decision": "REVIEW"}
            """;

    @Test
    @DisplayName("Record screening shows the decision on the payment")
    void RecordScreening_DecisionSent_ShowsOnPayment() {
        String id = submit(newKey(), payment("125.50", "NZD")).id();
        assertThat(fetch(id).body().get("fraudScreening").get("status").asString()).isEqualTo("PENDING");

        assertThat(recordScreening(id, REVIEW).status()).isEqualTo(204);

        JsonNode screening = fetch(id).body().get("fraudScreening");
        assertThat(screening.get("status").asString()).isEqualTo("COMPLETED");
        assertThat(screening.get("decision").asString()).isEqualTo("REVIEW");
        assertThat(screening.get("screenedAt")).isNotNull();
    }

    @Test
    @DisplayName("Record screening with a second decision keeps the first")
    void RecordScreening_SecondDecision_KeepsFirst() {
        String id = submit(newKey(), payment("125.50", "NZD")).id();
        recordScreening(id, REVIEW);

        assertThat(recordScreening(id, REVIEW).status()).isEqualTo(204);
        assertThat(recordScreening(id, "{\"status\": \"COMPLETED\", \"decision\": \"ACCEPT\"}").status()).isEqualTo(204);
        assertThat(recordScreening(id, "{\"status\": \"FAILED\"}").status()).isEqualTo(204);

        JsonNode screening = fetch(id).body().get("fraudScreening");
        assertThat(screening.get("decision").asString()).isEqualTo("REVIEW");
    }

    @Test
    @DisplayName("Record screening after FAILED still accepts a later decision")
    void RecordScreening_FailedThenDecision_AcceptsLaterDecision() {
        String id = submit(newKey(), payment("125.50", "NZD")).id();

        recordScreening(id, "{\"status\": \"FAILED\"}");
        assertThat(fetch(id).body().get("fraudScreening").get("status").asString()).isEqualTo("FAILED");

        recordScreening(id, REVIEW);
        assertThat(fetch(id).body().get("fraudScreening").get("decision").asString()).isEqualTo("REVIEW");
    }

    @Test
    @DisplayName("Record screening for an unknown payment or without a decision returns 404 or 400")
    void RecordScreening_UnknownPaymentOrNoDecision_Returns404Or400() {
        assertThat(recordScreening("00000000-0000-0000-0000-000000000000", REVIEW).status()).isEqualTo(404);

        String id = submit(newKey(), payment("125.50", "NZD")).id();
        assertThat(recordScreening(id, "{\"status\": \"COMPLETED\"}").status()).isEqualTo(400);
    }

    @Test
    @DisplayName("Submit payment with a key reused for a different request returns 409")
    void SubmitPayment_KeyReusedForDifferentRequest_Returns409() {
        String key = newKey();
        submit(key, payment("125.50", "NZD"));

        Response conflict = submit(key, payment("999.00", "NZD"));

        assertThat(conflict.status()).isEqualTo(409);
        assertThat(count("payment", "idempotency_key", key)).isEqualTo(1);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidInstructions")
    @DisplayName("Submit payment with an invalid field returns 400 naming the field")
    void SubmitPayment_InvalidField_Returns400NamingField(String reason, String body, String expectedField) {
        String key = newKey();

        Response response = submit(key, body);

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.body().get("errors").valueStream().map(e -> e.get("field").asString()))
                .contains(expectedField);
        assertThat(count("payment", "idempotency_key", key)).isZero();
    }

    static Stream<Arguments> invalidInstructions() {
        String valid = payment("125.50", "NZD");
        String yesterday = LocalDate.now().minusDays(1).toString();
        return Stream.of(
                Arguments.of("negative amount", valid.replace("\"125.50\"", "\"-5.00\""), "amount.value"),
                Arguments.of("zero amount", valid.replace("\"125.50\"", "\"0.00\""), "amount.value"),
                Arguments.of("fraction of a cent", valid.replace("\"125.50\"", "\"125.505\""), "amount.value"),
                Arguments.of("unsupported currency", valid.replace("NZD", "EUR"), "amount.currency"),
                Arguments.of("malformed source account", valid.replace("02-0500-0123456-00", "0205000123456"),
                        "sourceAccount"),
                Arguments.of("malformed destination account", valid.replace("12-3140-0456789-001", "12-3140"),
                        "destination.accountNumber"),
                Arguments.of("missing payee name", valid.replace("John Well", " "), "destination.name"),
                Arguments.of("execution date in the past",
                        valid.replaceAll("\"requestedExecutionDate\": \"[^\"]+\"",
                                "\"requestedExecutionDate\": \"" + yesterday + "\""),
                        "requestedExecutionDate"));
    }

    @Test
    @DisplayName("Submit payment with an unparseable body returns 400")
    void SubmitPayment_UnparseableBody_Returns400() {
        assertThat(submit(newKey(), "{ \"amount\": ").status()).isEqualTo(400);
        assertThat(submit(newKey(), payment("125.50", "NZD").replace("requestedExecutionDate", "somethingwrong"))
        .status()).isEqualTo(400);
    }

    @Test
    @DisplayName("Get payment with an unknown id returns 404")
    void GetPayment_UnknownId_Returns404() {
        Response response = fetch("00000000-0000-0000-0000-000000000000");

        assertThat(response.status()).isEqualTo(404);
        JsonNode title = response.body().get("title");
        assertThat(title.asString()).isEqualTo("Payment not found");
    }
}
