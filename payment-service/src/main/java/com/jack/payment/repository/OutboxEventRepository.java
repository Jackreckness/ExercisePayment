package com.jack.payment.repository;

import com.jack.payment.entity.OutboxEvent;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

    /**
     * SKIP LOCKED lets several replicas run the relay at once: each takes rows nobody
     * else is holding instead of queueing behind another replica's batch.
     */
    @Query(value = """
            select * from outbox_event
            where published_at is null
            order by id
            limit :limit
            for update skip locked
            """, nativeQuery = true)
    List<OutboxEvent> lockNextUnpublished(@Param("limit") int limit);

    long countByPublishedAtIsNull();
}
