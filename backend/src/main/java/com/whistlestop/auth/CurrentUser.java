package com.whistlestop.auth;

import com.whistlestop.entity.User;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

/** The user the current request is authenticated as, set by the JWT filter from the bearer token. */
public final class CurrentUser {

    private CurrentUser() {
    }

    /** The logged-in user, or empty for a request without a valid token. */
    public static Optional<User> get() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof User user) {
            return Optional.of(user);
        }
        return Optional.empty();
    }
}
