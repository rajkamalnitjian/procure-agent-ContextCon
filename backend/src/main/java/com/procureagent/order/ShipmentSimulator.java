package com.procureagent.order;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/** Fakes carrier updates so the demo shows an order moving to delivered within a couple of minutes. */
@Component
public class ShipmentSimulator {
    private final PurchaseOrderRepository orders;
    private final OrderService orderService;
    private final boolean enabled;

    public ShipmentSimulator(PurchaseOrderRepository orders, OrderService orderService,
                             @Value("${procure.shipments.simulate:true}") boolean enabled) {
        this.orders = orders;
        this.orderService = orderService;
        this.enabled = enabled;
    }

    @Scheduled(fixedDelayString = "${procure.shipments.step-ms:20000}")
    public void tick() {
        if (!enabled) return;
        for (PurchaseOrder o : orders.findByStatusIn(List.of("PAID", "SHIPPED"))) {
            orderService.advanceShipment(o);
        }
    }
}
