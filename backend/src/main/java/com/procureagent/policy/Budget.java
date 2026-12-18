package com.procureagent.policy;

import com.procureagent.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "budget")
public class Budget extends BaseEntity {
    @Column(name = "cost_center")
    public String costCenter;
    /** YYYY-MM. */
    public String period;
    @Column(name = "limit_paise")
    public long limitPaise;
    @Column(name = "spent_paise")
    public long spentPaise;
    @Column(name = "reserved_paise")
    public long reservedPaise;

    public long remainingPaise() {
        return limitPaise - spentPaise - reservedPaise;
    }
}
