package com.jack.common.inbox;

import com.jack.common.event.PaymentSubmittedEvent;
import com.jack.common.exception.NonRetryableException;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Works through the inbox. For each due event:
 *
 * <ul>
 *   <li>the handler succeeds: the event is DONE;</li>
 *   <li>the handler fails: the event waits for the retry delay and is tried again,
 *       while the events behind it carry on;</li>
 *   <li>the handler fails for the last allowed time, says retrying cannot help, or the
 *       payload cannot be read: the event is FAILED and stays in the table.</li>
 * </ul>
 */
public class InboxProcessor {

    private static final Logger log = LoggerFactory.getLogger(InboxProcessor.class);

    private final InboxStore inbox;
    private final JsonMapper jsonMapper;
    private final EventHandler handler;
    private final InboxProperties properties;

    public InboxProcessor(InboxStore inbox, JsonMapper jsonMapper, EventHandler handler, InboxProperties properties) {
        this.inbox = inbox;
        this.jsonMapper = jsonMapper;
        this.handler = handler;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${inbox.poll-interval:1s}")
    public void processDueEvents() {
        Optional<InboxEvent> next = inbox.claimNext(properties.retryDelay());
        while (next.isPresent()) {
            process(next.get());
            next = inbox.claimNext(properties.retryDelay());
        }
    }

    /** The handler runs outside any database transaction, so a slow call holds no connection. */
    void process(InboxEvent claimed) {
        PaymentSubmittedEvent event;
        try {
            event = jsonMapper.readValue(claimed.payload(), PaymentSubmittedEvent.class);
        } catch (JacksonException e) {
            log.error("Event {} failed: unreadable payload", claimed.eventId());
            inbox.markFailed(claimed.eventId(), "unreadable payload: " + e.getOriginalMessage());
            return;
        }

        try {
            handler.handle(event);
            inbox.markDone(claimed.eventId());
        } catch (NonRetryableException e) {
            giveUp(claimed, event, e.getMessage());
        } catch (RuntimeException e) {
            if (claimed.attempts() >= properties.maxAttempts()) {
                giveUp(claimed, event, "gave up after %d attempts: %s".formatted(claimed.attempts(), e));
                return;
            }
            log.warn("Attempt {} of {} failed for payment {}, will retry: {}",
                    claimed.attempts(), properties.maxAttempts(), event.paymentId(), e.toString());
            inbox.retryLater(claimed.eventId(), e.toString(), properties.retryDelay());
        }
    }

    private void giveUp(InboxEvent claimed, PaymentSubmittedEvent event, String reason) {
        log.error("Event {} for payment {} failed: {}", claimed.eventId(), event.paymentId(), reason);
        inbox.markFailed(claimed.eventId(), reason);
        try {
            handler.gaveUp(event);
        } catch (RuntimeException e) {
            log.warn("Could not report the failure of payment {}: {}", event.paymentId(), e.getMessage());
        }
    }
}
