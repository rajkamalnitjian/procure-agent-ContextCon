package com.procureagent.order;

import com.procureagent.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "purchase_order")
public class PurchaseOrder extends BaseEntity {
    @Column(name = "request_id")
    public Long requestId;
    @Column(name = "supplier_id")
    public Long supplierId;
    @Column(name = "total_paise")
    public long totalPaise;
    /** DRAFT, APPROVAL_PENDING, APPROVED, PAID, SHIPPED, DELIVERED, CANCELLED, ESCALATED. */
    public String status;
    @Column(name = "po_number")
    public String poNumber;
}
