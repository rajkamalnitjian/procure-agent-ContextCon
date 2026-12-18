package com.procureagent.agent.tools;

import com.procureagent.agent.AgentTool;
import com.procureagent.agent.Inputs;
import com.procureagent.agent.ToolContext;
import com.procureagent.agent.ToolResult;
import com.procureagent.order.OrderService;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class TrackOrderTool implements AgentTool {
    private final OrderService orders;

    public TrackOrderTool(OrderService orders) {
        this.orders = orders;
    }

    @Override
    public String name() {
        return "track_order";
    }

    @Override
    public String description() {
        return "Get an order's status and shipment events.";
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of("order_id", Inputs.prop("integer", "Order to track"));
    }

    @Override
    public List<String> required() {
        return List.of("order_id");
    }

    @Override
    public ToolResult execute(ToolContext ctx, Map<String, Object> in) {
        var view = orders.view(Inputs.lng(in, "order_id"));
        if (!view.order().requestId.equals(ctx.requestId())) return ToolResult.error("Wrong request");
        var events = view.shipments().stream().map(e -> e.status + " at " + e.location).toList();
        return ToolResult.ok("Order is " + view.order().status, Map.of(
                "status", view.order().status, "poNumber", String.valueOf(view.order().poNumber),
                "shipments", events));
    }
}
