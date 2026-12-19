package com.procureagent.order;

import com.procureagent.auth.Auth;
import com.procureagent.auth.Access;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {
    private final OrderService orders;
    private final Access access;

    public OrderController(OrderService orders, Access access) {
        this.orders = orders;
        this.access = access;
    }

    @GetMapping
    public List<PurchaseOrder> list() {
        return access.visible(Auth.current(), orders.list(), o -> o.requestId);
    }

    @GetMapping("/{id}")
    public OrderService.OrderView get(@PathVariable Long id) {
        return orders.view(id);
    }
}
