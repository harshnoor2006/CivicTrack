package com.civictrack.views.shared;

import com.civictrack.service.ComplaintServiceException;
import com.civictrack.service.UserService;
import com.civictrack.service.ValidationUtils;
import com.civictrack.views.components.ViewHelper;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.PermitAll;

@Route(value = "change-password", layout = MainLayout.class)
@PageTitle("Change password | CivicTrack")
@PermitAll
public class ChangePasswordView extends VerticalLayout {

    public ChangePasswordView(UserService userService) {
        setMaxWidth("480px");
        getStyle().set("margin", "0 auto");

        PasswordField current = new PasswordField("Current password");
        current.setRequiredIndicatorVisible(true);
        current.setWidth("100%");

        PasswordField newPwd = new PasswordField("New password");
        newPwd.setRequiredIndicatorVisible(true);
        newPwd.setHelperText("At least 8 characters with uppercase, lowercase, digit, and special character.");
        newPwd.setWidth("100%");

        PasswordField confirm = new PasswordField("Confirm new password");
        confirm.setRequiredIndicatorVisible(true);
        confirm.setWidth("100%");

        FormLayout form = new FormLayout(current, newPwd, confirm);
        form.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 1));

        Button save = new Button("Change password", e -> {
            boolean ok = true;
            if (current.isEmpty()) {
                current.setInvalid(true);
                current.setErrorMessage("Current password is required.");
                ok = false;
            } else {
                current.setInvalid(false);
            }
            String pwdError = ValidationUtils.validatePasswordStrength(newPwd.getValue());
            if (pwdError != null) {
                newPwd.setInvalid(true);
                newPwd.setErrorMessage(pwdError);
                ok = false;
            } else {
                newPwd.setInvalid(false);
            }
            if (!newPwd.getValue().equals(confirm.getValue())) {
                confirm.setInvalid(true);
                confirm.setErrorMessage("Passwords do not match.");
                ok = false;
            } else {
                confirm.setInvalid(false);
            }
            if (!ok) return;

            try {
                userService.changePassword(current.getValue(), newPwd.getValue());
                ViewHelper.success("Password changed successfully.");
                current.clear();
                newPwd.clear();
                confirm.clear();
            } catch (ComplaintServiceException ex) {
                ViewHelper.error(ex.getMessage());
            }
        });
        save.addThemeVariants(ButtonVariant.LUMO_PRIMARY);

        Paragraph subtitle = new Paragraph("Enter your current password and choose a new strong password.");
        subtitle.addClassName("page-subtitle");

        Div card = new Div(subtitle, form, save);
        card.addClassName("form-card");
        add(new H2("Change password"), card);
    }
}
