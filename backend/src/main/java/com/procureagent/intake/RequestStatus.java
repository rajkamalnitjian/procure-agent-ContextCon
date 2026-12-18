package com.procureagent.intake;

/** Lifecycle of a purchase request. See docs/architecture.md for the state diagram. */
public enum RequestStatus {
    SUBMITTED,
    CLARIFYING,
    SOURCING,
    NEGOTIATING,
    POLICY_CHECK,
    AWAITING_APPROVAL,
    PAYING,
    ORDER_PLACED,
    DELIVERED,
    ESCALATED,
    CANCELLED
}
