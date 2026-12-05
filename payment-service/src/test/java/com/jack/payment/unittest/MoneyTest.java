package com.jack.payment.unittest;

import static org.assertj.core.api.Assertions.assertThat;

import com.jack.payment.entity.Money;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MoneyTest {

    @Test
    @DisplayName("Add decimal amounts has no floating-point error")
    void Add_DecimalAmounts_HasNoFloatingPointError() {
        // 0.1 + 0.2 as doubles is 0.30000000000000004
        BigDecimal sum = Money.of("0.10", "NZD").amount().add(Money.of("0.20", "NZD").amount());

        assertThat(sum).isEqualTo(new BigDecimal("0.30"));
    }

    @Test
    @DisplayName("Create with any scale holds the currency's own scale")
    void Create_AnyScale_HoldsCurrencyScale() {
        assertThat(Money.of("125.5", "NZD").amount()).isEqualTo(new BigDecimal("125.50"));
        assertThat(Money.of("125.5000", "NZD")).isEqualTo(Money.of("125.50", "NZD"));
    }
}
