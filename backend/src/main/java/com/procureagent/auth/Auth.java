package com.procureagent.auth;

import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

/** Reads the user that {@link AuthInterceptor} resolved for the current HTTP request. */
public final class Auth {
    static final String ATTR = "procure.currentUser";

    private Auth() {}

    /** The signed-in user. Only valid inside a controller call. */
    public static CurrentUser current() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        Object u = attrs == null ? null : attrs.getAttribute(ATTR, RequestAttributes.SCOPE_REQUEST);
        if (u == null) throw new IllegalStateException("No signed-in user");
        return (CurrentUser) u;
    }
}
