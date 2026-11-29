package com.civictrack.views.admin;

import com.civictrack.domain.AppUser;
import com.civictrack.domain.Complaint;
import com.civictrack.domain.ComplaintPriority;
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
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.spring.data.VaadinSpringDataHelpers;
import jakarta.annotation.security.RolesAllowed;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.stream.Stream;

@Route(value = "admin/complaints", layout = MainLayout.class)
@PageTitle("All complaints | CivicTrack")
@RolesAllowed("ROLE_" + UserRoles.ADMIN)
public class AdminComplaintsView extends VerticalLayout {

    private final ComplaintService service;
    private final PhotoStorageService photoStorage;
    private final Grid<Complaint> grid = new Grid<>(Complaint.class, false);
    private final TextField search = new TextField();
    private final ComboBox<ComplaintStatus> statusFilter = new ComboBox<>();
    private final ComboBox<ComplaintPriority> priorityFilter = new ComboBox<>();

    public AdminComplaintsView(ComplaintService service, PhotoStorageService photoStorage) {
        this.service = service;
        this.photoStorage = photoStorage;
        setSizeFull();

        search.setPlaceholder("Search by ID, title or location");
        search.setPrefixComponent(VaadinIcon.SEARCH.create());
        search.setClearButtonVisible(true);
        search.setWidth("300px");
        search.setValueChangeMode(ValueChangeMode.LAZY);
        search.addValueChangeListener(e -> refresh());

        statusFilter.setPlaceholder("All statuses");
        statusFilter.setItems(ComplaintStatus.values());
        statusFilter.setItemLabelGenerator(ComplaintStatus::getLabel);
        statusFilter.setClearButtonVisible(true);
        statusFilter.addValueChangeListener(e -> refresh());

        priorityFilter.setPlaceholder("All priorities");
        priorityFilter.setItems(ComplaintPriority.values());
        priorityFilter.setItemLabelGenerator(ComplaintPriority::getLabel);
        priorityFilter.setClearButtonVisible(true);
        priorityFilter.addValueChangeListener(e -> refresh());

        Button refreshBtn = new Button("Refresh", VaadinIcon.REFRESH.create(), e -> refresh());
        Anchor exportAnchor = ViewHelper.csvExportAnchor(
                "Export CSV",
                "civictrack-complaints.csv",
                () -> service.exportComplaintsCsv(
                        search.getValue(),
                        statusFilter.getValue(),
                        priorityFilter.getValue()));

        HorizontalLayout toolbar = new HorizontalLayout(search, statusFilter, priorityFilter, refreshBtn, exportAnchor);
        toolbar.setPadding(false);
        toolbar.addClassName("toolbar-row");

        configureGrid();
        Div card = new Div(toolbar, grid);
        card.addClassNames("section-card", "grid-card");
        add(new H2("All complaints"), card);
        refresh();
    }

    private void configureGrid() {
        grid.addColumn(Complaint::getComplaintCode).setHeader("Tracking ID").setAutoWidth(true);
        grid.addColumn(Complaint::getTitle).setHeader("Title").setFlexGrow(2);
        grid.addColumn(c -> c.getCategory().getLabel()).setHeader("Category").setAutoWidth(true);
        grid.addComponentColumn(c -> ViewHelper.priorityBadge(c.getPriority())).setHeader("Priority").setAutoWidth(true);
        grid.addComponentColumn(c -> ViewHelper.statusBadge(c.getStatus())).setHeader("Status").setAutoWidth(true);
        grid.addComponentColumn(ViewHelper::slaBadge).setHeader("SLA").setAutoWidth(true);
        grid.addColumn(Complaint::getLocation).setHeader("Location").setFlexGrow(1);
        grid.addColumn(c -> c.getAssignedOfficer() == null ? "-" : c.getAssignedOfficer().getFullName())
                .setHeader("Officer").setAutoWidth(true);
        grid.addColumn(c -> ViewHelper.dateTime(c.getCreatedAt())).setHeader("Submitted").setAutoWidth(true);
        grid.addComponentColumn(this::actions).setHeader("Actions").setAutoWidth(true).setFlexGrow(0);
        grid.addItemDoubleClickListener(e -> openDetails(e.getItem()));
        grid.setPartNameGenerator(c -> c.isOverdue() ? "overdue-row" : null);
        grid.setEmptyStateComponent(ViewHelper.emptyState(
                VaadinIcon.SEARCH, "No matching complaints", "Try clearing your search or status/priority filters."));
        grid.setSizeFull();
        grid.setPageSize(25);
        grid.setItems(
                query -> {
                    try {
                        return service.searchComplaints(
                                search.getValue(),
                                statusFilter.getValue(),
                                priorityFilter.getValue(),
                                VaadinSpringDataHelpers.toSpringPageRequest(query)).stream();
                    } catch (AccessDeniedException ex) {
                        ViewHelper.error(ex.getMessage());
                        return Stream.empty();
                    }
                },
                query -> {
                    try {
                        return (int) service.countComplaints(
                                search.getValue(), statusFilter.getValue(), priorityFilter.getValue());
                    } catch (AccessDeniedException ex) {
                        return 0;
                    }
                });
    }

    private HorizontalLayout actions(Complaint c) {
        HorizontalLayout row = new HorizontalLayout();
        row.setSpacing(false);
        ComplaintStatus s = c.getStatus();
        if (s == ComplaintStatus.REPORTED) {
            row.add(small("Review", e -> confirmReview(c)));
        }
        if (s.canTransitionTo(ComplaintStatus.ASSIGNED)) {
            Button assign = small("Assign officer", e -> openAssignDialog(c));
            assign.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
            row.add(assign);
        }
        if (c.isSlaActive()) {
            row.add(small("Priority", e -> openPriorityDialog(c)));
        }
        if (s.canTransitionTo(ComplaintStatus.REJECTED)) {
            Button reject = small("Reject", e -> openRejectDialog(c));
            reject.addThemeVariants(ButtonVariant.LUMO_ERROR);
            row.add(reject);
        }
        if (s.canTransitionTo(ComplaintStatus.CLOSED)) {
            Button close = small("Close", e -> openCloseDialog(c));
            close.addThemeVariants(ButtonVariant.LUMO_SUCCESS);
            row.add(close);
        }
        if (s.canTransitionTo(ComplaintStatus.REOPENED)) {
            Button reopen = small("Reopen", e -> openReopenDialog(c));
            reopen.addThemeVariants(ButtonVariant.LUMO_WARNING);
            row.add(reopen);
        }
        row.add(small("Details", e -> openDetails(c)));
        return row;
    }

    private Button small(String text, com.vaadin.flow.component.ComponentEventListener<
            com.vaadin.flow.component.ClickEvent<Button>> listener) {
        Button b = new Button(text, listener);
        b.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        return b;
    }

    private void refresh() {
        grid.getDataProvider().refreshAll();
    }

    // ---- Review -----------------------------------------------------------------

    private void confirmReview(Complaint c) {
        ConfirmDialog d = new ConfirmDialog();
        d.setHeader("Review complaint");
        d.setText("Move " + c.getComplaintCode() + " to 'Under review'?");
        d.setCancelable(true);
        d.setConfirmText("Start review");
        d.addConfirmListener(e -> run(() -> {
            service.reviewComplaint(c.getId());
            ViewHelper.success(c.getComplaintCode() + " is now under review.");
        }));
        d.open();
    }

    // ---- Reject -----------------------------------------------------------------

    private void openRejectDialog(Complaint c) {
        ComplaintWorkflowDialogs.openNoteDialog(
                "Reject " + c.getComplaintCode(),
                "The reason is saved in the complaint history and shown to the citizen.",
                "Rejection reason",
                true,
                "A rejection reason is required.",
                "Reject complaint",
                ButtonVariant.LUMO_ERROR,
                reason -> run(() -> {
                    service.rejectComplaint(c.getId(), reason);
                    ViewHelper.success(c.getComplaintCode() + " was rejected.");
                }));
    }

    // ---- Close / Reopen ---------------------------------------------------------

    private void openCloseDialog(Complaint c) {
        ComplaintWorkflowDialogs.openNoteDialog(
                "Close " + c.getComplaintCode(),
                "Closing marks this complaint as finally completed. No further changes can be made afterward.",
                "Closing note (optional)",
                false,
                "",
                "Close complaint",
                ButtonVariant.LUMO_SUCCESS,
                note -> run(() -> {
                    service.closeComplaint(c.getId(), note);
                    ViewHelper.success(c.getComplaintCode() + " has been closed.");
                }));
    }

    private void openReopenDialog(Complaint c) {
        ComplaintWorkflowDialogs.openNoteDialog(
                "Reopen " + c.getComplaintCode(),
                "Reopening moves this complaint back to the assignment queue so an officer can address it again.",
                "Reason for reopening",
                true,
                "Please provide a reason for reopening this complaint.",
                "Reopen complaint",
                ButtonVariant.LUMO_WARNING,
                reason -> run(() -> {
                    service.reopenComplaint(c.getId(), reason);
                    ViewHelper.success(c.getComplaintCode() + " has been reopened.");
                }));
    }

    // ---- Assign officer ---------------------------------------------------------

    private void openAssignDialog(Complaint c) {
        List<AppUser> officers;
        try {
            officers = service.getActiveOfficers();
        } catch (AccessDeniedException ex) {
            ViewHelper.error(ex.getMessage());
            return;
        }
        if (officers.isEmpty()) {
            ViewHelper.error("There are no active officers to assign.");
            return;
        }

        Dialog d = new Dialog();
        d.setHeaderTitle("Assign officer - " + c.getComplaintCode());
        ComboBox<AppUser> officer = new ComboBox<>("Officer");
        officer.setItems(officers);
        officer.setItemLabelGenerator(u -> {
            long workload = getWorkload(u.getId());
            return u.getFullName() + " (" + u.getEmail() + ")"
                    + (workload > 0 ? "  –  " + workload + " active" : "");
        });
        officer.setRequiredIndicatorVisible(true);
        officer.setWidth("420px");
        officer.setMaxWidth("90vw");
        d.add(officer);

        Button assign = new Button("Assign", e -> {
            if (officer.isEmpty()) {
                officer.setInvalid(true);
                officer.setErrorMessage("Please select an officer from the list.");
                return;
            }
            confirmAssign(d, c, officer.getValue());
        });
        assign.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        d.getFooter().add(new Button("Cancel", e -> d.close()), assign);
        d.open();
    }

    private void confirmAssign(Dialog parent, Complaint c, AppUser officer) {
        ConfirmDialog confirm = new ConfirmDialog();
        confirm.setHeader("Confirm assignment");
        confirm.setText("Assign " + c.getComplaintCode() + " to " + officer.getFullName() + "?");
        confirm.setCancelable(true);
        confirm.setConfirmText("Assign");
        confirm.addConfirmListener(e -> run(() -> {
            service.assignOfficer(c.getId(), officer.getId());
            ViewHelper.success(c.getComplaintCode() + " assigned to " + officer.getFullName() + ".");
            parent.close();
        }));
        confirm.open();
    }

    // ---- Priority ---------------------------------------------------------------

    private void openPriorityDialog(Complaint c) {
        Dialog d = new Dialog();
        d.setHeaderTitle("Set priority - " + c.getComplaintCode());
        ComboBox<ComplaintPriority> picker = new ComboBox<>("Priority");
        picker.setItems(ComplaintPriority.values());
        picker.setItemLabelGenerator(p -> p.getLabel() + " (" + p.getSlaHours() + "h SLA)");
        picker.setValue(c.getPriority());
        picker.setRequiredIndicatorVisible(true);
        picker.setWidth("320px");
        d.add(picker);

        Button save = new Button("Update priority", e -> {
            if (picker.isEmpty()) {
                picker.setInvalid(true);
                picker.setErrorMessage("Select a priority.");
                return;
            }
            run(() -> {
                service.updatePriority(c.getId(), picker.getValue());
                ViewHelper.success(c.getComplaintCode() + " priority set to " + picker.getValue().getLabel() + ".");
                d.close();
            });
        });
        save.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        d.getFooter().add(new Button("Cancel", e -> d.close()), save);
        d.open();
    }

    // ---- Details / helpers ------------------------------------------------------

    private void openDetails(Complaint c) {
        try {
            new ComplaintDetailsDialog(c, service.getHistory(c.getId()), photoStorage, service).open();
        } catch (ComplaintServiceException | AccessDeniedException ex) {
            ViewHelper.error(ex.getMessage());
        }
    }

    /** Runs a service action, reports business errors, and refreshes the table. */
    private void run(Runnable action) {
        try {
            action.run();
        } catch (ComplaintServiceException | AccessDeniedException ex) {
            ViewHelper.error(ex.getMessage());
        }
        refresh();
    }

    /** Returns the number of active complaints for the given officer (0 on any error). */
    private long getWorkload(Long officerId) {
        try {
            return service.getOfficerActiveWorkload(officerId);
        } catch (Exception e) {
            return 0;
        }
    }
}
