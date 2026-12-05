package com.jack.payment.job;

import com.jack.payment.config.PaymentProperties;
import com.jack.payment.service.OutboxService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxService outboxService;
    private final int batchSize;

    public OutboxRelay(OutboxService outboxService, PaymentProperties properties) {
        this.outboxService = outboxService;
        this.batchSize = properties.outbox().batchSize();
    }

    @Scheduled(fixedDelayString = "${payment.outbox.poll-interval}")
    public void drain() {
        try {
            int published;
            do {
                published = outboxService.publishNextBatch();
            } while (published == batchSize);
        } catch (RuntimeException e) {
            // Nothing is lost: the batch rolled back and the next poll picks it up again.
            log.warn("Outbox publish failed, will retry on the next poll: {}", e.toString());
        }
    }
}
