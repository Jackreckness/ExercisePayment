package com.jack.payment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Objects;

/**
 * An amount in an ISO 4217 currency, held at the currency's own scale (NZD 2, JPY 0).
 * An amount with more decimal places than the currency allows is rejected, never rounded.
 */
@Embeddable
public record Money(
        @Column(name = "amount", nullable = false, precision = 19, scale = 4) BigDecimal amount,
        @Column(name = "currency", nullable = false, length = 3) Currency currency) {

    public Money {
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(currency, "currency");
        if (hasSubMinorUnits(amount, currency)) {
            throw new IllegalArgumentException(
                    "%s allows %d decimal places".formatted(currency, currency.getDefaultFractionDigits()));
        }
        // Pad to the currency's scale (125.5 -> 125.50). Never rounds: finer amounts were rejected above.
        amount = amount.setScale(currency.getDefaultFractionDigits(), RoundingMode.UNNECESSARY);
    }

    public static Money of(String amount, String currencyCode) {
        return new Money(new BigDecimal(amount), Currency.getInstance(currencyCode));
    }

    public static boolean hasSubMinorUnits(BigDecimal amount, Currency currency) {
        return amount.stripTrailingZeros().scale() > currency.getDefaultFractionDigits();
    }

    public String currencyCode() {
        return currency.getCurrencyCode();
    }

    @Override
    public String toString() {
        return amount.toPlainString() + " " + currency.getCurrencyCode();
    }
}
