package com.jack.payment.exception;

public class IdempotencyConflictException extends RuntimeException {

    public IdempotencyConflictException(String idempotencyKey) {
        super("Idempotency-Key '%s' was already used for a different payment instruction".formatted(idempotencyKey));
    }
}
