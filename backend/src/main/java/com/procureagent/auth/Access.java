package com.procureagent.auth;

import com.procureagent.intake.IntakeService;
import com.procureagent.intake.PurchaseRequest;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.function.Function;

/** Who can see which purchase request. Everything tied to a request (orders, runs, escalations) follows it. */
@Component
public class Access {
    private final IntakeService intake;

    public Access(IntakeService intake) {
        this.intake = intake;
    }

    /** Finance sees all; managers see their cost center; requesters see their own; suppliers see none. */
    public static boolean canSee(CurrentUser u, PurchaseRequest r) {
        return switch (u.role()) {
            case FINANCE -> true;
            case MANAGER -> r.costCenter != null && r.costCenter.equals(u.costCenter());
            case REQUESTER -> u.id().equals(r.requesterId);
            case SUPPLIER -> false;
        };
    }

    public boolean canSeeRequest(CurrentUser u, Long requestId) {
        return requestId != null && canSee(u, intake.get(requestId));
    }

    /** Keeps the items whose request the user can see. */
    public <T> List<T> visible(CurrentUser u, List<T> items, Function<T, Long> requestId) {
        if (u.is(Role.FINANCE)) return items;
        return items.stream().filter(i -> canSeeRequest(u, requestId.apply(i))).toList();
    }
}
