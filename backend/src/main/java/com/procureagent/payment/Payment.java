package com.procureagent.payment;

import com.procureagent.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "payment")
public class Payment extends BaseEntity {
    @Column(name = "card_id")
    public Long cardId;
    @Column(name = "order_id")
    public Long orderId;
    @Column(name = "amount_paise")
    public long amountPaise;
    /** AUTHORIZED, CAPTURED or DECLINED. */
    public String status;
    @Column(name = "decline_reason")
    public String declineReason;
    @Column(name = "idempotency_key")
    public String idempotencyKey;
}
