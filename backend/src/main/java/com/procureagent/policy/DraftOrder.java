package com.procureagent.policy;

import java.util.Set;

/** Everything the policy engine needs to judge an order. Built by the caller from order and supplier data. */
public record DraftOrder(
        Long requestId,
        Long orderId,
        String costCenter,
        String supplierName,
        boolean supplierApproved,
        boolean supplierKycDone,
        String paymentTerms,
        long totalPaise,
        Long requestBudgetPaise,
        Set<String> categories,
        /** Distinct approved vendors that quoted on the request, not raw quote rows. */
        int quotesCompared) {}
