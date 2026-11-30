package com.civictrack.views.shared;

import com.civictrack.domain.AppUser;
import com.civictrack.domain.UserRoles;
import com.civictrack.service.CurrentUserService;
import com.civictrack.service.LiveNotificationBroadcaster;
import com.civictrack.service.NotificationService;
import com.civictrack.views.admin.AdminComplaintsView;
import com.civictrack.views.admin.AdminDashboardView;
import com.civictrack.views.admin.AdminUsersView;
import com.civictrack.views.citizen.MyComplaintsView;
import com.civictrack.views.citizen.SubmitComplaintView;
import com.civictrack.views.components.BrandLogo;
import com.civictrack.views.components.ViewHelper;
import com.civictrack.views.officer.OfficerDashboardView;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.applayout.AppLayout;
import com.vaadin.flow.component.applayout.DrawerToggle;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.sidenav.SideNav;
import com.vaadin.flow.component.sidenav.SideNavItem;
import com.vaadin.flow.router.AfterNavigationEvent;
import com.vaadin.flow.router.AfterNavigationObserver;
import com.vaadin.flow.spring.security.AuthenticationContext;
import jakarta.annotation.security.PermitAll;
import org.springframework.beans.factory.annotation.Autowired;

/** Application shell: header with user avatar pill, theme toggle, live push badge, and role-specific drawer. */
@PermitAll
public class MainLayout extends AppLayout implements AfterNavigationObserver {

    private final NotificationService notificationService;
    private final LiveNotificationBroadcaster broadcaster;
    private final Long currentUserId;
    private final Button notificationsBtn;
    private Runnable unregisterPush;

    @Autowired
    public MainLayout(CurrentUserService currentUser,
                      AuthenticationContext authContext,
                      NotificationService notificationService,
                      LiveNotificationBroadcaster broadcaster) {
        this.notificationService = notificationService;
        this.broadcaster = broadcaster;
        setPrimarySection(Section.DRAWER);

        Div brand = BrandLogo.createLockup("Civic Issue Portal", false);

        AppUser user = currentUser.findCurrent().orElse(null);
        this.currentUserId = user == null ? null : user.getId();

        Div spacer = new Div();
        spacer.addClassName("navbar-spacer");

        Div userPill = buildUserPill(user);

        Button themeToggle = new Button(VaadinIcon.ADJUST.create(), e -> ViewHelper.toggleTheme(UI.getCurrent()));
        themeToggle.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        themeToggle.getElement().setAttribute("aria-label", "Toggle light or dark theme");
        themeToggle.getElement().setAttribute("title", "Toggle light / dark theme");

        notificationsBtn = new Button(VaadinIcon.BELL.create(),
                e -> UI.getCurrent().navigate(NotificationsView.class));
        notificationsBtn.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        notificationsBtn.addClassName("nav-notif-btn");

        Button logout = new Button("Log out", VaadinIcon.SIGN_OUT.create(), e -> authContext.logout());
        logout.addThemeVariants(ButtonVariant.LUMO_TERTIARY);

        addToDrawer(brand, buildNav(user));
        addToNavbar(new DrawerToggle(), spacer, userPill, themeToggle, notificationsBtn, logout);
    }

    private Div buildUserPill(AppUser user) {
        if (user == null) {
            return new Div();
        }
        Span avatar = new Span(ViewHelper.initials(user.getFullName()));
        avatar.addClassName("user-avatar");

        Span name = new Span(user.getFullName());
        name.addClassName("user-name-label");

        Div pill = new Div(avatar, name, ViewHelper.roleBadge(user.getRole()));
        pill.addClassName("user-pill");
        return pill;
    }

    @Override
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);
        ViewHelper.applySavedTheme(attachEvent.getUI());
        if (broadcaster != null && currentUserId != null) {
            unregisterPush = broadcaster.register(currentUserId, attachEvent.getUI(), payload -> {
                refreshNotificationBadge();
                Notification toast = Notification.show(
                        payload.title() + ": " + payload.message(),
                        4500,
                        Notification.Position.BOTTOM_END);
                toast.addThemeVariants(NotificationVariant.INFO);
                if (getContent() instanceof NotificationsView nv) {
                    nv.refreshFromPush();
                }
            });
        }
    }

    @Override
    protected void onDetach(DetachEvent detachEvent) {
        if (unregisterPush != null) {
            unregisterPush.run();
            unregisterPush = null;
        }
        super.onDetach(detachEvent);
    }

    @Override
    public void afterNavigation(AfterNavigationEvent event) {
        refreshNotificationBadge();
    }

    public void refreshNotificationBadge() {
        long unread = currentUserId != null
                ? notificationService.getUnreadCountForUser(currentUserId)
                : notificationService.getUnreadCount();
        if (unread > 0) {
            notificationsBtn.setText(unread + " new");
            notificationsBtn.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
            notificationsBtn.addClassName("nav-notif-unread");
        } else {
            notificationsBtn.setText("");
            notificationsBtn.removeThemeVariants(ButtonVariant.LUMO_PRIMARY);
            notificationsBtn.removeClassName("nav-notif-unread");
        }
        notificationsBtn.getElement().setAttribute("aria-label",
                unread > 0 ? "Notifications (" + unread + " unread)" : "Notifications");
    }

    private SideNav buildNav(AppUser user) {
        SideNav nav = new SideNav();
        if (user == null) {
            return nav;
        }
        switch (user.getRole()) {
            case UserRoles.ADMIN -> {
                nav.addItem(new SideNavItem("Dashboard", AdminDashboardView.class, VaadinIcon.DASHBOARD.create()));
                nav.addItem(new SideNavItem("All complaints", AdminComplaintsView.class, VaadinIcon.LIST.create()));
                nav.addItem(new SideNavItem("User management", AdminUsersView.class, VaadinIcon.USERS.create()));
            }
            case UserRoles.OFFICER ->
                nav.addItem(new SideNavItem("My assignments", OfficerDashboardView.class, VaadinIcon.TASKS.create()));
            case UserRoles.CITIZEN -> {
                nav.addItem(new SideNavItem("My complaints", MyComplaintsView.class, VaadinIcon.CLIPBOARD_TEXT.create()));
                nav.addItem(new SideNavItem("Submit complaint", SubmitComplaintView.class, VaadinIcon.PLUS_CIRCLE.create()));
            }
            default -> {
            }
        }
        nav.addItem(new SideNavItem("Notifications", NotificationsView.class, VaadinIcon.BELL.create()));
        nav.addItem(new SideNavItem("Change password", ChangePasswordView.class, VaadinIcon.LOCK.create()));
        return nav;
    }
}
