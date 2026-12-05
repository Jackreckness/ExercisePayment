package com.jack.fraudscreening.client;

import com.jack.common.exception.NonRetryableException;
import com.jack.fraudscreening.dto.ScreeningRequest;
import com.jack.fraudscreening.enums.FraudDecision;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

/**
 * Calls the third-party screening API. Every outcome is one of three things: a
 * decision, "try again later" (a {@link RuntimeException}) or
 * "do not try again" ({@link NonRetryableException}).
 *
 * <p>There is no retry loop in here. A failed call fails the attempt, and the inbox
 * tries the event again later.
 */
public class FraudScreeningClient {

    static final String CHECK_PATH = "/screening/v2/check";

    private final RestClient restClient;
    private final ScreeningResponseParser parser;
    private final JsonMapper jsonMapper;

    public FraudScreeningClient(RestClient restClient, ScreeningResponseParser parser, JsonMapper jsonMapper) {
        this.restClient = restClient;
        this.parser = parser;
        this.jsonMapper = jsonMapper;
    }

    public FraudDecision check(ScreeningRequest request) {
        try {
            return restClient.post()
                    .uri(CHECK_PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_XML)
                    .body(jsonMapper.writeValueAsString(request))
                    .exchange((httpRequest, response) -> interpret(response.getStatusCode(),
                            new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8)));
        } catch (ResourceAccessException e) {
            // connect or read timeout, connection reset, DNS failure
            throw new RuntimeException("no response from fraud provider: " + e.getMessage(), e);
        }
    }

    private FraudDecision interpret(HttpStatusCode status, String body) {
        if (status.value() == 408 || status.value() == 429) {
            // Request timeout or rate limit: the provider is busy, so try again later.
            throw new RuntimeException("fraud provider answered HTTP " + status.value());
        }
        if (status.is4xxClientError()) {
            // Our request is wrong (or our credentials are). Sending it again will not help.
            throw new NonRetryableException("fraud provider refused the request with HTTP " + status.value());
        }
        // Read the body whatever the status: errors arrive with 200 as well as 500.
        FraudDecision decision = parser.parse(body);
        if (!status.is2xxSuccessful()) {
            throw new RuntimeException("fraud provider answered HTTP " + status.value());
        }
        return decision;
    }
}
