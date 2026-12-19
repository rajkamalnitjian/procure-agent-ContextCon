package com.procureagent.escalation;

import com.procureagent.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "escalation_ticket")
public class EscalationTicket extends BaseEntity {
    @Column(name = "request_id")
    public Long requestId;
    @Column(name = "reason_code")
    public String reasonCode;
    public String brief;
    @Column(name = "suggested_action")
    public String suggestedAction;
    /** OPEN or RESOLVED. */
    public String status;
    @Column(name = "assignee_id")
    public Long assigneeId;

    /** RESUME (sent back to the agent with guidance), CANCEL (request cancelled) or CLOSE (handled outside). */
    public String resolution;
    @Column(name = "resolution_note")
    public String resolutionNote;
    @Column(name = "resolved_by")
    public String resolvedBy;
    @Column(name = "resolved_at")
    public java.time.Instant resolvedAt;
}
