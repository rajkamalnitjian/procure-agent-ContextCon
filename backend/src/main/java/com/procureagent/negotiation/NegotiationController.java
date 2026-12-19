package com.procureagent.negotiation;

import com.procureagent.auth.Role;
import com.procureagent.auth.CurrentUser;
import com.procureagent.auth.Auth;
import com.procureagent.auth.Access;
import com.procureagent.negotiation.NegotiationSimulator.NegotiationView;
import com.procureagent.negotiation.NegotiationSimulator.SupplierReply;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Negotiations, and the Supplier Inbox where a person answers the agent's offers. */
@RestController
@RequestMapping("/api/v1/negotiations")
public class NegotiationController {
    private final NegotiationSimulator negotiations;
    private final Access access;

    public NegotiationController(NegotiationSimulator negotiations, Access access) {
        this.negotiations = negotiations;
        this.access = access;
    }

    public record Reply(@NotBlank @Pattern(regexp = "(?i)ACCEPT|COUNTER|REJECT") String decision,
                        Long counterInr, String message) {}

    @GetMapping
    public List<NegotiationView> list(@RequestParam(required = false) Long supplierId,
                                      @RequestParam(required = false) String status) {
        CurrentUser me = Auth.current();
        if (me.is(Role.SUPPLIER)) return negotiations.list(me.supplierId(), status);
        return access.visible(me, negotiations.list(supplierId, status), v -> v.negotiation().requestId);
    }

    @GetMapping("/{id}")
    public NegotiationView get(@PathVariable Long id) {
        return negotiations.view(negotiations.get(id));
    }

    @PostMapping("/{id}/supplier-reply")
    public SupplierReply reply(@PathVariable Long id, @Validated @RequestBody Reply r) {
        return negotiations.supplierReply(id, r.decision(), r.counterInr(), r.message());
    }
}
