package com.civictrack.views.admin;

import com.civictrack.domain.Complaint;
import com.civictrack.domain.ComplaintCategory;
import com.civictrack.domain.UserRoles;
import com.civictrack.service.AdminDashboardSnapshot;
import com.civictrack.service.ComplaintService;
import com.civictrack.service.ComplaintServiceException;
import com.civictrack.service.DashboardStatsDto;
import com.civictrack.service.OfficerWorkloadDto;
import com.civictrack.service.PhotoStorageService;
import com.civictrack.views.components.ComplaintDetailsDialog;
import com.civictrack.views.components.ViewHelper;
import com.civictrack.views.shared.MainLayout;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Locale;

@Route(value = "admin", layout = MainLayout.class)
@PageTitle("Dashboard | CivicTrack")
@RolesAllowed("ROLE_" + UserRoles.ADMIN)
public class AdminDashboardView extends VerticalLayout {

    public AdminDashboardView(ComplaintService service, PhotoStorageService photoStorage) {
        AdminDashboardSnapshot snap = service.getAdminDashboardSnapshot();
        DashboardStatsDto s = snap.stats();

        // ── Welcome banner & quick actions ────────────────────────────────────
        Paragraph subtitle = new Paragraph("Monitor civic volume, SLA compliance, and officer workload at a glance.");
        subtitle.addClassName("welcome-banner-subtitle");
        Div bannerText = new Div(new H2("Administrator dashboard"), subtitle);
        bannerText.addClassName("welcome-banner-text");

        Button reviewBtn = new Button("Review complaints", VaadinIcon.LIST.create(),
                e -> getUI().ifPresent(ui -> ui.navigate(AdminComplaintsView.class)));
        reviewBtn.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button usersBtn = new Button("Manage users", VaadinIcon.USERS.create(),
                e -> getUI().ifPresent(ui -> ui.navigate(AdminUsersView.class)));
        Div actions = new Div(
                reviewBtn,
                usersBtn,
                ViewHelper.csvExportAnchor("Export CSV", "civictrack-complaints.csv",
                        () -> service.exportComplaintsCsv(null, null, null)));
        actions.addClassName("welcome-actions");

        Div banner = new Div(bannerText, actions);
        banner.addClassName("welcome-banner");

        // ── Status & SLA summary cards ────────────────────────────────────────
        Div stats = new Div(
                ViewHelper.statCard("Total complaints", s.total(), "stat-total", VaadinIcon.CLIPBOARD_TEXT),
                ViewHelper.statCard("Reported", s.reported(), "stat-reported", VaadinIcon.CLOCK),
                ViewHelper.statCard("Under review", s.underReview(), "stat-review", VaadinIcon.EYE),
                ViewHelper.statCard("In progress", s.inProgress(), "stat-progress", VaadinIcon.TOOLS),
                ViewHelper.statCard("Resolved", s.resolved(), "stat-resolved", VaadinIcon.CHECK_CIRCLE),
                ViewHelper.statCard("Reopened", s.reopened(), "stat-reopened", VaadinIcon.REFRESH),
                ViewHelper.statCard("Overdue SLA", s.overdue(), "stat-overdue", VaadinIcon.WARNING));
        stats.addClassName("stat-grid");

        // ── Two-column analytics: Resolution pipeline & Officer workload ──────
        Div analyticsRow = new Div(
                buildPipelineCard(s),
                buildOfficerWorkloadCard(snap.workloads()));
        analyticsRow.addClassName("dashboard-two-col");

        // ── Visual category breakdown with proportional bars ──────────────────
        Div categoryGrid = buildCategoryGrid(s);

        // ── Recent complaints card ────────────────────────────────────────────
        Grid<Complaint> recent = new Grid<>(Complaint.class, false);
        recent.addColumn(Complaint::getComplaintCode).setHeader("Tracking ID").setAutoWidth(true);
        recent.addColumn(Complaint::getTitle).setHeader("Title").setFlexGrow(2);
        recent.addColumn(c -> c.getCategory().getLabel()).setHeader("Category").setAutoWidth(true);
        recent.addComponentColumn(c -> ViewHelper.priorityBadge(c.getPriority())).setHeader("Priority").setAutoWidth(true);
        recent.addComponentColumn(c -> ViewHelper.statusBadge(c.getStatus())).setHeader("Status").setAutoWidth(true);
        recent.addComponentColumn(ViewHelper::slaBadge).setHeader("SLA").setAutoWidth(true);
        recent.addColumn(c -> ViewHelper.dateTime(c.getCreatedAt())).setHeader("Submitted").setAutoWidth(true);
        recent.setPartNameGenerator(c -> c.isOverdue() ? "overdue-row" : null);
        recent.setEmptyStateComponent(ViewHelper.emptyState(
                VaadinIcon.INBOX, "No complaints submitted yet", "New citizen reports will appear here."));
        recent.setItems(snap.recent());
        recent.setAllRowsVisible(true);
        recent.addItemDoubleClickListener(e -> {
            Complaint c = e.getItem();
            try {
                new ComplaintDetailsDialog(c, service.getHistory(c.getId()), photoStorage, service).open();
            } catch (ComplaintServiceException | AccessDeniedException ex) {
                ViewHelper.error(ex.getMessage());
            }
        });

        Div recentCard = new Div(new H3("Recent complaints"), recent);
        recentCard.addClassName("section-card");

        add(banner,
                stats,
                analyticsRow,
                new H3("Complaints by category"),
                categoryGrid,
                recentCard);
    }

    private Div buildPipelineCard(DashboardStatsDto s) {
        long activeSum = Math.max(1L, s.reported() + s.underReview() + s.inProgress() + s.resolved() + s.reopened());
        Div bar = new Div(
                segment("seg-reported", s.reported(), activeSum),
                segment("seg-review", s.underReview(), activeSum),
                segment("seg-progress", s.inProgress(), activeSum),
                segment("seg-resolved", s.resolved(), activeSum),
                segment("seg-reopened", s.reopened(), activeSum));
        bar.addClassName("pipeline-bar");

        Div legend = new Div(
                legendItem("seg-reported", "Reported", s.reported()),
                legendItem("seg-review", "Under review", s.underReview()),
                legendItem("seg-progress", "In progress", s.inProgress()),
                legendItem("seg-resolved", "Resolved / Closed", s.resolved()),
                legendItem("seg-reopened", "Reopened", s.reopened()));
        legend.addClassName("pipeline-legend");

        long openBacklog = s.reported() + s.underReview() + s.inProgress() + s.reopened();
        long resolvedRate = s.total() == 0 ? 0L : Math.round((s.resolved() * 100.0) / s.total());
        Div insight = new Div(
                insightItem("Open backlog: ", String.valueOf(openBacklog)),
                insightItem("Completion rate: ", resolvedRate + "%"),
                insightItem("SLA overdue: ", String.valueOf(s.overdue())));
        insight.addClassName("pipeline-insight");

        Div card = new Div(new H3("Resolution pipeline"), bar, legend, insight);
        card.addClassName("section-card");
        return card;
    }

    private Span insightItem(String label, String value) {
        Span strong = new Span(value);
        strong.getStyle().set("font-weight", "700");
        return new Span(new Span(label), strong);
    }

    private Div buildOfficerWorkloadCard(List<OfficerWorkloadDto> workloads) {
        Div card = new Div(new H3("Officer workload"));
        card.addClassName("section-card");
        if (workloads.isEmpty()) {
            card.add(ViewHelper.emptyState(
                    VaadinIcon.USERS,
                    "No field officers yet",
                    "Create or promote an officer account in Manage users."));
            return card;
        }
        long maxActive = Math.max(1L, workloads.stream().mapToLong(OfficerWorkloadDto::activeCount).max().orElse(1L));
        Div list = new Div();
        list.addClassName("workload-list");
        for (OfficerWorkloadDto w : workloads) {
            Span avatar = new Span(ViewHelper.initials(w.fullName()));
            avatar.addClassName("workload-avatar");
            Span name = new Span(w.fullName());
            name.addClassName("workload-name");
            Div person = new Div(avatar, name);
            person.addClassName("workload-person");

            Span counts = new Span(w.activeCount() + " active · " + w.resolvedCount() + " resolved");
            counts.addClassName("workload-counts");

            Div top = new Div(person, counts);
            top.addClassName("workload-row-top");

            Div fill = new Div();
            fill.addClassName("workload-bar-fill");
            double pct = w.activeCount() == 0 ? 0.0 : (w.activeCount() * 100.0) / maxActive;
            fill.getStyle().set("width", String.format(Locale.ROOT, "%.1f%%", pct));
            Div track = new Div(fill);
            track.addClassName("workload-bar-track");

            Div row = new Div(top, track);
            row.addClassName("workload-row");
            list.add(row);
        }
        card.add(list);
        return card;
    }

    private Div segment(String cssClass, long value, long total) {
        Div seg = new Div();
        seg.addClassNames("pipeline-seg", cssClass);
        double pct = (value * 100.0) / total;
        seg.getStyle().set("width", String.format(java.util.Locale.ROOT, "%.2f%%", pct));
        return seg;
    }

    private Span legendItem(String dotClass, String label, long count) {
        Span dot = new Span();
        dot.addClassNames("legend-dot", dotClass);
        Span text = new Span(label + ": " + count);
        Span item = new Span(dot, text);
        item.addClassName("legend-item");
        return item;
    }

    private Div buildCategoryGrid(DashboardStatsDto s) {
        long maxCount = 1L;
        for (ComplaintCategory cat : ComplaintCategory.values()) {
            maxCount = Math.max(maxCount, s.byCategory().getOrDefault(cat, 0L));
        }
        long total = Math.max(1L, s.total());

        Div categoryGrid = new Div();
        categoryGrid.addClassName("category-grid");
        for (ComplaintCategory cat : ComplaintCategory.values()) {
            long count = s.byCategory().getOrDefault(cat, 0L);
            Icon icon = ViewHelper.categoryIcon(cat).create();
            icon.addClassName("category-card-icon");

            Span name = new Span(icon, new Span(cat.getLabel()));
            name.addClassName("category-card-name");
            Span countLabel = new Span(String.valueOf(count));
            countLabel.addClassName("category-card-count");

            Div top = new Div(name, countLabel);
            top.addClassName("category-card-top");

            Div fill = new Div();
            fill.addClassName("category-bar-fill");
            double fillPct = count == 0 ? 0.0 : (count * 100.0) / maxCount;
            fill.getStyle().set("width", String.format(java.util.Locale.ROOT, "%.1f%%", fillPct));

            Div track = new Div(fill);
            track.addClassName("category-bar-track");

            long sharePct = Math.round((count * 100.0) / total);
            Span pct = new Span(sharePct + "% of total complaints");
            pct.addClassName("category-card-pct");

            Div card = new Div(top, track, pct);
            card.addClassName("category-card");
            categoryGrid.add(card);
        }
        return categoryGrid;
    }
}
