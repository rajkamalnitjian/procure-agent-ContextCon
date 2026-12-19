package com.procureagent.auth;

import java.util.EnumSet;
import java.util.Set;

/** What each kind of user may do. See {@link AccessRules} for the full matrix. */
public enum Role {
    /** Raises purchase requests and follows their own requests and orders. */
    REQUESTER,
    /** Approves orders for their team and sees their cost center's requests, orders and policy. */
    MANAGER,
    /** Sees everything, owns escalations, policy and payments. */
    FINANCE,
    /** An outside supplier: answers the agent's offers for their own company only. */
    SUPPLIER;

    public static final Set<Role> INTERNAL = EnumSet.of(REQUESTER, MANAGER, FINANCE);
}
