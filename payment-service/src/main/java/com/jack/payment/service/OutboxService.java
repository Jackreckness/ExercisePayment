package com.jack.payment.service;

import com.jack.common.config.Topology;
import com.jack.payment.config.PaymentProperties;
import com.jack.payment.entity.OutboxEvent;
import com.jack.payment.repository.OutboxEventRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OutboxService {

    private final OutboxEventRepository outbox;
    private final RabbitTemplate rabbitTemplate;
    private final Clock clock;
    private final int batchSize;
    private final long confirmTimeoutMillis;

    public OutboxService(OutboxEventRepository outbox, RabbitTemplate rabbitTemplate, Clock clock,
                         PaymentProperties properties) {
        this.outbox = outbox;
        this.rabbitTemplate = rabbitTemplate;
        this.clock = clock;
        this.batchSize = properties.outbox().batchSize();
        this.confirmTimeoutMillis = properties.outbox().confirmTimeout().toMillis();
    }

    /**
     * Publishes the next batch of unpublished events and marks them sent once the broker has confirmed them all.
     * If any confirm fails, the transaction rolls back and the whole batch is sent again on the next poll. Only the
     * database update is all-or-nothing: the broker may already hold some of the messages, so consumers can see
     * duplicates, which their inboxes absorb.
     *
     * @return the number of events published in this batch
     */
    @Transactional
    public int publishNextBatch() {
        List<OutboxEvent> batch = outbox.lockNextUnpublished(batchSize);
        if (batch.isEmpty()) {
            return 0;
        }
        // Returns only when the broker has confirmed it holds every message; otherwise it throws.
        rabbitTemplate.invoke(operations -> {
            for (OutboxEvent event : batch) {
                operations.send(Topology.EXCHANGE, Topology.PAYMENT_SUBMITTED_KEY, toMessage(event));
            }
            operations.waitForConfirmsOrDie(confirmTimeoutMillis);
            return null;
        });

        Instant now = Instant.now(clock);
        batch.forEach(event -> event.markPublished(now));
        return batch.size();
    }

    /** The payload is already JSON; a message body is bytes, so it is only encoded, not converted. */
    private static Message toMessage(OutboxEvent event) {
        return MessageBuilder.withBody(event.getPayload().getBytes(StandardCharsets.UTF_8))
                .setMessageId(event.getEventId().toString())
                .setType(event.getEventType())
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                .build();
    }
}
