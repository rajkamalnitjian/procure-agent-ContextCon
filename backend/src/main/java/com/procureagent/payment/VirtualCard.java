package com.procureagent.payment;

import com.procureagent.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "virtual_card")
public class VirtualCard extends BaseEntity {
    @Column(name = "order_id")
    public Long orderId;
    public String last4;
    @Column(name = "cap_paise")
    public long capPaise;
    @Column(name = "spent_paise")
    public long spentPaise;
    /** ACTIVE, USED or CANCELLED. */
    public String status;
    @Column(name = "single_use")
    public boolean singleUse;
}
