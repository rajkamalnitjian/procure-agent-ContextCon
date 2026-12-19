package com.procureagent.auth;

import com.procureagent.agent.AgentRunRepository;
import com.procureagent.approval.AppUserRepository;
import com.procureagent.approval.ApprovalTaskRepository;
import com.procureagent.common.Json;
import com.procureagent.intake.IntakeService;
import com.procureagent.negotiation.Negotiation;
import com.procureagent.negotiation.NegotiationRepository;
import com.procureagent.order.PurchaseOrderRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Demo sign-in and access control. The UI sends the chosen user as the X-User-Id header (or a userId query
 * parameter, for the event stream). Each API call is checked against {@link AccessRules}, then against the
 * object it touches: whose request, which supplier, which approver.
 */
@Component
public class AuthInterceptor implements HandlerInterceptor {
    private static final Pattern REQUEST = Pattern.compile("/api/v1/requests/(\\d+)(/.*)?");
    private static final Pattern ORDER = Pattern.compile("/api/v1/orders/(\\d+)");
    private static final Pattern RUN = Pattern.compile("/api/v1/runs/(\\d+)/steps");
    private static final Pattern NEGOTIATION = Pattern.compile("/api/v1/negotiations/(\\d+)(/supplier-reply)?");
    private static final Pattern APPROVAL = Pattern.compile("/api/v1/approvals/(\\d+)/decision");

    private final AppUserRepository users;
    private final Access access;
    private final IntakeService intake;
    private final PurchaseOrderRepository orders;
    private final AgentRunRepository runs;
    private final NegotiationRepository negotiations;
    private final ApprovalTaskRepository approvals;

    public AuthInterceptor(AppUserRepository users, Access access, IntakeService intake,
                           PurchaseOrderRepository orders, AgentRunRepository runs,
                           NegotiationRepository negotiations, ApprovalTaskRepository approvals) {
        this.users = users;
        this.access = access;
        this.intake = intake;
        this.orders = orders;
        this.runs = runs;
        this.negotiations = negotiations;
        this.approvals = approvals;
    }

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) throws IOException {
        String method = req.getMethod();
        String path = req.getRequestURI();
        if ("OPTIONS".equals(method) || !path.startsWith("/api/")) return true;
        if ("GET".equals(method) && "/api/v1/users".equals(path)) return true; // the sign-in list

        CurrentUser user = resolve(req);
        if (user == null) return deny(res, 401, "Sign in: pick a user (X-User-Id header)");

        Set<Role> roles = AccessRules.allowed(method, path).orElse(null);
        if (roles == null || !roles.contains(user.role())) {
            return deny(res, 403, user.role() + " users can't " + method + " " + path);
        }
        String why = objectCheck(user, method, path);
        if (why != null) return deny(res, 403, why);

        req.setAttribute(Auth.ATTR, user);
        return true;
    }

    private CurrentUser resolve(HttpServletRequest req) {
        String raw = req.getHeader("X-User-Id");
        if (raw == null || raw.isBlank()) raw = req.getParameter("userId");
        if (raw == null || !raw.matches("\\d+")) return null;
        return users.findById(Long.parseLong(raw)).map(CurrentUser::of).orElse(null);
    }

    /** Returns why the user may not touch this object, or null if they may. Missing objects fall through to 404. */
    private String objectCheck(CurrentUser u, String method, String path) {
        Matcher m;
        if ((m = REQUEST.matcher(path)).matches()) {
            Long id = Long.parseLong(m.group(1));
            if (!exists(() -> intake.get(id))) return null;
            if (!access.canSeeRequest(u, id)) return "This request belongs to someone else";
            if ("POST".equals(method) && "/messages".equals(m.group(2))
                    && !u.id().equals(intake.get(id).requesterId)) {
                return "Only the requester can answer the agent";
            }
            return null;
        }
        if ((m = ORDER.matcher(path)).matches()) {
            return orders.findById(Long.parseLong(m.group(1)))
                    .filter(o -> !access.canSeeRequest(u, o.requestId))
                    .map(o -> "This order belongs to someone else").orElse(null);
        }
        if ((m = RUN.matcher(path)).matches()) {
            return runs.findById(Long.parseLong(m.group(1)))
                    .filter(r -> !access.canSeeRequest(u, r.requestId))
                    .map(r -> "This run belongs to someone else").orElse(null);
        }
        if ((m = NEGOTIATION.matcher(path)).matches()) {
            Negotiation n = negotiations.findById(Long.parseLong(m.group(1))).orElse(null);
            if (n == null) return null;
            if (u.is(Role.SUPPLIER)) {
                return n.supplierId.equals(u.supplierId()) ? null : "This negotiation is with another supplier";
            }
            return access.canSeeRequest(u, n.requestId) ? null : "This negotiation belongs to someone else";
        }
        if ((m = APPROVAL.matcher(path)).matches()) {
            return approvals.findById(Long.parseLong(m.group(1)))
                    .filter(t -> !u.id().equals(t.approverId))
                    .map(t -> "Only the assigned approver can decide").orElse(null);
        }
        return null;
    }

    private static boolean exists(Runnable lookup) {
        try {
            lookup.run();
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static boolean deny(HttpServletResponse res, int status, String message) throws IOException {
        res.setStatus(status);
        res.setContentType("application/json");
        res.getWriter().write(Json.write(Map.of("status", status, "error", message)));
        return false;
    }
}
