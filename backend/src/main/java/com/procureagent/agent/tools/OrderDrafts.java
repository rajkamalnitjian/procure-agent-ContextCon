package com.procureagent.agent.tools;

import com.procureagent.catalog.CatalogService;
import com.procureagent.catalog.Supplier;
import com.procureagent.intake.IntakeService;
import com.procureagent.intake.PurchaseRequest;
import com.procureagent.order.OrderService;
import com.procureagent.order.PurchaseOrder;
import com.procureagent.policy.DraftOrder;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.stream.Collectors;

/** Builds the policy engine's view of an order from order, request and supplier data. */
@Component
public class OrderDrafts {
    private final OrderService orders;
    private final IntakeService intake;
    private final CatalogService catalog;

    public OrderDrafts(OrderService orders, IntakeService intake, CatalogService catalog) {
        this.orders = orders;
        this.intake = intake;
        this.catalog = catalog;
    }

    public DraftOrder of(Long orderId) {
        PurchaseOrder o = orders.get(orderId);
        PurchaseRequest r = intake.get(o.requestId);
        Supplier s = catalog.supplier(o.supplierId);
        Set<String> categories = orders.lines(o.id).stream()
                .map(l -> catalog.product(l.productId).category).collect(Collectors.toSet());
        return new DraftOrder(r.id, o.id, r.costCenter, s.name, s.approved, s.kycDone, s.paymentTerms,
                o.totalPaise, r.budgetPaise, categories, catalog.approvedSuppliersQuoted(r.id));
    }
}
