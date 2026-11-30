package com.civictrack.repository;

import com.civictrack.domain.AppNotification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<AppNotification, Long> {

    @EntityGraph(attributePaths = {"recipient", "complaint", "complaint.citizen", "complaint.assignedOfficer"})
    List<AppNotification> findByRecipientIdOrderByCreatedAtDescIdDesc(Long recipientId);

    long countByRecipientIdAndReadFalse(Long recipientId);

    Optional<AppNotification> findByIdAndRecipientId(Long id, Long recipientId);
}
