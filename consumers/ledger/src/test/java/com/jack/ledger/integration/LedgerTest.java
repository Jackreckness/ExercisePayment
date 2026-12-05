package com.jack.ledger.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.jack.common.event.PaymentSubmittedEvent;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LedgerTest extends BaseIntegrationTest {

    @Test
    @DisplayName("Post debit for a submitted payment records the debit")
    void PostDebit_SubmittedPayment_RecordsDebit() {
        PaymentSubmittedEvent event = event("125.50", "John Well");

        publish(event);

        await().atMost(Duration.ofSeconds(20)).until(() -> debitsFor(event.paymentId()) == 1);
        var row = jdbc.sql("select type, account, amount, currency from transactions where payment_id = ?")
                .param(event.paymentId()).query().singleRow();
        assertThat(row.get("type")).isEqualTo("DEBIT");
        assertThat(row.get("account")).isEqualTo("02-0500-0123456-00");
        assertThat((BigDecimal) row.get("amount")).isEqualByComparingTo("125.50");
        assertThat(row.get("currency")).isEqualTo("NZD");
    }

    @Test
    @DisplayName("Post debit with the same event three times posts one debit")
    void PostDebit_SameEventThreeTimes_PostsOneDebit() {
        PaymentSubmittedEvent event = event("80.00", "John Well");

        publish(event);
        publish(event);
        publish(event);

        // Wait for the first, then check the count does not move while the duplicates are consumed.
        await().atMost(Duration.ofSeconds(20)).until(() -> debitsFor(event.paymentId()) == 1);
        await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(5))
                .until(() -> debitsFor(event.paymentId()) == 1);
    }

    @Test
    @DisplayName("Post debit with two events for one payment posts one debit")
    void PostDebit_TwoEventsForOnePayment_PostsOneDebit() {
        UUID paymentId = UUID.randomUUID();
        PaymentSubmittedEvent first = event(paymentId, "60.00", "John Well");
        PaymentSubmittedEvent second = event(paymentId, "60.00", "John Well");

        publish(first);
        publish(second);

        await().atMost(Duration.ofSeconds(20))
                .until(() -> inboxStatus(first).equals("DONE") && inboxStatus(second).equals("DONE"));
        assertThat(debitsFor(paymentId)).isEqualTo(1);
    }

    private long debitsFor(UUID paymentId) {
        return jdbc.sql("select count(*) from transactions where payment_id = ?")
                .param(paymentId).query(Long.class).single();
    }
}
