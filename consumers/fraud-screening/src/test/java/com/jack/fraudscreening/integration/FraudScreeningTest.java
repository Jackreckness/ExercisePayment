package com.jack.fraudscreening.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.jack.common.event.PaymentSubmittedEvent;
import com.jack.common.exception.NonRetryableException;
import com.jack.fraudscreening.client.FraudScreeningClient;
import com.jack.fraudscreening.client.PaymentServiceClient;
import com.jack.fraudscreening.dto.ScreeningRequest;
import com.jack.fraudscreening.enums.FraudDecision;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatcher;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * The provider and the payment service are replaced so each test decides how they
 * behave. The broker, the database and everything in between are real.
 */
class FraudScreeningTest extends BaseIntegrationTest {

    private static final Duration PATIENCE = Duration.ofSeconds(20);
    private static final int MAX_ATTEMPTS = 3;
    private static final FraudDecision REVIEW = FraudDecision.REVIEW;

    @MockitoBean
    private FraudScreeningClient provider;

    @MockitoBean
    private PaymentServiceClient paymentService;

    @BeforeEach
    void providerAnswersByDefault() {
        when(provider.check(any())).thenReturn(REVIEW);
    }

    @Test
    @DisplayName("Screen payment sends the decision to the payment service")
    void ScreenPayment_ProviderDecides_SendsDecisionToPaymentService() {
        PaymentSubmittedEvent event = event("125.50", "John Well");

        publish(event);

        await().atMost(PATIENCE).until(() -> inboxStatus(event).equals("DONE"));
        verify(paymentService).recordDecision(event.paymentId(), REVIEW);
    }

    @Test
    @DisplayName("Screen payment with a duplicate event calls the provider once")
    void ScreenPayment_DuplicateEvent_CallsProviderOnce() {
        PaymentSubmittedEvent event = event("125.50", "John Well");

        publish(event);
        publish(event);
        publish(event);

        await().atMost(PATIENCE).until(() -> inboxStatus(event).equals("DONE"));
        await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(5)).until(() ->
                jdbc.sql("select count(*) from inbox_event where event_id = ?")
                        .param(event.eventId()).query(Long.class).single() == 1);
        verify(provider, times(1)).check(argThat(isFor(event)));
        verify(paymentService, times(1)).recordDecision(eq(event.paymentId()), any());
    }

    @Test
    @DisplayName("Screen payment that keeps failing gives up without blocking others")
    void ScreenPayment_ProviderKeepsFailing_GivesUpWithoutBlockingOthers() {
        when(provider.check(argThat(r -> r != null && r.destinationName().equals("Unscreenable Ltd"))))
                .thenThrow(new RuntimeException("fraud provider error SVC-503: unavailable"));
        PaymentSubmittedEvent failing = event("80.00", "Unscreenable Ltd");
        PaymentSubmittedEvent healthy = event("45.00", "John Well");

        publish(failing);
        publish(healthy);

        // The healthy payment, published second, is screened while the first is still waiting to be retried.
        await().atMost(PATIENCE).until(() -> inboxStatus(healthy).equals("DONE"));

        await().atMost(PATIENCE).until(() -> inboxStatus(failing).equals("FAILED"));
        verify(provider, times(MAX_ATTEMPTS)).check(argThat(isFor(failing)));
        verify(paymentService).recordFailure(failing.paymentId());
        verify(paymentService, never()).recordDecision(eq(failing.paymentId()), any());

        // Not lost: the event is still in the inbox with the reason next to it.
        var row = jdbc.sql("select attempts, last_error from inbox_event where event_id = ?")
                .param(failing.eventId()).query().singleRow();
        assertThat(row.get("attempts")).isEqualTo(MAX_ATTEMPTS);
        assertThat((String) row.get("last_error")).contains("gave up after 3 attempts").contains("SVC-503");
    }

    @Test
    @DisplayName("Screen payment with a final provider error does not retry")
    void ScreenPayment_FinalProviderError_DoesNotRetry() {
        when(provider.check(argThat(r -> r != null && r.destinationName().equals("Rejected Ltd"))))
                .thenThrow(new NonRetryableException("fraud provider error REQ-422: unsupported"));
        PaymentSubmittedEvent event = event("80.00", "Rejected Ltd");

        publish(event);

        await().atMost(PATIENCE).until(() -> inboxStatus(event).equals("FAILED"));
        verify(provider, times(1)).check(argThat(isFor(event)));
        verify(paymentService).recordFailure(event.paymentId());
    }

    @Test
    @DisplayName("Screen payment with the payment service down retries without calling the provider again")
    void ScreenPayment_PaymentServiceDown_RetriesWithoutCallingProviderAgain() {
        PaymentSubmittedEvent event = event("125.50", "John Well");
        doThrow(new IllegalStateException("payment service unavailable")).doNothing()
                .when(paymentService).recordDecision(eq(event.paymentId()), any());

        publish(event);

        await().atMost(PATIENCE).until(() -> inboxStatus(event).equals("DONE"));
        verify(provider, times(1)).check(argThat(isFor(event)));
        verify(paymentService, times(2)).recordDecision(event.paymentId(), REVIEW);
    }

    private static ArgumentMatcher<ScreeningRequest> isFor(PaymentSubmittedEvent event) {
        return request -> request != null && request.requestRef().equals("PAY-" + event.paymentId());
    }
}
