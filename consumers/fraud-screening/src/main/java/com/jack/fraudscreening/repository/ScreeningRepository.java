package com.jack.fraudscreening.repository;

import com.jack.fraudscreening.enums.FraudDecision;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The screening table: one decision per payment. */
@Repository
public class ScreeningRepository {

    private final JdbcClient jdbc;

    public ScreeningRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<FraudDecision> find(UUID paymentId) {
        return jdbc.sql("select decision from screening where payment_id = :paymentId")
                .param("paymentId", paymentId)
                .query(String.class)
                .optional()
                .map(FraudDecision::valueOf);
    }

    /** The first decision for a payment is kept; a later one changes nothing. */
    public void save(UUID paymentId, FraudDecision decision) {
        jdbc.sql("""
                        insert into screening (payment_id, decision) values (:paymentId, :decision)
                        on conflict (payment_id) do nothing
                        """)
                .param("paymentId", paymentId)
                .param("decision", decision.name())
                .update();
    }
}
