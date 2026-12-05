package com.jack.fraudscreening.listener;

import com.jack.common.config.Topology;
import com.jack.common.inbox.InboxStore;
import com.jack.fraudscreening.service.ScreeningService;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Receiving is only storing: once the event is in the inbox the message is
 * acknowledged. If the insert fails, the message goes back on the queue. The
 * screening itself is done by {@link ScreeningService}.
 */
@Component
public class FraudScreeningListener {

    private final InboxStore inbox;

    public FraudScreeningListener(InboxStore inbox) {
        this.inbox = inbox;
    }

    @RabbitListener(queues = Topology.FRAUD_QUEUE)
    public void onMessage(Message message) {
        inbox.save(message);
    }
}
