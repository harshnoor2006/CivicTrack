package com.civictrack.views.components;

import com.civictrack.domain.Complaint;
import com.civictrack.domain.ComplaintPriority;
import com.civictrack.domain.ComplaintStatus;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.server.streams.DownloadHandler;
import com.vaadin.flow.server.streams.DownloadResponse;

import java.io.ByteArrayInputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** Static helper methods shared by all views: date formatting, status/priority/SLA badges, images, stat cards, and toasts. */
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
        Span number = new Span(String.valueOf(value));
        number.addClassName("stat-value");
        Span text = new Span(label);
        text.addClassName("stat-label");
        Div card = new Div(number, text);
        card.addClassNames("stat-card", cssClass);
        return card;
    }

    public static void success(String message) {
        Notification n = Notification.show(message, 4000, Notification.Position.TOP_END);
        n.addThemeVariants(NotificationVariant.SUCCESS);
    }

    public static void error(String message) {
        Notification n = Notification.show(message, 6000, Notification.Position.TOP_END);
        n.addThemeVariants(NotificationVariant.ERROR);
    }
}
