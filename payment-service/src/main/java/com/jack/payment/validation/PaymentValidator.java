package com.jack.payment.validation;

import com.jack.payment.config.PaymentProperties;
import com.jack.payment.dto.MoneyDto;
import com.jack.payment.dto.PaymentRequest;
import com.jack.payment.dto.Violation;
import com.jack.payment.entity.Money;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The rules the field annotations cannot express: they need configuration (supported
 * currencies), the clock ("not in the past") or two fields together. Runs with the field
 * annotations under {@code @Valid}, so one 400 lists every problem. Spring creates it
 * and injects the constructor arguments.
 *
 * <p>A field that is missing has already failed its own annotation, so each rule skips
 * when what it needs is null.
 */
public class PaymentValidator implements ConstraintValidator<ValidPayment, PaymentRequest> {

    private final Set<String> supportedCurrencies;
    private final Clock clock;

    @Autowired
    public PaymentValidator(PaymentProperties properties, Clock clock) {
        this(properties.supportedCurrencies(), clock);
    }

    public PaymentValidator(Set<String> supportedCurrencies, Clock clock) {
        this.supportedCurrencies = supportedCurrencies;
        this.clock = clock;
    }

    @Override
    public boolean isValid(PaymentRequest request, ConstraintValidatorContext context) {
        if (request == null) {
            return true;
        }
        List<Violation> violations = validate(request);
        if (violations.isEmpty()) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        for (Violation violation : violations) {
            context.buildConstraintViolationWithTemplate(violation.message())
                    .addPropertyNode(violation.field())
                    .addConstraintViolation();
        }
        return false;
    }

    public List<Violation> validate(PaymentRequest request) {
        List<Violation> violations = new ArrayList<>();

        MoneyDto amount = request.amount();
        if (amount != null && amount.currency() != null) {
            if (!supportedCurrencies.contains(amount.currency())) {
                violations.add(new Violation("amount.currency",
                        "must be one of " + supportedCurrencies.stream().sorted().toList()));
            } else if (amount.value() != null) {
                Currency currency = Currency.getInstance(amount.currency());
                if (Money.hasSubMinorUnits(amount.value(), currency)) {
                    violations.add(new Violation("amount.value", "must have at most %d decimal places for %s"
                            .formatted(currency.getDefaultFractionDigits(), currency)));
                }
            }
        }

        LocalDate executionDate = request.requestedExecutionDate();
        if (executionDate != null && executionDate.isBefore(LocalDate.now(clock))) {
            violations.add(new Violation("requestedExecutionDate", "must not be in the past"));
        }

        if (request.sourceAccount() != null && request.destination() != null
                && request.sourceAccount().equals(request.destination().accountNumber())) {
            violations.add(new Violation("destination.accountNumber", "must differ from the source account"));
        }

        return violations;
    }
}
