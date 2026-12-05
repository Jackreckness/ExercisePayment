package com.jack.fraudscreening.client;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

import com.jack.common.exception.NonRetryableException;
import com.jack.fraudscreening.enums.FraudDecision;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

/** What is sent to the payment service, and which of its answers are worth another attempt. */
class PaymentServiceClientTest {

    private static final String BASE_URL = "http://payment-service.test";
    private static final UUID PAYMENT_ID = UUID.fromString("7f3a9c00-0000-4000-8000-000000000001");
    private static final String URL = BASE_URL + "/payments/" + PAYMENT_ID + "/screening";
    private static final FraudDecision REVIEW = FraudDecision.REVIEW;

    private MockRestServiceServer paymentService;
    private PaymentServiceClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
        paymentService = MockRestServiceServer.bindTo(builder).build();
        client = new PaymentServiceClient(builder.build(), JsonMapper.builder().build());
    }

    @Test
    @DisplayName("Record decision sends COMPLETED with the decision")
    void RecordDecision_WithDecision_SendsCompleted() {
        paymentService.expect(requestTo(URL))
                .andExpect(method(HttpMethod.PUT))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.decision").value("REVIEW"))
                .andRespond(withNoContent());

        client.recordDecision(PAYMENT_ID, REVIEW);

        paymentService.verify();
    }

    @Test
    @DisplayName("Record decision: a 4xx is final, a 5xx is retryable")
    void RecordDecision_ClientOrServerError_OnlyServerErrorIsRetryable() {
        paymentService.expect(requestTo(URL)).andRespond(withStatus(NOT_FOUND));
        paymentService.expect(requestTo(URL)).andRespond(withStatus(SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> client.recordDecision(PAYMENT_ID, REVIEW))
                .isInstanceOf(NonRetryableException.class);
        assertThatThrownBy(() -> client.recordDecision(PAYMENT_ID, REVIEW))
                .isNotInstanceOf(NonRetryableException.class);
    }
}
