package com.civictrack.repository;

import com.civictrack.domain.ComplaintComment;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ComplaintCommentRepository extends JpaRepository<ComplaintComment, Long> {

    @EntityGraph(attributePaths = {"complaint", "complaint.citizen", "complaint.assignedOfficer", "author"})
    List<ComplaintComment> findByComplaintIdOrderByCreatedAtAscIdAsc(Long complaintId);
}
