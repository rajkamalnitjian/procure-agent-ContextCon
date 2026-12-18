package com.procureagent.audit;

import com.procureagent.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "decision_event")
public class DecisionEvent extends BaseEntity {
    @Column(name = "request_id")
    public Long requestId;
    /** AGENT, POLICY, USER or SYSTEM. */
    public String actor;
    public String type;
    public String summary;
    public String reason;
    @Column(columnDefinition = "json")
    public String payload;
}
