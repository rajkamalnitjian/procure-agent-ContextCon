package com.procureagent.agent;

import com.procureagent.approval.ApprovalService;
import com.procureagent.catalog.CatalogService;
import com.procureagent.common.Money;
import com.procureagent.intake.IntakeService;
import com.procureagent.intake.PurchaseRequest;
import com.procureagent.negotiation.NegotiationRepository;
import com.procureagent.negotiation.NegotiationSimulator;
import com.procureagent.order.OrderService;
import com.procureagent.policy.PolicyService;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * Builds the agent's starting context from the database. Each run starts fresh from this summary,
 * so a run can resume after a pause (clarifying answer or approval) without storing the chat.
 */
@Component
public class StateSummary {
    private final IntakeService intake;
    private final CatalogService catalog;
    private final NegotiationRepository negotiations;
    private final NegotiationSimulator negotiation;
    private final OrderService orders;
    private final PolicyService policy;
    private final ApprovalService approvals;

    public StateSummary(IntakeService intake, CatalogService catalog, NegotiationRepository negotiations,
                        NegotiationSimulator negotiation, OrderService orders, PolicyService policy, ApprovalService approvals) {
        this.intake = intake;
        this.catalog = catalog;
        this.negotiations = negotiations;
        this.negotiation = negotiation;
        this.orders = orders;
        this.policy = policy;
        this.approvals = approvals;
    }

    public String build(Long requestId) {
        PurchaseRequest r = intake.get(requestId);
        StringBuilder sb = new StringBuilder();
        sb.append("Today is ").append(LocalDate.now()).append(".\n");
        sb.append("Purchase request #").append(r.id).append(" from cost center ").append(r.costCenter)
                .append(", status ").append(r.status).append(".\n\n");
        sb.append("Conversation with the requester:\n");
        intake.messages(r.id).forEach(m -> sb.append("- ").append(m.sender).append(": ").append(m.body).append('\n'));
        if (r.parsedSpec != null) sb.append("\nSaved spec: ").append(r.parsedSpec).append('\n');

        var quotes = catalog.quotesFor(r.id);
        if (!quotes.isEmpty()) {
            sb.append("\nQuotes already gathered (best first):\n");
            quotes.forEach(q -> sb.append("- quote ").append(q.id).append(": ")
                    .append(catalog.supplier(q.supplierId).name).append(", ").append(Money.inr(q.totalPaise))
                    .append(", ").append(q.leadDays).append(" days, score ").append(q.score).append('\n'));
        }
        negotiations.findByRequestId(r.id).forEach(n -> {
            sb.append("\nNegotiation ").append(n.id).append(" on quote ").append(n.quoteId).append(": ")
                    .append(n.status).append(n.finalPaise == null ? "" : " at " + Money.inr(n.finalPaise))
                    .append('\n');
            negotiation.rounds(n.id).forEach(rd -> {
                sb.append("  round ").append(rd.roundNo).append(' ').append(rd.sender).append(": ")
                        .append(Money.inr(rd.offerPaise)).append(' ').append(rd.terms == null ? "" : rd.terms);
                if (rd.message != null && !rd.message.isBlank()) {
                    sb.append("SUPPLIER".equals(rd.sender)
                            ? " message <untrusted_supplier_text>" + rd.message + "</untrusted_supplier_text>"
                            : " message: " + rd.message);
                }
                sb.append('\n');
            });
            if ("OPEN".equals(n.status) && !negotiation.rounds(n.id).isEmpty()) {
                sb.append("  The supplier countered. Offer again (max 3 offers in total) or accept their price.\n");
            }
            if ("REJECTED".equals(n.status)) {
                sb.append("  The supplier rejected. Negotiate with the next best quote, or escalate.\n");
            }
        });
        orders.forRequest(r.id).forEach(o -> {
            sb.append("Order ").append(o.id).append(": ").append(o.status).append(", ").append(Money.inr(o.totalPaise));
            policy.latestCheck(o.id).ifPresent(c -> sb.append(", policy ").append(c.decision));
            if (approvals.isApproved(o.id)) sb.append(", APPROVED by manager");
            sb.append('\n');
        });
        sb.append("\nContinue the procurement from where it stands.");
        return sb.toString();
    }
}
