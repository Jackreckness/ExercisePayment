package com.jack.notification.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.verify;

import com.jack.common.event.PaymentSubmittedEvent;
import com.jack.notification.service.NotificationService;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

class NotificationTest extends BaseIntegrationTest {

    @MockitoSpyBean
    private NotificationService notifications;

    @Test
    @DisplayName("Handle the same event delivered three times notifies once")
    void Handle_SameEventThreeTimes_NotifiesOnce() {
        PaymentSubmittedEvent event = event("125.50", "John Well");

        publish(event);
        publish(event);
        publish(event);

        await().atMost(Duration.ofSeconds(20)).until(() -> "DONE".equals(inboxStatus(event)));
        verify(notifications, after(2_000).times(1)).handle(event);
    }

    @Test
    @DisplayName("Handle the same event twice records one notification")
    void Handle_SameEventTwice_RecordsOneNotification() {
        PaymentSubmittedEvent event = event("125.50", "John Well");

        // As if the app crashed after notifying but before the inbox marked the event done.
        notifications.handle(event);
        notifications.handle(event);

        assertThat(jdbc.sql("select count(*) from notification where payment_id = ?")
                .param(event.paymentId()).query(Integer.class).single()).isEqualTo(1);
    }
}
