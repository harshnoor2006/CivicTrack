package com.civictrack.views.shared;

import com.civictrack.service.ComplaintServiceException;
import com.civictrack.service.UserService;
import com.civictrack.service.ValidationUtils;
import com.civictrack.views.components.ViewHelper;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.EmailField;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.server.auth.AnonymousAllowed;

@Route("register")
@PageTitle("Create account | CivicTrack")
@AnonymousAllowed
public class RegisterView extends VerticalLayout {

    public RegisterView(UserService userService) {
        setPadding(false);
        setSpacing(false);
        setSizeFull();

        TextField name = new TextField("Full name");
        name.setMaxLength(120);
        name.setRequiredIndicatorVisible(true);

        EmailField email = new EmailField("Email");
        email.setMaxLength(150);
        email.setRequiredIndicatorVisible(true);
        email.setErrorMessage("Enter a valid email address.");

        PasswordField password = new PasswordField("Password");
        password.setRequiredIndicatorVisible(true);
        password.setHelperText("At least 8 characters with uppercase, lowercase, digit, and special character.");

        PasswordField confirm = new PasswordField("Confirm password");
        confirm.setRequiredIndicatorVisible(true);

        Button create = new Button("Create account");
        create.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        create.setWidthFull();
        create.addClickListener(e -> {
            if (!validate(name, email, password, confirm)) {
                return;
            }
            try {
                userService.registerCitizen(name.getValue(), email.getValue(), password.getValue());
                ViewHelper.success("Account created. You can sign in now.");
                UI.getCurrent().navigate(LoginView.class);
            } catch (ComplaintServiceException ex) {
                ViewHelper.error(ex.getMessage());
            }
        });

        FormLayout form = new FormLayout(name, email, password, confirm);
        form.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 1));

        Paragraph subtitle = new Paragraph("Register to report local civic issues and receive live resolution updates.");
        subtitle.addClassName("page-subtitle");

        Div footer = new Div(new RouterLink("Already have an account? Sign in", LoginView.class));
        footer.addClassName("auth-card-footer");

        Div card = new Div(new H2("Create a citizen account"), subtitle, form, create, footer);
        card.addClassName("auth-card");

        add(ViewHelper.authSplitContainer(card));
    }

    @Override
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);
        ViewHelper.applySavedTheme(attachEvent.getUI());
    }

    private boolean validate(TextField name, EmailField email, PasswordField password, PasswordField confirm) {
        boolean ok = true;
        if (name.isEmpty() || name.getValue().trim().length() > 120) {
            name.setInvalid(true);
            name.setErrorMessage("Enter your full name (max 120 characters).");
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

        String rawPass = password.getValue() == null ? "" : password.getValue();
        String passError = ValidationUtils.validatePasswordStrength(rawPass);
        if (passError != null) {
            password.setInvalid(true);
            password.setErrorMessage(passError);
            ok = false;
        } else {
            password.setInvalid(false);
        }

        if (!rawPass.equals(confirm.getValue())) {
            confirm.setInvalid(true);
            confirm.setErrorMessage("Passwords do not match.");
            ok = false;
        } else {
            confirm.setInvalid(false);
        }
        return ok;
    }
}
