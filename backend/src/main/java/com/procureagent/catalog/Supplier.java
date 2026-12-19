package com.procureagent.catalog;

import com.procureagent.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;

@Entity
@Table(name = "supplier")
public class Supplier extends BaseEntity {
    public String name;
    public BigDecimal rating;
    @Column(name = "avg_lead_days")
    public int avgLeadDays;
    @Column(name = "is_approved")
    public boolean approved;
    @Column(name = "kyc_done")
    public boolean kycDone;
    /** CHEAP_SLOW, FAST_PRICEY, BEST_RATED or NEW_VENDOR. Drives the negotiation simulator. */
    public String personality;
    @Column(name = "payment_terms")
    public String paymentTerms;
    @Column(name = "contact_email")
    public String contactEmail;
}
