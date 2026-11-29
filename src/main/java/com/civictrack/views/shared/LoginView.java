package com.civictrack.views.shared;

import com.civictrack.security.DemoAccountSeeder;
import com.civictrack.views.components.ViewHelper;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.login.LoginForm;
import com.vaadin.flow.component.login.LoginI18n;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.server.VaadinServletRequest;
import com.vaadin.flow.server.auth.AnonymousAllowed;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.web.csrf.CsrfToken;

@Route("login")
@PageTitle("Sign in | CivicTrack")
@AnonymousAllowed
public class LoginView extends VerticalLayout implements BeforeEnterObserver {

    private final LoginForm login = new LoginForm();
    private String csrfParam = "";
    private String csrfToken = "";

    @Autowired
    public LoginView(@Value("${civictrack.seed-demo-users:false}") boolean demoLoginEnabled) {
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

        Div footer = new Div(new RouterLink("New citizen? Create an account", RegisterView.class));
        footer.addClassName("auth-card-footer");

        Div card = new Div(subtitle, login);
        if (demoLoginEnabled) {
            card.add(buildDemoQuickSignIn());
        }
        card.add(footer);
        card.addClassName("auth-card");

        captureCsrfToken();
        add(ViewHelper.authSplitContainer(card));
    }

    private Div buildDemoQuickSignIn() {
        Span heading = new Span("Quick demo sign-in (1 click)");
        heading.addClassName("demo-login-title");

        Button citizenBtn = demoRoleButton(
                "Citizen",
                VaadinIcon.USER,
                "Sign in as Demo Citizen (" + DemoAccountSeeder.DEMO_CITIZEN_EMAIL + ")",
                DemoAccountSeeder.DEMO_CITIZEN_EMAIL,
                DemoAccountSeeder.DEMO_CITIZEN_PASSWORD);

        Button officerBtn = demoRoleButton(
                "Officer",
                VaadinIcon.TOOLS,
                "Sign in as Officer Gurpreet Singh (" + DemoAccountSeeder.DEMO_OFFICER_EMAIL + ")",
                DemoAccountSeeder.DEMO_OFFICER_EMAIL,
                DemoAccountSeeder.DEMO_OFFICER_PASSWORD);

        Button adminBtn = demoRoleButton(
                "Admin",
                VaadinIcon.DASHBOARD,
                "Sign in as System Administrator (" + DemoAccountSeeder.DEMO_ADMIN_EMAIL + ")",
                DemoAccountSeeder.DEMO_ADMIN_EMAIL,
                DemoAccountSeeder.DEMO_ADMIN_PASSWORD);

        Div grid = new Div(citizenBtn, officerBtn, adminBtn);
        grid.addClassName("demo-login-grid");

        Span hint = new Span("Instant sign-in with seeded demo credentials for Citizen, Officer, and Admin.");
        hint.addClassName("demo-login-hint");

        Div box = new Div(heading, grid, hint);
        box.addClassName("demo-login-box");
        return box;
    }

    private Button demoRoleButton(String label, VaadinIcon iconType, String tooltip, String email, String password) {
        Button btn = new Button(label, iconType.create(), e -> quickSignIn(email, password));
        btn.addClassName("demo-role-btn");
        btn.getElement().setAttribute("title", tooltip);
        btn.getElement().setAttribute("aria-label", tooltip);
        return btn;
    }

    private void quickSignIn(String email, String password) {
        captureCsrfToken();
        UI ui = UI.getCurrent();
        if (ui == null) {
            return;
        }
        // Submit the standard Spring Security formLogin endpoint so session fixation,
        // role authorization, and HomeView routing behave identically to manual sign-in.
        ui.getPage().executeJs("""
                const form = document.createElement('form');
                form.method = 'POST';
                form.action = 'login';
                form.style.display = 'none';
                const add = (n, v) => {
                  const input = document.createElement('input');
                  input.type = 'hidden';
                  input.name = n;
                  input.value = v;
                  form.appendChild(input);
                };
                add('username', $0);
                add('password', $1);
                if ($2 && $3) {
                  add($2, $3);
                } else {
                  const csrf = document.querySelector('vaadin-login-form input[name="_csrf"]');
                  if (csrf && csrf.value) {
                    add('_csrf', csrf.value);
                  }
                }
                document.body.appendChild(form);
                form.submit();
                """, email, password, csrfParam, csrfToken);
    }

    private void captureCsrfToken() {
        VaadinServletRequest vaadinReq = VaadinServletRequest.getCurrent();
        if (vaadinReq != null) {
            Object attr = vaadinReq.getHttpServletRequest().getAttribute(CsrfToken.class.getName());
            if (attr instanceof CsrfToken token) {
                this.csrfParam = token.getParameterName();
                this.csrfToken = token.getToken();
            }
        }
    }

    @Override
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);
        ViewHelper.applySavedTheme(attachEvent.getUI());
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        captureCsrfToken();
        if (event.getLocation().getQueryParameters().getParameters().containsKey("error")) {
            login.setError(true);
        }
    }
}
