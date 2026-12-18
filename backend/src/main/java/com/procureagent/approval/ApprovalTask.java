package com.procureagent.approval;

import com.procureagent.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "approval_task")
public class ApprovalTask extends BaseEntity {
    @Column(name = "order_id")
    public Long orderId;
    @Column(name = "approver_id")
    public Long approverId;
    /** PENDING, APPROVED or REJECTED. */
    public String status;
    public String comment;
    @Column(name = "decided_at")
    public Instant decidedAt;
}
