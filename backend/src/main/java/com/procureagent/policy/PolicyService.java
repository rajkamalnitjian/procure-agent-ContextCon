package com.procureagent.policy;

import com.procureagent.audit.AuditService;
import com.procureagent.common.Json;
import com.procureagent.common.Money;
import com.procureagent.common.PolicyViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

/** Runs the policy engine, stores each check, and owns cost-center budgets. */
@Service
public class PolicyService {
    private final PolicyRuleRepository rules;
    private final BudgetRepository budgets;
    private final PolicyCheckRepository checks;
    private final AuditService audit;

    public PolicyService(PolicyRuleRepository rules, BudgetRepository budgets, PolicyCheckRepository checks,
                         AuditService audit) {
        this.rules = rules;
        this.budgets = budgets;
        this.checks = checks;
        this.audit = audit;
    }

    public List<PolicyRule> activeRules() {
        return rules.findByActiveTrueOrderByIdAsc();
    }

    public List<Budget> budgets() {
        return budgets.findAll();
    }

    /** Dry run: evaluate without storing anything. */
    public PolicyDecision evaluate(DraftOrder order) {
        Long remaining = budgets.findByCostCenterAndPeriod(order.costCenter(), currentPeriod())
                .map(Budget::remainingPaise).orElse(null);
        return PolicyEngine.evaluate(order, activeRules(), remaining);
    }

    @Transactional
    public PolicyDecision check(DraftOrder order) {
        return check(order, "Policy check");
    }

    /** Evaluates, stores the check and logs it under the given label, e.g. the re-check the pay step makes. */
    @Transactional
    public PolicyDecision check(DraftOrder order, String label) {
        PolicyDecision decision = evaluate(order);
        if (order.orderId() != null) {
            PolicyCheck c = new PolicyCheck();
            c.orderId = order.orderId();
            c.decision = decision.outcome();
            c.results = Json.write(decision.results());
            checks.save(c);
        }
        audit.record(order.requestId(), "POLICY", "POLICY_" + decision.outcome(),
                label + " on " + Money.inr(order.totalPaise()) + ": " + decision.outcome(),
                decision.summary(), decision.results());
        return decision;
    }

    public Optional<PolicyCheck> latestCheck(Long orderId) {
        return checks.findFirstByOrderIdOrderByIdDesc(orderId);
    }

    /** Holds money against the budget once an order is allowed, so parallel orders cannot overspend. */
    @Transactional
    public void reserve(String costCenter, long amountPaise) {
        Budget b = lock(costCenter);
        if (b.remainingPaise() < amountPaise) {
            throw new PolicyViolationException("Budget for " + costCenter + " has only "
                    + Money.inr(b.remainingPaise()) + " left");
        }
        b.reservedPaise += amountPaise;
        budgets.save(b);
    }

    /** Moves a reservation to spent after a payment is captured. */
    @Transactional
    public void commit(String costCenter, long reservedPaise, long spentPaise) {
        Budget b = lock(costCenter);
        b.reservedPaise = Math.max(0, b.reservedPaise - reservedPaise);
        b.spentPaise += spentPaise;
        budgets.save(b);
    }

    @Transactional
    public void release(String costCenter, long amountPaise) {
        Budget b = lock(costCenter);
        b.reservedPaise = Math.max(0, b.reservedPaise - amountPaise);
        budgets.save(b);
    }

    private Budget lock(String costCenter) {
        return budgets.lockByCostCenterAndPeriod(costCenter, currentPeriod())
                .orElseThrow(() -> new PolicyViolationException("No budget for " + costCenter + " this month"));
    }

    static String currentPeriod() {
        return YearMonth.now().toString();
    }
}
