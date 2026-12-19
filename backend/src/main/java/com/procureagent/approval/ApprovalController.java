package com.procureagent.approval;

import com.procureagent.auth.Role;
import com.procureagent.auth.CurrentUser;
import com.procureagent.auth.Auth;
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

    /** approverId is optional: the signed-in manager decides. */
    public record Decision(Long approverId, @Pattern(regexp = "APPROVE|REJECT") String decision,
                           String comment) {}

    /** The directory of users, for managers and finance. */
    @GetMapping("/users")
    public List<AppUser> users() {
        return approvals.users();
    }

    @GetMapping("/approvals")
    public List<ApprovalTask> list(@RequestParam(required = false) String status) {
        CurrentUser me = Auth.current();
        List<ApprovalTask> all = approvals.list(status);
        return me.is(Role.FINANCE) ? all : all.stream().filter(t -> me.id().equals(t.approverId)).toList();
    }

    @PostMapping("/approvals/{id}/decision")
    public ApprovalTask decide(@PathVariable Long id, @Valid @RequestBody Decision body) {
        return approvals.decide(id, Auth.current().id(), "APPROVE".equals(body.decision()), body.comment());
    }
}
