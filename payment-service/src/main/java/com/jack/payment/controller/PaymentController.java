package com.jack.payment.controller;

import com.jack.payment.dto.PaymentRequest;
import com.jack.payment.dto.PaymentResponse;
import com.jack.payment.dto.ScreeningUpdate;
import com.jack.payment.dto.Violation;
import com.jack.payment.exception.InvalidPaymentException;
import com.jack.payment.service.PaymentService;
import com.jack.payment.service.PaymentService.PaymentSubmission;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/payments")
public class PaymentController {

    static final int MAX_IDEMPOTENCY_KEY_LENGTH = 64;

    private final PaymentService service;

    public PaymentController(PaymentService service) {
        this.service = service;
    }

    /**
     * Submits a payment: 201 when new. A repeat with the same key and body returns the
     * original payment (200); the same key with a different body returns 409.
     */
    @PostMapping
    public ResponseEntity<PaymentResponse> submit(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                                  @Valid @RequestBody PaymentRequest request) {
        if (idempotencyKey.isBlank() || idempotencyKey.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
            throw new InvalidPaymentException(List.of(new Violation("Idempotency-Key",
                    "must be between 1 and %d characters".formatted(MAX_IDEMPOTENCY_KEY_LENGTH))));
        }
        PaymentSubmission submission = service.submit(idempotencyKey, request);
        PaymentResponse body = PaymentResponse.from(submission.payment());
        if (submission.created()) {
            return ResponseEntity.created(URI.create("/payments/" + body.id())).body(body);
        }
        return ResponseEntity.ok(body);
    }

    /**
     * Returns the payment with the given ID, or 404 if it does not exist.
     */
    @GetMapping("/{id}")
    public ResponseEntity<PaymentResponse> get(@PathVariable UUID id) {
        return ResponseEntity.ok(PaymentResponse.from(service.get(id)));
    }

    /**
     * Records the result of a screening (called by fraud-screening). 404 if the payment
     * does not exist; once a decision is recorded, later updates change nothing (204).
     * Internal API: not to be exposed publicly.
     */
    @PutMapping("/{id}/screening")
    public ResponseEntity<Void> recordScreening(@PathVariable UUID id, @Valid @RequestBody ScreeningUpdate update) {
        service.recordScreening(id, update);
        return ResponseEntity.noContent().build();
    }
}
