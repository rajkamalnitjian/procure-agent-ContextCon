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

    public EscalationService(EscalationTicketRepository tickets, IntakeService intake, AuditService audit,
                             ClaudeClient claude) {
        this.tickets = tickets;
        this.intake = intake;
        this.audit = audit;
        this.claude = claude;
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

    @Transactional
    public EscalationTicket resolve(Long id, String note) {
        EscalationTicket t = tickets.findById(id).orElseThrow(() -> new NotFoundException("Escalation", id));
        t.status = "RESOLVED";
        tickets.save(t);
        audit.record(t.requestId, "USER", "ESCALATION_RESOLVED", "Escalation resolved", note, Map.of("ticketId", id));
        return t;
    }
}
