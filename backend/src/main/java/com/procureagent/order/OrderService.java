package com.procureagent.order;

import com.procureagent.audit.AuditService;
import com.procureagent.catalog.CatalogService;
import com.procureagent.catalog.Product;
import com.procureagent.catalog.Supplier;
import com.procureagent.common.Money;
import com.procureagent.common.NotFoundException;
import com.procureagent.intake.IntakeService;
import com.procureagent.intake.PurchaseRequest;
import com.procureagent.intake.RequestStatus;
import com.procureagent.mail.SupplierMailer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.procureagent.mail.MailTemplates.facts;
import static com.procureagent.mail.MailTemplates.para;
import static com.procureagent.mail.MailTemplates.table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Owns purchase orders, their lines and shipment tracking. */
@Service
public class OrderService {
    private final PurchaseOrderRepository orders;
    private final OrderLineRepository lines;
    private final ShipmentEventRepository shipments;
    private final IntakeService intake;
    private final AuditService audit;
    private final CatalogService catalog;
    private final SupplierMailer mailer;

    public OrderService(PurchaseOrderRepository orders, OrderLineRepository lines, ShipmentEventRepository shipments,
                        IntakeService intake, AuditService audit, CatalogService catalog, SupplierMailer mailer) {
        this.orders = orders;
        this.lines = lines;
        this.shipments = shipments;
        this.intake = intake;
        this.audit = audit;
        this.catalog = catalog;
        this.mailer = mailer;
    }

    /** Order statuses after money has moved. An order in one of these can never be paid again. */
    public static final Set<String> PAID_STATUSES = Set.of("PAID", "SHIPPED", "DELIVERED");

    public record OrderView(PurchaseOrder order, List<OrderLine> lines, List<ShipmentEvent> shipments) {}

    public PurchaseOrder get(Long id) {
        return orders.findById(id).orElseThrow(() -> new NotFoundException("Order", id));
    }

    public OrderView view(Long id) {
        return new OrderView(get(id), lines.findByOrderId(id), shipments.findByOrderIdOrderByIdAsc(id));
    }

    public List<PurchaseOrder> list() {
        return orders.findAllByOrderByIdDesc();
    }

    public List<PurchaseOrder> forRequest(Long requestId) {
        return orders.findByRequestId(requestId);
    }

    /** True once any order for the request has been paid. */
    public boolean hasPaidOrder(Long requestId) {
        return forRequest(requestId).stream().anyMatch(o -> PAID_STATUSES.contains(o.status));
    }

    public List<OrderLine> lines(Long orderId) {
        return lines.findByOrderId(orderId);
    }

    @Transactional
    public PurchaseOrder createDraft(Long requestId, Long supplierId, Long productId, int qty, long totalPaise) {
        PurchaseOrder o = new PurchaseOrder();
        o.requestId = requestId;
        o.supplierId = supplierId;
        o.totalPaise = totalPaise;
        o.status = "DRAFT";
        o = orders.save(o);
        OrderLine l = new OrderLine();
        l.orderId = o.id;
        l.productId = productId;
        l.qty = qty;
        l.unitPricePaise = totalPaise / qty;
        lines.save(l);
        return o;
    }

    @Transactional
    public PurchaseOrder setStatus(Long id, String status) {
        PurchaseOrder o = get(id);
        o.status = status;
        return orders.save(o);
    }

    /** Called by the payment service once a charge is captured. */
    @Transactional
    public PurchaseOrder markPaid(Long id) {
        PurchaseOrder o = get(id);
        o.status = "PAID";
        o.poNumber = String.format("PO-%d-%05d", LocalDate.now().getYear(), o.id);
        orders.save(o);
        addShipment(o, "CONFIRMED", "Supplier warehouse");
        intake.setStatus(o.requestId, RequestStatus.ORDER_PLACED);
        audit.record(o.requestId, "SYSTEM", "ORDER_PLACED", "Order " + o.poNumber + " placed for "
                + Money.inr(o.totalPaise), null, Map.of("orderId", o.id));
        emailPurchaseOrder(o);
        return o;
    }

    /** The purchase order agreement sent to the supplier, and the supplier's acknowledgement. */
    private void emailPurchaseOrder(PurchaseOrder o) {
        if (!mailer.enabled()) return;
        Supplier s = catalog.supplier(o.supplierId);
        PurchaseRequest r = intake.get(o.requestId);
        List<List<String>> rows = new ArrayList<>();
        for (OrderLine l : lines(o.id)) {
            Product p = catalog.product(l.productId);
            rows.add(List.of(p.sku, p.name, String.valueOf(l.qty), Money.inr(l.unitPricePaise),
                    Money.inr(l.unitPricePaise * l.qty)));
        }
        String subject = "[PR-" + o.requestId + "] Purchase Order " + o.poNumber + " - agreement";
        mailer.toSupplier(s.name, s.contactEmail, subject,
                para("Hello " + s.name + " team,\n\nPlease find our purchase order below. It confirms the price "
                        + "agreed in our negotiation. Payment has been made in full.")
                        + facts(List.of(
                        new String[]{"PO number", o.poNumber},
                        new String[]{"Order date", LocalDate.now().toString()},
                        new String[]{"Buyer", "Acme Corp, cost center " + r.costCenter},
                        new String[]{"Supplier", s.name},
                        new String[]{"Deliver by", r.neededBy == null ? "As agreed" : r.neededBy.toString()}))
                        + table(List.of("SKU", "Item", "Qty", "Unit price", "Amount"), rows)
                        + facts(List.of(
                        new String[]{"Order total (incl. agreed discount)", Money.inr(o.totalPaise)},
                        new String[]{"Payment", "Paid by single-use virtual card, capped at this order"}))
                        + "<h3>Terms</h3><ol>"
                        + "<li>Prices are fixed as agreed. No extra charges without a written amendment.</li>"
                        + "<li>Goods must match the item specification; non-conforming items are returned at the "
                        + "supplier's cost.</li>"
                        + "<li>Please confirm dispatch and share tracking against this PO number.</li>"
                        + "<li>Warranty per the supplier's quotation applies from delivery.</li>"
                        + "</ol>"
                        + para("Please reply to acknowledge this order.\n\nRegards,\nAcme Procurement Agent"));
        mailer.fromSupplier(s.name, s.contactEmail, "Re: " + subject,
                para("We acknowledge purchase order " + o.poNumber + " for " + Money.inr(o.totalPaise)
                        + " and confirm receipt of payment. We will share dispatch details shortly.\n\nRegards,\n"
                        + s.name));
    }

    /** Moves an order one step along the simulated shipment route. */
    @Transactional
    public void advanceShipment(PurchaseOrder o) {
        List<ShipmentEvent> history = shipments.findByOrderIdOrderByIdAsc(o.id);
        String last = history.isEmpty() ? "CONFIRMED" : history.get(history.size() - 1).status;
        String next = switch (last) {
            case "CONFIRMED" -> "PACKED";
            case "PACKED" -> "IN_TRANSIT";
            case "IN_TRANSIT" -> "OUT_FOR_DELIVERY";
            case "OUT_FOR_DELIVERY" -> "DELIVERED";
            default -> null;
        };
        if (next == null) return;
        String location = switch (next) {
            case "PACKED" -> "Supplier warehouse";
            case "IN_TRANSIT" -> "Regional hub";
            case "OUT_FOR_DELIVERY" -> "Local delivery center";
            default -> "Company office";
        };
        addShipment(o, next, location);
        if ("IN_TRANSIT".equals(next)) o.status = "SHIPPED";
        if ("DELIVERED".equals(next)) {
            o.status = "DELIVERED";
            intake.setStatus(o.requestId, RequestStatus.DELIVERED);
        }
        orders.save(o);
        audit.record(o.requestId, "SYSTEM", "SHIPMENT_" + next, o.poNumber + ": " + next.toLowerCase()
                .replace('_', ' ') + " (" + location + ")", null, Map.of("orderId", o.id));
    }

    private void addShipment(PurchaseOrder o, String status, String location) {
        ShipmentEvent e = new ShipmentEvent();
        e.orderId = o.id;
        e.status = status;
        e.location = location;
        e.occurredAt = Instant.now();
        shipments.save(e);
    }
}
