package com.procureagent.policy;

import java.util.List;

/** The policy engine's verdict, with one result per rule so the reason is always visible. */
public record PolicyDecision(Outcome outcome, List<RuleResult> results) {

    public enum Outcome { PASS, NEEDS_APPROVAL, BLOCK }

    public record RuleResult(String code, String description, boolean passed, String outcomeOnFail, String detail) {}

    public List<RuleResult> failures() {
        return results.stream().filter(r -> !r.passed()).toList();
    }

    public String summary() {
        if (outcome == Outcome.PASS) return "All " + results.size() + " rules passed";
        return outcome + ": " + String.join("; ", failures().stream().map(RuleResult::detail).toList());
    }
}
