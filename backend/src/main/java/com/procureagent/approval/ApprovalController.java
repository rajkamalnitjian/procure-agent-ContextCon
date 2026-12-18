package com.procureagent.approval;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class ApprovalController {
    private final ApprovalService approvals;

    public ApprovalController(ApprovalService approvals) {
        this.approvals = approvals;
    }

    public record Decision(@NotNull Long approverId, @Pattern(regexp = "APPROVE|REJECT") String decision,
                           String comment) {}

    /** For the demo's user switcher. */
    @GetMapping("/users")
    public List<AppUser> users() {
        return approvals.users();
    }

    @GetMapping("/approvals")
    public List<ApprovalTask> list(@RequestParam(required = false) String status) {
        return approvals.list(status);
    }

    @PostMapping("/approvals/{id}/decision")
    public ApprovalTask decide(@PathVariable Long id, @Valid @RequestBody Decision body) {
        return approvals.decide(id, body.approverId(), "APPROVE".equals(body.decision()), body.comment());
    }
}
