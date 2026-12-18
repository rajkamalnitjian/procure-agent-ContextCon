package com.procureagent.intake;

import com.procureagent.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "request_message")
public class RequestMessage extends BaseEntity {
    @Column(name = "request_id")
    public Long requestId;
    /** AGENT or USER. */
    public String sender;
    public String body;
}
