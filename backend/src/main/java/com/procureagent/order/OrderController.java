package com.procureagent.order;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {
    private final OrderService orders;

    public OrderController(OrderService orders) {
        this.orders = orders;
    }

    @GetMapping
    public List<PurchaseOrder> list() {
        return orders.list();
    }

    @GetMapping("/{id}")
    public OrderService.OrderView get(@PathVariable Long id) {
        return orders.view(id);
    }
}
