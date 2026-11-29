package com.civictrack.service;

import com.civictrack.domain.AppUser;
import com.civictrack.domain.UserRoles;
import com.civictrack.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UserServiceTest {

    @Mock UserRepository users;
    @Mock CurrentUserService currentUser;

    UserService service;
    BCryptPasswordEncoder encoder;
    AppUser admin;

    @BeforeEach
    void setUp() {
        encoder = new BCryptPasswordEncoder();
        service = new UserService(users, encoder, currentUser);
        admin = user(1L, "Admin", "admin@civictrack.local", UserRoles.ADMIN, true);
        admin.setPassword(encoder.encode("Admin@123"));
        when(users.save(any(AppUser.class))).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void registerCitizenValidatesFieldsAndEncodesPassword() {
        AppUser saved = service.registerCitizen("Jane Doe", "Jane@Example.com", "Secret@123");
        assertEquals("Jane Doe", saved.getFullName());
        assertEquals("jane@example.com", saved.getEmail());
        assertEquals(UserRoles.CITIZEN, saved.getRole());
        assertTrue(saved.isEnabled());
        assertTrue(saved.getPassword().startsWith("$2"));

        assertThrows(ComplaintServiceException.class, () -> service.registerCitizen(" ", "a@b.com", "Secret@123"));
        assertThrows(ComplaintServiceException.class, () -> service.registerCitizen("Jane", "bad-email", "Secret@123"));
        assertThrows(ComplaintServiceException.class, () -> service.registerCitizen("Jane", "a@b.com", "Short@1"));

        when(users.existsByEmailIgnoreCase("jane@example.com")).thenReturn(true);
        assertThrows(ComplaintServiceException.class, () -> service.registerCitizen("Jane", "jane@example.com", "Secret@123"));
    }

    @Test
    void registerAccountSupportsCitizenAndOfficerButRejectsAdminAndInvalidRole() {
        AppUser officerAcct = service.registerAccount("Arjun Officer", "Arjun@Example.com", "Secret@123", " officer ");
        assertEquals(UserRoles.OFFICER, officerAcct.getRole());
        assertEquals("arjun@example.com", officerAcct.getEmail());
        assertTrue(officerAcct.isEnabled());

        AppUser citizenAcct = service.registerAccount("Riya Citizen", "riya@example.com", "Secret@123", UserRoles.CITIZEN);
        assertEquals(UserRoles.CITIZEN, citizenAcct.getRole());

        assertThrows(ComplaintServiceException.class,
                () -> service.registerAccount("Bad", "bad@example.com", "Secret@123", UserRoles.ADMIN));
        assertThrows(ComplaintServiceException.class,
                () -> service.registerAccount("Bad", "bad@example.com", "Secret@123", " "));
        assertThrows(ComplaintServiceException.class,
                () -> service.registerAccount("Bad", "bad@example.com", "Secret@123", null));
    }

    @Test
    void passwordPolicyRejectsWeakPasswordsAndChangePasswordRequiresCurrentPassword() {
        // Weak passwords rejected at registration
        assertThrows(ComplaintServiceException.class, () -> service.registerCitizen("Jane", "a@b.com", "alllower@1"));
        assertThrows(ComplaintServiceException.class, () -> service.registerCitizen("Jane", "a@b.com", "ALLUPPER@1"));
        assertThrows(ComplaintServiceException.class, () -> service.registerCitizen("Jane", "a@b.com", "NoDigits@abc"));
        assertThrows(ComplaintServiceException.class, () -> service.registerCitizen("Jane", "a@b.com", "NoSpecial123"));
        assertThrows(ComplaintServiceException.class, () -> service.registerCitizen("Jane", "a@b.com", "Has Space@1"));

        // Change password validation
        when(currentUser.requireCurrent()).thenReturn(admin);
        assertThrows(ComplaintServiceException.class, () -> service.changePassword("", "NewPass@123"));
        assertThrows(ComplaintServiceException.class, () -> service.changePassword("Wrong@123", "NewPass@123"));
        assertThrows(ComplaintServiceException.class, () -> service.changePassword("Admin@123", "weakpass"));
        assertThrows(ComplaintServiceException.class, () -> service.changePassword("Admin@123", "Admin@123"));

        service.changePassword("Admin@123", "NewStrong@9");
        assertTrue(encoder.matches("NewStrong@9", admin.getPassword()));
    }

    @Test
    void adminCanCreateOfficerAndListUsersWithFilters() {
        when(currentUser.requireRole(UserRoles.ADMIN)).thenReturn(admin);
        AppUser officer = service.createUserByAdmin("Officer One", "off1@civictrack.local", "Officer@123", UserRoles.OFFICER);
        assertEquals(UserRoles.OFFICER, officer.getRole());
        assertTrue(officer.isEnabled());

        assertThrows(ComplaintServiceException.class,
                () -> service.createUserByAdmin("X", "x@y.com", "Officer@123", "SUPERUSER"));

        AppUser citizen = user(2L, "Citizen A", "cit@civictrack.local", UserRoles.CITIZEN, true);
        when(users.searchUsers(eq("OFFICER"), anyString())).thenReturn(List.of(officer));
        when(users.searchUsers(anyString(), eq("cit@"))).thenReturn(List.of(citizen));
        when(users.searchUsers(eq(""), eq(""))).thenReturn(List.of(admin, officer, citizen));

        PageRequest page = PageRequest.of(0, 25);
        when(users.searchUsers(eq("OFFICER"), eq(""), eq(page))).thenReturn(List.of(officer));
        when(users.countSearchUsers(eq("OFFICER"), eq(""))).thenReturn(1L);

        assertEquals(1, service.listUsers(null, UserRoles.OFFICER).size());
        assertEquals(1, service.listUsers("cit@", null).size());
        assertEquals(3, service.listUsers("", "").size());
        assertEquals(1, service.listUsers(null, UserRoles.OFFICER, page).size());
        assertEquals(1L, service.countUsers(null, UserRoles.OFFICER));
    }

    @Test
    void adminCanToggleUsersButCannotDisableSelf() {
        when(currentUser.requireRole(UserRoles.ADMIN)).thenReturn(admin);
        AppUser officer = user(2L, "Officer One", "off1@civictrack.local", UserRoles.OFFICER, true);
        when(users.findById(1L)).thenReturn(Optional.of(admin));
        when(users.findById(2L)).thenReturn(Optional.of(officer));

        assertThrows(ComplaintServiceException.class, () -> service.setUserEnabled(1L, false));

        service.setUserEnabled(2L, false);
        assertFalse(officer.isEnabled());
        service.setUserEnabled(2L, true);
        assertTrue(officer.isEnabled());
    }

    @Test
    void nonAdminCannotManageUsers() {
        when(currentUser.requireRole(UserRoles.ADMIN)).thenThrow(new AccessDeniedException("denied"));
        assertThrows(AccessDeniedException.class, () -> service.listUsers(null, null));
        assertThrows(AccessDeniedException.class,
                () -> service.createUserByAdmin("O", "o@c.com", "Password@123", UserRoles.OFFICER));
        assertThrows(AccessDeniedException.class, () -> service.setUserEnabled(2L, false));
    }

    private AppUser user(Long id, String name, String email, String role, boolean enabled) {
        AppUser u = new AppUser();
        u.setId(id);
        u.setFullName(name);
        u.setEmail(email);
        u.setRole(role);
        u.setEnabled(enabled);
        return u;
    }
}
