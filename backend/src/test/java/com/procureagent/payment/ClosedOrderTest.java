package com.procureagent.payment;

import com.procureagent.order.PurchaseOrder;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ClosedOrderTest {

    private static PurchaseOrder order(String status) {
        PurchaseOrder o = new PurchaseOrder();
        o.id = 7L;
        o.status = status;
        return o;
    }

    @Test
    void payableOrdersAreOpen() {
        assertThat(PaymentService.closedReason(order("DRAFT"))).isNull();
        assertThat(PaymentService.closedReason(order("APPROVED"))).isNull();
    }

    @Test
    void paidAndCancelledOrdersCanNeverBeChargedAgain() {
        assertThat(PaymentService.closedReason(order("PAID"))).isEqualTo("order 7 is already paid");
        assertThat(PaymentService.closedReason(order("SHIPPED"))).contains("already paid");
        assertThat(PaymentService.closedReason(order("DELIVERED"))).contains("already paid");
        assertThat(PaymentService.closedReason(order("CANCELLED"))).isEqualTo("order 7 was cancelled");
    }
}
