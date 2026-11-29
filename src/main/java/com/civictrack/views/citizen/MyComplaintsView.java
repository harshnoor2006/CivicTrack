package com.civictrack.views.citizen;

import com.civictrack.domain.Complaint;
import com.civictrack.domain.ComplaintStatus;
import com.civictrack.domain.UserRoles;
import com.civictrack.service.ComplaintServiceException;
import com.civictrack.service.ComplaintService;
import com.civictrack.service.PhotoStorageService;
import com.civictrack.views.shared.MainLayout;
import com.civictrack.views.components.ComplaintWorkflowDialogs;
import com.civictrack.views.components.ComplaintDetailsDialog;
import com.civictrack.views.components.ViewHelper;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;

@Route(value = "my-complaints", layout = MainLayout.class)
@PageTitle("My complaints | CivicTrack")
@RolesAllowed("ROLE_" + UserRoles.CITIZEN)
public class MyComplaintsView extends VerticalLayout {

    private final ComplaintService service;
    private final PhotoStorageService photoStorage;
    private final Grid<Complaint> grid = new Grid<>(Complaint.class, false);
    private final TextField codeField = new TextField();
    private final Div stats = new Div();

    public MyComplaintsView(ComplaintService service, PhotoStorageService photoStorage) {
        this.service = service;
        this.photoStorage = photoStorage;
        setSizeFull();
        stats.addClassName("stat-grid");

        Paragraph subtitle = new Paragraph("Submit civic issues, track resolution progress, and review completed repairs.");
        subtitle.addClassName("welcome-banner-subtitle");
        Div bannerText = new Div(new H2("My complaints"), subtitle);
        bannerText.addClassName("welcome-banner-text");

        Button reportBtn = new Button("Report new issue", VaadinIcon.PLUS_CIRCLE.create(),
                e -> getUI().ifPresent(ui -> ui.navigate(SubmitComplaintView.class)));
        reportBtn.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Div bannerActions = new Div(reportBtn);
        bannerActions.addClassName("welcome-actions");

        Div banner = new Div(bannerText, bannerActions);
        banner.addClassName("welcome-banner");

        codeField.setPlaceholder("Tracking code, e.g. CT-1A2B3C4D");
        codeField.setClearButtonVisible(true);
        codeField.setWidth("300px");
        Button track = new Button("Track", e -> track());
        track.addThemeVariants(ButtonVariant.LUMO_PRIMARY);

        grid.addColumn(Complaint::getComplaintCode).setHeader("Tracking ID").setAutoWidth(true);
        grid.addColumn(Complaint::getTitle).setHeader("Title").setFlexGrow(2);
        grid.addColumn(c -> c.getCategory().getLabel()).setHeader("Category").setAutoWidth(true);
        grid.addComponentColumn(c -> ViewHelper.priorityBadge(c.getPriority())).setHeader("Priority").setAutoWidth(true);
        grid.addComponentColumn(c -> ViewHelper.statusBadge(c.getStatus())).setHeader("Status").setAutoWidth(true);
        grid.addComponentColumn(ViewHelper::slaBadge).setHeader("SLA").setAutoWidth(true);
        grid.addColumn(c -> ViewHelper.dateTime(c.getCreatedAt())).setHeader("Submitted").setAutoWidth(true);
        grid.addComponentColumn(this::actions).setHeader("Actions").setAutoWidth(true).setFlexGrow(0);
        grid.addItemDoubleClickListener(e -> openDetails(e.getItem()));
        grid.setPartNameGenerator(c -> c.isOverdue() ? "overdue-row" : null);
        grid.setEmptyStateComponent(ViewHelper.emptyState(
                VaadinIcon.CLIPBOARD_TEXT,
                "No complaints submitted yet",
                "Use 'Report new issue' above or 'Submit complaint' in the menu to report a civic issue."));
        grid.setSizeFull();

        HorizontalLayout toolbar = new HorizontalLayout(codeField, track);
        toolbar.setPadding(false);
        toolbar.addClassName("toolbar-row");

        Div card = new Div(toolbar, grid);
        card.addClassNames("section-card", "grid-card");
        add(banner, stats, card);
        refresh();
    }

    private HorizontalLayout actions(Complaint c) {
        HorizontalLayout row = new HorizontalLayout();
        row.setSpacing(false);
        if (c.getStatus().canTransitionTo(ComplaintStatus.CLOSED)) {
            Button close = new Button("Close", e -> openCloseDialog(c));
            close.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SUCCESS, ButtonVariant.LUMO_SMALL);
            row.add(close);
        }
        if (c.getStatus().canTransitionTo(ComplaintStatus.REOPENED)) {
            Button reopen = new Button("Reopen", e -> openReopenDialog(c));
            reopen.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_WARNING, ButtonVariant.LUMO_SMALL);
            row.add(reopen);
        }
        Button details = new Button("Details", e -> openDetails(c));
        details.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        row.add(details);
        return row;
    }

    private void openCloseDialog(Complaint c) {
        ComplaintWorkflowDialogs.openNoteDialog(
                "Close " + c.getComplaintCode(),
                "Confirm that this issue has been resolved to your satisfaction.",
                "Feedback (optional)",
                false,
                "",
                "Confirm & close",
                ButtonVariant.LUMO_SUCCESS,
                note -> run(() -> {
                    service.closeComplaint(c.getId(), note);
                    ViewHelper.success(c.getComplaintCode() + " has been closed.");
                }));
    }

    private void openReopenDialog(Complaint c) {
        ComplaintWorkflowDialogs.openNoteDialog(
                "Reopen " + c.getComplaintCode(),
                "Explain why the issue is not resolved yet. An administrator will review and assign it.",
                "Reason for reopening",
                true,
                "Please explain why you are reopening this complaint.",
                "Reopen complaint",
                ButtonVariant.LUMO_WARNING,
                reason -> run(() -> {
                    service.reopenComplaint(c.getId(), reason);
                    ViewHelper.success(c.getComplaintCode() + " has been reopened.");
                }));
    }

    private void refresh() {
        try {
            List<Complaint> mine = service.getMyComplaints();
            grid.setItems(mine);
            long awaitingReview = mine.stream().filter(c -> c.getStatus() == ComplaintStatus.RESOLVED).count();
            long closed = mine.stream().filter(c -> c.getStatus() == ComplaintStatus.CLOSED).count();
            long active = mine.stream()
                    .filter(c -> c.getStatus() != ComplaintStatus.RESOLVED
                            && c.getStatus() != ComplaintStatus.CLOSED
                            && c.getStatus() != ComplaintStatus.REJECTED)
                    .count();
            stats.removeAll();
            stats.add(
                    ViewHelper.statCard("Total submitted", mine.size(), "stat-total", VaadinIcon.CLIPBOARD_TEXT),
                    ViewHelper.statCard("In progress", active, "stat-progress", VaadinIcon.TOOLS),
                    ViewHelper.statCard("Awaiting my review", awaitingReview, "stat-reported", VaadinIcon.CLOCK),
                    ViewHelper.statCard("Closed", closed, "stat-resolved", VaadinIcon.CHECK_CIRCLE));
        } catch (AccessDeniedException ex) {
            ViewHelper.error(ex.getMessage());
        }
    }

    private void track() {
        String code = codeField.getValue();
        if (code == null || code.isBlank()) {
            codeField.setInvalid(true);
            codeField.setErrorMessage("Enter a tracking code, e.g. CT-1A2B3C4D.");
            return;
        }
        codeField.setInvalid(false);
        try {
            openDetails(service.trackByCode(code));
        } catch (ComplaintServiceException | AccessDeniedException ex) {
            ViewHelper.error(ex.getMessage());
        }
    }

    private void openDetails(Complaint c) {
        try {
            new ComplaintDetailsDialog(c, service.getHistory(c.getId()), photoStorage, service).open();
        } catch (ComplaintServiceException | AccessDeniedException ex) {
            ViewHelper.error(ex.getMessage());
        }
    }

    private void run(Runnable action) {
        try {
            action.run();
        } catch (ComplaintServiceException | AccessDeniedException ex) {
            ViewHelper.error(ex.getMessage());
        }
        refresh();
    }
}
