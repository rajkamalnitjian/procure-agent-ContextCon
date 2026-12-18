package com.procureagent.payment;

import com.procureagent.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "ledger_entry")
public class LedgerEntry extends BaseEntity {
    @Column(name = "payment_id")
    public Long paymentId;
    public String account;
    @Column(name = "debit_paise")
    public long debitPaise;
    @Column(name = "credit_paise")
    public long creditPaise;
}
