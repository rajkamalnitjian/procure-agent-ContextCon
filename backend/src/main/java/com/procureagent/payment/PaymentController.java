package com.procureagent.payment;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {
    private final PaymentService payments;

    public PaymentController(PaymentService payments) {
        this.payments = payments;
    }

    public record CardRequest(@NotNull Long orderId, @Positive long capPaise) {}

    public record ChargeRequest(@NotNull Long cardId, @Positive long amountPaise) {}

    @PostMapping("/cards")
    public VirtualCard issue(@Valid @RequestBody CardRequest body) {
        return payments.issueCard(body.orderId(), body.capPaise());
    }

    @PostMapping("/charges")
    public Payment charge(@RequestHeader("Idempotency-Key") String key, @Valid @RequestBody ChargeRequest body) {
        return payments.charge(body.cardId(), body.amountPaise(), key);
    }

    @GetMapping("/ledger")
    public List<LedgerEntry> ledger() {
        return payments.ledger();
    }
}
