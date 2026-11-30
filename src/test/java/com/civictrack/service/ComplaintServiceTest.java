package com.civictrack.service;

import com.civictrack.domain.*;
import com.civictrack.repository.ComplaintCommentRepository;
import com.civictrack.repository.ComplaintRepository;
import com.civictrack.repository.ComplaintStatusHistoryRepository;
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

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ComplaintServiceTest {

    @Mock ComplaintRepository complaints;
    @Mock ComplaintStatusHistoryRepository history;
    @Mock ComplaintCommentRepository comments;
    @Mock UserRepository users;
    @Mock CurrentUserService currentUser;
    @Mock NotificationService notificationService;

    ComplaintService service;
    AppUser admin;
    AppUser officer;
    AppUser citizen;

    @BeforeEach
    void setUp() {
        service = new ComplaintService(complaints, history, comments, users, currentUser, notificationService);
        admin = user(1L, UserRoles.ADMIN, true);
        officer = user(2L, UserRoles.OFFICER, true);
        citizen = user(3L, UserRoles.CITIZEN, true);
        when(complaints.save(any(Complaint.class))).thenAnswer(i -> i.getArgument(0));
        when(history.save(any(ComplaintStatusHistory.class))).thenAnswer(i -> i.getArgument(0));
        when(comments.save(any(ComplaintComment.class))).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void reviewMovesReportedToUnderReviewAndWritesHistory() {
        Complaint c = complaint(ComplaintStatus.REPORTED);
        asAdmin();
        service.reviewComplaint(10L);

        assertEquals(ComplaintStatus.UNDER_REVIEW, c.getStatus());
        ArgumentCaptor<ComplaintStatusHistory> cap = ArgumentCaptor.forClass(ComplaintStatusHistory.class);
        verify(history).save(cap.capture());
        assertEquals(ComplaintStatus.REPORTED, cap.getValue().getPreviousStatus());
        assertEquals(ComplaintStatus.UNDER_REVIEW, cap.getValue().getNewStatus());
        assertSame(admin, cap.getValue().getChangedBy());
        verify(notificationService).notifyStatusChange(eq(c), eq(ComplaintStatus.REPORTED),
                eq(ComplaintStatus.UNDER_REVIEW), eq(admin), any());
    }

    @Test
    void rejectRequiresAReason() {
        complaint(ComplaintStatus.REPORTED);
        asAdmin();
        assertThrows(ComplaintServiceException.class, () -> service.rejectComplaint(10L, "  "));
    }

    @Test
    void rejectedComplaintCannotBeReviewedAgain() {
        complaint(ComplaintStatus.REJECTED);
        asAdmin();
        assertThrows(ComplaintServiceException.class, () -> service.reviewComplaint(10L));
    }

    @Test
    void assignOfficerWorksForUnderReviewAndReopened() {
        Complaint c = complaint(ComplaintStatus.UNDER_REVIEW);
        asAdmin();
        when(users.findById(2L)).thenReturn(Optional.of(officer));

        service.assignOfficer(10L, 2L);
        assertEquals(ComplaintStatus.ASSIGNED, c.getStatus());
        assertSame(officer, c.getAssignedOfficer());

        c.setStatus(ComplaintStatus.REOPENED);
        service.assignOfficer(10L, 2L);
        assertEquals(ComplaintStatus.ASSIGNED, c.getStatus());
    }

    @Test
    void assignOfficerRejectsReportedComplaint() {
        complaint(ComplaintStatus.REPORTED);
        asAdmin();
        when(users.findById(2L)).thenReturn(Optional.of(officer));
        assertThrows(ComplaintServiceException.class, () -> service.assignOfficer(10L, 2L));
    }

    @Test
    void assignOfficerRejectsNonOfficerAndDisabledOfficer() {
        complaint(ComplaintStatus.UNDER_REVIEW);
        asAdmin();
        when(users.findById(3L)).thenReturn(Optional.of(citizen));
        assertThrows(ComplaintServiceException.class, () -> service.assignOfficer(10L, 3L));

        AppUser disabled = user(4L, UserRoles.OFFICER, false);
        when(users.findById(4L)).thenReturn(Optional.of(disabled));
        assertThrows(ComplaintServiceException.class, () -> service.assignOfficer(10L, 4L));
    }

    @Test
    void adminActionsAreDeniedToOtherRoles() {
        when(currentUser.requireRole(UserRoles.ADMIN)).thenThrow(new AccessDeniedException("no"));
        assertThrows(AccessDeniedException.class, () -> service.reviewComplaint(10L));
        assertThrows(AccessDeniedException.class, () -> service.getActiveOfficers());
    }

    @Test
    void officerCanStartAndResolveOnlyTheirOwnComplaint() {
        Complaint c = complaint(ComplaintStatus.ASSIGNED);
        c.setAssignedOfficer(officer);
        when(currentUser.requireRole(UserRoles.OFFICER)).thenReturn(officer);

        service.startWork(10L);
        assertEquals(ComplaintStatus.IN_PROGRESS, c.getStatus());
        assertThrows(ComplaintServiceException.class, () -> service.resolveComplaint(10L, ""));
        service.resolveComplaint(10L, "Pothole filled");
        assertEquals(ComplaintStatus.RESOLVED, c.getStatus());

        AppUser other = user(9L, UserRoles.OFFICER, true);
        when(currentUser.requireRole(UserRoles.OFFICER)).thenReturn(other);
        c.setStatus(ComplaintStatus.ASSIGNED);
        assertThrows(AccessDeniedException.class, () -> service.startWork(10L));
    }

    @Test
    void citizenOwnerAndAdminCanCloseResolvedComplaint() {
        Complaint c = complaint(ComplaintStatus.RESOLVED);
        when(currentUser.requireCurrent()).thenReturn(citizen);
        service.closeComplaint(10L, null);
        assertEquals(ComplaintStatus.CLOSED, c.getStatus());

        c.setStatus(ComplaintStatus.RESOLVED);
        when(currentUser.requireCurrent()).thenReturn(admin);
        service.closeComplaint(10L, "Verified complete");
        assertEquals(ComplaintStatus.CLOSED, c.getStatus());
    }

    @Test
    void closeAndReopenDenyOtherCitizensAndOfficers() {
        Complaint c = complaint(ComplaintStatus.RESOLVED);
        AppUser otherCitizen = user(88L, UserRoles.CITIZEN, true);
        when(currentUser.requireCurrent()).thenReturn(otherCitizen);
        assertThrows(AccessDeniedException.class, () -> service.closeComplaint(10L, null));
        assertThrows(AccessDeniedException.class, () -> service.reopenComplaint(10L, "Still broken"));

        when(currentUser.requireCurrent()).thenReturn(officer);
        assertThrows(AccessDeniedException.class, () -> service.closeComplaint(10L, null));
        assertThrows(AccessDeniedException.class, () -> service.reopenComplaint(10L, "Still broken"));
    }

    @Test
    void reopenRequiresReasonAndResolvedStatus() {
        Complaint c = complaint(ComplaintStatus.RESOLVED);
        when(currentUser.requireCurrent()).thenReturn(citizen);
        assertThrows(ComplaintServiceException.class, () -> service.reopenComplaint(10L, "   "));

        service.reopenComplaint(10L, "Leak returned after 2 days");
        assertEquals(ComplaintStatus.REOPENED, c.getStatus());

        c.setStatus(ComplaintStatus.IN_PROGRESS);
        assertThrows(ComplaintServiceException.class, () -> service.reopenComplaint(10L, "Not resolved"));
    }

    @Test
    void citizenCannotTrackSomeoneElsesComplaint() {
        Complaint c = complaint(ComplaintStatus.REPORTED);
        c.setComplaintCode("CT-AAAA1111");
        c.setCitizen(user(77L, UserRoles.CITIZEN, true));
        when(currentUser.requireCurrent()).thenReturn(citizen);
        when(complaints.findByComplaintCode("CT-AAAA1111")).thenReturn(Optional.of(c));
        assertThrows(ComplaintServiceException.class, () -> service.trackByCode("ct-aaaa1111"));
    }

    @Test
    void submitCreatesReportedComplaintWithOptionalPhotoAndHistory() {
        when(currentUser.requireRole(UserRoles.CITIZEN)).thenReturn(citizen);
        Complaint c = service.submitComplaint("Broken light", "Dark street",
                ComplaintCategory.STREETLIGHTS, "Model Town", "abc-123.jpg");
        assertEquals(ComplaintStatus.REPORTED, c.getStatus());
        assertEquals("abc-123.jpg", c.getPhotoPath());
        assertTrue(c.getComplaintCode().matches("CT-[0-9A-F]{8}"));
        verify(history).save(any(ComplaintStatusHistory.class));
        verify(notificationService).notifyStatusChange(eq(c), eq(null),
                eq(ComplaintStatus.REPORTED), eq(citizen), any());

        assertThrows(ComplaintServiceException.class,
                () -> service.submitComplaint(" ", "d", ComplaintCategory.OTHER, "x"));
        assertThrows(ComplaintServiceException.class,
                () -> service.submitComplaint("Title", "d", ComplaintCategory.OTHER, "x", "../evil.png"));
    }

    @Test
    void priorityDefaultsSlaUpdateAndResolutionProofPhotoWork() {
        when(currentUser.requireRole(UserRoles.CITIZEN)).thenReturn(citizen);
        Complaint safety = service.submitComplaint("Downed power line", "Live wire",
                ComplaintCategory.PUBLIC_SAFETY, "Sector 9", null, null);
        assertEquals(ComplaintPriority.URGENT, safety.getPriority());
        assertNotNull(safety.getDueAt());

        Complaint c = complaint(ComplaintStatus.IN_PROGRESS);
        c.setAssignedOfficer(officer);
        when(currentUser.requireRole(UserRoles.ADMIN)).thenReturn(admin);
        c.setSlaBreachedNotified(true);
        service.updatePriority(10L, ComplaintPriority.LOW);
        assertEquals(ComplaintPriority.LOW, c.getPriority());
        assertFalse(c.isSlaBreachedNotified());

        when(currentUser.requireRole(UserRoles.OFFICER)).thenReturn(officer);
        assertThrows(ComplaintServiceException.class,
                () -> service.resolveComplaint(10L, "Fixed", "../bad.jpg"));
        service.resolveComplaint(10L, "Repaired pole", "after-proof.png");
        assertEquals(ComplaintStatus.RESOLVED, c.getStatus());
        assertEquals("after-proof.png", c.getResolutionPhotoPath());
    }

    @Test
    void commentsValidateContentPermissionsAndTerminalStates() {
        Complaint c = complaint(ComplaintStatus.ASSIGNED);
        c.setAssignedOfficer(officer);

        when(currentUser.requireCurrent()).thenReturn(citizen);
        assertThrows(ComplaintServiceException.class, () -> service.addComment(10L, "   "));
        ComplaintComment added = service.addComment(10L, "Please check near Gate 2");
        assertEquals("Please check near Gate 2", added.getBody());
        verify(notificationService).notifyCommentAdded(c, citizen, "Please check near Gate 2");

        AppUser otherCitizen = user(99L, UserRoles.CITIZEN, true);
        when(currentUser.requireCurrent()).thenReturn(otherCitizen);
        assertThrows(ComplaintServiceException.class, () -> service.addComment(10L, "Intruder"));
        assertThrows(ComplaintServiceException.class, () -> service.getComments(10L));

        c.setStatus(ComplaintStatus.CLOSED);
        when(currentUser.requireCurrent()).thenReturn(citizen);
        assertThrows(ComplaintServiceException.class, () -> service.addComment(10L, "After close"));
    }

    @Test
    void getOfficerWorkloadsSortsByActiveCountThenName() {
        asAdmin();
        AppUser officerB = user(21L, UserRoles.OFFICER, true);
        officerB.setFullName("Officer Beta");
        officerB.setEmail("beta@civictrack.local");

        AppUser officerA = user(22L, UserRoles.OFFICER, true);
        officerA.setFullName("Officer Alpha");
        officerA.setEmail("alpha@civictrack.local");

        when(users.findByRoleAndEnabledTrue(UserRoles.OFFICER))
                .thenReturn(List.of(officerA, officerB));
        when(complaints.countGroupedByOfficerAndStatus()).thenReturn(List.of(
                new Object[]{22L, ComplaintStatus.ASSIGNED, 1L},
                new Object[]{22L, ComplaintStatus.RESOLVED, 3L},
                new Object[]{22L, ComplaintStatus.CLOSED, 1L},
                new Object[]{21L, ComplaintStatus.IN_PROGRESS, 3L},
                new Object[]{21L, ComplaintStatus.RESOLVED, 2L}
        ));

        List<OfficerWorkloadDto> result = service.getOfficerWorkloads();
        assertEquals(2, result.size());
        assertEquals("Officer Beta", result.get(0).fullName());
        assertEquals(3L, result.get(0).activeCount());
        assertEquals(2L, result.get(0).resolvedCount());
        assertEquals("Officer Alpha", result.get(1).fullName());
        assertEquals(1L, result.get(1).activeCount());
        assertEquals(4L, result.get(1).resolvedCount());
    }

    @Test
    void getAdminDashboardSnapshotAggregatesGroupedCounts() {
        asAdmin();
        when(complaints.countGroupedByCategory()).thenReturn(List.of(
                new Object[]{ComplaintCategory.ROADS, 4L},
                new Object[]{ComplaintCategory.WATER_SUPPLY, 2L}
        ));
        when(complaints.countGroupedByStatus()).thenReturn(List.of(
                new Object[]{ComplaintStatus.REPORTED, 2L},
                new Object[]{ComplaintStatus.ASSIGNED, 1L},
                new Object[]{ComplaintStatus.IN_PROGRESS, 1L},
                new Object[]{ComplaintStatus.RESOLVED, 1L},
                new Object[]{ComplaintStatus.CLOSED, 1L}
        ));
        when(complaints.countByStatusInAndDueAtBefore(any(), any())).thenReturn(1L);
        when(users.findByRoleAndEnabledTrue(UserRoles.OFFICER)).thenReturn(List.of(officer));
        when(complaints.countGroupedByOfficerAndStatus()).thenReturn(List.of());
        Complaint recent = complaint(ComplaintStatus.REPORTED);
        when(complaints.findTop5ByOrderByCreatedAtDesc()).thenReturn(List.of(recent));

        AdminDashboardSnapshot snap = service.getAdminDashboardSnapshot();
        assertEquals(6L, snap.stats().total());
        assertEquals(2L, snap.stats().reported());
        assertEquals(2L, snap.stats().inProgress());
        assertEquals(2L, snap.stats().resolved());
        assertEquals(1L, snap.stats().overdue());
        assertEquals(4L, snap.stats().byCategory().get(ComplaintCategory.ROADS));
        assertEquals(0L, snap.stats().byCategory().get(ComplaintCategory.ELECTRICITY));
        assertEquals(1, snap.workloads().size());
        assertEquals(1, snap.recent().size());
    }

    @Test
    void exportComplaintsCsvEscapesQuotesAndNeutralizesFormulaPrefixes() {
        asAdmin();
        Complaint c = complaint(ComplaintStatus.IN_PROGRESS);
        c.setTitle("=cmd|'/C calc'!A0 \"urgent\"");
        c.setCategory(ComplaintCategory.ROADS);
        c.setPriority(ComplaintPriority.HIGH);
        c.setLocation("+Sector 4");
        c.setAssignedOfficer(officer);
        when(complaints.searchComplaints(null, null, "")).thenReturn(List.of(c));

        String csv = service.exportComplaintsCsv(null, null, null);
        assertTrue(csv.startsWith("Tracking ID,Title,Category,Priority,Status,SLA Deadline,Overdue,Location,Citizen,Assigned Officer,Submitted At\n"));
        assertTrue(csv.contains("\"'=cmd|'/C calc'!A0 \"\"urgent\"\"\""));
        assertTrue(csv.contains("\"'+Sector 4\""));
    }

    // ---- helpers
    private void asAdmin() {
        when(currentUser.requireRole(UserRoles.ADMIN)).thenReturn(admin);
    }

    private Complaint complaint(ComplaintStatus status) {
        Complaint c = new Complaint();
        c.setId(10L);
        c.setComplaintCode("CT-12345678");
        c.setTitle("Test issue");
        c.setStatus(status);
        c.setCitizen(citizen);
        when(complaints.findById(10L)).thenReturn(Optional.of(c));
        return c;
    }

    private AppUser user(Long id, String role, boolean enabled) {
        AppUser u = new AppUser();
        u.setId(id);
        u.setRole(role);
        u.setEnabled(enabled);
        u.setFullName("User " + id);
        return u;
    }
}
