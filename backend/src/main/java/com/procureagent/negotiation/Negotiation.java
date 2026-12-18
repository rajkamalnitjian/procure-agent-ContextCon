package com.procureagent.negotiation;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.procureagent.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "negotiation")
public class Negotiation extends BaseEntity {
    @Column(name = "request_id")
    public Long requestId;
    @Column(name = "supplier_id")
    public Long supplierId;
    @Column(name = "quote_id")
    public Long quoteId;
    /** OPEN, AGREED or FAILED. */
    public String status;
    @Column(name = "start_paise")
    public long startPaise;
    @Column(name = "final_paise")
    public Long finalPaise;
    /** The supplier's hidden walk-away price. Never sent to the agent or the UI. */
    @JsonIgnore
    @Column(name = "floor_paise")
    public long floorPaise;
}
