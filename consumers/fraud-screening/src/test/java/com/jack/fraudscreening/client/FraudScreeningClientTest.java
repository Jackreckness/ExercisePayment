package com.jack.fraudscreening.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.jack.common.exception.NonRetryableException;
import com.jack.fraudscreening.dto.ScreeningRequest;
import com.jack.fraudscreening.enums.FraudDecision;
import java.net.SocketTimeoutException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

/** How each kind of provider response is classified: decision, try again, or give up. */
class FraudScreeningClientTest {

    private static final String BASE_URL = "https://fraud.vendor.test";
    private static final ScreeningRequest REQUEST = new ScreeningRequest("PAY-1", "02-0500-0123456-00",
            "12-3140-0456789-001", "John Well", "125.50", "NZD");

    private static final String ACCEPT = """
            <fs:ScreeningResponse xmlns:fs="urn:vendor:fraudscreen:v2">
              <fs:Result><fs:Decision>ACCEPT</fs:Decision><fs:RiskScore>4.20</fs:RiskScore></fs:Result>
            </fs:ScreeningResponse>
            """;
    private static final String RETRYABLE_ERROR = """
            <fs:ScreeningResponse xmlns:fs="urn:vendor:fraudscreen:v2">
              <fs:Error>
                <fs:Code>SVC-503</fs:Code>
                <fs:Message>Scoring engine temporarily unavailable</fs:Message>
                <fs:Retryable>true</fs:Retryable>
              </fs:Error>
            </fs:ScreeningResponse>
            """;

    private MockRestServiceServer vendor;
    private FraudScreeningClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
        vendor = MockRestServiceServer.bindTo(builder).build();
        client = new FraudScreeningClient(builder.build(), new ScreeningResponseParser(), JsonMapper.builder().build());
    }

    @Test
    @DisplayName("Check with a valid response returns the decision and sends the exact amount")
    void Check_ValidResponse_ReturnsDecisionAndSendsExactAmount() {
        vendor.expect(requestTo(BASE_URL + "/screening/v2/check"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.requestRef").value("PAY-1"))
                .andExpect(jsonPath("$.amount").value("125.50"))
                .andRespond(withSuccess(ACCEPT, MediaType.APPLICATION_XML));

        assertThat(client.check(REQUEST)).isEqualTo(FraudDecision.ACCEPT);
        vendor.verify();
    }

    @Test
    @DisplayName("Check with an error reported with HTTP 200 throws a retryable error")
    void Check_ErrorWithHttp200_ThrowsUnavailable() {
        vendor.expect(requestTo(BASE_URL + "/screening/v2/check"))
                .andRespond(withSuccess(RETRYABLE_ERROR, MediaType.APPLICATION_XML));

        assertThatThrownBy(() -> client.check(REQUEST))
                .isExactlyInstanceOf(RuntimeException.class)
                .hasMessageContaining("SVC-503");
    }

    @Test
    @DisplayName("Check with HTTP 500 carrying a decision does not use the decision")
    void Check_Http500WithDecision_ThrowsUnavailable() {
        vendor.expect(requestTo(BASE_URL + "/screening/v2/check"))
                .andRespond(withServerError().body(ACCEPT).contentType(MediaType.APPLICATION_XML));

        assertThatThrownBy(() -> client.check(REQUEST)).isExactlyInstanceOf(RuntimeException.class);
    }

    @Test
    @DisplayName("Check with a timeout throws a retryable error")
    void Check_Timeout_ThrowsUnavailable() {
        vendor.expect(requestTo(BASE_URL + "/screening/v2/check"))
                .andRespond(withException(new SocketTimeoutException("Read timed out")));

        assertThatThrownBy(() -> client.check(REQUEST)).isExactlyInstanceOf(RuntimeException.class);
    }

    @Test
    @DisplayName("Check with a 4xx throws a non-retryable error")
    void Check_ClientError_ThrowsRejected() {
        vendor.expect(requestTo(BASE_URL + "/screening/v2/check")).andRespond(withBadRequest());

        assertThatThrownBy(() -> client.check(REQUEST)).isInstanceOf(NonRetryableException.class);
    }

    @Test
    @DisplayName("Check with HTTP 408 or 429 throws a retryable error")
    void Check_TimeoutOrRateLimited_ThrowsUnavailable() {
        vendor.expect(requestTo(BASE_URL + "/screening/v2/check")).andRespond(withStatus(HttpStatus.REQUEST_TIMEOUT));
        vendor.expect(requestTo(BASE_URL + "/screening/v2/check")).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertThatThrownBy(() -> client.check(REQUEST)).isExactlyInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> client.check(REQUEST)).isExactlyInstanceOf(RuntimeException.class);
    }
}
