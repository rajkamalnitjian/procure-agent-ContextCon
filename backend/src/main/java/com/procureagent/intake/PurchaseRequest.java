package com.procureagent.intake;

import com.procureagent.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.LocalDate;

@Entity
@Table(name = "purchase_request")
public class PurchaseRequest extends BaseEntity {
    @Column(name = "requester_id")
    public Long requesterId;
    @Column(name = "raw_text")
    public String rawText;
    /** Structured spec produced by the agent's parse_request tool. */
    @Column(name = "parsed_spec", columnDefinition = "json")
    public String parsedSpec;
    @Column(name = "budget_paise")
    public Long budgetPaise;
    @Column(name = "needed_by")
    public LocalDate neededBy;
    @Column(name = "cost_center")
    public String costCenter;
    @Enumerated(EnumType.STRING)
    public RequestStatus status;
}
