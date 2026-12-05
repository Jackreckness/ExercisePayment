package com.jack.payment.unittest;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.jack.payment.config.PaymentProperties;
import com.jack.payment.job.OutboxRelay;
import com.jack.payment.service.OutboxService;
import java.time.Duration;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpException;

@ExtendWith(MockitoExtension.class)
class OutboxRelayTest {

    private static final int BATCH_SIZE = 10;

    @Mock
    private OutboxService outboxService;

    @Test
    @DisplayName("Drain with full batches keeps publishing until a batch is short")
    void Drain_FullBatches_PublishesUntilShortBatch() {
        when(outboxService.publishNextBatch()).thenReturn(BATCH_SIZE, BATCH_SIZE, 3);

        relay().drain();

        verify(outboxService, times(3)).publishNextBatch();
    }

    @Test
    @DisplayName("Drain with nothing to publish stops after one call")
    void Drain_NothingToPublish_StopsAfterOneCall() {
        when(outboxService.publishNextBatch()).thenReturn(0);

        relay().drain();

        verify(outboxService, times(1)).publishNextBatch();
    }

    @Test
    @DisplayName("Drain when the broker fails stops and leaves the batch for the next poll")
    void Drain_BrokerFails_StopsWithoutThrowing() {
        when(outboxService.publishNextBatch()).thenReturn(BATCH_SIZE).thenThrow(new AmqpException("broker down"));

        assertThatCode(() -> relay().drain()).doesNotThrowAnyException();

        verify(outboxService, times(2)).publishNextBatch();
    }

    private OutboxRelay relay() {
        return new OutboxRelay(outboxService, new PaymentProperties(Set.of("NZD"),
                new PaymentProperties.Outbox(Duration.ofSeconds(1), BATCH_SIZE, Duration.ofSeconds(5))));
    }
}
