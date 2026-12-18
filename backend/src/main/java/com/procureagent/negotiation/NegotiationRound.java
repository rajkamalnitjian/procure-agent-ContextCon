package com.procureagent.negotiation;

import com.procureagent.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "negotiation_round")
public class NegotiationRound extends BaseEntity {
    @Column(name = "negotiation_id")
    public Long negotiationId;
    @Column(name = "round_no")
    public int roundNo;
    /** AGENT or SUPPLIER. */
    public String sender;
    @Column(name = "offer_paise")
    public long offerPaise;
    @Column(columnDefinition = "json")
    public String terms;
    public String message;
}
