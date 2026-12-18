package com.procureagent.policy;

import com.procureagent.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "policy_rule")
public class PolicyRule extends BaseEntity {
    public String code;
    public String description;
    @Column(name = "rule_type")
    public String ruleType;
    @Column(columnDefinition = "json")
    public String params;
    /** NEEDS_APPROVAL or BLOCK. */
    @Column(name = "outcome_on_fail")
    public String outcomeOnFail;
    public boolean active;
}
