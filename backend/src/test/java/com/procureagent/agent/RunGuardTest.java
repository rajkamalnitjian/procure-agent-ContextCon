package com.procureagent.agent;

import com.procureagent.intake.RequestStatus;
import com.procureagent.order.PurchaseOrder;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RunGuardTest {

    private static PurchaseOrder order(String status) {
        PurchaseOrder o = new PurchaseOrder();
        o.id = 1L;
        o.status = status;
        return o;
    }

    @Test
    void newAndInFlightRequestsCanRun() {
        assertThat(AgentOrchestrator.whyNotRunnable(RequestStatus.SUBMITTED, List.of())).isNull();
        assertThat(AgentOrchestrator.whyNotRunnable(RequestStatus.CLARIFYING, List.of())).isNull();
        assertThat(AgentOrchestrator.whyNotRunnable(RequestStatus.POLICY_CHECK, List.of(order("DRAFT")))).isNull();
    }

    @Test
    void finishedRequestsNeverRunAgain() {
        for (RequestStatus s : List.of(RequestStatus.ORDER_PLACED, RequestStatus.DELIVERED,
                RequestStatus.ESCALATED, RequestStatus.CANCELLED)) {
            assertThat(AgentOrchestrator.whyNotRunnable(s, List.of())).as(s.name()).isNotNull();
        }
    }

    @Test
    void aPaidOrderStopsTheRunWhateverTheRequestStatus() {
        for (String paid : List.of("PAID", "SHIPPED", "DELIVERED")) {
            assertThat(AgentOrchestrator.whyNotRunnable(RequestStatus.PAYING, List.of(order(paid))))
                    .as(paid).contains("already paid");
        }
    }

    @Test
    void approvalWaitResumesOnlyOnceTheManagerApproved() {
        assertThat(AgentOrchestrator.whyNotRunnable(RequestStatus.AWAITING_APPROVAL,
                List.of(order("APPROVAL_PENDING")))).contains("waiting for manager approval");
        assertThat(AgentOrchestrator.whyNotRunnable(RequestStatus.AWAITING_APPROVAL,
                List.of(order("DRAFT"), order("APPROVED")))).isNull();
    }
}
