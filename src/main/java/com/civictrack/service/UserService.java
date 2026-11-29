package com.civictrack.service;

import com.civictrack.domain.AppUser;
import com.civictrack.domain.UserRoles;
import com.civictrack.repository.UserRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class UserService {

    private static final Set<String> VALID_ROLES = Set.of(UserRoles.CITIZEN, UserRoles.OFFICER, UserRoles.ADMIN);
    private static final Set<String> SELF_REGISTER_ROLES = Set.of(UserRoles.CITIZEN, UserRoles.OFFICER);

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final CurrentUserService currentUser;

    public UserService(UserRepository users, PasswordEncoder encoder, CurrentUserService currentUser) {
        this.users = users;
        this.encoder = encoder;
        this.currentUser = currentUser;
    }

    /** Public self-registration defaulting to a Citizen account. */
    @Transactional
    public AppUser registerCitizen(String fullName, String email, String rawPassword) {
        return registerAccount(fullName, email, rawPassword, UserRoles.CITIZEN);
    }

    /** Public self-registration allowing Citizens and Field Officers (never Admins). */
    @Transactional
    public AppUser registerAccount(String fullName, String email, String rawPassword, String role) {
        String normalized = role == null ? "" : role.trim().toUpperCase(Locale.ROOT);
        if (!SELF_REGISTER_ROLES.contains(normalized)) {
            throw new ComplaintServiceException("Select Citizen or Officer as your account type.");
        }
        return validateAndCreate(fullName, email, rawPassword, normalized);
    }

    /** Administrator-only user creation (typically for onboarding officers or additional admins). */
    @Transactional
    public AppUser createUserByAdmin(String fullName, String email, String rawPassword, String role) {
        currentUser.requireRole(UserRoles.ADMIN);
        if (role == null || !VALID_ROLES.contains(role.toUpperCase(Locale.ROOT))) {
            throw new ComplaintServiceException("Select a valid role.");
        }
        return validateAndCreate(fullName, email, rawPassword, role.toUpperCase(Locale.ROOT));
    }

    /** Administrator-only user listing with optional text and role filter. */
    @Transactional(readOnly = true)
    public List<AppUser> listUsers(String search, String roleFilter) {
        currentUser.requireRole(UserRoles.ADMIN);
        return users.searchUsers(normalizeRole(roleFilter), normalizeQuery(search));
    }

    /** Paged user listing for lazy UI Grid loading. */
    @Transactional(readOnly = true)
    public List<AppUser> listUsers(String search, String roleFilter, Pageable pageable) {
        currentUser.requireRole(UserRoles.ADMIN);
        return users.searchUsers(normalizeRole(roleFilter), normalizeQuery(search), pageable);
    }

    /** Total matching users for {@link #listUsers(String, String, Pageable)}. */
    @Transactional(readOnly = true)
    public long countUsers(String search, String roleFilter) {
        currentUser.requireRole(UserRoles.ADMIN);
        return users.countSearchUsers(normalizeRole(roleFilter), normalizeQuery(search));
    }

    private String normalizeQuery(String search) {
        return search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeRole(String roleFilter) {
        return roleFilter == null ? "" : roleFilter.trim().toUpperCase(Locale.ROOT);
    }

    /** Administrator-only enable/disable account toggle; prevents self-disable. */
    @Transactional
    public AppUser setUserEnabled(Long userId, boolean enabled) {
        AppUser admin = currentUser.requireRole(UserRoles.ADMIN);
        if (userId == null) {
            throw new ComplaintServiceException("User not specified.");
        }
        AppUser target = users.findById(userId)
                .orElseThrow(() -> new ComplaintServiceException("User not found."));
        if (!enabled && target.getId() != null && target.getId().equals(admin.getId())) {
            throw new ComplaintServiceException("You cannot disable your own account.");
        }
        target.setEnabled(enabled);
        return users.save(target);
    }

    /**
     * Allows the currently authenticated user to change their own password.
     * Requires the correct current password before updating to the new one.
     */
    @Transactional
    public void changePassword(String currentPassword, String newPassword) {
        AppUser user = currentUser.requireCurrent();
        if (currentPassword == null || currentPassword.isBlank()) {
            throw new ComplaintServiceException("Current password is required.");
        }
        if (!encoder.matches(currentPassword, user.getPassword())) {
            throw new ComplaintServiceException("Current password is incorrect.");
        }
        requireValidPassword(newPassword);
        if (encoder.matches(newPassword, user.getPassword())) {
            throw new ComplaintServiceException("New password must be different from the current password.");
        }
        user.setPassword(encoder.encode(newPassword));
        users.save(user);
    }

    /** Used by the demo-data seeder and admin paths where the caller supplies a pre-encoded password. */
    @Transactional
    public AppUser create(String fullName, String email, String encodedPassword, String role) {
        AppUser user = new AppUser();
        user.setFullName(fullName);
        user.setEmail(email);
        user.setPassword(encodedPassword);
        user.setRole(role);
        user.setEnabled(true);
        return users.save(user);
    }

    private AppUser validateAndCreate(String fullName, String email, String rawPassword, String role) {
        if (fullName == null || fullName.isBlank()) {
            throw new ComplaintServiceException("Full name is required.");
        }
        if (fullName.trim().length() > 120) {
            throw new ComplaintServiceException("Full name must be 120 characters or fewer.");
        }
        if (email == null || !ValidationUtils.EMAIL.matcher(email.trim()).matches()) {
            throw new ComplaintServiceException("Enter a valid email address.");
        }
        if (email.trim().length() > 150) {
            throw new ComplaintServiceException("Email must be 150 characters or fewer.");
        }
        requireValidPassword(rawPassword);
        if (users.existsByEmailIgnoreCase(email.trim())) {
            throw new ComplaintServiceException("An account with this email already exists.");
        }
        return create(fullName.trim(), email.trim().toLowerCase(Locale.ROOT), encoder.encode(rawPassword), role);
    }

    private void requireValidPassword(String rawPassword) {
        String strengthError = ValidationUtils.validatePasswordStrength(rawPassword);
        if (strengthError != null) {
            throw new ComplaintServiceException(strengthError);
        }
    }
}
