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

    private final ComplaintService service;
    private final PhotoStorageService photoStorage;
    private final Grid<Complaint> grid = new Grid<>(Complaint.class, false);
    private final Div stats = new Div();

    public OfficerDashboardView(ComplaintService service, PhotoStorageService photoStorage) {
        this.service = service;
        this.photoStorage = photoStorage;
        setSizeFull();
        stats.addClassName("stat-grid");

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
                "No complaints assigned yet",
                "When an administrator assigns a civic issue to you, it will appear here."));
        grid.setSizeFull();

        Div card = new Div(grid);
        card.addClassNames("section-card", "grid-card");
        add(new H2("My assigned complaints"), stats, card);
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

    private void refresh() {
        try {
            List<Complaint> mine = service.getAssignedComplaints();
            grid.setItems(mine);
            long overdue = mine.stream().filter(Complaint::isOverdue).count();
            stats.removeAll();
            stats.add(
                    ViewHelper.statCard("Assigned to me", mine.size(), "stat-total", VaadinIcon.TASKS),
                    ViewHelper.statCard("To start", count(mine, ComplaintStatus.ASSIGNED), "stat-reported", VaadinIcon.CLOCK),
                    ViewHelper.statCard("In progress", count(mine, ComplaintStatus.IN_PROGRESS), "stat-progress", VaadinIcon.TOOLS),
                    ViewHelper.statCard("Resolved", count(mine, ComplaintStatus.RESOLVED), "stat-resolved", VaadinIcon.CHECK_CIRCLE),
                    ViewHelper.statCard("Overdue SLA", overdue, "stat-overdue", VaadinIcon.WARNING));
        } catch (AccessDeniedException ex) {
            ViewHelper.error(ex.getMessage());
        }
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
