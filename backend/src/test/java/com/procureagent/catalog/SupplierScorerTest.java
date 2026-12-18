package com.procureagent.catalog;

import com.procureagent.catalog.SupplierScorer.Candidate;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SupplierScorerTest {

    @Test
    void cheapestDoesNotWinWhenItMissesTheDeadline() {
        var cheapSlow = new Candidate("a", "Cheap", 1_000_000, 21, 3.8, true, false, 10);
        var balanced = new Candidate("b", "Balanced", 1_080_000, 7, 4.7, true, false, 10);
        var scored = SupplierScorer.score(List.of(cheapSlow, balanced));
        assertThat(scored.get(0).candidate().key()).isEqualTo("b");
        assertThat(scored.get(1).missesDeadline()).isTrue();
    }

    @Test
    void unapprovedVendorLosesPolicyFitPoints() {
        var vendor = new Candidate("a", "New", 900_000, 5, 4.0, false, true, null);
        var approved = new Candidate("b", "Approved", 1_000_000, 5, 4.0, true, false, null);
        var scored = SupplierScorer.score(List.of(vendor, approved));
        assertThat(scored.stream().filter(s -> s.candidate().key().equals("a")).findFirst().orElseThrow()
                .breakdown().get("policyFit")).isZero();
    }

    @Test
    void weightsSumToOne() {
        assertThat(SupplierScorer.W_PRICE + SupplierScorer.W_DELIVERY + SupplierScorer.W_RATING
                + SupplierScorer.W_POLICY).isEqualTo(1.0);
    }
}
