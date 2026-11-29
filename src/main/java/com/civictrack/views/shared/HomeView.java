package com.civictrack.views.shared;

import com.civictrack.domain.AppUser;
import com.civictrack.domain.UserRoles;
import com.civictrack.service.CurrentUserService;
import com.civictrack.views.admin.AdminDashboardView;
import com.civictrack.views.citizen.MyComplaintsView;
import com.civictrack.views.officer.OfficerDashboardView;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.PermitAll;

/** Landing route: forwards each role to its own home page, and unauthenticated users to login. */
@Route("")
@PermitAll
public class HomeView extends Div implements BeforeEnterObserver {

    private final CurrentUserService currentUser;

    public HomeView(CurrentUserService currentUser) {
        this.currentUser = currentUser;
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        // Use findCurrent() instead of requireCurrent() so unauthenticated users are
        // forwarded to the login page (Vaadin / Spring Security handles the redirect)
        // rather than getting an AccessDeniedException error page.
        AppUser user = currentUser.findCurrent().orElse(null);
        if (user == null || !user.isEnabled()) {
            event.forwardTo(LoginView.class);
            return;
        }
        switch (user.getRole()) {
            case UserRoles.ADMIN   -> event.forwardTo(AdminDashboardView.class);
            case UserRoles.OFFICER -> event.forwardTo(OfficerDashboardView.class);
            default                -> event.forwardTo(MyComplaintsView.class);
        }
    }
}
