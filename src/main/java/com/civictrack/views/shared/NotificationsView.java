package com.civictrack.views.shared;

import com.civictrack.domain.AppNotification;
import com.civictrack.domain.Complaint;
import com.civictrack.service.ComplaintServiceException;
import com.civictrack.service.ComplaintService;
import com.civictrack.service.NotificationService;
import com.civictrack.service.PhotoStorageService;
import com.civictrack.views.components.ComplaintDetailsDialog;
import com.civictrack.views.components.ViewHelper;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.PermitAll;
import org.springframework.security.access.AccessDeniedException;

@Route(value = "notifications", layout = MainLayout.class)
@PageTitle("Notifications | CivicTrack")
@PermitAll
public class NotificationsView extends VerticalLayout {

    private final NotificationService notificationService;
    private final ComplaintService complaintService;
    private final PhotoStorageService photoStorage;
    private final Grid<AppNotification> grid = new Grid<>(AppNotification.class, false);
    private final Span summary = new Span();

    public NotificationsView(NotificationService notificationService,
                             ComplaintService complaintService,
                             PhotoStorageService photoStorage) {
        this.notificationService = notificationService;
        this.complaintService = complaintService;
        this.photoStorage = photoStorage;
        setSizeFull();

        Button markAll = new Button("Mark all as read", VaadinIcon.CHECK_CIRCLE.create(), e -> markAllAsRead());
        Button refreshBtn = new Button("Refresh", VaadinIcon.REFRESH.create(), e -> refresh());

        HorizontalLayout toolbar = new HorizontalLayout(summary, markAll, refreshBtn);
        toolbar.setAlignItems(Alignment.CENTER);

        grid.addComponentColumn(this::titleCell).setHeader("Notification").setAutoWidth(true).setFlexGrow(1);
        grid.addColumn(AppNotification::getMessage).setHeader("Details").setFlexGrow(2);
        grid.addColumn(n -> n.getComplaint() == null ? "-" : n.getComplaint().getComplaintCode())
                .setHeader("Tracking ID").setAutoWidth(true);
        grid.addColumn(n -> ViewHelper.dateTime(n.getCreatedAt())).setHeader("Time").setAutoWidth(true);
        grid.addComponentColumn(this::actions).setHeader("Actions").setAutoWidth(true).setFlexGrow(0);
        grid.setEmptyStateComponent(ViewHelper.emptyState(
                VaadinIcon.BELL, "All caught up", "You have no notifications yet."));
        grid.setSizeFull();

        toolbar.addClassName("toolbar-row");
        Div card = new Div(toolbar, grid);
        card.addClassNames("section-card", "grid-card");
        add(new H2("Notifications"), card);
        refresh();
    }

    private Span titleCell(AppNotification n) {
        Span s = new Span((n.isRead() ? "" : "\u2022 ") + n.getTitle());
        s.addClassName(n.isRead() ? "notif-read-title" : "notif-unread-title");
        return s;
    }

    private HorizontalLayout actions(AppNotification n) {
        HorizontalLayout row = new HorizontalLayout();
        row.setSpacing(false);
        if (n.getComplaint() != null) {
            Button view = new Button("View complaint", e -> openComplaint(n));
            view.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
            row.add(view);
        }
        if (!n.isRead()) {
            Button mark = new Button("Mark read", e -> markRead(n));
            mark.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
            row.add(mark);
        }
        return row;
    }

    public void refreshFromPush() {
        refresh();
    }

    private void refresh() {
        try {
            var items = notificationService.getMyNotifications();
            long unread = items.stream().filter(n -> !n.isRead()).count();
            summary.setText(unread == 0 ? "All caught up" : unread + " unread notification" + (unread == 1 ? "" : "s"));
            grid.setItems(items);
            // Refresh the notification badge in the nav bar
            getUI().flatMap(ui -> ui.getChildren()
                    .filter(MainLayout.class::isInstance)
                    .map(MainLayout.class::cast)
                    .findFirst())
                    .ifPresent(MainLayout::refreshNotificationBadge);
        } catch (AccessDeniedException ex) {
            ViewHelper.error(ex.getMessage());
        }
    }

    private void markRead(AppNotification n) {
        try {
            notificationService.markAsRead(n.getId());
            refresh();
        } catch (ComplaintServiceException | AccessDeniedException ex) {
            ViewHelper.error(ex.getMessage());
        }
    }

    private void markAllAsRead() {
        try {
            notificationService.markAllAsRead();
            ViewHelper.success("All notifications marked as read.");
            refresh();
        } catch (AccessDeniedException ex) {
            ViewHelper.error(ex.getMessage());
        }
    }

    private void openComplaint(AppNotification n) {
        try {
            if (!n.isRead()) {
                notificationService.markAsRead(n.getId());
                refresh();
            }
            Complaint c = complaintService.trackByCode(n.getComplaint().getComplaintCode());
            new ComplaintDetailsDialog(c, complaintService.getHistory(c.getId()), photoStorage, complaintService).open();
        } catch (ComplaintServiceException | AccessDeniedException ex) {
            ViewHelper.error(ex.getMessage());
        }
    }
}
