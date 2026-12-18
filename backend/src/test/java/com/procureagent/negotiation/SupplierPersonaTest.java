package com.procureagent.negotiation;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SupplierPersonaTest {
    @Test
    void upfrontPaymentLowersTheFloor() {
        long start = 1_000_000;
        for (SupplierPersona p : SupplierPersona.values()) {
            assertThat(p.floorWithUpfront(start)).isLessThan(p.floor(start));
            assertThat(p.floor(start)).isLessThan(start);
        }
    }

    @Test
    void unknownPersonaFallsBackToBestRated() {
        assertThat(SupplierPersona.of("NOPE")).isEqualTo(SupplierPersona.BEST_RATED);
    }
}
