package com.procureagent.auth;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import static com.procureagent.auth.Role.FINANCE;
import static com.procureagent.auth.Role.MANAGER;
import static com.procureagent.auth.Role.REQUESTER;
import static com.procureagent.auth.Role.SUPPLIER;

/**
 * Which roles may call which endpoint. Anything not listed is denied. Per-object checks (whose request,
 * which supplier, which approver) happen in {@link AuthInterceptor} and the controllers.
 */
public final class AccessRules {
    private AccessRules() {}

    record Rule(String method, Pattern path, Set<Role> roles) {}

    private static final Set<Role> INTERNAL = Role.INTERNAL;
    private static final Set<Role> STAFF = EnumSet.of(MANAGER, FINANCE);

    static final List<Rule> RULES = List.of(
            rule("GET", "/api/v1/auth/me", EnumSet.allOf(Role.class)),
            rule("GET", "/api/v1/users", STAFF),
            rule("GET", "/api/v1/(suppliers|products)", INTERNAL),
            rule("POST", "/api/v1/requests", EnumSet.of(REQUESTER, MANAGER)),
            rule("GET", "/api/v1/requests", INTERNAL),
            rule("GET", "/api/v1/requests/\\d+(/(messages|quotes|events|stream|runs))?", INTERNAL),
            rule("POST", "/api/v1/requests/\\d+/(messages|run)", INTERNAL),
            rule("GET", "/api/v1/runs/\\d+/steps", INTERNAL),
            rule("GET", "/api/v1/orders(/\\d+)?", INTERNAL),
            rule("GET", "/api/v1/negotiations(/\\d+)?", EnumSet.of(SUPPLIER, MANAGER, FINANCE)),
            rule("POST", "/api/v1/negotiations/\\d+/supplier-reply", EnumSet.of(SUPPLIER)),
            rule("GET", "/api/v1/approvals", STAFF),
            rule("POST", "/api/v1/approvals/\\d+/decision", EnumSet.of(MANAGER)),
            rule("GET", "/api/v1/escalations", STAFF),
            rule("POST", "/api/v1/escalations/\\d+/resolve", EnumSet.of(FINANCE, MANAGER)),
            rule("GET", "/api/v1/(policy/rules|budgets)", STAFF),
            rule("POST", "/api/v1/policy/check", EnumSet.of(FINANCE)),
            rule("GET", "/api/v1/payments/ledger", EnumSet.of(FINANCE)),
            rule("POST", "/api/v1/payments/(cards|charges)", EnumSet.of(FINANCE)));

    private static Rule rule(String method, String regex, Set<Role> roles) {
        return new Rule(method, Pattern.compile(regex), roles);
    }

    /** The roles allowed to call this endpoint, or empty if no rule matches (denied). */
    public static Optional<Set<Role>> allowed(String method, String path) {
        return RULES.stream()
                .filter(r -> r.method().equalsIgnoreCase(method) && r.path().matcher(path).matches())
                .map(Rule::roles).findFirst();
    }
}
