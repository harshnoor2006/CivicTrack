package com.civictrack;

import com.civictrack.domain.UserRoles;
import com.civictrack.views.admin.AdminComplaintsView;
import com.civictrack.views.admin.AdminDashboardView;
import com.civictrack.views.admin.AdminUsersView;
import com.civictrack.views.citizen.MyComplaintsView;
import com.civictrack.views.citizen.SubmitComplaintView;
import com.civictrack.views.officer.OfficerDashboardView;
import com.civictrack.views.shared.AccessDeniedErrorView;
import com.civictrack.views.shared.LoginView;
import com.civictrack.views.shared.NotificationsView;
import com.civictrack.views.shared.RegisterView;
import com.civictrack.views.shared.RouteNotFoundErrorView;
import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class CivicTrackBrowserlessUiTest extends SpringBrowserlessTest {

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void anonymousUserCanOpenLoginAndRegister() {
        navigate(LoginView.class);
        assertTrue(find(H1.class).withText("CivicTrack").exists());
        assertTrue(find(Button.class).withText("Citizen").exists());
        assertTrue(find(Button.class).withText("Officer").exists());
        assertTrue(find(Button.class).withText("Admin").exists());

        LoginView prodLogin = new LoginView(false);
        assertTrue(prodLogin.getChildren().noneMatch(c ->
                c.getElement().getOuterHTML().contains("demo-login-box")));

        navigate(RegisterView.class);
        assertTrue(find(H2.class).withText("Create a citizen account").exists());
    }

    @Test
    void citizenCanAccessCitizenViewsAndIsDeniedAdminViews() {
        loginAndReinit("citizen@civictrack.local", UserRoles.CITIZEN);

        navigate(MyComplaintsView.class);
        assertTrue(find(H2.class).withText("My complaints").exists());
        assertTrue(find(Button.class).withText("Report new issue").exists());

        navigate(SubmitComplaintView.class);
        assertTrue(find(H2.class).withText("Report a civic issue").exists());

        navigate(NotificationsView.class);
        assertTrue(find(H2.class).withText("Notifications").exists());

        navigate("admin", AccessDeniedErrorView.class);
        assertTrue(find(H1.class).withText("403 - Access denied").exists());
    }

    @Test
    void adminCanAccessDashboardComplaintsUsersAndNotFoundView() {
        loginAndReinit("admin@civictrack.local", UserRoles.ADMIN);

        navigate(AdminDashboardView.class);
        assertTrue(find(H2.class).withText("Administrator dashboard").exists());
        assertTrue(find(H3.class).withText("Officer workload").exists());
        assertTrue(find(Button.class).withText("Review complaints").exists());

        navigate(AdminComplaintsView.class);
        assertTrue(find(H2.class).withText("All complaints").exists());

        navigate(AdminUsersView.class);
        assertTrue(find(H2.class).withText("User management").exists());

        navigate("non-existent-route", RouteNotFoundErrorView.class);
        assertTrue(find(H1.class).withText("404 - Page not found").exists());
    }

    @Test
    void officerCanAccessAssignedDashboard() {
        loginAndReinit("officer1@civictrack.local", UserRoles.OFFICER);

        navigate(OfficerDashboardView.class);
        assertTrue(find(H2.class).withText("My assigned complaints").exists());
        assertTrue(find(Button.class).all().stream().anyMatch(b -> b.getText().startsWith("All (")));
    }

    private void loginAndReinit(String email, String role) {
        cleanVaadinEnvironment();
        var auth = new UsernamePasswordAuthenticationToken(
                email, "N/A", List.of(new SimpleGrantedAuthority("ROLE_" + role)));
        SecurityContextHolder.getContext().setAuthentication(auth);
        initVaadinEnvironment();
    }
}
