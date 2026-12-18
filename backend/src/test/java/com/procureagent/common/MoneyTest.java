package com.procureagent.common;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MoneyTest {
    @Test
    void usesIndianGrouping() {
        assertThat(Money.inr(0)).isEqualTo("Rs 0");
        assertThat(Money.inr(99_900)).isEqualTo("Rs 999");
        assertThat(Money.inr(1_000_00)).isEqualTo("Rs 1,000");
        assertThat(Money.inr(15_00_000_00L)).isEqualTo("Rs 15,00,000");
        assertThat(Money.inr(1_07_90_500_00L)).isEqualTo("Rs 1,07,90,500");
    }
}
