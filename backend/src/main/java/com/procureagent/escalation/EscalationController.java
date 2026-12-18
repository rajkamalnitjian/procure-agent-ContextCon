package com.procureagent.escalation;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/escalations")
public class EscalationController {
    private final EscalationService escalations;

    public EscalationController(EscalationService escalations) {
        this.escalations = escalations;
    }

    public record Resolve(String note) {}

    @GetMapping
    public List<EscalationTicket> list() {
        return escalations.list();
    }

    @PostMapping("/{id}/resolve")
    public EscalationTicket resolve(@PathVariable Long id, @RequestBody(required = false) Resolve body) {
        return escalations.resolve(id, body == null ? null : body.note());
    }
}
