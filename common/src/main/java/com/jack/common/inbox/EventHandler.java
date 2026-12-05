package com.jack.common.inbox;

import com.jack.common.event.PaymentSubmittedEvent;

/** The work a consumer does for one event. It may run more than once for the same event. */
public interface EventHandler {

    void handle(PaymentSubmittedEvent event);

    /** Called once when the inbox stops retrying an event. */
    default void gaveUp(PaymentSubmittedEvent event) {
    }
}
