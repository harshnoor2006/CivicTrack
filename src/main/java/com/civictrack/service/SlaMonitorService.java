package com.civictrack.service;

import com.civictrack.domain.Complaint;
import com.civictrack.domain.ComplaintStatus;
import com.civictrack.repository.ComplaintRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/**
 * Periodically checks for active complaints whose SLA deadline has passed
 * and dispatches one-time overdue alert notifications to admins and assigned officers.
 */
@Service
public class SlaMonitorService {

    private static final Logger log = LoggerFactory.getLogger(SlaMonitorService.class);

    public static final Set<ComplaintStatus> ACTIVE_SLA_STATUSES = Set.of(
            ComplaintStatus.REPORTED,
            ComplaintStatus.UNDER_REVIEW,
            ComplaintStatus.ASSIGNED,
            ComplaintStatus.IN_PROGRESS,
            ComplaintStatus.REOPENED);

    private final ComplaintRepository complaints;
    private final NotificationService notificationService;
    private final boolean enabled;

    public SlaMonitorService(ComplaintRepository complaints,
                             NotificationService notificationService,
                             @Value("${civictrack.sla.check-enabled:true}") boolean enabled) {
        this.complaints = complaints;
        this.notificationService = notificationService;
        this.enabled = enabled;
    }

    @Scheduled(fixedDelayString = "${civictrack.sla.check-interval-ms:300000}")
    @Transactional
    public void scheduledSlaCheck() {
        if (!enabled) {
            return;
        }
        int alerted = processOverdueComplaints();
        if (alerted > 0) {
            log.info("Dispatched SLA overdue notifications for {} complaint(s).", alerted);
        }
    }

    /** Finds un-notified overdue complaints, marks them notified, and sends alerts. */
    @Transactional
    public int processOverdueComplaints() {
        List<Complaint> overdue = complaints.findOverdueUnnotified(ACTIVE_SLA_STATUSES, LocalDateTime.now());
        for (Complaint c : overdue) {
            c.setSlaBreachedNotified(true);
            complaints.save(c);
            notificationService.notifySlaBreach(c);
        }
        return overdue.size();
    }
}
