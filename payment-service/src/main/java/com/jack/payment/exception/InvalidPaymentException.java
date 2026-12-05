package com.jack.payment.exception;

import com.jack.payment.dto.Violation;
import java.util.List;

public class InvalidPaymentException extends RuntimeException {

    private final List<Violation> violations;

    public InvalidPaymentException(List<Violation> violations) {
        super("Payment instruction is invalid: " + violations);
        this.violations = List.copyOf(violations);
    }

    public List<Violation> getViolations() {
        return violations;
    }
}
