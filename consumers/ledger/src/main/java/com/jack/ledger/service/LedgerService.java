package com.jack.ledger.service;

import com.jack.common.event.PaymentSubmittedEvent;
import com.jack.common.inbox.EventHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

@Service
public class LedgerService implements EventHandler {

    private static final Logger log = LoggerFactory.getLogger(LedgerService.class);

    private final JdbcClient jdbc;

    public LedgerService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void handle(PaymentSubmittedEvent event) {
        postDebit(event);
    }

    /**
     * Posts the debit for a payment at most once. The guard is the unique constraint on
     * (payment_id, type), keyed on the payment rather than the event, so even two
     * different events for the same payment could not debit the customer twice. Being a
     * single statement, it also holds when two deliveries run at the same moment.
     *
     * @return false if the debit was already posted
     */
    public boolean postDebit(PaymentSubmittedEvent event) {
        int inserted = jdbc.sql("""
                        insert into transactions (payment_id, type, account, amount, currency)
                        values (:paymentId, 'DEBIT', :account, :amount, :currency)
                        on conflict (payment_id, type) do nothing
                        """)
                .param("paymentId", event.paymentId())
                .param("account", event.sourceAccount())
                .param("amount", event.amount())
                .param("currency", event.currency())
                .update();
        if (inserted == 0) {
            log.info("Debit for payment {} already posted, skipping duplicate event {}",
                    event.paymentId(), event.eventId());
            return false;
        }
        log.info("Posted debit of {} {} to {} for payment {}",
                event.amount().toPlainString(), event.currency(), event.sourceAccount(), event.paymentId());
        return true;
    }
}
