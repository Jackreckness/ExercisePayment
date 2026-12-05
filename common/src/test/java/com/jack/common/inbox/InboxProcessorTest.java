package com.jack.common.inbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.jack.common.event.PaymentSubmittedEvent;
import com.jack.common.exception.NonRetryableException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** The retry policy: when an event is retried, when it is given up on, and that one bad event does not stop the rest. */
class InboxProcessorTest {

    private static final int MAX_ATTEMPTS = 3;
    private static final Duration RETRY_DELAY = Duration.ofSeconds(10);

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final InboxStore inbox = mock(InboxStore.class);
    private final List<PaymentSubmittedEvent> handled = new ArrayList<>();
    private final List<PaymentSubmittedEvent> givenUp = new ArrayList<>();
    private RuntimeException failure;

    private final EventHandler handler = new EventHandler() {
        @Override
        public void handle(PaymentSubmittedEvent event) {
            if (failure != null && event.destinationName().equals("Unscreenable Ltd")) {
                throw failure;
            }
            handled.add(event);
        }

        @Override
        public void gaveUp(PaymentSubmittedEvent event) {
            givenUp.add(event);
        }
    };

    private final InboxProcessor processor = new InboxProcessor(inbox, jsonMapper, handler,
            new InboxProperties(MAX_ATTEMPTS, RETRY_DELAY, Duration.ofMillis(500)));

    @Test
    @DisplayName("Process with a successful handler marks the event done")
    void Process_HandlerSucceeds_MarksEventDone() {
        PaymentSubmittedEvent event = event("John Well");
        InboxEvent row = row(event, 1);

        processor.process(row);

        assertThat(handled).containsExactly(event);
        verify(inbox).markDone(row.eventId());
    }

    @Test
    @DisplayName("Process with a failing handler schedules another attempt")
    void Process_HandlerFails_SchedulesAnotherAttempt() {
        failure = new IllegalStateException("provider timed out");
        InboxEvent row = row(event("Unscreenable Ltd"), 1);

        processor.process(row);

        verify(inbox).retryLater(row.eventId(), "java.lang.IllegalStateException: provider timed out", RETRY_DELAY);
        verify(inbox, never()).markFailed(any(), any());
        assertThat(givenUp).isEmpty();
    }

    @Test
    @DisplayName("Process when the last attempt fails marks the event failed")
    void Process_LastAttemptFails_MarksEventFailed() {
        failure = new IllegalStateException("provider timed out");
        PaymentSubmittedEvent event = event("Unscreenable Ltd");
        InboxEvent row = row(event, MAX_ATTEMPTS);

        processor.process(row);

        verify(inbox).markFailed(row.eventId(), "gave up after 3 attempts: java.lang.IllegalStateException: provider timed out");
        verify(inbox, never()).retryLater(any(), any(), any());
        assertThat(givenUp).containsExactly(event);
    }

    @Test
    @DisplayName("Process with a non-retryable error marks the event failed immediately")
    void Process_NonRetryableError_MarksEventFailedImmediately() {
        failure = new NonRetryableException("request refused");
        PaymentSubmittedEvent event = event("Unscreenable Ltd");
        InboxEvent row = row(event, 1);

        processor.process(row);

        verify(inbox).markFailed(row.eventId(), "request refused");
        assertThat(givenUp).containsExactly(event);
    }

    @Test
    @DisplayName("Process with an unreadable payload marks the event failed")
    void Process_UnreadablePayload_MarksEventFailed() {
        InboxEvent row = new InboxEvent(UUID.randomUUID(), "not json", 1);

        processor.process(row);

        verify(inbox).markFailed(eq(row.eventId()), contains("unreadable payload"));
        assertThat(handled).isEmpty();
    }

    @Test
    @DisplayName("Process due events with one failing event still processes the others")
    void ProcessDueEvents_OneEventFailing_ProcessesTheOthers() {
        failure = new IllegalStateException("provider timed out");
        InboxEvent failing = row(event("Unscreenable Ltd"), 1);
        PaymentSubmittedEvent healthy = event("John Well");
        InboxEvent next = row(healthy, 1);
        when(inbox.claimNext(RETRY_DELAY)).thenReturn(Optional.of(failing), Optional.of(next), Optional.empty());

        processor.processDueEvents();

        verify(inbox).retryLater(eq(failing.eventId()), any(), any());
        verify(inbox).markDone(next.eventId());
        assertThat(handled).containsExactly(healthy);
    }

    private InboxEvent row(PaymentSubmittedEvent event, int attempts) {
        return new InboxEvent(event.eventId(), jsonMapper.writeValueAsString(event), attempts);
    }

    private static PaymentSubmittedEvent event(String payeeName) {
        return new PaymentSubmittedEvent(UUID.randomUUID(), UUID.randomUUID(), "02-0500-0123456-00", payeeName,
                "12-3140-0456789-001", new BigDecimal("125.50"), "NZD", "Invoice 1042",
                LocalDate.of(2026, 12, 5), Instant.parse("2026-12-04T01:00:00Z"));
    }
}
