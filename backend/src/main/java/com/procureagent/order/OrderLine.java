package com.procureagent.order;

import com.procureagent.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "order_line")
public class OrderLine extends BaseEntity {
    @Column(name = "order_id")
    public Long orderId;
    @Column(name = "product_id")
    public Long productId;
    public int qty;
    @Column(name = "unit_price_paise")
    public long unitPricePaise;
}
