package com.jack.common.config;

import java.util.ArrayList;
import java.util.List;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;

/**
 * A simple topology for the payment service: a single exchange and three queues, one for each consumer. 
 * The exchange is durable and non-auto-delete, and the queues are durable. The routing key for all queues 
 * is the same.
 */
public final class Topology {

    public static final String EXCHANGE = "payments.events";
    public static final String PAYMENT_SUBMITTED_KEY = "payment.submitted";

    public static final String NOTIFICATION_QUEUE = "payments.notification";
    public static final String FRAUD_QUEUE = "payments.fraud";
    public static final String LEDGER_QUEUE = "payments.ledger";

    public static final List<String> QUEUES = List.of(NOTIFICATION_QUEUE, FRAUD_QUEUE, LEDGER_QUEUE);

    private Topology() {
    }

    static Declarables declarables() {
        TopicExchange exchange = new TopicExchange(EXCHANGE, true, false);
        List<Declarable> declarables = new ArrayList<>();
        declarables.add(exchange);
        for (String name : QUEUES) {
            Queue queue = QueueBuilder.durable(name).build();
            declarables.add(queue);
            declarables.add(BindingBuilder.bind(queue).to(exchange).with(PAYMENT_SUBMITTED_KEY));
        }
        return new Declarables(declarables);
    }
}
