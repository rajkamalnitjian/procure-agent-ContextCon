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

    /** CATALOG for the seeded vendors, CRUSTDATA for real companies found and verified through Crustdata. */
    public String source = "CATALOG";
    public String domain;
    @Column(name = "linkedin_url")
    public String linkedinUrl;
    @Column(name = "year_founded")
    public Integer yearFounded;
    public Integer headcount;
    public String headquarters;
    public String description;
    @Column(name = "crustdata_company_id")
    public Long crustdataCompanyId;
    @Column(name = "verification_note")
    public String verificationNote;
    @Column(name = "verified_at")
    public java.time.Instant verifiedAt;
}
