package com.jack.payment.dto;

import com.jack.payment.validation.ValidPayment;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** Field formats are declared here; the business rules are in {@link ValidPayment}. */
@ValidPayment
public record PaymentRequest(
        @NotBlank @Pattern(regexp = NZ_ACCOUNT, message = NZ_ACCOUNT_MESSAGE) String sourceAccount,
        @NotNull @Valid Destination destination,
        @NotNull @Valid MoneyDto amount,
        @NotBlank @Size(max = 35) String reference,
        // A New Zealand date, whatever the client's time zone.
        @NotNull LocalDate requestedExecutionDate) {

    // Currently only supports New Zealand account numbers in the format 02-0500-0123456-00.
    static final String NZ_ACCOUNT = "\\d{2}-\\d{4}-\\d{7}-\\d{2,3}";
    static final String NZ_ACCOUNT_MESSAGE = "must be a New Zealand account number such as 02-0500-0123456-00";

    public record Destination(
            @NotBlank @Size(max = 140) String name,
            @NotBlank @Pattern(regexp = NZ_ACCOUNT, message = NZ_ACCOUNT_MESSAGE) String accountNumber) {
    }
}
