package com.procureagent.escalation;

import com.procureagent.audit.AuditService;
import com.procureagent.common.NotFoundException;
import com.procureagent.intake.IntakeService;
import com.procureagent.intake.PurchaseRequest;
import com.procureagent.intake.RequestStatus;
import com.procureagent.llm.ClaudeClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Hands a request to a person with a brief they can act on without reading the whole log. */
@Service
public class EscalationService {
    /** The finance user who owns the handoff queue in the demo data. */
    static final long DEFAULT_ASSIGNEE = 3L;

    private final EscalationTicketRepository tickets;
    private final IntakeService intake;
    private final AuditService audit;
    private final ClaudeClient claude;
    private final org.springframework.context.ApplicationEventPublisher events;

    public EscalationService(EscalationTicketRepository tickets, IntakeService intake, AuditService audit,
                             ClaudeClient claude, org.springframework.context.ApplicationEventPublisher events) {
        this.tickets = tickets;
        this.intake = intake;
        this.audit = audit;
        this.claude = claude;
        this.events = events;
    }

    public List<EscalationTicket> list() {
        return tickets.findAllByOrderByIdDesc();
    }

    public List<EscalationTicket> forRequest(Long requestId) {
        return tickets.findByRequestId(requestId);
    }

    @Transactional
    public EscalationTicket open(Long requestId, String reasonCode, String whatBlocked, String suggestedAction) {
        PurchaseRequest r = intake.get(requestId);
        String log = audit.forRequest(requestId).stream()
                .map(e -> "- " + e.actor + ": " + e.summary + (e.reason == null ? "" : " (" + e.reason + ")"))
                .collect(Collectors.joining("\n"));

        String fallback = "Request: " + r.rawText + "\n\nWhat was tried:\n" + log + "\n\nWhy it stopped: "
                + whatBlocked;
        String brief = claude.quickText(
                "You write handoff briefs for a procurement team. Use 4 short sections: Request, What was tried, "
                        + "Why it stopped, Suggested next step. Be factual and brief. Do not invent facts.",
                "Request: " + r.rawText + "\nDecision log:\n" + log + "\nBlocked because: " + whatBlocked
                        + "\nSuggested next step: " + suggestedAction, 500)
                .orElse(fallback);

        EscalationTicket t = new EscalationTicket();
        t.requestId = requestId;
        t.reasonCode = reasonCode;
        t.brief = brief;
        t.suggestedAction = suggestedAction;
        t.status = "OPEN";
        t.assigneeId = DEFAULT_ASSIGNEE;
        t = tickets.save(t);
        intake.setStatus(requestId, RequestStatus.ESCALATED);
        audit.record(requestId, "AGENT", "ESCALATED", "Handed to a human: " + reasonCode, whatBlocked,
                Map.of("ticketId", t.id));
        return t;
    }

    /** A person closed an escalation; RESUME re-runs the agent once the transaction commits. */
    public record EscalationResolved(Long requestId, Long ticketId, String action) {}

    /**
     * Closes a ticket and moves the request to an end state the requester can see:
     * RESUME sends it back to the agent with the person's guidance, CANCEL cancels it,
     * CLOSE records that it was handled outside the agent.
     */
    @Transactional
    public EscalationTicket resolve(Long id, String action, String note, String resolvedBy) {
        EscalationTicket t = tickets.findById(id).orElseThrow(() -> new NotFoundException("Escalation", id));
        if (!"OPEN".equals(t.status)) throw new IllegalStateException("Escalation " + id + " is already resolved");
        String a = action == null || action.isBlank() ? "CLOSE" : action.trim().toUpperCase();
        if (!java.util.Set.of("RESUME", "CANCEL", "CLOSE").contains(a)) {
            throw new IllegalArgumentException("action must be RESUME, CANCEL or CLOSE");
        }
        String n = note == null ? "" : note.trim();
        if ("RESUME".equals(a) && n.isEmpty()) {
            throw new IllegalArgumentException("Say what the agent should do differently when sending it back");
        }
        t.status = "RESOLVED";
        t.resolution = a;
        t.resolutionNote = n.isEmpty() ? null : n;
        t.resolvedBy = resolvedBy;
        t.resolvedAt = java.time.Instant.now();
        tickets.save(t);

        String who = resolvedBy == null ? "A reviewer" : resolvedBy;
        switch (a) {
            case "RESUME" -> {
                // The guidance goes in as a requester message, so both the LLM and the rule-based planner read it.
                intake.addMessage(t.requestId, "USER", "Guidance from " + who + ": " + n);
                intake.clearSpec(t.requestId);
                intake.setStatus(t.requestId, RequestStatus.SUBMITTED);
                audit.record(t.requestId, "USER", "ESCALATION_RESOLVED", who + " sent the request back to the agent",
                        n, Map.of("ticketId", id, "action", a));
            }
            case "CANCEL" -> {
                intake.setStatus(t.requestId, RequestStatus.CANCELLED);
                intake.addMessage(t.requestId, "AGENT", "This request was cancelled by " + who
                        + (n.isEmpty() ? "." : ": " + n));
                audit.record(t.requestId, "USER", "ESCALATION_RESOLVED", who + " cancelled the request",
                        n.isEmpty() ? null : n, Map.of("ticketId", id, "action", a));
            }
            default -> {
                intake.addMessage(t.requestId, "AGENT", who + " is handling this request directly"
                        + (n.isEmpty() ? "." : ": " + n));
                audit.record(t.requestId, "USER", "ESCALATION_RESOLVED", who + " is handling it outside the agent",
                        n.isEmpty() ? null : n, Map.of("ticketId", id, "action", a));
            }
        }
        events.publishEvent(new EscalationResolved(t.requestId, id, a));
        return t;
    }
}
