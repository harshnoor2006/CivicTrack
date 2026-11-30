package com.civictrack.repository;

import com.civictrack.domain.ComplaintStatusHistory;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ComplaintStatusHistoryRepository extends JpaRepository<ComplaintStatusHistory, Long> {

    @EntityGraph(attributePaths = {"complaint", "complaint.citizen", "complaint.assignedOfficer", "changedBy"})
    List<ComplaintStatusHistory> findByComplaintIdOrderByChangedAtAscIdAsc(Long complaintId);
}
