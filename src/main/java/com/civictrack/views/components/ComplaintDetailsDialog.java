package com.civictrack.views.components;

import com.civictrack.domain.Complaint;
import com.civictrack.domain.ComplaintComment;
import com.civictrack.domain.ComplaintStatus;
import com.civictrack.domain.ComplaintStatusHistory;
import com.civictrack.service.ComplaintService;
import com.civictrack.service.ComplaintServiceException;
import com.civictrack.service.PhotoStorageService;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.textfield.TextArea;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;

/**
 * Dialog displaying complaint details, priority & SLA status, Before/After evidence photos,
 * full status audit timeline, and an interactive two-way comment thread.
 */
public class ComplaintDetailsDialog extends Dialog {

    private final Complaint complaint;
    private final ComplaintService complaintService;
    private final Div commentsContainer = new Div();

    public ComplaintDetailsDialog(Complaint c, List<ComplaintStatusHistory> history) {
        this(c, history, null, null);
    }

    public ComplaintDetailsDialog(Complaint c, List<ComplaintStatusHistory> history,
                                  PhotoStorageService photoStorage) {
        this(c, history, photoStorage, null);
    }

    public ComplaintDetailsDialog(Complaint c, List<ComplaintStatusHistory> history,
                                  PhotoStorageService photoStorage, ComplaintService complaintService) {
        this.complaint = c;
        this.complaintService = complaintService;

        setHeaderTitle(c.getComplaintCode() + " - " + c.getTitle());
        setWidth("740px");
        setMaxWidth("95vw");

        Div body = new Div();
        body.addClassName("details-body");
        body.add(row("Status", ViewHelper.statusBadge(c.getStatus())));
        body.add(row("Priority", ViewHelper.priorityBadge(c.getPriority())));
        body.add(row("SLA deadline", buildSlaValue(c)));
        body.add(row("Category", new Span(c.getCategory().getLabel())));
        body.add(row("Location", new Span(c.getLocation())));
        body.add(row("Submitted by", new Span(c.getCitizen().getFullName())));
        body.add(row("Assigned officer",
                new Span(c.getAssignedOfficer() == null ? "Not assigned yet" : c.getAssignedOfficer().getFullName())));
        body.add(row("Submitted", new Span(ViewHelper.dateTime(c.getCreatedAt()))));
        body.add(row("Last updated", new Span(ViewHelper.dateTime(c.getUpdatedAt()))));

        Div description = new Div(new Span(c.getDescription()));
        description.addClassName("details-description");
        body.add(new H4("Description"), description);

        addPhotosSection(body, c, photoStorage);
        addHistorySection(body, history);
        if (complaintService != null) {
            addCommentsSection(body, c);
        }

        add(body);
        getFooter().add(new Button("Close", e -> close()));
    }

    private Component buildSlaValue(Complaint c) {
        if (c.getDueAt() == null) {
            return new Span("-");
        }
        HorizontalLayout layout = new HorizontalLayout(
                ViewHelper.slaBadge(c),
                new Span(ViewHelper.dateTime(c.getDueAt())));
        layout.setAlignItems(com.vaadin.flow.component.orderedlayout.FlexComponent.Alignment.CENTER);
        layout.setPadding(false);
        return layout;
    }

    private void addPhotosSection(Div body, Complaint c, PhotoStorageService photoStorage) {
        boolean hasBefore = c.getPhotoPath() != null && !c.getPhotoPath().isBlank();
        boolean hasAfter = c.getResolutionPhotoPath() != null && !c.getResolutionPhotoPath().isBlank();
        if (!hasBefore && !hasAfter) {
            return;
        }
        body.add(new H4(hasBefore && hasAfter ? "Evidence photos (Before & After)" : "Attached photo"));
        Div grid = new Div();
        grid.addClassName(hasBefore && hasAfter ? "photo-compare-grid" : "details-body");
        if (hasBefore) {
            grid.add(photoCard(hasAfter ? "Before (Submitted)" : "Submitted evidence",
                    c.getPhotoPath(), "Evidence photo for " + c.getComplaintCode(), photoStorage));
        }
        if (hasAfter) {
            grid.add(photoCard("After (Resolution proof)",
                    c.getResolutionPhotoPath(), "Resolution photo for " + c.getComplaintCode(), photoStorage));
        }
        body.add(grid);
    }

    private Div photoCard(String label, String storedPath, String alt, PhotoStorageService photoStorage) {
        Div card = new Div();
        card.addClassName("photo-card");
        Span heading = new Span(label);
        heading.addClassName("photo-card-label");
        card.add(heading);

        Optional<PhotoStorageService.StoredPhoto> photo = photoStorage == null
                ? Optional.empty()
                : photoStorage.load(storedPath);
        if (photo.isPresent()) {
            PhotoStorageService.StoredPhoto p = photo.get();
            Image image = ViewHelper.memoryImage(p.fileName(), p.contentType(), p.data(), alt, "details-photo");
            card.add(image);
        } else {
            Span missing = new Span("Photo is not available.");
            missing.addClassName("timeline-meta");
            card.add(missing);
        }
        return card;
    }

    private void addHistorySection(Div body, List<ComplaintStatusHistory> history) {
        body.add(new H4("History"));
        Div timeline = new Div();
        timeline.addClassName("timeline");
        for (ComplaintStatusHistory h : history) {
            String title;
            if (h.getPreviousStatus() == null) {
                title = "Submitted";
            } else if (h.getPreviousStatus() == h.getNewStatus()) {
                title = h.getNewStatus().getLabel() + " (Update)";
            } else {
                title = h.getPreviousStatus().getLabel() + " \u2192 " + h.getNewStatus().getLabel();
            }
            Span heading = new Span(title);
            heading.addClassName("timeline-title");
            Span meta = new Span(h.getChangedBy().getFullName() + " \u00b7 " + ViewHelper.dateTime(h.getChangedAt()));
            meta.addClassName("timeline-meta");
            Div item = new Div(heading, meta);
            if (h.getDescription() != null && !h.getDescription().isBlank()) {
                Span note = new Span(h.getDescription());
                note.addClassName("timeline-note");
                item.add(note);
            }
            item.addClassName("timeline-item");
            timeline.add(item);
        }
        body.add(timeline);
    }

    private void addCommentsSection(Div body, Complaint c) {
        body.add(new H4("Comments"));
        commentsContainer.addClassName("comments-list");
        refreshComments();
        body.add(commentsContainer);

        if (c.getStatus() != ComplaintStatus.CLOSED && c.getStatus() != ComplaintStatus.REJECTED) {
            TextArea input = new TextArea("Add a comment");
            input.setPlaceholder("Write an update or question...");
            input.setMaxLength(1000);
            input.setWidthFull();

            Button post = new Button("Post comment", e -> {
                String text = input.getValue() == null ? "" : input.getValue().trim();
                if (text.isBlank()) {
                    input.setInvalid(true);
                    input.setErrorMessage("Please enter a comment.");
                    return;
                }
                input.setInvalid(false);
                try {
                    complaintService.addComment(c.getId(), text);
                    input.clear();
                    refreshComments();
                    ViewHelper.success("Comment posted.");
                } catch (ComplaintServiceException | AccessDeniedException ex) {
                    ViewHelper.error(ex.getMessage());
                }
            });
            post.addThemeVariants(ButtonVariant.LUMO_PRIMARY, ButtonVariant.LUMO_SMALL);
            body.add(input, post);
        }
    }

    private void refreshComments() {
        commentsContainer.removeAll();
        try {
            List<ComplaintComment> items = complaintService.getComments(complaint.getId());
            if (items.isEmpty()) {
                Span empty = new Span("No comments yet.");
                empty.addClassName("timeline-meta");
                commentsContainer.add(empty);
                return;
            }
            for (ComplaintComment comment : items) {
                Span meta = new Span(comment.getAuthor().getFullName()
                        + " (" + comment.getAuthor().getRole() + ") \u00b7 "
                        + ViewHelper.dateTime(comment.getCreatedAt()));
                meta.addClassName("comment-meta");
                Span text = new Span(comment.getBody());
                text.addClassName("comment-body");
                Div card = new Div(meta, text);
                card.addClassName("comment-item");
                commentsContainer.add(card);
            }
        } catch (ComplaintServiceException | AccessDeniedException ex) {
            Span err = new Span(ex.getMessage());
            err.addClassName("timeline-meta");
            commentsContainer.add(err);
        }
    }

    private static Div row(String label, Component value) {
        Span l = new Span(label);
        l.addClassName("detail-label");
        Div row = new Div(l, value);
        row.addClassName("detail-row");
        return row;
    }
}
