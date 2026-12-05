package com.jack.payment.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.jack.payment.entity.Money;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/** The JSON form of {@link Money}. The value is written as a string so clients never parse it as a float. */
public record MoneyDto(
        @NotNull @Positive @Digits(integer = 15, fraction = 4)
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal value,
        @NotBlank @Pattern(regexp = "[A-Z]{3}", message = "must be a 3-letter ISO 4217 code") String currency) {

    public static MoneyDto from(Money money) {
        return new MoneyDto(money.amount(), money.currencyCode());
    }

    /** Only call once the currency is known to be supported and the scale fits it. */
    public Money toMoney() {
        return Money.of(value.toPlainString(), currency);
    }
}
