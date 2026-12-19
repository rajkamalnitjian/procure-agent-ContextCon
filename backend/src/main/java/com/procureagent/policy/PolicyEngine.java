package com.procureagent.policy;

import com.procureagent.common.Json;
import com.procureagent.common.Money;
import com.procureagent.policy.PolicyDecision.Outcome;
import com.procureagent.policy.PolicyDecision.RuleResult;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Pure, deterministic rule evaluation. No LLM, no database, no side effects.
 * This is the only component that can say yes to spending money.
 */
public final class PolicyEngine {
    private PolicyEngine() {}

    /**
     * @param remainingBudgetPaise remaining cost-center budget for the month, or null if no budget exists
     */
    public static PolicyDecision evaluate(DraftOrder order, List<PolicyRule> rules, Long remainingBudgetPaise) {
        List<RuleResult> results = new ArrayList<>();
        for (PolicyRule rule : rules) {
            results.add(check(rule, order, remainingBudgetPaise));
        }
        Outcome outcome = Outcome.PASS;
        for (RuleResult r : results) {
            if (r.passed()) continue;
            if ("BLOCK".equals(r.outcomeOnFail())) {
                outcome = Outcome.BLOCK;
                break;
            }
            outcome = Outcome.NEEDS_APPROVAL;
        }
        return new PolicyDecision(outcome, results);
    }

    private static RuleResult check(PolicyRule rule, DraftOrder o, Long remaining) {
        Map<String, Object> p = Json.readMap(rule.params);
        String total = Money.inr(o.totalPaise());
        return switch (rule.ruleType) {
            case "MAX_ORDER_AMOUNT" -> {
                long limit = num(p, "limit_paise");
                boolean ok = o.totalPaise() <= limit;
                yield result(rule, ok, ok ? total + " is within the " + Money.inr(limit) + " auto-approve limit"
                        : total + " is above the " + Money.inr(limit) + " auto-approve limit");
            }
            case "WITHIN_REQUEST_BUDGET" -> {
                if (o.requestBudgetPaise() == null) yield result(rule, true, "No budget stated in the request");
                boolean ok = o.totalPaise() <= o.requestBudgetPaise();
                yield result(rule, ok, total + (ok ? " fits" : " exceeds") + " the requested budget of "
                        + Money.inr(o.requestBudgetPaise()));
            }
            case "WITHIN_COST_CENTER_BUDGET" -> {
                if (remaining == null) yield result(rule, false, "No budget set up for cost center " + o.costCenter());
                boolean ok = o.totalPaise() <= remaining;
                yield result(rule, ok, total + (ok ? " fits" : " exceeds") + " the " + Money.inr(remaining)
                        + " left this month for " + o.costCenter());
            }
            case "APPROVED_VENDOR_ONLY" -> {
                boolean ok = o.supplierApproved() && o.supplierKycDone();
                yield result(rule, ok, o.supplierName() + (ok ? " is an approved vendor"
                        : " is not an approved vendor (no contract or KYC)"));
            }
            case "BLOCKED_CATEGORY" -> {
                Collection<?> blocked = (Collection<?>) p.getOrDefault("categories", List.of());
                List<String> hit = o.categories().stream().filter(blocked::contains).toList();
                yield result(rule, hit.isEmpty(), hit.isEmpty() ? "No blocked categories"
                        : "Blocked categories: " + String.join(", ", hit));
            }
            case "MIN_QUOTES" -> {
                long above = num(p, "above_paise");
                long min = num(p, "min_quotes");
                boolean ok = o.totalPaise() <= above || o.quotesCompared() >= min;
                yield result(rule, ok, o.quotesCompared() + " quotes from approved vendors compared"
                        + (ok ? "" : "; at least " + min + " needed above " + Money.inr(above)));
            }
            case "NO_FULL_ADVANCE" -> {
                boolean ok = o.paymentTerms() == null || !o.paymentTerms().toLowerCase().contains("100% advance");
                yield result(rule, ok, ok ? "Payment terms are acceptable"
                        : "Supplier demands 100% advance payment");
            }
            default -> result(rule, false, "Unknown rule type " + rule.ruleType + "; failing safe");
        };
    }

    private static RuleResult result(PolicyRule rule, boolean passed, String detail) {
        return new RuleResult(rule.code, rule.description, passed, rule.outcomeOnFail, detail);
    }

    private static long num(Map<String, Object> p, String key) {
        Object v = p.get(key);
        if (!(v instanceof Number n)) throw new IllegalStateException("Rule param " + key + " missing");
        return n.longValue();
    }
}
