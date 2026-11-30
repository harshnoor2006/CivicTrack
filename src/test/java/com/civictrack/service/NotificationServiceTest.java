package com.civictrack.service;

import com.civictrack.domain.*;
import com.civictrack.repository.NotificationRepository;
import com.civictrack.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NotificationServiceTest {

    @Mock NotificationRepository notifications;
    @Mock UserRepository users;
    @Mock CurrentUserService currentUser;
    @Mock EmailNotificationService emailNotificationService;
    @Mock LiveNotificationBroadcaster liveBroadcaster;

    NotificationService service;
    AppUser admin;
    AppUser officer;
    AppUser citizen;
    Complaint complaint;

    @BeforeEach
    void setUp() {
        service = new NotificationService(notifications, users, currentUser, emailNotificationService, liveBroadcaster);
        admin = user(1L, UserRoles.ADMIN, "Admin");
        officer = user(2L, UserRoles.OFFICER, "Officer");
        citizen = user(3L, UserRoles.CITIZEN, "Citizen");

        complaint = new Complaint();
        complaint.setId(10L);
        complaint.setComplaintCode("CT-AAAABBBB");
        complaint.setTitle("Water leak");
        complaint.setCategory(ComplaintCategory.WATER_SUPPLY);
        complaint.setLocation("Main St");
        complaint.setCitizen(citizen);
        complaint.setAssignedOfficer(officer);

        when(notifications.save(any(AppNotification.class))).thenAnswer(i -> i.getArgument(0));
        when(users.findByRoleAndEnabledTrue(UserRoles.ADMIN)).thenReturn(List.of(admin));
    }

    @Test
    void assignNotifiesBothCitizenAndOfficerAndDispatchesEmailContext() {
        service.notifyStatusChange(complaint, ComplaintStatus.UNDER_REVIEW, ComplaintStatus.ASSIGNED, admin, "Assigned");

        ArgumentCaptor<AppNotification> cap = ArgumentCaptor.forClass(AppNotification.class);
        verify(notifications, times(2)).save(cap.capture());
        List<Long> recipientIds = cap.getAllValues().stream().map(n -> n.getRecipient().getId()).toList();
        assertTrue(recipientIds.contains(citizen.getId()));
        assertTrue(recipientIds.contains(officer.getId()));

        ArgumentCaptor<EmailNotificationService.EmailContext> emailCap =
                ArgumentCaptor.forClass(EmailNotificationService.EmailContext.class);
        verify(emailNotificationService).sendStatusChangeEmail(emailCap.capture());
        assertEquals(ComplaintStatus.ASSIGNED, emailCap.getValue().newStatus());
        assertEquals("CT-AAAABBBB", emailCap.getValue().complaintCode());
    }

    @Test
    void reopenByCitizenNotifiesAdminsAndOfficerButNotCitizenSelf() {
        service.notifyStatusChange(complaint, ComplaintStatus.RESOLVED, ComplaintStatus.REOPENED, citizen, "Still leaking");

        ArgumentCaptor<AppNotification> cap = ArgumentCaptor.forClass(AppNotification.class);
        verify(notifications, times(2)).save(cap.capture());
        List<Long> recipientIds = cap.getAllValues().stream().map(n -> n.getRecipient().getId()).toList();
        assertTrue(recipientIds.contains(admin.getId()));
        assertTrue(recipientIds.contains(officer.getId()));
        assertFalse(recipientIds.contains(citizen.getId()));
    }

    @Test
    void markAsReadEnforcesOwnership() {
        AppNotification n = new AppNotification();
        n.setId(99L);
        n.setRecipient(citizen);
        n.setRead(false);
        when(notifications.findById(99L)).thenReturn(Optional.of(n));

        when(currentUser.requireCurrent()).thenReturn(officer);
        assertThrows(AccessDeniedException.class, () -> service.markAsRead(99L));

        when(currentUser.requireCurrent()).thenReturn(citizen);
        service.markAsRead(99L);
        assertTrue(n.isRead());
    }

    @Test
    void commentAndSlaBreachNotifyParticipantsAndBroadcastLivePush() {
        service.notifyCommentAdded(complaint, citizen, "Gate is locked after 6 PM");

        ArgumentCaptor<AppNotification> cap = ArgumentCaptor.forClass(AppNotification.class);
        verify(notifications).save(cap.capture());
        assertEquals(officer.getId(), cap.getValue().getRecipient().getId());
        verify(liveBroadcaster).notifyUser(eq(officer.getId()), anyString(), contains("Gate is locked"));

        complaint.setPriority(ComplaintPriority.URGENT);
        service.notifySlaBreach(complaint);
        verify(notifications, times(3)).save(any(AppNotification.class));
        verify(liveBroadcaster).notifyUser(eq(admin.getId()), contains("SLA overdue"), anyString());
    }

    @Test
    void unreadCountForUserSkipsUserLookup() {
        when(notifications.countByRecipientIdAndReadFalse(3L)).thenReturn(5L);
        assertEquals(5L, service.getUnreadCountForUser(3L));
        assertEquals(0L, service.getUnreadCountForUser(null));
        verify(currentUser, never()).findCurrent();
    }

    private AppUser user(Long id, String role, String name) {
        AppUser u = new AppUser();
        u.setId(id);
        u.setRole(role);
        u.setFullName(name);
        u.setEmail(name.toLowerCase() + "@civictrack.local");
        u.setEnabled(true);
        return u;
    }
}
