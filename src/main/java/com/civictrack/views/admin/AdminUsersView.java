package com.civictrack.views.admin;

import com.civictrack.domain.AppUser;
import com.civictrack.domain.UserRoles;
import com.civictrack.service.ComplaintServiceException;
import com.civictrack.service.CurrentUserService;
import com.civictrack.service.UserService;
import com.civictrack.service.ValidationUtils;
import com.civictrack.views.shared.MainLayout;
import com.civictrack.views.components.ViewHelper;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.EmailField;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.spring.data.VaadinSpringDataHelpers;
import jakarta.annotation.security.RolesAllowed;
import org.springframework.security.access.AccessDeniedException;

import java.util.stream.Stream;

@Route(value = "admin/users", layout = MainLayout.class)
@PageTitle("User management | CivicTrack")
@RolesAllowed("ROLE_" + UserRoles.ADMIN)
public class AdminUsersView extends VerticalLayout {

    private final UserService userService;
    private final CurrentUserService currentUser;
    private final Grid<AppUser> grid = new Grid<>(AppUser.class, false);
    private final TextField search = new TextField();
    private final ComboBox<String> roleFilter = new ComboBox<>();

    public AdminUsersView(UserService userService, CurrentUserService currentUser) {
        this.userService = userService;
        this.currentUser = currentUser;
        setSizeFull();

        search.setPlaceholder("Search by name or email");
        search.setPrefixComponent(VaadinIcon.SEARCH.create());
        search.setClearButtonVisible(true);
        search.setWidth("280px");
        search.setValueChangeMode(ValueChangeMode.LAZY);
        search.addValueChangeListener(e -> refresh());

        roleFilter.setPlaceholder("All roles");
        roleFilter.setItems(UserRoles.CITIZEN, UserRoles.OFFICER, UserRoles.ADMIN);
        roleFilter.setClearButtonVisible(true);
        roleFilter.addValueChangeListener(e -> refresh());

        Button newUser = new Button("New user", VaadinIcon.USER_CHECK.create(), e -> openCreateDialog());
        newUser.addThemeVariants(ButtonVariant.LUMO_PRIMARY);

        Button refreshBtn = new Button("Refresh", VaadinIcon.REFRESH.create(), e -> refresh());

        HorizontalLayout toolbar = new HorizontalLayout(search, roleFilter, newUser, refreshBtn);
        toolbar.setPadding(false);
        toolbar.addClassName("toolbar-row");

        configureGrid();
        Div card = new Div(toolbar, grid);
        card.addClassNames("section-card", "grid-card");
        add(new H2("User management"), card);
        refresh();
    }

    private void configureGrid() {
        grid.addColumn(AppUser::getFullName).setHeader("Full name").setFlexGrow(2);
        grid.addColumn(AppUser::getEmail).setHeader("Email").setFlexGrow(2);
        grid.addComponentColumn(u -> ViewHelper.roleBadge(u.getRole())).setHeader("Role").setAutoWidth(true);
        grid.addComponentColumn(u -> ViewHelper.enabledBadge(u.isEnabled())).setHeader("Status").setAutoWidth(true);
        grid.addColumn(u -> ViewHelper.dateTime(u.getCreatedAt())).setHeader("Created").setAutoWidth(true);
        grid.addComponentColumn(this::actions).setHeader("Actions").setAutoWidth(true).setFlexGrow(0);
        grid.setEmptyStateComponent(ViewHelper.emptyState(
                VaadinIcon.USERS, "No users found", "Adjust your search query or role filter."));
        grid.setSizeFull();
        grid.setPageSize(25);
        grid.setItems(
                query -> {
                    try {
                        return userService.listUsers(
                                search.getValue(),
                                roleFilter.getValue(),
                                VaadinSpringDataHelpers.toSpringPageRequest(query)).stream();
                    } catch (AccessDeniedException ex) {
                        ViewHelper.error(ex.getMessage());
                        return Stream.empty();
                    }
                },
                query -> {
                    try {
                        return (int) userService.countUsers(search.getValue(), roleFilter.getValue());
                    } catch (AccessDeniedException ex) {
                        return 0;
                    }
                });
    }

    private HorizontalLayout actions(AppUser u) {
        HorizontalLayout row = new HorizontalLayout();
        row.setSpacing(false);
        Long selfId = currentUser.findCurrent().map(AppUser::getId).orElse(null);
        boolean isSelf = selfId != null && selfId.equals(u.getId());

        if (u.isEnabled()) {
            Button disable = new Button("Disable", e -> confirmToggle(u, false));
            disable.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ERROR, ButtonVariant.LUMO_SMALL);
            disable.setEnabled(!isSelf);
            if (isSelf) {
                disable.getElement().setAttribute("title", "You cannot disable your own account.");
            }
            row.add(disable);
        } else {
            Button enable = new Button("Enable", e -> confirmToggle(u, true));
            enable.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SUCCESS, ButtonVariant.LUMO_SMALL);
            row.add(enable);
        }
        return row;
    }

    private void confirmToggle(AppUser u, boolean enable) {
        ConfirmDialog d = new ConfirmDialog();
        d.setHeader(enable ? "Enable account" : "Disable account");
        d.setText((enable ? "Enable " : "Disable ") + u.getFullName() + " (" + u.getEmail() + ")?");
        d.setCancelable(true);
        d.setConfirmText(enable ? "Enable" : "Disable");
        if (!enable) {
            d.setConfirmButtonTheme("error primary");
        }
        d.addConfirmListener(e -> {
            try {
                userService.setUserEnabled(u.getId(), enable);
                ViewHelper.success(u.getFullName() + " has been " + (enable ? "enabled." : "disabled."));
            } catch (ComplaintServiceException | AccessDeniedException ex) {
                ViewHelper.error(ex.getMessage());
            }
            refresh();
        });
        d.open();
    }

    private void openCreateDialog() {
        Dialog d = new Dialog();
        d.setHeaderTitle("Create user account");
        d.setWidth("440px");
        d.setMaxWidth("95vw");

        TextField name = new TextField("Full name");
        name.setMaxLength(120);
        name.setRequiredIndicatorVisible(true);

        EmailField email = new EmailField("Email");
        email.setMaxLength(150);
        email.setRequiredIndicatorVisible(true);

        ComboBox<String> role = new ComboBox<>("Role");
        role.setItems(UserRoles.OFFICER, UserRoles.ADMIN, UserRoles.CITIZEN);
        role.setValue(UserRoles.OFFICER);
        role.setRequiredIndicatorVisible(true);

        PasswordField password = new PasswordField("Initial password");
        password.setRequiredIndicatorVisible(true);
        password.setHelperText("At least 8 characters with uppercase, lowercase, digit, and special character.");

        FormLayout form = new FormLayout(name, email, role, password);
        form.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 1));
        d.add(form);

        Button create = new Button("Create account", e -> {
            boolean ok = true;
            if (name.isEmpty()) {
                name.setInvalid(true);
                name.setErrorMessage("Full name is required.");
                ok = false;
            } else {
                name.setInvalid(false);
            }
            String rawEmail = email.getValue() == null ? "" : email.getValue().trim();
            if (rawEmail.isEmpty() || !ValidationUtils.EMAIL.matcher(rawEmail).matches()) {
                email.setInvalid(true);
                email.setErrorMessage("Enter a valid email address.");
                ok = false;
            } else {
                email.setInvalid(false);
            }
            if (role.isEmpty()) {
                role.setInvalid(true);
                role.setErrorMessage("Select a role.");
                ok = false;
            } else {
                role.setInvalid(false);
            }
            String pwdError = ValidationUtils.validatePasswordStrength(password.getValue());
            if (pwdError != null) {
                password.setInvalid(true);
                password.setErrorMessage(pwdError);
                ok = false;
            } else {
                password.setInvalid(false);
            }
            if (!ok) {
                return;
            }
            try {
                AppUser created = userService.createUserByAdmin(
                        name.getValue(), email.getValue(), password.getValue(), role.getValue());
                ViewHelper.success("Created " + created.getRole() + " account for " + created.getFullName() + ".");
                d.close();
                refresh();
            } catch (ComplaintServiceException | AccessDeniedException ex) {
                ViewHelper.error(ex.getMessage());
            }
        });
        create.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        d.getFooter().add(new Button("Cancel", e -> d.close()), create);
        d.open();
    }

    private void refresh() {
        grid.getDataProvider().refreshAll();
    }
}
