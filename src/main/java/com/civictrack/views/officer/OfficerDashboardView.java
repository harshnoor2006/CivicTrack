package com.civictrack.views.officer;

import com.civictrack.domain.Complaint;
import com.civictrack.domain.ComplaintStatus;
import com.civictrack.domain.UserRoles;
import com.civictrack.service.ComplaintService;
import com.civictrack.service.ComplaintServiceException;
import com.civictrack.service.PhotoStorageService;
import com.civictrack.views.components.ComplaintDetailsDialog;
import com.civictrack.views.components.PhotoUploadField;
import com.civictrack.views.components.ViewHelper;
import com.civictrack.views.shared.MainLayout;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;

@Route(value = "officer", layout = MainLayout.class)
@PageTitle("My assignments | CivicTrack")
@RolesAllowed("ROLE_" + UserRoles.OFFICER)
public class OfficerDashboardView extends VerticalLayout {

    private enum FilterMode { ALL, TO_START, IN_PROGRESS, OVERDUE }

    private final ComplaintService service;
    private final PhotoStorageService photoStorage;
    private final Grid<Complaint> grid = new Grid<>(Complaint.class, false);
    private final Div stats = new Div();
    private final Button allBtn = new Button("All", e -> selectFilter(FilterMode.ALL));
    private final Button toStartBtn = new Button("To start", e -> selectFilter(FilterMode.TO_START));
    private final Button inProgressBtn = new Button("In progress", e -> selectFilter(FilterMode.IN_PROGRESS));
    private final Button overdueBtn = new Button("Overdue", e -> selectFilter(FilterMode.OVERDUE));

    private FilterMode activeFilter = FilterMode.ALL;
    private List<Complaint> allAssigned = List.of();

    public OfficerDashboardView(ComplaintService service, PhotoStorageService photoStorage) {
        this.service = service;
        this.photoStorage = photoStorage;
        setSizeFull();
        stats.addClassName("stat-grid");

        Paragraph subtitle = new Paragraph("Start assigned field work, upload after-repair photos, and watch SLA deadlines.");
        subtitle.addClassName("welcome-banner-subtitle");
        Div bannerText = new Div(new H2("My assigned complaints"), subtitle);
        bannerText.addClassName("welcome-banner-text");

        Button refreshBtn = new Button("Refresh", VaadinIcon.REFRESH.create(), e -> refresh());
        Div bannerActions = new Div(refreshBtn);
        bannerActions.addClassName("welcome-actions");

        Div banner = new Div(bannerText, bannerActions);
        banner.addClassName("welcome-banner");

        grid.addColumn(Complaint::getComplaintCode).setHeader("Tracking ID").setAutoWidth(true);
        grid.addColumn(Complaint::getTitle).setHeader("Title").setFlexGrow(2);
        grid.addColumn(c -> c.getCategory().getLabel()).setHeader("Category").setAutoWidth(true);
        grid.addComponentColumn(c -> ViewHelper.priorityBadge(c.getPriority())).setHeader("Priority").setAutoWidth(true);
        grid.addComponentColumn(c -> ViewHelper.statusBadge(c.getStatus())).setHeader("Status").setAutoWidth(true);
        grid.addComponentColumn(ViewHelper::slaBadge).setHeader("SLA").setAutoWidth(true);
        grid.addColumn(Complaint::getLocation).setHeader("Location").setFlexGrow(1);
        grid.addColumn(c -> ViewHelper.dateTime(c.getUpdatedAt())).setHeader("Updated").setAutoWidth(true);
        grid.addComponentColumn(this::actions).setHeader("Actions").setAutoWidth(true).setFlexGrow(0);
        grid.addItemDoubleClickListener(e -> openDetails(e.getItem()));
        grid.setPartNameGenerator(c -> c.isOverdue() ? "overdue-row" : null);
        grid.setEmptyStateComponent(ViewHelper.emptyState(
                VaadinIcon.CLIPBOARD_CHECK,
                "No matching complaints",
                "Try another filter pill or check back when an administrator assigns a civic issue."));
        grid.setSizeFull();

        Div filterPills = new Div(allBtn, toStartBtn, inProgressBtn, overdueBtn);
        filterPills.addClassName("filter-pills");

        Div card = new Div(filterPills, grid);
        card.addClassNames("section-card", "grid-card");
        add(banner, stats, card);
        refresh();
    }

    private HorizontalLayout actions(Complaint c) {
        HorizontalLayout row = new HorizontalLayout();
        row.setSpacing(false);
        if (c.getStatus() == ComplaintStatus.ASSIGNED) {
            Button start = new Button("Start work", e -> confirmStart(c));
            start.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_SMALL);
            row.add(start);
        }
        if (c.getStatus() == ComplaintStatus.IN_PROGRESS) {
            Button resolve = new Button("Mark resolved", e -> openResolveDialog(c));
            resolve.addThemeVariants(ButtonVariant.LUMO_SUCCESS, ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_SMALL);
            row.add(resolve);
        }
        Button details = new Button("Details", e -> openDetails(c));
        details.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        row.add(details);
        return row;
    }

    private void selectFilter(FilterMode mode) {
        this.activeFilter = mode;
        applyFilter();
    }

    private void refresh() {
        try {
            allAssigned = service.getAssignedComplaints();
            long toStart = count(allAssigned, ComplaintStatus.ASSIGNED);
            long inProgress = count(allAssigned, ComplaintStatus.IN_PROGRESS);
            long resolved = count(allAssigned, ComplaintStatus.RESOLVED);
            long overdue = allAssigned.stream().filter(Complaint::isOverdue).count();

            allBtn.setText("All (" + allAssigned.size() + ")");
            toStartBtn.setText("To start (" + toStart + ")");
            inProgressBtn.setText("In progress (" + inProgress + ")");
            overdueBtn.setText("Overdue (" + overdue + ")");

            stats.removeAll();
            stats.add(
                    ViewHelper.statCard("Assigned to me", allAssigned.size(), "stat-total", VaadinIcon.TASKS),
                    ViewHelper.statCard("To start", toStart, "stat-reported", VaadinIcon.CLOCK),
                    ViewHelper.statCard("In progress", inProgress, "stat-progress", VaadinIcon.TOOLS),
                    ViewHelper.statCard("Resolved", resolved, "stat-resolved", VaadinIcon.CHECK_CIRCLE),
                    ViewHelper.statCard("Overdue SLA", overdue, "stat-overdue", VaadinIcon.WARNING));
            applyFilter();
        } catch (AccessDeniedException ex) {
            ViewHelper.error(ex.getMessage());
        }
    }

    private void applyFilter() {
        setPillActive(allBtn, activeFilter == FilterMode.ALL);
        setPillActive(toStartBtn, activeFilter == FilterMode.TO_START);
        setPillActive(inProgressBtn, activeFilter == FilterMode.IN_PROGRESS);
        setPillActive(overdueBtn, activeFilter == FilterMode.OVERDUE);

        List<Complaint> filtered = switch (activeFilter) {
            case TO_START -> allAssigned.stream().filter(c -> c.getStatus() == ComplaintStatus.ASSIGNED).toList();
            case IN_PROGRESS -> allAssigned.stream().filter(c -> c.getStatus() == ComplaintStatus.IN_PROGRESS).toList();
            case OVERDUE -> allAssigned.stream().filter(Complaint::isOverdue).toList();
            case ALL -> allAssigned;
        };
        grid.setItems(filtered);
    }

    private void setPillActive(Button btn, boolean active) {
        btn.removeThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_TERTIARY);
        btn.addThemeVariants(ButtonVariant.LUMO_SMALL,
                active ? ButtonVariant.LUMO_PRIMARY : ButtonVariant.LUMO_TERTIARY);
    }

    private long count(List<Complaint> list, ComplaintStatus status) {
        return list.stream().filter(c -> c.getStatus() == status).count();
    }

    private void confirmStart(Complaint c) {
        ConfirmDialog d = new ConfirmDialog();
        d.setHeader("Start work");
        d.setText("Mark " + c.getComplaintCode() + " as in progress?");
        d.setCancelable(true);
        d.setConfirmText("Start work");
        d.addConfirmListener(e -> run(() -> {
            service.startWork(c.getId());
            ViewHelper.success(c.getComplaintCode() + " is now in progress.");
        }));
        d.open();
    }

    private void openResolveDialog(Complaint c) {
        Dialog d = new Dialog();
        d.setHeaderTitle("Resolve " + c.getComplaintCode());
        d.setWidth("500px");
        d.setMaxWidth("95vw");

        TextArea noteField = new TextArea("Resolution note");
        noteField.setRequiredIndicatorVisible(true);
        noteField.setMaxLength(500);
        noteField.setHelperText("Maximum 500 characters");
        noteField.setWidthFull();

        PhotoUploadField proofPhoto =
                new PhotoUploadField("Optional resolution proof photo (JPG, PNG, or WebP, max 5 MB)");

        d.add(new Paragraph("Describe what was done and optionally attach an after-repair photo."),
                noteField, proofPhoto);

        Button submit = new Button("Mark resolved", e -> {
            String note = noteField.getValue() == null ? "" : noteField.getValue().trim();
            if (note.isBlank()) {
                noteField.setInvalid(true);
                noteField.setErrorMessage("A resolution note is required.");
                return;
            }
            if (note.length() > 500) {
                noteField.setInvalid(true);
                noteField.setErrorMessage("Text must be 500 characters or fewer.");
                return;
            }
            noteField.setInvalid(false);

            String storedPhoto = null;
            try {
                storedPhoto = proofPhoto.storeIfPresent(photoStorage);
                service.resolveComplaint(c.getId(), note, storedPhoto);
                ViewHelper.success(c.getComplaintCode() + " marked as resolved.");
                d.close();
                refresh();
            } catch (ComplaintServiceException | AccessDeniedException ex) {
                photoStorage.deleteQuietly(storedPhoto);
                ViewHelper.error(ex.getMessage());
            }
        });
        submit.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_SUCCESS);

        d.getFooter().add(new Button("Cancel", e -> d.close()), submit);
        d.open();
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
