package com.procureagent.auth;

import com.procureagent.approval.AppUser;

/** The signed-in user for one HTTP request. */
public record CurrentUser(Long id, String name, Role role, String costCenter, Long supplierId) {

    public static CurrentUser of(AppUser u) {
        return new CurrentUser(u.id, u.name, Role.valueOf(u.role), u.costCenter, u.supplierId);
    }

    public boolean is(Role r) {
        return role == r;
    }
}
