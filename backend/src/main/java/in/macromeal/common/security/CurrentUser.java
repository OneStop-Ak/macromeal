package in.macromeal.common.security;

import org.springframework.security.core.Authentication;

/** The authentication name is always the numeric user id. */
public final class CurrentUser {
    private CurrentUser() {}

    public static long id(Authentication auth) {
        return Long.parseLong(auth.getName());
    }
}
