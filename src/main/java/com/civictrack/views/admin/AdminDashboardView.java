package com.civictrack.views.admin;

import com.civictrack.domain.Complaint;
import com.civictrack.domain.ComplaintCategory;
import com.civictrack.domain.UserRoles;
import com.civictrack.service.ComplaintService;
import com.civictrack.service.DashboardStatsDto;
import com.civictrack.views.shared.MainLayout;
import com.civictrack.views.components.ViewHelper;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;

@Route(value = "admin", layout = MainLayout.class)
@PageTitle("Dashboard | CivicTrack")
@RolesAllowed("ROLE_" + UserRoles.ADMIN)
public class AdminDashboardView extends VerticalLayout {

    public AdminDashboardView(ComplaintService service) {
        DashboardStatsDto s = service.getDashboardStats();

        // ── Status & SLA summary cards ────────────────────────────────────────
        Div stats = new Div(
                ViewHelper.statCard("Total complaints", s.total(), "stat-total"),
                ViewHelper.statCard("Reported", s.reported(), "stat-reported"),
                ViewHelper.statCard("Under review", s.underReview(), "stat-review"),
                ViewHelper.statCard("In progress", s.inProgress(), "stat-progress"),
                ViewHelper.statCard("Resolved", s.resolved(), "stat-resolved"),
                ViewHelper.statCard("Reopened", s.reopened(), "stat-reopened"),
                ViewHelper.statCard("Overdue SLA", s.overdue(), "stat-overdue"));
        stats.addClassName("stat-grid");

        // ── Category breakdown ────────────────────────────────────────────────
        Div categoryGrid = new Div();
        categoryGrid.addClassName("stat-grid");
        for (ComplaintCategory cat : ComplaintCategory.values()) {
            long count = s.byCategory().getOrDefault(cat, 0L);
            categoryGrid.add(ViewHelper.statCard(cat.getLabel(), count, "stat-category"));
        }

        // ── Recent complaints grid ────────────────────────────────────────────
        Grid<Complaint> recent = new Grid<>(Complaint.class, false);
        recent.addColumn(Complaint::getComplaintCode).setHeader("Tracking ID").setAutoWidth(true);
        recent.addColumn(Complaint::getTitle).setHeader("Title").setFlexGrow(2);
        recent.addColumn(c -> c.getCategory().getLabel()).setHeader("Category").setAutoWidth(true);
        recent.addComponentColumn(c -> ViewHelper.priorityBadge(c.getPriority())).setHeader("Priority").setAutoWidth(true);
        recent.addComponentColumn(c -> ViewHelper.statusBadge(c.getStatus())).setHeader("Status").setAutoWidth(true);
        recent.addComponentColumn(ViewHelper::slaBadge).setHeader("SLA").setAutoWidth(true);
        recent.addColumn(c -> ViewHelper.dateTime(c.getCreatedAt())).setHeader("Submitted").setAutoWidth(true);
        recent.setItems(service.getRecentComplaints());
        recent.setAllRowsVisible(true);

        add(new H2("Administrator dashboard"),
                stats,
                new H3("Complaints by category"),
                categoryGrid,
                new H3("Recent complaints"),
                recent);
    }
}
