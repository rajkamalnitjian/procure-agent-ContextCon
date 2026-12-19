package com.procureagent.catalog;

import com.procureagent.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "quote")
public class Quote extends BaseEntity {
    @Column(name = "request_id")
    public Long requestId;
    @Column(name = "supplier_id")
    public Long supplierId;
    @Column(name = "product_id")
    public Long productId;
    public int qty;
    @Column(name = "total_paise")
    public long totalPaise;
    @Column(name = "lead_days")
    public int leadDays;
    @Column(name = "warranty_months")
    public int warrantyMonths;
    public BigDecimal score;
    @Column(name = "score_breakdown", columnDefinition = "json")
    public String scoreBreakdown;
    @Column(name = "is_winner")
    public boolean winner;
    public String reason;
    /** True once a later get_quotes call replaced this quote. Superseded quotes cannot be bought. */
    public boolean superseded;
}
