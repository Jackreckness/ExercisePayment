package com.jack.ledger.listener;

import com.jack.common.config.Topology;
import com.jack.common.inbox.InboxStore;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Receiving is only storing: once the event is in the inbox the message is
 * acknowledged. If the insert fails, the message goes back on the queue.
 */
@Component
public class LedgerListener {

    private final InboxStore inbox;

    public LedgerListener(InboxStore inbox) {
        this.inbox = inbox;
    }

    @RabbitListener(queues = Topology.LEDGER_QUEUE)
    public void onMessage(Message message) {
        inbox.save(message);
    }
}
