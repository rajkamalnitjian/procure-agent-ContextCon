package com.procureagent.policy;

import com.procureagent.policy.PolicyDecision.Outcome;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PolicyEngineTest {

    private static PolicyRule rule(String code, String type, String params, String onFail) {
        PolicyRule r = new PolicyRule();
        r.code = code;
        r.description = code;
        r.ruleType = type;
        r.params = params;
        r.outcomeOnFail = onFail;
        r.active = true;
        return r;
    }

    private static final List<PolicyRule> RULES = List.of(
            rule("AUTO_APPROVE_LIMIT", "MAX_ORDER_AMOUNT", "{\"limit_paise\": 100000000}", "NEEDS_APPROVAL"),
            rule("REQUEST_BUDGET", "WITHIN_REQUEST_BUDGET", "{}", "BLOCK"),
            rule("COST_CENTER_BUDGET", "WITHIN_COST_CENTER_BUDGET", "{}", "BLOCK"),
            rule("APPROVED_VENDOR", "APPROVED_VENDOR_ONLY", "{}", "BLOCK"),
            rule("BLOCKED_CATEGORIES", "BLOCKED_CATEGORY", "{\"categories\": [\"GIFT_CARD\"]}", "BLOCK"),
            rule("THREE_QUOTES", "MIN_QUOTES", "{\"above_paise\": 50000000, \"min_quotes\": 3}", "BLOCK"),
            rule("NO_ADVANCE", "NO_FULL_ADVANCE", "{}", "BLOCK"));

    private static DraftOrder order(long totalRupees, boolean approvedVendor, String terms, int quotes) {
        return new DraftOrder(1L, 1L, "ENG", "Supplier", approvedVendor, approvedVendor, terms,
                totalRupees * 100, 1_500_000L * 100, Set.of("LAPTOP"), quotes);
    }

    @Test
    void smallOrderFromApprovedVendorPasses() {
        var d = PolicyEngine.evaluate(order(400_000, true, "Net 30", 3), RULES, 5_000_000_000L);
        assertThat(d.outcome()).isEqualTo(Outcome.PASS);
        assertThat(d.failures()).isEmpty();
    }

    @Test
    void orderAboveAutoApproveLimitNeedsApproval() {
        var d = PolicyEngine.evaluate(order(1_390_000, true, "Net 30", 4), RULES, 5_000_000_000L);
        assertThat(d.outcome()).isEqualTo(Outcome.NEEDS_APPROVAL);
        assertThat(d.failures()).extracting(PolicyDecision.RuleResult::code).containsExactly("AUTO_APPROVE_LIMIT");
    }

    @Test
    void unvettedVendorIsBlockedEvenWhenCheap() {
        var d = PolicyEngine.evaluate(order(200_000, false, "100% advance", 3), RULES, 5_000_000_000L);
        assertThat(d.outcome()).isEqualTo(Outcome.BLOCK);
        assertThat(d.failures()).extracting(PolicyDecision.RuleResult::code)
                .contains("APPROVED_VENDOR", "NO_ADVANCE");
    }

    @Test
    void overRequestBudgetIsBlocked() {
        var d = PolicyEngine.evaluate(order(1_600_000, true, "Net 30", 3), RULES, 5_000_000_000L);
        assertThat(d.outcome()).isEqualTo(Outcome.BLOCK);
    }

    @Test
    void notEnoughQuotesForLargeOrderIsBlocked() {
        var d = PolicyEngine.evaluate(order(600_000, true, "Net 30", 2), RULES, 5_000_000_000L);
        assertThat(d.outcome()).isEqualTo(Outcome.BLOCK);
    }

    @Test
    void missingCostCenterBudgetFailsSafe() {
        var d = PolicyEngine.evaluate(order(100_000, true, "Net 30", 3), RULES, null);
        assertThat(d.outcome()).isEqualTo(Outcome.BLOCK);
    }

    @Test
    void unknownRuleTypeFailsSafe() {
        var d = PolicyEngine.evaluate(order(100_000, true, "Net 30", 3),
                List.of(rule("X", "SOMETHING_NEW", "{}", "BLOCK")), 5_000_000_000L);
        assertThat(d.outcome()).isEqualTo(Outcome.BLOCK);
    }
}
