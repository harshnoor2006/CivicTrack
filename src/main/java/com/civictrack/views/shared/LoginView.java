package com.civictrack.views.shared;

import com.civictrack.views.components.ViewHelper;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.login.LoginForm;
import com.vaadin.flow.component.login.LoginI18n;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.server.auth.AnonymousAllowed;

@Route("login")
@PageTitle("Sign in | CivicTrack")
@AnonymousAllowed
public class LoginView extends VerticalLayout implements BeforeEnterObserver {

    private final LoginForm login = new LoginForm();

    public LoginView() {
        setPadding(false);
        setSpacing(false);
        setSizeFull();

        LoginI18n i18n = new LoginI18n();
        LoginI18n.Form form = new LoginI18n.Form();
        form.setTitle("Welcome back");
        form.setUsername("Email");
        form.setPassword("Password");
        form.setSubmit("Sign in");
        form.setForgotPassword("Forgot password?");
        i18n.setForm(form);
        LoginI18n.ErrorMessage errorMsg = new LoginI18n.ErrorMessage();
        errorMsg.setTitle("Incorrect email or password");
        errorMsg.setMessage("Check that you have entered the correct email and password and try again.");
        i18n.setErrorMessage(errorMsg);
        login.setI18n(i18n);
        login.setAction("login");
        login.setForgotPasswordButtonVisible(false);

        Paragraph subtitle = new Paragraph("Sign in with your citizen, officer, or administrator account.");
        subtitle.addClassName("page-subtitle");

        Div footer = new Div(new RouterLink("New here? Create a Citizen or Officer account", RegisterView.class));
        footer.addClassName("auth-card-footer");

        Div card = new Div(subtitle, login, footer);
        card.addClassName("auth-card");

        add(ViewHelper.authSplitContainer(card));
    }

    @Override
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);
        ViewHelper.applySavedTheme(attachEvent.getUI());
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        if (event.getLocation().getQueryParameters().getParameters().containsKey("error")) {
            login.setError(true);
        }
    }
}
