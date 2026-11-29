package com.civictrack.service;

import com.civictrack.domain.AppUser;
import com.civictrack.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.Optional;

/** Resolves the logged-in user and enforces role checks inside the service layer. */
@Service
public class CurrentUserService {

    private final UserRepository users;

    public CurrentUserService(UserRepository users) {
        this.users = users;
    }

    public Optional<AppUser> findCurrent() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return Optional.empty();
        }
        return users.findByEmailIgnoreCase(auth.getName());
    }

    public AppUser requireCurrent() {
        AppUser user = findCurrent().orElseThrow(() -> new AccessDeniedException("You must be logged in."));
        if (!user.isEnabled()) {
            throw new AccessDeniedException("Your account is disabled.");
        }
        return user;
    }

    public AppUser requireRole(String role) {
        AppUser user = requireCurrent();
        if (!user.hasRole(role)) {
            throw new AccessDeniedException("This action requires the " + role + " role.");
        }
        return user;
    }
}
