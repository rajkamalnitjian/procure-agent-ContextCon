package com.procureagent.approval;

import com.procureagent.audit.AuditService;
import com.procureagent.common.Money;
import com.procureagent.common.NotFoundException;
import com.procureagent.intake.IntakeService;
import com.procureagent.intake.RequestStatus;
import com.procureagent.order.OrderService;
import com.procureagent.order.PurchaseOrder;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Manager approvals for orders above the auto-approve limit. */
@Service
public class ApprovalService {
    private final ApprovalTaskRepository tasks;
    private final AppUserRepository users;
    private final OrderService orders;
    private final IntakeService intake;
    private final AuditService audit;
    private final ApplicationEventPublisher events;

    public ApprovalService(ApprovalTaskRepository tasks, AppUserRepository users, OrderService orders,
                           IntakeService intake, AuditService audit, ApplicationEventPublisher events) {
        this.tasks = tasks;
        this.users = users;
        this.orders = orders;
        this.intake = intake;
        this.audit = audit;
        this.events = events;
    }

    /** Published when a manager decides, so the agent can resume the run. */
    public record ApprovalDecided(Long requestId, Long orderId, boolean approved, String comment) {}

    public List<AppUser> users() {
        return users.findAll();
    }

    public AppUser user(Long id) {
        return users.findById(id).orElseThrow(() -> new NotFoundException("User", id));
    }

    public List<ApprovalTask> list(String status) {
        return status == null ? tasks.findAllByOrderByIdDesc() : tasks.findByStatusOrderByIdDesc(status);
    }

    public boolean isApproved(Long orderId) {
        return tasks.findFirstByOrderIdOrderByIdDesc(orderId).map(t -> "APPROVED".equals(t.status)).orElse(false);
    }

    /** Sends the order to the requester's manager. */
    @Transactional
    public ApprovalTask request(Long orderId, Long requesterId, String why) {
        PurchaseOrder o = orders.get(orderId);
        AppUser requester = user(requesterId);
        if (requester.managerId == null) throw new IllegalStateException(requester.name + " has no manager");
        AppUser manager = user(requester.managerId);

        ApprovalTask t = new ApprovalTask();
        t.orderId = orderId;
        t.approverId = manager.id;
        t.status = "PENDING";
        t = tasks.save(t);
        orders.setStatus(orderId, "APPROVAL_PENDING");
        intake.setStatus(o.requestId, RequestStatus.AWAITING_APPROVAL);
        audit.record(o.requestId, "AGENT", "APPROVAL_REQUESTED", "Asked " + manager.name + " to approve "
                + Money.inr(o.totalPaise), why, Map.of("approvalId", t.id, "orderId", orderId));
        return t;
    }

    @Transactional
    public ApprovalTask decide(Long taskId, Long approverId, boolean approve, String comment) {
        ApprovalTask t = tasks.findById(taskId).orElseThrow(() -> new NotFoundException("Approval", taskId));
        if (!"PENDING".equals(t.status)) throw new IllegalStateException("Approval already " + t.status);
        if (!t.approverId.equals(approverId)) throw new IllegalArgumentException("Only the assigned approver can decide");
        t.status = approve ? "APPROVED" : "REJECTED";
        t.comment = comment;
        t.decidedAt = Instant.now();
        tasks.save(t);

        PurchaseOrder o = orders.setStatus(t.orderId, approve ? "APPROVED" : "CANCELLED");
        AppUser approver = user(approverId);
        audit.record(o.requestId, "USER", approve ? "APPROVED" : "REJECTED",
                approver.name + (approve ? " approved " : " rejected ") + Money.inr(o.totalPaise), comment,
                Map.of("approvalId", t.id, "orderId", o.id));
        events.publishEvent(new ApprovalDecided(o.requestId, o.id, approve, comment));
        return t;
    }
}
