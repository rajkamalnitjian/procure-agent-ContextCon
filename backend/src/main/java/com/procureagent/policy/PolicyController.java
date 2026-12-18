package com.procureagent.policy;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class PolicyController {
    private final PolicyService policy;

    public PolicyController(PolicyService policy) {
        this.policy = policy;
    }

    @GetMapping("/policy/rules")
    public List<PolicyRule> rules() {
        return policy.activeRules();
    }

    @GetMapping("/budgets")
    public List<Budget> budgets() {
        return policy.budgets();
    }

    /** Dry run for demos: nothing is stored. */
    @PostMapping("/policy/check")
    public PolicyDecision dryRun(@RequestBody DraftOrder order) {
        return policy.evaluate(order);
    }
}
