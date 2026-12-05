package com.jack.notification.repository;

import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The notification table: one notification per payment. */
@Repository
public class NotificationRepository {

    private final JdbcClient jdbc;

    public NotificationRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Returns true if the notification is new, false if this payment was already notified. */
    public boolean record(UUID paymentId, String message) {
        return jdbc.sql("""
                        insert into notification (payment_id, message) values (:paymentId, :message)
                        on conflict (payment_id) do nothing
                        """)
                .param("paymentId", paymentId)
                .param("message", message)
                .update() == 1;
    }
}
