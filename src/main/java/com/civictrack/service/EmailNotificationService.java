package com.civictrack.service;

import com.civictrack.domain.AppUser;
import com.civictrack.domain.Complaint;
import com.civictrack.domain.ComplaintStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/**
 * Sends email notifications on key complaint lifecycle events (ASSIGNED, RESOLVED, REJECTED).
 * Disabled by default; enable via {@code civictrack.email.enabled=true} and configure SMTP.
 */
@Service
public class EmailNotificationService {

    private static final Logger log = LoggerFactory.getLogger(EmailNotificationService.class);

    private final JavaMailSender mailSender;
    private final boolean enabled;
    private final String fromAddress;

    @Autowired
    public EmailNotificationService(ObjectProvider<JavaMailSender> mailSenderProvider,
                                    @Value("${civictrack.email.enabled:false}") boolean enabled,
                                    @Value("${civictrack.email.from:noreply@civictrack.local}") String fromAddress) {
        this(mailSenderProvider.getIfAvailable(), enabled, fromAddress);
    }

    EmailNotificationService(JavaMailSender mailSender, boolean enabled, String fromAddress) {
        this.mailSender = mailSender;
        this.enabled = enabled;
        this.fromAddress = fromAddress;
    }

    /**
     * Immutable snapshot of complaint/user fields so @Async execution never accesses
     * Hibernate entities outside the originating transaction.
     */
    public record EmailContext(
            String complaintCode,
            String title,
            String categoryLabel,
            String location,
            ComplaintStatus newStatus,
            String citizenEmail,
            String citizenName,
            String officerEmail,
            String officerName,
            String note) {

        public static EmailContext from(Complaint complaint, ComplaintStatus newStatus, String note) {
            AppUser citizen = complaint.getCitizen();
            AppUser officer = complaint.getAssignedOfficer();
            String category = complaint.getCategory() != null ? complaint.getCategory().getLabel() : "General";
            return new EmailContext(
                    complaint.getComplaintCode(),
                    complaint.getTitle(),
                    category,
                    complaint.getLocation(),
                    newStatus,
                    citizen != null ? citizen.getEmail() : null,
                    citizen != null ? citizen.getFullName() : null,
                    officer != null ? officer.getEmail() : null,
                    officer != null ? officer.getFullName() : null,
                    note);
        }
    }

    /**
     * Triggered asynchronously by NotificationService for key lifecycle transitions.
     */
    @Async
    public void sendStatusChangeEmail(EmailContext ctx) {
        if (!enabled || ctx == null || ctx.newStatus() == null) {
            return;
        }
        if (mailSender == null) {
            log.warn("Email notifications are enabled but no JavaMailSender bean is configured.");
            return;
        }

        switch (ctx.newStatus()) {
            case ASSIGNED -> sendAssignedEmails(ctx);
            case RESOLVED -> sendResolvedEmail(ctx);
            case REJECTED -> sendRejectedEmail(ctx);
            default -> { /* In-app notification only for other transitions */ }
        }
    }

    private void sendAssignedEmails(EmailContext ctx) {
        String code = ctx.complaintCode();

        String assignedName = ctx.officerName() != null && !ctx.officerName().isBlank()
                ? ctx.officerName() : "an officer";
        send(ctx.citizenEmail(),
                "CivicTrack: Officer assigned to " + code,
                "Hello " + safeName(ctx.citizenName()) + ",\n\n"
                        + "Your complaint " + code + " (\"" + ctx.title() + "\") "
                        + "has been assigned to " + assignedName + ".\n\n"
                        + "You will be notified when work begins.\n\n"
                        + "— CivicTrack");

        send(ctx.officerEmail(),
                "CivicTrack: New assignment - " + code,
                "Hello " + safeName(ctx.officerName()) + ",\n\n"
                        + "Complaint " + code + " (\"" + ctx.title() + "\") "
                        + "has been assigned to you.\n\n"
                        + "Category: " + ctx.categoryLabel() + "\n"
                        + "Location: " + ctx.location() + "\n\n"
                        + "Please review and begin work at your earliest convenience.\n\n"
                        + "— CivicTrack");
    }

    private void sendResolvedEmail(EmailContext ctx) {
        String code = ctx.complaintCode();
        String noteBlock = ctx.note() != null && !ctx.note().isBlank()
                ? "Resolution note: " + ctx.note().trim() + "\n\n" : "";
        send(ctx.citizenEmail(),
                "CivicTrack: Complaint " + code + " resolved",
                "Hello " + safeName(ctx.citizenName()) + ",\n\n"
                        + "Your complaint " + code + " (\"" + ctx.title() + "\") "
                        + "has been marked as resolved.\n\n"
                        + noteBlock
                        + "If the issue is not fully resolved, you can reopen it from your dashboard.\n\n"
                        + "— CivicTrack");
    }

    private void sendRejectedEmail(EmailContext ctx) {
        String code = ctx.complaintCode();
        String noteBlock = ctx.note() != null && !ctx.note().isBlank()
                ? "Reason: " + ctx.note().trim() + "\n\n" : "";
        send(ctx.citizenEmail(),
                "CivicTrack: Complaint " + code + " rejected",
                "Hello " + safeName(ctx.citizenName()) + ",\n\n"
                        + "Your complaint " + code + " (\"" + ctx.title() + "\") "
                        + "has been rejected.\n\n"
                        + noteBlock
                        + "If you believe this is a mistake, please submit a new complaint with additional details.\n\n"
                        + "— CivicTrack");
    }

    private void send(String to, String subject, String body) {
        if (to == null || to.isBlank()) {
            return;
        }
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromAddress);
            message.setTo(to);
            message.setSubject(subject);
            message.setText(body);
            mailSender.send(message);
            log.info("Email sent to {} — {}", to, subject);
        } catch (MailException e) {
            log.error("Failed to send email to {} — {}: {}", to, subject, e.getMessage());
        }
    }

    private String safeName(String name) {
        return name != null && !name.isBlank() ? name.trim() : "User";
    }
}
