package com.procureagent.agent;

import com.procureagent.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "agent_step")
public class AgentStep extends BaseEntity {
    @Column(name = "run_id")
    public Long runId;
    public int seq;
    @Column(name = "tool_name")
    public String toolName;
    @Column(name = "tool_input", columnDefinition = "json")
    public String toolInput;
    @Column(name = "tool_output", columnDefinition = "json")
    public String toolOutput;
    public String reason;
}
