package com.jack.fraudscreening.client;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import tools.jackson.databind.json.JsonMapper;

/**
 * Answers the fraud provider calls in place of the real vendor, for local runs. It sits
 * in the client's RestClient, so the request to the configured URL is built as normal
 * and the client still reads the status and parses the XML; only the network is
 * skipped. It is unreliable on purpose:
 * <ul>
 *   <li>{@code failureRate}: a vendor error, half with HTTP 200 and half with 500, as the vendor documents;</li>
 *   <li>{@code delayRate}: no answer within the read timeout, so the call times out;</li>
 *   <li>otherwise a decision by amount: under 1000 ACCEPT, under 10000 REVIEW, else DECLINE.</li>
 * </ul>
 */
public class FakeFraudProvider implements ClientHttpRequestInterceptor {

    private static final BigDecimal REVIEW_FROM = new BigDecimal("1000");
    private static final BigDecimal DECLINE_FROM = new BigDecimal("10000");

    private final double failureRate;
    private final double delayRate;
    private final Duration readTimeout;
    private final JsonMapper jsonMapper;

    public FakeFraudProvider(double failureRate, double delayRate, Duration readTimeout, JsonMapper jsonMapper) {
        this.failureRate = failureRate;
        this.delayRate = delayRate;
        this.readTimeout = readTimeout;
        this.jsonMapper = jsonMapper;
    }

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
            throws SocketTimeoutException {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        if (random.nextDouble() < delayRate) {
            sleep(readTimeout);
            throw new SocketTimeoutException("Read timed out (fake provider delay)");
        }
        if (random.nextDouble() < failureRate) {
            return response(random.nextBoolean() ? HttpStatus.OK : HttpStatus.INTERNAL_SERVER_ERROR, ERROR);
        }

        var json = jsonMapper.readTree(body);
        BigDecimal amount = new BigDecimal(json.path("amount").asString("0"));
        String decision = amount.compareTo(DECLINE_FROM) >= 0 ? "DECLINE"
                : amount.compareTo(REVIEW_FROM) >= 0 ? "REVIEW"
                : "ACCEPT";
        String timestamp = OffsetDateTime.now().truncatedTo(ChronoUnit.SECONDS).toString();
        return response(HttpStatus.OK, RESULT.formatted(json.path("requestRef").asString(""), timestamp, decision));
    }

    private static void sleep(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static ClientHttpResponse response(HttpStatus status, String xml) {
        return new ClientHttpResponse() {
            @Override
            public HttpStatusCode getStatusCode() {
                return status;
            }

            @Override
            public String getStatusText() {
                return status.getReasonPhrase();
            }

            @Override
            public HttpHeaders getHeaders() {
                HttpHeaders headers = new HttpHeaders();
                headers.setContentType(MediaType.APPLICATION_XML);
                return headers;
            }

            @Override
            public InputStream getBody() {
                return new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8));
            }

            @Override
            public void close() {
            }
        };
    }

    private static final String RESULT = """
            <?xml version="1.0" encoding="UTF-8"?>
            <fs:ScreeningResponse xmlns:fs="urn:vendor:fraudscreen:v2">
              <fs:Header>
                <fs:RequestRef>%s</fs:RequestRef>
                <fs:Timestamp>%s</fs:Timestamp>
              </fs:Header>
              <fs:Result>
                <fs:Decision>%s</fs:Decision>
                <fs:RiskScore>50.00</fs:RiskScore>
              </fs:Result>
            </fs:ScreeningResponse>
            """;

    private static final String ERROR = """
            <?xml version="1.0" encoding="UTF-8"?>
            <fs:ScreeningResponse xmlns:fs="urn:vendor:fraudscreen:v2">
              <fs:Error>
                <fs:Code>SVC-503</fs:Code>
                <fs:Message>Scoring engine temporarily unavailable</fs:Message>
                <fs:Retryable>true</fs:Retryable>
              </fs:Error>
            </fs:ScreeningResponse>
            """;
}
