package com.procureagent.escalation;

import com.procureagent.auth.Auth;
import com.procureagent.auth.Access;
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
    private final Access access;

    public EscalationController(EscalationService escalations, Access access) {
        this.escalations = escalations;
        this.access = access;
    }

    public record Resolve(String note) {}

    @GetMapping
    public List<EscalationTicket> list() {
        return access.visible(Auth.current(), escalations.list(), t -> t.requestId);
    }

    @PostMapping("/{id}/resolve")
    public EscalationTicket resolve(@PathVariable Long id, @RequestBody(required = false) Resolve body) {
        return escalations.resolve(id, body == null ? null : body.note());
    }
}
