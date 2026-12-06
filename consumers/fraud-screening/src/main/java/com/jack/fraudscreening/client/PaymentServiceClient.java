package com.jack.fraudscreening.client;

import com.jack.common.exception.NonRetryableException;
import com.jack.fraudscreening.enums.FraudDecision;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

/**
 * Tells the payment service how screening ended, so the decision shows on
 * GET /payments/{id}. The call is safe to repeat: the payment service keeps the first
 * decision it is given.
 */
public class PaymentServiceClient {

    private final RestClient restClient;
    private final JsonMapper jsonMapper;
    private enum ScreeningOutcome { COMPLETED, FAILED }

    public PaymentServiceClient(RestClient restClient, JsonMapper jsonMapper) {
        this.restClient = restClient;
        this.jsonMapper = jsonMapper;
    }

    record ScreeningUpdate(ScreeningOutcome status, FraudDecision decision) {
    }

    public void recordDecision(UUID paymentId, FraudDecision decision) {
        send(paymentId, new ScreeningUpdate(ScreeningOutcome.COMPLETED, decision));
    }

    public void recordFailure(UUID paymentId) {
        send(paymentId, new ScreeningUpdate(ScreeningOutcome.FAILED, null));
    }

    /**
     * Sends a screening update to the payment service. A 4xx means the update was rejected and
     * is not retried, except 408 and 429; those, a 5xx or a network error are retried by the inbox.
     */
    private void send(UUID paymentId, ScreeningUpdate update) {
        try {
            restClient.put()
                    .uri("/payments/{id}/screening", paymentId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(jsonMapper.writeValueAsString(update))
                    .retrieve()
                    .toBodilessEntity();
        } catch (HttpClientErrorException e) {
            int status = e.getStatusCode().value();
            if (status == 408 || status == 429) {
                // Request timeout or rate limit: the payment service is busy, so try again later.
                throw e;
            }
            throw new NonRetryableException(
                    "payment service refused the screening result with HTTP " + status, e);
        }
    }
}
