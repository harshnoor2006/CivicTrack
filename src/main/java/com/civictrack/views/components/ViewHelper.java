package com.civictrack.views.components;

import com.civictrack.domain.Complaint;
import com.civictrack.domain.ComplaintCategory;
import com.civictrack.domain.ComplaintPriority;
import com.civictrack.domain.ComplaintStatus;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.server.streams.DownloadHandler;
import com.vaadin.flow.server.streams.DownloadResponse;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.function.Supplier;

/** Shared UI factory methods: badges, KPI cards, empty states, split auth layout, theme switching, and toasts. */
public final class ViewHelper {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm");

    private ViewHelper() {
    }

    public static String dateTime(LocalDateTime value) {
        return value == null ? "" : DATE_TIME.format(value);
    }

    public static Span statusBadge(ComplaintStatus status) {
        Span badge = new Span(status.getLabel());
        badge.addClassNames("status-badge", "status-" + status.name().toLowerCase().replace('_', '-'));
        return badge;
    }

    public static Span priorityBadge(ComplaintPriority priority) {
        ComplaintPriority p = priority == null ? ComplaintPriority.MEDIUM : priority;
        Span badge = new Span(p.getLabel());
        badge.addClassNames("status-badge", "priority-" + p.name().toLowerCase());
        return badge;
    }

    public static Span slaBadge(Complaint c) {
        if (c == null || c.getDueAt() == null) {
            return new Span("-");
        }
        if (!c.isSlaActive()) {
            Span done = new Span(c.getStatus() == ComplaintStatus.REJECTED ? "Closed" : "Met");
            done.addClassNames("status-badge", "sla-done");
            done.getElement().setAttribute("title", "Target was " + dateTime(c.getDueAt()));
            return done;
        }
        if (c.isOverdue()) {
            Span overdue = new Span("Overdue");
            overdue.addClassNames("status-badge", "sla-overdue");
            overdue.getElement().setAttribute("title", "SLA deadline passed: " + dateTime(c.getDueAt()));
            return overdue;
        }
        if (c.isDueSoon()) {
            Span soon = new Span("Due soon");
            soon.addClassNames("status-badge", "sla-soon");
            soon.getElement().setAttribute("title", "Due: " + dateTime(c.getDueAt()));
            return soon;
        }
        Span ok = new Span("On track");
        ok.addClassNames("status-badge", "sla-ok");
        ok.getElement().setAttribute("title", "Due: " + dateTime(c.getDueAt()));
        return ok;
    }

    public static Span roleBadge(String role) {
        String label = role == null ? "" : role.toUpperCase();
        Span badge = new Span(label);
        badge.addClassNames("status-badge", "role-" + label.toLowerCase());
        return badge;
    }

    public static Span enabledBadge(boolean enabled) {
        Span badge = new Span(enabled ? "Active" : "Disabled");
        badge.addClassNames("status-badge", enabled ? "user-active" : "user-disabled");
        return badge;
    }

    public static VaadinIcon categoryIcon(ComplaintCategory category) {
        if (category == null) {
            return VaadinIcon.TAG;
        }
        return switch (category) {
            case ROADS -> VaadinIcon.ROAD;
            case WATER_SUPPLY -> VaadinIcon.DROP;
            case SANITATION -> VaadinIcon.TRASH;
            case DRAINAGE -> VaadinIcon.SLIDERS;
            case STREETLIGHTS -> VaadinIcon.LIGHTBULB;
            case ELECTRICITY -> VaadinIcon.BOLT;
            case PUBLIC_SAFETY -> VaadinIcon.SHIELD;
            case OTHER -> VaadinIcon.TAG;
        };
    }

    public static String initials(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "?";
        }
        String[] parts = fullName.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, 1).toUpperCase();
        }
        return (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1)).toUpperCase();
    }

    public static Image memoryImage(String fileName, String contentType, byte[] data, String alt, String cssClass) {
        String safeType = (contentType == null || contentType.isBlank()) ? "image/jpeg" : contentType;
        DownloadHandler handler = DownloadHandler.fromInputStream(event ->
                new DownloadResponse(new ByteArrayInputStream(data), fileName, safeType, data.length));
        Image image = new Image(handler, alt);
        if (cssClass != null && !cssClass.isBlank()) {
            image.addClassName(cssClass);
        }
        return image;
    }

    public static Div statCard(String label, long value, String cssClass) {
        return statCard(label, value, cssClass, null);
    }

    public static Div statCard(String label, long value, String cssClass, VaadinIcon iconType) {
        Span number = new Span(String.valueOf(value));
        number.addClassName("stat-value");
        Span text = new Span(label);
        text.addClassName("stat-label");
        Div meta = new Div(number, text);
        meta.addClassName("stat-meta");

        Div card = new Div(meta);
        if (iconType != null) {
            Icon icon = iconType.create();
            icon.addClassName("stat-icon");
            Div iconWrap = new Div(icon);
            iconWrap.addClassName("stat-icon-wrap");
            card.add(iconWrap);
        }
        card.addClassNames("stat-card", cssClass);
        return card;
    }

    public static Div emptyState(VaadinIcon iconType, String title, String subtitle) {
        Icon icon = iconType.create();
        icon.addClassName("empty-state-icon");
        Span heading = new Span(title);
        heading.addClassName("empty-state-title");
        Span desc = new Span(subtitle);
        desc.addClassName("empty-state-subtitle");
        Div box = new Div(icon, heading, desc);
        box.addClassName("empty-state");
        return box;
    }

    /** Creates the branded split-screen shell used on public authentication pages (/login, /register). */
    public static Div authSplitContainer(Component authFormCard) {
        Div lockup = BrandLogo.createLockup("Municipal Issue & SLA Platform", true);

        Span headline = new Span("Report public issues. Track every resolution.");
        headline.addClassName("auth-hero-headline");

        Span sub = new Span("Connecting citizens, administrators, and field officers with transparent SLAs, photographic proof, and real-time updates.");
        sub.addClassName("auth-hero-sub");

        Div highlights = new Div(
                heroStep(VaadinIcon.CAMERA, "1. Report with Evidence", "Pinpoint the location, priority, and attach a before photo."),
                heroStep(VaadinIcon.CLOCK, "2. Priority SLA & Dispatch", "Admins assign officers by workload with automatic SLA alerts."),
                heroStep(VaadinIcon.CHECK_CIRCLE, "3. Verified Resolution", "Review before/after photos and discuss directly on the case.")
        );
        highlights.addClassName("auth-hero-steps");

        Div hero = new Div(lockup, headline, sub, highlights);
        hero.addClassName("auth-hero");

        Div rightPane = new Div(authFormCard);
        rightPane.addClassName("auth-form-pane");

        Div shell = new Div(hero, rightPane);
        shell.addClassName("auth-split");
        return shell;
    }

    private static Div heroStep(VaadinIcon iconType, String title, String desc) {
        Icon icon = iconType.create();
        icon.addClassName("auth-step-icon");
        Span t = new Span(title);
        t.addClassName("auth-step-title");
        Span d = new Span(desc);
        d.addClassName("auth-step-desc");
        Div text = new Div(t, d);
        text.addClassName("auth-step-text");
        Div row = new Div(icon, text);
        row.addClassName("auth-step");
        return row;
    }

    /** Applies the user's saved light/dark theme from localStorage on UI attach. */
    public static void applySavedTheme(UI ui) {
        if (ui == null) {
            return;
        }
        ui.getPage().executeJs("""
                const saved = localStorage.getItem('civictrack-theme');
                if (saved === 'light' || saved === 'dark') {
                  document.documentElement.setAttribute('data-theme', saved);
                  document.documentElement.style.colorScheme = saved;
                }
                """);
    }

    /** Toggles light/dark mode explicitly and persists the choice in localStorage. */
    public static void toggleTheme(UI ui) {
        if (ui == null) {
            return;
        }
        ui.getPage().executeJs("""
                const root = document.documentElement;
                const current = root.getAttribute('data-theme')
                  || (window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light');
                const next = current === 'dark' ? 'light' : 'dark';
                root.setAttribute('data-theme', next);
                root.style.colorScheme = next;
                localStorage.setItem('civictrack-theme', next);
                """);
    }

    public static void success(String message) {
        Notification n = Notification.show(message, 4000, Notification.Position.TOP_END);
        n.addThemeVariants(NotificationVariant.SUCCESS);
    }

    public static void error(String message) {
        Notification n = Notification.show(message, 6000, Notification.Position.TOP_END);
        n.addThemeVariants(NotificationVariant.ERROR);
    }

    /** Builds a download link wrapping a button that generates CSV content on click. */
    public static Anchor csvExportAnchor(String buttonText, String fileName, Supplier<String> csvSupplier) {
        DownloadHandler handler = DownloadHandler.fromInputStream(event -> {
            byte[] bytes = csvSupplier.get().getBytes(StandardCharsets.UTF_8);
            return new DownloadResponse(
                    new ByteArrayInputStream(bytes),
                    fileName,
                    "text/csv; charset=UTF-8",
                    bytes.length);
        });
        Anchor anchor = new Anchor();
        anchor.setHref(handler);
        anchor.getElement().setAttribute("download", true);
        anchor.addClassName("csv-download-anchor");
        Button btn = new Button(buttonText, VaadinIcon.DOWNLOAD.create());
        anchor.add(btn);
        return anchor;
    }
}
