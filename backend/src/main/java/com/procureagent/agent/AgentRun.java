package com.procureagent.agent;

import com.procureagent.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "agent_run")
public class AgentRun extends BaseEntity {
    @Column(name = "request_id")
    public Long requestId;
    /** RUNNING, WAITING, DONE or FAILED. */
    public String status;
    public String model;
    @Column(name = "input_tokens")
    public long inputTokens;
    @Column(name = "output_tokens")
    public long outputTokens;
    @Column(name = "started_at")
    public Instant startedAt;
    @Column(name = "ended_at")
    public Instant endedAt;
}
