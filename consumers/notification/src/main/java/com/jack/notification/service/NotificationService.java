package com.jack.notification.service;

import com.jack.common.event.PaymentSubmittedEvent;
import com.jack.common.inbox.EventHandler;
import com.jack.notification.repository.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * The notification is a row keyed on the payment; the log line only reports it. If the app
 * crashes after the insert but before the inbox marks the event done, the retry finds the
 * row and sends nothing again.
 */
@Service
public class NotificationService implements EventHandler {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notifications;

    public NotificationService(NotificationRepository notifications) {
        this.notifications = notifications;
    }

    @Override
    public void handle(PaymentSubmittedEvent event) {
        String message = "Payment %s of %s %s to %s submitted".formatted(
                event.paymentId(), event.amount().toPlainString(), event.currency(), event.destinationName());
        if (notifications.record(event.paymentId(), message)) {
            log.info("Notified customer: {}", message);
        } else {
            log.debug("Payment {} already notified", event.paymentId());
        }
    }
}
