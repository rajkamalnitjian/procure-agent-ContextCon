package com.procureagent.policy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.stream.Collectors;

/** Makes sure every cost center has a budget for the current month, copying its latest limit. */
@Component
public class BudgetBootstrap implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(BudgetBootstrap.class);
    private final BudgetRepository budgets;

    public BudgetBootstrap(BudgetRepository budgets) {
        this.budgets = budgets;
    }

    @Override
    public void run(ApplicationArguments args) {
        String period = PolicyService.currentPeriod();
        var latestByCenter = budgets.findAll().stream().collect(Collectors.groupingBy(b -> b.costCenter,
                Collectors.maxBy(Comparator.comparing(b -> b.period))));
        latestByCenter.forEach((center, latest) -> {
            if (latest.isEmpty() || budgets.findByCostCenterAndPeriod(center, period).isPresent()) return;
            Budget b = new Budget();
            b.costCenter = center;
            b.period = period;
            b.limitPaise = latest.get().limitPaise;
            budgets.save(b);
            log.info("Created {} budget for {}", center, period);
        });
    }
}
