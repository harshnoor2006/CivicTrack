package com.civictrack.service;

import com.civictrack.domain.Complaint;
import com.civictrack.domain.ComplaintPriority;
import com.civictrack.domain.ComplaintStatus;
import com.civictrack.repository.ComplaintRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SlaMonitorServiceTest {

    @Mock ComplaintRepository complaints;
    @Mock NotificationService notificationService;

    @Test
    void processOverdueComplaintsMarksNotifiedAndAlerts() {
        Complaint overdue = new Complaint();
        overdue.setComplaintCode("CT-SLA00001");
        overdue.setTitle("Exposed manhole");
        overdue.setPriority(ComplaintPriority.URGENT);
        overdue.setStatus(ComplaintStatus.ASSIGNED);
        overdue.setDueAt(LocalDateTime.now().minusHours(2));
        overdue.setSlaBreachedNotified(false);

        when(complaints.findOverdueUnnotified(eq(SlaMonitorService.ACTIVE_SLA_STATUSES), any()))
                .thenReturn(List.of(overdue));

        SlaMonitorService monitor = new SlaMonitorService(complaints, notificationService, true);
        int count = monitor.processOverdueComplaints();

        assertEquals(1, count);
        assertTrue(overdue.isSlaBreachedNotified());
        verify(complaints).save(overdue);
        verify(notificationService).notifySlaBreach(overdue);
    }

    @Test
    void scheduledCheckSkipsWhenDisabled() {
        SlaMonitorService monitor = new SlaMonitorService(complaints, notificationService, false);
        monitor.scheduledSlaCheck();
        verifyNoInteractions(complaints, notificationService);
    }
}
