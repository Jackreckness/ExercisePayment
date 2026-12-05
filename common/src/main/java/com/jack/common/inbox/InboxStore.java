package com.jack.common.inbox;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.springframework.amqp.core.Message;
import org.springframework.jdbc.core.simple.JdbcClient;

/** The inbox_event table. */
public class InboxStore {

    private final JdbcClient jdbc;

    public InboxStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Stores a message as it arrived, without reading it. The event id is the primary
     * key, so the same event delivered again changes nothing.
     */
    public void save(Message message) {
        jdbc.sql("insert into inbox_event (event_id, payload) values (:eventId, :payload) on conflict do nothing")
                .param("eventId", eventId(message))
                .param("payload", new String(message.getBody(), StandardCharsets.UTF_8))
                .update();
    }

    /**
     * Takes the next due event and, in the same statement, counts the attempt and books
     * the following one. If this process dies mid-attempt the event is due again
     * after the delay. SKIP LOCKED lets several instances share one inbox.
     */
    public Optional<InboxEvent> claimNext(Duration retryDelay) {
        return jdbc.sql("""
                        update inbox_event
                        set attempts = attempts + 1,
                            next_attempt_at = now() + :delayMillis * interval '1 millisecond'
                        where event_id = (select event_id from inbox_event
                                          where status = 'PENDING' and next_attempt_at <= now()
                                          order by next_attempt_at
                                          limit 1
                                          for update skip locked)
                        returning event_id, payload, attempts
                        """)
                .param("delayMillis", retryDelay.toMillis())
                .query((row, n) -> new InboxEvent(row.getObject("event_id", UUID.class), row.getString("payload"),
                        row.getInt("attempts")))
                .optional();
    }

    public void markDone(UUID eventId) {
        jdbc.sql("update inbox_event set status = 'DONE', last_error = null where event_id = :eventId")
                .param("eventId", eventId)
                .update();
    }

    public void retryLater(UUID eventId, String error, Duration retryDelay) {
        jdbc.sql("""
                        update inbox_event
                        set last_error = :error, next_attempt_at = now() + :delayMillis * interval '1 millisecond'
                        where event_id = :eventId
                        """)
                .param("error", error)
                .param("delayMillis", retryDelay.toMillis())
                .param("eventId", eventId)
                .update();
    }

    /** The row stays in the table with its error. Setting status back to PENDING replays it. */
    public void markFailed(UUID eventId, String error) {
        jdbc.sql("update inbox_event set status = 'FAILED', last_error = :error where event_id = :eventId")
                .param("error", error)
                .param("eventId", eventId)
                .update();
    }

    /** The publisher sets the event id as the message id. Without one, the body decides, so duplicates still match. */
    private static UUID eventId(Message message) {
        String messageId = message.getMessageProperties().getMessageId();
        if (messageId == null) {
            return UUID.nameUUIDFromBytes(message.getBody());
        }
        try {
            return UUID.fromString(messageId);
        } catch (IllegalArgumentException e) {
            return UUID.nameUUIDFromBytes(message.getBody());
        }
    }
}
