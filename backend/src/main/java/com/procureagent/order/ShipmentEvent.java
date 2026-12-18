package com.procureagent.order;

import com.procureagent.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "shipment_event")
public class ShipmentEvent extends BaseEntity {
    @Column(name = "order_id")
    public Long orderId;
    /** CONFIRMED, PACKED, IN_TRANSIT, OUT_FOR_DELIVERY, DELIVERED. */
    public String status;
    public String location;
    public LocalDate eta;
    @Column(name = "occurred_at")
    public Instant occurredAt;
}
