package com.civictrack.service;

import com.civictrack.domain.AppUser;
import com.civictrack.domain.Complaint;
import com.civictrack.domain.ComplaintCategory;
import com.civictrack.domain.ComplaintComment;
import com.civictrack.domain.ComplaintPriority;
import com.civictrack.domain.ComplaintStatus;
import com.civictrack.domain.ComplaintStatusHistory;
import com.civictrack.domain.UserRoles;
import com.civictrack.repository.ComplaintCommentRepository;
import com.civictrack.repository.ComplaintRepository;
import com.civictrack.repository.ComplaintStatusHistoryRepository;
import com.civictrack.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class ComplaintService {

    private static final int MAX_REASON_LENGTH = 500;
    private static final int MAX_COMMENT_LENGTH = 1000;

    private final ComplaintRepository complaints;
    private final ComplaintStatusHistoryRepository history;
    private final ComplaintCommentRepository comments;
    private final UserRepository users;
    private final CurrentUserService currentUser;
    private final NotificationService notificationService;

    public ComplaintService(ComplaintRepository complaints,
                            ComplaintStatusHistoryRepository history,
                            UserRepository users,
                            CurrentUserService currentUser,
                            NotificationService notificationService) {
        this(complaints, history, null, users, currentUser, notificationService);
    }

    @Autowired
    public ComplaintService(ComplaintRepository complaints,
                            ComplaintStatusHistoryRepository history,
                            ComplaintCommentRepository comments,
                            UserRepository users,
                            CurrentUserService currentUser,
                            NotificationService notificationService) {
        this.complaints = complaints;
        this.history = history;
        this.comments = comments;
        this.users = users;
        this.currentUser = currentUser;
        this.notificationService = notificationService;
    }

    // ------------------------------------------------------------------ citizen

    @Transactional
    public Complaint submitComplaint(String title, String description,
                                     ComplaintCategory category, String location) {
        return submitComplaint(title, description, category, location, null, null);
    }

    @Transactional
    public Complaint submitComplaint(String title, String description,
                                     ComplaintCategory category, String location, String photoPath) {
        return submitComplaint(title, description, category, location, photoPath, null);
    }

    @Transactional
    public Complaint submitComplaint(String title, String description,
                                     ComplaintCategory category, String location,
                                     String photoPath, ComplaintPriority priority) {
        AppUser citizen = currentUser.requireRole(UserRoles.CITIZEN);

        if (title == null || title.isBlank()) throw new ComplaintServiceException("Title is required.");
        if (title.trim().length() > 150) throw new ComplaintServiceException("Title must be 150 characters or fewer.");
        if (description == null || description.isBlank()) throw new ComplaintServiceException("Description is required.");
        if (category == null) throw new ComplaintServiceException("Select a category.");
        if (location == null || location.isBlank()) throw new ComplaintServiceException("Location is required.");
        if (location.trim().length() > 255) throw new ComplaintServiceException("Location must be 255 characters or fewer.");

        String cleanPhoto = sanitizePhotoPath(photoPath);
        ComplaintPriority effectivePriority = priority != null ? priority : ComplaintPriority.defaultFor(category);

        Complaint c = new Complaint();
        c.setComplaintCode(generateUniqueCode());
        c.setTitle(title.trim());
        c.setDescription(description.trim());
        c.setCategory(category);
        c.setPriority(effectivePriority);
        c.setLocation(location.trim());
        c.setPhotoPath(cleanPhoto);
        c.setStatus(ComplaintStatus.REPORTED);
        c.setCitizen(citizen);
        c.setDueAt(LocalDateTime.now().plusHours(effectivePriority.getSlaHours()));
        c = complaints.save(c);

        record(c, null, ComplaintStatus.REPORTED, citizen,
                "Complaint submitted (" + effectivePriority.getLabel() + " priority)");
        notificationService.notifyStatusChange(c, null, ComplaintStatus.REPORTED, citizen, "Complaint submitted");
        return c;
    }

    @Transactional(readOnly = true)
    public List<Complaint> getMyComplaints() {
        AppUser citizen = currentUser.requireRole(UserRoles.CITIZEN);
        return complaints.findByCitizenIdOrderByCreatedAtDesc(citizen.getId());
    }

    /**
     * Looks a complaint up by tracking code. Citizens only see their own complaints, officers
     * only their assigned ones; anyone else gets the same "not found" answer so codes can't be probed.
     */
    @Transactional(readOnly = true)
    public Complaint trackByCode(String code) {
        AppUser user = currentUser.requireCurrent();
        if (code == null || code.isBlank()) throw new ComplaintServiceException("Enter a tracking code.");
        Complaint c = complaints.findByComplaintCode(code.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(this::notFound);
        if (!canView(user, c)) throw notFound();
        return c;
    }

    @Transactional(readOnly = true)
    public List<ComplaintStatusHistory> getHistory(Long complaintId) {
        AppUser user = currentUser.requireCurrent();
        Complaint c = load(complaintId);
        if (!canView(user, c)) throw notFound();
        return history.findByComplaintIdOrderByChangedAtAscIdAsc(complaintId);
    }

    // -------------------------------------------------------- close / reopen

    /** RESOLVED -> CLOSED. Allowed for the owning citizen or an administrator. */
    @Transactional
    public Complaint closeComplaint(Long complaintId, String note) {
        AppUser actor = currentUser.requireCurrent();
        Complaint c = load(complaintId);
        requireOwnerOrAdmin(actor, c);

        String description;
        if (note != null && !note.isBlank()) {
            description = requireText(note, "Closing note cannot be blank.");
        } else {
            description = actor.hasRole(UserRoles.ADMIN)
                    ? "Complaint closed by administrator"
                    : "Resolution confirmed and closed by citizen";
        }
        changeStatus(c, ComplaintStatus.CLOSED, actor, description);
        return c;
    }

    /** RESOLVED -> REOPENED. Allowed for the owning citizen or an administrator; reason mandatory. */
    @Transactional
    public Complaint reopenComplaint(Long complaintId, String reason) {
        AppUser actor = currentUser.requireCurrent();
        Complaint c = load(complaintId);
        requireOwnerOrAdmin(actor, c);

        String cleaned = requireText(reason, "A reason is required to reopen a complaint.");
        changeStatus(c, ComplaintStatus.REOPENED, actor, cleaned);
        return c;
    }

    // -------------------------------------------------------------------- admin

    @Transactional(readOnly = true)
    public DashboardStatsDto getDashboardStats() {
        currentUser.requireRole(UserRoles.ADMIN);
        return buildDashboardStats();
    }

    /** Combined admin dashboard payload fetched in a single auth check and transaction. */
    @Transactional(readOnly = true)
    public AdminDashboardSnapshot getAdminDashboardSnapshot() {
        currentUser.requireRole(UserRoles.ADMIN);
        return new AdminDashboardSnapshot(
                buildDashboardStats(),
                buildOfficerWorkloads(),
                complaints.findTop5ByOrderByCreatedAtDesc());
    }

    private DashboardStatsDto buildDashboardStats() {
        Map<ComplaintCategory, Long> byCategory = new EnumMap<>(ComplaintCategory.class);
        for (ComplaintCategory cat : ComplaintCategory.values()) {
            byCategory.put(cat, 0L);
        }
        for (Object[] row : complaints.countGroupedByCategory()) {
            ComplaintCategory cat = (ComplaintCategory) row[0];
            long count = ((Number) row[1]).longValue();
            if (cat != null) {
                byCategory.put(cat, count);
            }
        }

        Map<ComplaintStatus, Long> byStatus = new EnumMap<>(ComplaintStatus.class);
        long total = 0L;
        for (Object[] row : complaints.countGroupedByStatus()) {
            ComplaintStatus status = (ComplaintStatus) row[0];
            long count = ((Number) row[1]).longValue();
            if (status != null) {
                byStatus.put(status, count);
                total += count;
            }
        }

        long overdue = complaints.countByStatusInAndDueAtBefore(
                SlaMonitorService.ACTIVE_SLA_STATUSES, LocalDateTime.now());
        return new DashboardStatsDto(
                total,
                byStatus.getOrDefault(ComplaintStatus.REPORTED, 0L),
                byStatus.getOrDefault(ComplaintStatus.UNDER_REVIEW, 0L),
                byStatus.getOrDefault(ComplaintStatus.ASSIGNED, 0L)
                        + byStatus.getOrDefault(ComplaintStatus.IN_PROGRESS, 0L),
                byStatus.getOrDefault(ComplaintStatus.RESOLVED, 0L)
                        + byStatus.getOrDefault(ComplaintStatus.CLOSED, 0L),
                byStatus.getOrDefault(ComplaintStatus.REOPENED, 0L),
                overdue,
                byCategory);
    }

    @Transactional(readOnly = true)
    public List<Complaint> getRecentComplaints() {
        currentUser.requireRole(UserRoles.ADMIN);
        return complaints.findTop5ByOrderByCreatedAtDesc();
    }

    /** All complaints, optionally filtered by free text (code, title, location) and status. */
    @Transactional(readOnly = true)
    public List<Complaint> searchComplaints(String text, ComplaintStatus status) {
        return searchComplaints(text, status, (ComplaintPriority) null);
    }

    /** All complaints, optionally filtered by free text, status, and priority. */
    @Transactional(readOnly = true)
    public List<Complaint> searchComplaints(String text, ComplaintStatus status, ComplaintPriority priority) {
        currentUser.requireRole(UserRoles.ADMIN);
        return complaints.searchComplaints(status, priority, normalizeQuery(text));
    }

    /** Paged complaint search for lazy UI Grid loading. */
    @Transactional(readOnly = true)
    public List<Complaint> searchComplaints(String text, ComplaintStatus status, Pageable pageable) {
        return searchComplaints(text, status, null, pageable);
    }

    /** Paged complaint search with optional priority filter for lazy UI Grid loading. */
    @Transactional(readOnly = true)
    public List<Complaint> searchComplaints(String text, ComplaintStatus status,
                                            ComplaintPriority priority, Pageable pageable) {
        currentUser.requireRole(UserRoles.ADMIN);
        return complaints.searchComplaints(status, priority, normalizeQuery(text), pageable);
    }

    /** Total matching complaints for {@link #searchComplaints(String, ComplaintStatus, Pageable)}. */
    @Transactional(readOnly = true)
    public long countComplaints(String text, ComplaintStatus status) {
        return countComplaints(text, status, null);
    }

    /** Total matching complaints with optional priority filter. */
    @Transactional(readOnly = true)
    public long countComplaints(String text, ComplaintStatus status, ComplaintPriority priority) {
        currentUser.requireRole(UserRoles.ADMIN);
        return complaints.countSearchComplaints(status, priority, normalizeQuery(text));
    }

    /** Allows an administrator to adjust complaint priority and recalculate its SLA deadline. */
    @Transactional
    public Complaint updatePriority(Long complaintId, ComplaintPriority newPriority) {
        AppUser admin = currentUser.requireRole(UserRoles.ADMIN);
        if (newPriority == null) {
            throw new ComplaintServiceException("Select a valid priority.");
        }
        Complaint c = load(complaintId);
        if (!c.isSlaActive()) {
            throw new ComplaintServiceException("Priority can only be updated while a complaint is open.");
        }
        ComplaintPriority previous = c.getPriority();
        if (previous == newPriority) {
            return c;
        }
        LocalDateTime baseline = c.getCreatedAt() != null ? c.getCreatedAt() : LocalDateTime.now();
        LocalDateTime newDue = baseline.plusHours(newPriority.getSlaHours());
        c.setPriority(newPriority);
        c.setDueAt(newDue);
        if (newDue.isAfter(LocalDateTime.now())) {
            c.setSlaBreachedNotified(false);
        }
        complaints.save(c);
        record(c, c.getStatus(), c.getStatus(), admin,
                "Priority changed from " + previous.getLabel() + " to " + newPriority.getLabel());
        return c;
    }

    /** Returns active and resolved workload counts for every enabled officer (admin-only). */
    @Transactional(readOnly = true)
    public List<OfficerWorkloadDto> getOfficerWorkloads() {
        currentUser.requireRole(UserRoles.ADMIN);
        return buildOfficerWorkloads();
    }

    private List<OfficerWorkloadDto> buildOfficerWorkloads() {
        Map<Long, long[]> countsByOfficer = new HashMap<>();
        for (Object[] row : complaints.countGroupedByOfficerAndStatus()) {
            Long officerId = (Long) row[0];
            ComplaintStatus status = (ComplaintStatus) row[1];
            long count = ((Number) row[2]).longValue();
            if (officerId == null || status == null) {
                continue;
            }
            long[] counts = countsByOfficer.computeIfAbsent(officerId, k -> new long[2]);
            if (status == ComplaintStatus.ASSIGNED || status == ComplaintStatus.IN_PROGRESS) {
                counts[0] += count;
            } else if (status == ComplaintStatus.RESOLVED || status == ComplaintStatus.CLOSED) {
                counts[1] += count;
            }
        }
        return getActiveOfficers().stream()
                .map(o -> {
                    long[] counts = countsByOfficer.getOrDefault(o.getId(), new long[]{0L, 0L});
                    return new OfficerWorkloadDto(o.getId(), o.getFullName(), o.getEmail(), counts[0], counts[1]);
                })
                .sorted(Comparator.comparingLong(OfficerWorkloadDto::activeCount).reversed()
                        .thenComparing(OfficerWorkloadDto::fullName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /** Exports matching complaints as UTF-8 CSV (admin-only). */
    @Transactional(readOnly = true)
    public String exportComplaintsCsv(String text, ComplaintStatus status, ComplaintPriority priority) {
        currentUser.requireRole(UserRoles.ADMIN);
        List<Complaint> rows = complaints.searchComplaints(status, priority, normalizeQuery(text));
        StringBuilder sb = new StringBuilder();
        sb.append("Tracking ID,Title,Category,Priority,Status,SLA Deadline,Overdue,Location,Citizen,Assigned Officer,Submitted At\n");
        for (Complaint c : rows) {
            sb.append(csvCell(c.getComplaintCode())).append(',')
              .append(csvCell(c.getTitle())).append(',')
              .append(csvCell(c.getCategory().getLabel())).append(',')
              .append(csvCell(c.getPriority().getLabel())).append(',')
              .append(csvCell(c.getStatus().getLabel())).append(',')
              .append(csvCell(c.getDueAt() == null ? "" : c.getDueAt().toString())).append(',')
              .append(csvCell(c.isOverdue() ? "Yes" : "No")).append(',')
              .append(csvCell(c.getLocation())).append(',')
              .append(csvCell(c.getCitizen() == null ? "" : c.getCitizen().getFullName())).append(',')
              .append(csvCell(c.getAssignedOfficer() == null ? "Unassigned" : c.getAssignedOfficer().getFullName())).append(',')
              .append(csvCell(c.getCreatedAt() == null ? "" : c.getCreatedAt().toString())).append('\n');
        }
        return sb.toString();
    }

    private String csvCell(String raw) {
        String s = raw == null ? "" : raw;
        // Neutralize spreadsheet formula triggers on export
        if (!s.isEmpty() && (s.charAt(0) == '=' || s.charAt(0) == '+' || s.charAt(0) == '-' || s.charAt(0) == '@')) {
            s = "'" + s;
        }
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    private String normalizeQuery(String text) {
        return text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
    }

    /** REPORTED -> UNDER_REVIEW */
    @Transactional
    public Complaint reviewComplaint(Long complaintId) {
        AppUser admin = currentUser.requireRole(UserRoles.ADMIN);
        Complaint c = load(complaintId);
        changeStatus(c, ComplaintStatus.UNDER_REVIEW, admin, "Complaint moved to review by administrator");
        return c;
    }

    /** REPORTED / UNDER_REVIEW -> REJECTED, reason mandatory. */
    @Transactional
    public Complaint rejectComplaint(Long complaintId, String reason) {
        AppUser admin = currentUser.requireRole(UserRoles.ADMIN);
        String cleaned = requireText(reason, "A rejection reason is required.");
        Complaint c = load(complaintId);
        changeStatus(c, ComplaintStatus.REJECTED, admin, cleaned);
        return c;
    }

    @Transactional(readOnly = true)
    public List<AppUser> getActiveOfficers() {
        currentUser.requireRole(UserRoles.ADMIN);
        return users.findByRoleAndEnabledTrue(UserRoles.OFFICER).stream()
                .sorted(Comparator.comparing(AppUser::getFullName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /**
     * Returns the number of active (ASSIGNED or IN_PROGRESS) complaints for the given officer.
     * Used by the assign-officer dialog so admins can make an informed workload decision.
     */
    @Transactional(readOnly = true)
    public long getOfficerActiveWorkload(Long officerId) {
        currentUser.requireRole(UserRoles.ADMIN);
        return complaints.countByAssignedOfficerIdAndStatusIn(
                officerId, Set.of(ComplaintStatus.ASSIGNED, ComplaintStatus.IN_PROGRESS));
    }

    /** UNDER_REVIEW / REOPENED -> ASSIGNED */
    @Transactional
    public Complaint assignOfficer(Long complaintId, Long officerId) {
        AppUser admin = currentUser.requireRole(UserRoles.ADMIN);
        if (officerId == null) throw new ComplaintServiceException("Select an officer.");

        AppUser officer = users.findById(officerId)
                .orElseThrow(() -> new ComplaintServiceException("The selected officer does not exist."));
        if (!officer.hasRole(UserRoles.OFFICER)) {
            throw new ComplaintServiceException("The selected user is not an officer.");
        }
        if (!officer.isEnabled()) {
            throw new ComplaintServiceException("The selected officer's account is disabled.");
        }

        Complaint c = load(complaintId);
        if (!c.getStatus().canTransitionTo(ComplaintStatus.ASSIGNED)) {
            throw new ComplaintServiceException("Only complaints that are under review or reopened can be assigned.");
        }
        c.setAssignedOfficer(officer);
        changeStatus(c, ComplaintStatus.ASSIGNED, admin, "Assigned to officer " + officer.getFullName());
        return c;
    }

    // ------------------------------------------------------------------ officer

    @Transactional(readOnly = true)
    public List<Complaint> getAssignedComplaints() {
        AppUser officer = currentUser.requireRole(UserRoles.OFFICER);
        return complaints.findByAssignedOfficerIdOrderByUpdatedAtDesc(officer.getId());
    }

    /** ASSIGNED -> IN_PROGRESS */
    @Transactional
    public Complaint startWork(Long complaintId) {
        AppUser officer = currentUser.requireRole(UserRoles.OFFICER);
        Complaint c = load(complaintId);
        requireAssignedTo(c, officer);
        changeStatus(c, ComplaintStatus.IN_PROGRESS, officer, "Officer started work on the complaint");
        return c;
    }

    /** IN_PROGRESS -> RESOLVED, resolution note mandatory, optional proof photo. */
    @Transactional
    public Complaint resolveComplaint(Long complaintId, String resolutionNote) {
        return resolveComplaint(complaintId, resolutionNote, null);
    }

    /** IN_PROGRESS -> RESOLVED, resolution note mandatory, optional proof photo path. */
    @Transactional
    public Complaint resolveComplaint(Long complaintId, String resolutionNote, String resolutionPhotoPath) {
        AppUser officer = currentUser.requireRole(UserRoles.OFFICER);
        String note = requireText(resolutionNote, "A resolution note is required.");
        String cleanResPhoto = sanitizePhotoPath(resolutionPhotoPath);
        Complaint c = load(complaintId);
        requireAssignedTo(c, officer);
        if (cleanResPhoto != null) {
            c.setResolutionPhotoPath(cleanResPhoto);
        }
        changeStatus(c, ComplaintStatus.RESOLVED, officer, note);
        return c;
    }

    // ------------------------------------------------------------------ comments

    @Transactional(readOnly = true)
    public List<ComplaintComment> getComments(Long complaintId) {
        AppUser user = currentUser.requireCurrent();
        Complaint c = load(complaintId);
        if (!canView(user, c)) throw notFound();
        return comments == null ? List.of() : comments.findByComplaintIdOrderByCreatedAtAscIdAsc(complaintId);
    }

    @Transactional
    public ComplaintComment addComment(Long complaintId, String body) {
        AppUser actor = currentUser.requireCurrent();
        Complaint c = load(complaintId);
        if (!canView(actor, c)) throw notFound();
        if (c.getStatus() == ComplaintStatus.CLOSED || c.getStatus() == ComplaintStatus.REJECTED) {
            throw new ComplaintServiceException("Comments cannot be added to closed or rejected complaints.");
        }
        if (body == null || body.isBlank()) {
            throw new ComplaintServiceException("Comment cannot be empty.");
        }
        String cleaned = body.trim();
        if (cleaned.length() > MAX_COMMENT_LENGTH) {
            throw new ComplaintServiceException("Comment must be " + MAX_COMMENT_LENGTH + " characters or fewer.");
        }
        if (comments == null) {
            throw new IllegalStateException("ComplaintCommentRepository is not configured.");
        }
        ComplaintComment comment = new ComplaintComment();
        comment.setComplaint(c);
        comment.setAuthor(actor);
        comment.setBody(cleaned);
        comment = comments.save(comment);
        notificationService.notifyCommentAdded(c, actor, cleaned);
        return comment;
    }

    // ------------------------------------------------------------------ helpers

    private String sanitizePhotoPath(String photoPath) {
        if (photoPath == null || photoPath.isBlank()) {
            return null;
        }
        String clean = photoPath.trim();
        if (clean.length() > 255 || clean.contains("..") || clean.contains("/") || clean.contains("\\")) {
            throw new ComplaintServiceException("Invalid photo reference.");
        }
        return clean;
    }

    private Complaint load(Long id) {
        if (id == null) throw new ComplaintServiceException("Complaint not specified.");
        return complaints.findById(id).orElseThrow(() -> new ComplaintServiceException("Complaint not found."));
    }

    private void changeStatus(Complaint c, ComplaintStatus next, AppUser actor, String description) {
        ComplaintStatus previous = c.getStatus();
        if (!previous.canTransitionTo(next)) {
            throw new ComplaintServiceException("A complaint cannot move from " + previous.getLabel()
                    + " to " + next.getLabel() + ".");
        }
        c.setStatus(next);
        complaints.save(c);
        record(c, previous, next, actor, description);
        notificationService.notifyStatusChange(c, previous, next, actor, description);
    }

    private void record(Complaint c, ComplaintStatus previous, ComplaintStatus next,
                        AppUser actor, String description) {
        ComplaintStatusHistory entry = new ComplaintStatusHistory();
        entry.setComplaint(c);
        entry.setPreviousStatus(previous);
        entry.setNewStatus(next);
        entry.setChangedBy(actor);
        entry.setDescription(description);
        history.save(entry);
    }

    private void requireAssignedTo(Complaint c, AppUser officer) {
        if (c.getAssignedOfficer() == null || !c.getAssignedOfficer().getId().equals(officer.getId())) {
            throw new AccessDeniedException("This complaint is not assigned to you.");
        }
    }

    private void requireOwnerOrAdmin(AppUser actor, Complaint c) {
        if (actor.hasRole(UserRoles.ADMIN)) {
            return;
        }
        if (actor.hasRole(UserRoles.CITIZEN) && c.getCitizen().getId().equals(actor.getId())) {
            return;
        }
        throw new AccessDeniedException("Only the complaint owner or an administrator can perform this action.");
    }

    private boolean canView(AppUser user, Complaint c) {
        if (user.hasRole(UserRoles.ADMIN)) return true;
        if (user.hasRole(UserRoles.CITIZEN)) return c.getCitizen().getId().equals(user.getId());
        if (user.hasRole(UserRoles.OFFICER)) {
            return c.getAssignedOfficer() != null && c.getAssignedOfficer().getId().equals(user.getId());
        }
        return false;
    }

    private String requireText(String value, String message) {
        if (value == null || value.isBlank()) throw new ComplaintServiceException(message);
        String cleaned = value.trim();
        if (cleaned.length() > MAX_REASON_LENGTH) {
            throw new ComplaintServiceException("Text must be " + MAX_REASON_LENGTH + " characters or fewer.");
        }
        return cleaned;
    }

    private ComplaintServiceException notFound() {
        return new ComplaintServiceException("No complaint found for that tracking code.");
    }

    private String generateUniqueCode() {
        String code;
        do {
            code = "CT-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase(Locale.ROOT);
        } while (complaints.existsByComplaintCode(code));
        return code;
    }
}
