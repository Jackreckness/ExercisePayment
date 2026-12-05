package com.jack.payment.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** The business rules for a payment instruction, checked by {@link PaymentValidator}. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = PaymentValidator.class)
public @interface ValidPayment {

    String message() default "is not a valid payment instruction";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
