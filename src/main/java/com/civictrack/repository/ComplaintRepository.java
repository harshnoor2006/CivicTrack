package com.civictrack.repository;

import com.civictrack.domain.Complaint;
import com.civictrack.domain.ComplaintCategory;
import com.civictrack.domain.ComplaintPriority;
import com.civictrack.domain.ComplaintStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ComplaintRepository extends JpaRepository<Complaint, Long> {

    Optional<Complaint> findByComplaintCode(String complaintCode);

    boolean existsByComplaintCode(String complaintCode);

    List<Complaint> findByCitizenIdOrderByCreatedAtDesc(Long citizenId);

    List<Complaint> findByAssignedOfficerIdOrderByUpdatedAtDesc(Long officerId);

    List<Complaint> findAllByOrderByCreatedAtDesc();

    List<Complaint> findTop5ByOrderByCreatedAtDesc();

    long countByStatus(ComplaintStatus status);

    long countByStatusIn(Collection<ComplaintStatus> statuses);

    /** Count active complaints past their SLA deadline. */
    long countByStatusInAndDueAtBefore(Collection<ComplaintStatus> statuses, LocalDateTime cutoff);

    /** Find overdue active complaints that have not yet generated an SLA breach notification. */
    @Query("SELECT c FROM Complaint c " +
           "WHERE c.status IN :statuses " +
           "AND c.dueAt IS NOT NULL AND c.dueAt < :now " +
           "AND c.slaBreachedNotified = false")
    List<Complaint> findOverdueUnnotified(@Param("statuses") Collection<ComplaintStatus> statuses,
                                          @Param("now") LocalDateTime now);

    /** Active workload for a specific officer (ASSIGNED or IN_PROGRESS complaints). */
    long countByAssignedOfficerIdAndStatusIn(Long officerId, Collection<ComplaintStatus> statuses);

    /** Count complaints per category for the dashboard breakdown. */
    long countByCategory(ComplaintCategory category);

    /** Filtered complaint search with optional status, priority, and free-text match. */
    @Query("SELECT c FROM Complaint c " +
           "WHERE (:status IS NULL OR c.status = :status) " +
           "AND (:priority IS NULL OR c.priority = :priority) " +
           "AND (:q = '' OR LOWER(c.complaintCode) LIKE LOWER(CONCAT('%', :q, '%')) " +
           "              OR LOWER(c.title)         LIKE LOWER(CONCAT('%', :q, '%')) " +
           "              OR LOWER(c.location)      LIKE LOWER(CONCAT('%', :q, '%'))) " +
           "ORDER BY c.createdAt DESC")
    List<Complaint> searchComplaints(@Param("status") ComplaintStatus status,
                                     @Param("priority") ComplaintPriority priority,
                                     @Param("q") String q);

    /** Paged variant with optional status and priority filter. */
    @Query("SELECT c FROM Complaint c " +
           "WHERE (:status IS NULL OR c.status = :status) " +
           "AND (:priority IS NULL OR c.priority = :priority) " +
           "AND (:q = '' OR LOWER(c.complaintCode) LIKE LOWER(CONCAT('%', :q, '%')) " +
           "              OR LOWER(c.title)         LIKE LOWER(CONCAT('%', :q, '%')) " +
           "              OR LOWER(c.location)      LIKE LOWER(CONCAT('%', :q, '%'))) " +
           "ORDER BY c.createdAt DESC")
    List<Complaint> searchComplaints(@Param("status") ComplaintStatus status,
                                     @Param("priority") ComplaintPriority priority,
                                     @Param("q") String q,
                                     Pageable pageable);

    /** Count matching rows for {@link #searchComplaints(ComplaintStatus, ComplaintPriority, String, Pageable)}. */
    @Query("SELECT COUNT(c) FROM Complaint c " +
           "WHERE (:status IS NULL OR c.status = :status) " +
           "AND (:priority IS NULL OR c.priority = :priority) " +
           "AND (:q = '' OR LOWER(c.complaintCode) LIKE LOWER(CONCAT('%', :q, '%')) " +
           "              OR LOWER(c.title)         LIKE LOWER(CONCAT('%', :q, '%')) " +
           "              OR LOWER(c.location)      LIKE LOWER(CONCAT('%', :q, '%')))")
    long countSearchComplaints(@Param("status") ComplaintStatus status,
                               @Param("priority") ComplaintPriority priority,
                               @Param("q") String q);

    default List<Complaint> searchComplaints(ComplaintStatus status, String q) {
        return searchComplaints(status, null, q);
    }

    default List<Complaint> searchComplaints(ComplaintStatus status, String q, Pageable pageable) {
        return searchComplaints(status, null, q, pageable);
    }

    default long countSearchComplaints(ComplaintStatus status, String q) {
        return countSearchComplaints(status, null, q);
    }
}
