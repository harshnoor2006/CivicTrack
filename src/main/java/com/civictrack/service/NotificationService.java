package com.civictrack.service;

import com.civictrack.domain.AppNotification;
import com.civictrack.domain.AppUser;
import com.civictrack.domain.Complaint;
import com.civictrack.domain.ComplaintStatus;
import com.civictrack.domain.UserRoles;
import com.civictrack.repository.NotificationRepository;
import com.civictrack.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Manages persistent in-app notifications triggered by complaint lifecycle transitions
 * and dispatches optional email notifications for key milestones.
 */
@Service
public class NotificationService {

    private final NotificationRepository notifications;
    private final UserRepository users;
    private final CurrentUserService currentUser;
    private final EmailNotificationService emailNotificationService;
    private final LiveNotificationBroadcaster liveBroadcaster;

    public NotificationService(NotificationRepository notifications,
                               UserRepository users,
                               CurrentUserService currentUser,
                               EmailNotificationService emailNotificationService) {
        this(notifications, users, currentUser, emailNotificationService, null);
    }

    @Autowired
    public NotificationService(NotificationRepository notifications,
                               UserRepository users,
                               CurrentUserService currentUser,
                               EmailNotificationService emailNotificationService,
                               LiveNotificationBroadcaster liveBroadcaster) {
        this.notifications = notifications;
        this.users = users;
        this.currentUser = currentUser;
        this.emailNotificationService = emailNotificationService;
        this.liveBroadcaster = liveBroadcaster;
    }

    @Transactional
    public void notifyStatusChange(Complaint complaint, ComplaintStatus previous, ComplaintStatus next,
                                   AppUser actor, String note) {
        if (complaint == null || next == null) {
            return;
        }
        String code = complaint.getComplaintCode();
        switch (next) {
            case REPORTED -> notifyActiveAdmins(complaint, actor,
                    "New complaint submitted",
                    "New complaint " + code + ": " + complaint.getTitle());
            case UNDER_REVIEW -> notifyIfNotActor(complaint.getCitizen(), actor, complaint,
                    "Complaint under review",
                    "Your complaint " + code + " is now under review.");
            case REJECTED -> notifyIfNotActor(complaint.getCitizen(), actor, complaint,
                    "Complaint rejected",
                    "Your complaint " + code + " was rejected: " + safeText(note));
            case ASSIGNED -> {
                String officerName = complaint.getAssignedOfficer() == null
                        ? "an officer" : complaint.getAssignedOfficer().getFullName();
                notifyIfNotActor(complaint.getCitizen(), actor, complaint,
                        "Officer assigned",
                        "Your complaint " + code + " has been assigned to " + officerName + ".");
                notifyIfNotActor(complaint.getAssignedOfficer(), actor, complaint,
                        "New complaint assigned",
                        "Complaint " + code + " (" + complaint.getTitle() + ") has been assigned to you.");
            }
            case IN_PROGRESS -> notifyIfNotActor(complaint.getCitizen(), actor, complaint,
                    "Work started",
                    "Work has started on your complaint " + code + ".");
            case RESOLVED -> notifyIfNotActor(complaint.getCitizen(), actor, complaint,
                    "Complaint resolved",
                    "Your complaint " + code + " was marked resolved: " + safeText(note));
            case CLOSED -> {
                notifyIfNotActor(complaint.getCitizen(), actor, complaint,
                        "Complaint closed",
                        "Your complaint " + code + " has been closed.");
                notifyIfNotActor(complaint.getAssignedOfficer(), actor, complaint,
                        "Complaint closed",
                        "Complaint " + code + " has been closed.");
            }
            case REOPENED -> {
                notifyActiveAdmins(complaint, actor,
                        "Complaint reopened",
                        "Complaint " + code + " was reopened: " + safeText(note));
                notifyIfNotActor(complaint.getAssignedOfficer(), actor, complaint,
                        "Complaint reopened",
                        "Complaint " + code + " was reopened: " + safeText(note));
                notifyIfNotActor(complaint.getCitizen(), actor, complaint,
                        "Complaint reopened",
                        "Your complaint " + code + " was reopened: " + safeText(note));
            }
        }
        if (emailNotificationService != null) {
            emailNotificationService.sendStatusChangeEmail(
                    EmailNotificationService.EmailContext.from(complaint, next, note));
        }
    }

    @Transactional(readOnly = true)
    public List<AppNotification> getMyNotifications() {
        AppUser user = currentUser.requireCurrent();
        return notifications.findByRecipientIdOrderByCreatedAtDescIdDesc(user.getId());
    }

    @Transactional(readOnly = true)
    public long getUnreadCount() {
        return currentUser.findCurrent()
                .filter(AppUser::isEnabled)
                .map(u -> notifications.countByRecipientIdAndReadFalse(u.getId()))
                .orElse(0L);
    }

    /** Fast unread notification count when caller already resolved the user id. */
    @Transactional(readOnly = true)
    public long getUnreadCountForUser(Long userId) {
        return userId == null ? 0L : notifications.countByRecipientIdAndReadFalse(userId);
    }

    @Transactional
    public void markAsRead(Long notificationId) {
        AppUser user = currentUser.requireCurrent();
        if (notificationId == null) {
            throw new ComplaintServiceException("Notification not specified.");
        }
        AppNotification n = notifications.findById(notificationId)
                .orElseThrow(() -> new ComplaintServiceException("Notification not found."));
        if (!n.getRecipient().getId().equals(user.getId())) {
            throw new AccessDeniedException("You cannot modify another user's notification.");
        }
        if (!n.isRead()) {
            n.setRead(true);
            notifications.save(n);
        }
    }

    @Transactional
    public void markAllAsRead() {
        AppUser user = currentUser.requireCurrent();
        List<AppNotification> mine = notifications.findByRecipientIdOrderByCreatedAtDescIdDesc(user.getId());
        List<AppNotification> unread = mine.stream().filter(n -> !n.isRead()).toList();
        if (!unread.isEmpty()) {
            unread.forEach(n -> n.setRead(true));
            notifications.saveAll(unread);
        }
    }

    /** Notifies relevant participants when a new comment is posted on a complaint. */
    @Transactional
    public void notifyCommentAdded(Complaint complaint, AppUser actor, String body) {
        if (complaint == null) {
            return;
        }
        String code = complaint.getComplaintCode();
        String authorName = actor == null ? "Someone" : actor.getFullName();
        String preview = truncate(safeText(body), 120);
        String title = "New comment on " + code;
        String message = authorName + " commented: " + preview;

        notifyIfNotActor(complaint.getCitizen(), actor, complaint, title, message);
        notifyIfNotActor(complaint.getAssignedOfficer(), actor, complaint, title, message);
        if (actor != null && actor.hasRole(UserRoles.CITIZEN) && complaint.getAssignedOfficer() == null) {
            notifyActiveAdmins(complaint, actor, title, message);
        }
    }

    /** Dispatches one-time SLA breach alerts to active administrators and the assigned officer. */
    @Transactional
    public void notifySlaBreach(Complaint complaint) {
        if (complaint == null) {
            return;
        }
        String code = complaint.getComplaintCode();
        String title = "SLA overdue: " + code;
        String message = "Complaint " + code + " (" + complaint.getPriority().getLabel()
                + " priority: " + complaint.getTitle() + ") has exceeded its SLA deadline.";
        notifyActiveAdmins(complaint, null, title, message);
        notifyIfNotActor(complaint.getAssignedOfficer(), null, complaint, title, message);
    }

    private void notifyActiveAdmins(Complaint complaint, AppUser actor, String title, String message) {
        Set<Long> seen = new LinkedHashSet<>();
        for (AppUser admin : users.findByRoleAndEnabledTrue(UserRoles.ADMIN)) {
            if (admin.getId() != null && seen.add(admin.getId())) {
                notifyIfNotActor(admin, actor, complaint, title, message);
            }
        }
    }

    private void notifyIfNotActor(AppUser recipient, AppUser actor, Complaint complaint,
                                  String title, String message) {
        if (recipient == null) {
            return;
        }
        if (actor != null && actor.getId() != null && actor.getId().equals(recipient.getId())) {
            return;
        }
        AppNotification n = new AppNotification();
        n.setRecipient(recipient);
        n.setComplaint(complaint);
        n.setTitle(truncate(title, 150));
        n.setMessage(truncate(message, 600));
        n.setRead(false);
        notifications.save(n);
        if (liveBroadcaster != null) {
            liveBroadcaster.notifyUser(recipient.getId(), n.getTitle(), n.getMessage());
        }
    }

    private String safeText(String text) {
        return text == null ? "" : text.trim();
    }

    private String truncate(String value, int max) {
        if (value == null) return "";
        return value.length() <= max ? value : value.substring(0, max - 3) + "...";
    }
}
