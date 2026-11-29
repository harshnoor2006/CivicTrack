package com.civictrack.security;

import com.civictrack.domain.UserRoles;
import com.civictrack.repository.UserRepository;
import com.civictrack.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Creates one demo account per role the first time the app starts. Disabled by default — enable in dev only. */
@Component
@ConditionalOnProperty(name = "civictrack.seed-demo-users", havingValue = "true")
public class DemoAccountSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoAccountSeeder.class);

    private final UserRepository users;
    private final UserService userService;
    private final PasswordEncoder encoder;

    public DemoAccountSeeder(UserRepository users, UserService userService, PasswordEncoder encoder) {
        this.users = users;
        this.userService = userService;
        this.encoder = encoder;
    }

    @Override
    public void run(String... args) {
        seed("System Administrator",    "admin@civictrack.local",   "Admin@123",   UserRoles.ADMIN);
        seed("Officer Gurpreet Singh",  "officer1@civictrack.local","Officer@123", UserRoles.OFFICER);
        seed("Officer Simran Kaur",     "officer2@civictrack.local","Officer@123", UserRoles.OFFICER);
        seed("Demo Citizen",            "citizen@civictrack.local", "Citizen@123", UserRoles.CITIZEN);
    }

    private void seed(String name, String email, String rawPassword, String role) {
        if (!users.existsByEmailIgnoreCase(email)) {
            // Always BCrypt-encode the password before persisting
            userService.create(name, email, encoder.encode(rawPassword), role);
            log.warn("Created demo {} account {} – change or disable before deploying.", role, email);
        }
    }
}
