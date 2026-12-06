package com.jack.payment.service;

import com.jack.common.event.PaymentSubmittedEvent;
import com.jack.payment.dto.ScreeningUpdate;
import com.jack.payment.dto.PaymentRequest;
import com.jack.payment.dto.Violation;
import com.jack.payment.entity.Money;
import com.jack.payment.entity.OutboxEvent;
import com.jack.payment.entity.Payment;
import com.jack.payment.enums.ScreeningStatus;
import com.jack.payment.exception.IdempotencyConflictException;
import com.jack.payment.exception.InvalidPaymentException;
import com.jack.payment.exception.PaymentNotFoundException;
import com.jack.payment.repository.OutboxEventRepository;
import com.jack.payment.repository.PaymentRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository payments;
    private final OutboxEventRepository outbox;
    private final TransactionTemplate transaction;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    public PaymentService(PaymentRepository payments, OutboxEventRepository outbox,
                          TransactionTemplate transaction, JsonMapper jsonMapper, Clock clock) {
        this.payments = payments;
        this.outbox = outbox;
        this.transaction = transaction;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    public record PaymentSubmission(Payment payment, boolean created) {
    }

    /**
     * Submits a payment. If the idempotency key has been used before, the original payment
     * is returned, or a conflict is raised if the request differs.
     */
    public PaymentSubmission submit(String idempotencyKey, PaymentRequest request) {
        Money amount = request.amount().toMoney();

        // A hash of the instruction detects a repeated key sent with different details.
        String requestHash = hash(request, amount);

        var existing = payments.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            return replay(existing.get(), requestHash);
        }

        Payment payment = new Payment(idempotencyKey, requestHash, request.sourceAccount(),
                request.destination().name(), request.destination().accountNumber(), amount,
                request.reference(), request.requestedExecutionDate(), Instant.now(clock));
        try {
            // One transaction: the payment and its outbox event are saved together or not at all.
            Payment created = transaction.execute(status -> insertWithEvent(payment));
            log.info("Accepted payment {} for {}", created.getId(), amount);
            return new PaymentSubmission(created, true);
        } catch (DataIntegrityViolationException e) {
            // A concurrent request with the same key won the race (unique constraint):
            // return its payment, or 409 if the details differ.
            Payment winner = payments.findByIdempotencyKey(idempotencyKey).orElseThrow(() -> e);
            return replay(winner, requestHash);
        }
    }

    public Payment get(UUID id) {
        return payments.findById(id).orElseThrow(() -> new PaymentNotFoundException(id));
    }

    /**
     * Records the result of a screening. The first decision is final: a later decision or
     * failure changes nothing. A failure only applies while the payment is still PENDING.
     */
    @Transactional
    public void recordScreening(UUID id, ScreeningUpdate update) {
        if (update.status() == ScreeningStatus.COMPLETED && update.decision() == null) {
            throw new InvalidPaymentException(List.of(new Violation("decision", "is required when status is COMPLETED")));
        }
        Payment payment = payments.findByIdForUpdate(id).orElseThrow(() -> new PaymentNotFoundException(id));
        switch (update.status()) {
            case COMPLETED -> payment.completeScreening(update.decision(), Instant.now(clock));
            case FAILED -> payment.failScreening();
            case PENDING -> throw new InvalidPaymentException(
                    List.of(new Violation("status", "must be COMPLETED or FAILED")));
        }
        log.info("Screening of payment {} recorded as {}", id, update.status());
    }

    /**
     * Stores the payment and its PaymentSubmitted event together: either both exist or
     * neither does, which is what lets the outbox promise every accepted payment is
     * eventually published. Flushes so a duplicate key fails here, inside submit's try block.
     */
    private Payment insertWithEvent(Payment payment) {
        Payment saved = payments.saveAndFlush(payment);
        Instant now = Instant.now(clock);
        PaymentSubmittedEvent event = new PaymentSubmittedEvent(UUID.randomUUID(), saved.getId(),
                saved.getSourceAccount(), saved.getDestinationName(), saved.getDestinationAccount(),
                saved.getAmount().amount(), saved.getAmount().currencyCode(), saved.getReference(),
                saved.getExecutionDate(), now);
        outbox.save(new OutboxEvent(event.eventId(), saved.getId(), PaymentSubmittedEvent.TYPE,
                jsonMapper.writeValueAsString(event), now));
        return saved;
    }

    /**
     * Replays a previously accepted payment for a repeated idempotency key. If the
     * details have changed, throws an exception to indicate the conflict.
     */
    private PaymentSubmission replay(Payment original, String requestHash) {
        if (!original.getRequestHash().equals(requestHash)) {
            throw new IdempotencyConflictException(original.getIdempotencyKey());
        }
        log.info("Replayed payment {} for a repeated idempotency key", original.getId());
        return new PaymentSubmission(original, false);
    }

    /** Fingerprint of the instruction, so a reused key with different details is caught. */
    private static String hash(PaymentRequest request, Money amount) {
        String canonical = String.join("|",
                request.sourceAccount(),
                request.destination().name(),
                request.destination().accountNumber(),
                amount.amount().toPlainString(),
                amount.currencyCode(),
                request.reference(),
                request.requestedExecutionDate().toString());
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
