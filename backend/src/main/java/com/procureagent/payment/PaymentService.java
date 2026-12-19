package com.procureagent.payment;

import com.procureagent.approval.ApprovalService;
import com.procureagent.audit.AuditService;
import com.procureagent.common.Money;
import com.procureagent.common.NotFoundException;
import com.procureagent.common.PolicyViolationException;
import com.procureagent.intake.IntakeService;
import com.procureagent.order.OrderService;
import com.procureagent.order.PurchaseOrder;
import com.procureagent.policy.PolicyCheck;
import com.procureagent.policy.PolicyDecision.Outcome;
import com.procureagent.policy.PolicyService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.List;
import java.util.Map;

/**
 * Mock payment rail. Issues single-use virtual cards capped at the approved amount and
 * refuses any card that policy has not allowed. The cap is the last line of defence:
 * even a tricked agent cannot charge more than was approved.
 */
@Service
public class PaymentService {
    /** Allowance over the order total for tax rounding. */
    static final double CAP_TOLERANCE = 0.02;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final VirtualCardRepository cards;
    private final PaymentRepository payments;
    private final LedgerEntryRepository ledger;
    private final OrderService orders;
    private final PolicyService policy;
    private final ApprovalService approvals;
    private final IntakeService intake;
    private final AuditService audit;

    public PaymentService(VirtualCardRepository cards, PaymentRepository payments, LedgerEntryRepository ledger,
                          OrderService orders, PolicyService policy, ApprovalService approvals,
                          IntakeService intake, AuditService audit) {
        this.cards = cards;
        this.payments = payments;
        this.ledger = ledger;
        this.orders = orders;
        this.policy = policy;
        this.approvals = approvals;
        this.intake = intake;
        this.audit = audit;
    }

    public static long maxCap(long orderTotalPaise) {
        return Math.round(orderTotalPaise * (1 + CAP_TOLERANCE));
    }

    /** Issues a card only if the latest policy check passed, or needed approval and was approved. */
    @Transactional
    public VirtualCard issueCard(Long orderId, long capPaise) {
        PurchaseOrder order = orders.get(orderId);
        // Checked before anything else: a paid order must never get a second card (and a second reservation).
        String closed = closedReason(order);
        if (closed != null) throw refuse(order, closed);
        for (VirtualCard existing : cards.findByOrderId(orderId)) {
            if ("ACTIVE".equals(existing.status)) return existing; // idempotent retry
        }
        PolicyCheck check = policy.latestCheck(orderId)
                .orElseThrow(() -> refuse(order, "no policy check on record for this order"));
        boolean allowed = check.decision == Outcome.PASS
                || (check.decision == Outcome.NEEDS_APPROVAL && approvals.isApproved(orderId));
        if (!allowed) {
            throw refuse(order, check.decision == Outcome.BLOCK ? "policy blocked this order"
                    : "manager approval is still missing");
        }
        if (capPaise > maxCap(order.totalPaise)) {
            throw refuse(order, "requested cap " + Money.inr(capPaise) + " is above the approved "
                    + Money.inr(order.totalPaise) + " plus 2%");
        }

        String costCenter = intake.get(order.requestId).costCenter;
        policy.reserve(costCenter, capPaise);

        VirtualCard c = new VirtualCard();
        c.orderId = orderId;
        c.last4 = String.format("%04d", RANDOM.nextInt(10_000));
        c.capPaise = capPaise;
        c.status = "ACTIVE";
        c.singleUse = true;
        c = cards.save(c);
        audit.record(order.requestId, "SYSTEM", "CARD_ISSUED", "Single-use card ending " + c.last4
                + " issued with a hard cap of " + Money.inr(capPaise), null, Map.of("cardId", c.id));
        return c;
    }

    /** Charges a card. Repeating a call with the same idempotency key returns the first result. */
    @Transactional
    public Payment charge(Long cardId, long amountPaise, String idempotencyKey) {
        var previous = payments.findByIdempotencyKey(idempotencyKey);
        if (previous.isPresent()) return previous.get();

        VirtualCard card = cards.lockById(cardId).orElseThrow(() -> new NotFoundException("Card", cardId));
        PurchaseOrder order = orders.get(card.orderId);

        Payment p = new Payment();
        p.cardId = card.id;
        p.orderId = card.orderId;
        p.amountPaise = amountPaise;
        p.idempotencyKey = idempotencyKey;

        String decline = null;
        String closed = closedReason(order);
        if (!"ACTIVE".equals(card.status)) decline = "card is " + card.status.toLowerCase();
        else if (closed != null) {
            // A live card on a closed order is spare. Cancel it and give its reservation back to the budget.
            decline = closed;
            card.status = "CANCELLED";
            cards.save(card);
            policy.release(intake.get(order.requestId).costCenter, card.capPaise - card.spentPaise);
        } else if (amountPaise > card.capPaise - card.spentPaise) decline = "amount " + Money.inr(amountPaise)
                + " is over the card cap of " + Money.inr(card.capPaise - card.spentPaise);

        if (decline != null) {
            p.status = "DECLINED";
            p.declineReason = decline;
            p = payments.save(p);
            audit.record(order.requestId, "SYSTEM", "PAYMENT_DECLINED", "Card ending " + card.last4
                    + " declined", decline, Map.of("paymentId", p.id));
            return p;
        }

        p.status = "CAPTURED";
        p = payments.save(p);
        card.spentPaise += amountPaise;
        if (card.singleUse) card.status = "USED";
        cards.save(card);

        String costCenter = intake.get(order.requestId).costCenter;
        ledger.save(entry(p.id, "expense:" + costCenter, amountPaise, 0));
        ledger.save(entry(p.id, "card-clearing", 0, amountPaise));
        policy.commit(costCenter, card.capPaise, amountPaise);

        audit.record(order.requestId, "SYSTEM", "PAYMENT_CAPTURED", "Paid " + Money.inr(amountPaise)
                + " on card ending " + card.last4, null, Map.of("paymentId", p.id));
        orders.markPaid(order.id);
        return p;
    }

    public List<LedgerEntry> ledger() {
        return ledger.findAllByOrderByIdDesc();
    }

    private static LedgerEntry entry(Long paymentId, String account, long debit, long credit) {
        LedgerEntry e = new LedgerEntry();
        e.paymentId = paymentId;
        e.account = account;
        e.debitPaise = debit;
        e.creditPaise = credit;
        return e;
    }

    /** Why no money may move for this order any more, or null while it is still payable. */
    static String closedReason(PurchaseOrder order) {
        if (OrderService.PAID_STATUSES.contains(order.status)) return "order " + order.id + " is already paid";
        if ("CANCELLED".equals(order.status)) return "order " + order.id + " was cancelled";
        return null;
    }

    private PolicyViolationException refuse(PurchaseOrder order, String why) {
        audit.record(order.requestId, "SYSTEM", "CARD_REFUSED", "Payment refused for order " + order.id, why,
                Map.of("orderId", order.id));
        return new PolicyViolationException("Payment refused: " + why);
    }
}
