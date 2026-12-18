package com.procureagent.policy;

import com.procureagent.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

@Entity
@Table(name = "policy_check")
public class PolicyCheck extends BaseEntity {
    @Column(name = "order_id")
    public Long orderId;
    @Enumerated(EnumType.STRING)
    public PolicyDecision.Outcome decision;
    @Column(columnDefinition = "json")
    public String results;
}
