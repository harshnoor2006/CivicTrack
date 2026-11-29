package com.civictrack.domain;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "complaints")
public class Complaint {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "complaint_code", nullable = false, unique = true, length = 20)
    private String complaintCode;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private ComplaintCategory category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ComplaintStatus status = ComplaintStatus.REPORTED;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ComplaintPriority priority = ComplaintPriority.MEDIUM;

    @Column(nullable = false, length = 255)
    private String location;

    @Column(name = "photo_path", length = 255)
    private String photoPath;

    /** Optional evidence photo uploaded by the resolving officer. */
    @Column(name = "resolution_photo_path", length = 255)
    private String resolutionPhotoPath;

    /** The citizen who submitted the complaint. */
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "citizen_id", nullable = false, updatable = false)
    private AppUser citizen;

    /** The officer responsible for resolving the complaint (null until assigned). */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "assigned_officer_id")
    private AppUser assignedOfficer;

    @Column(name = "due_at")
    private LocalDateTime dueAt;

    @Column(name = "sla_breached_notified", nullable = false)
    private boolean slaBreachedNotified = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        if (priority == null) {
            priority = ComplaintPriority.MEDIUM;
        }
        createdAt = LocalDateTime.now();
        updatedAt = createdAt;
        if (dueAt == null) {
            dueAt = createdAt.plusHours(priority.getSlaHours());
        }
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    /** True while the complaint is still open and awaiting resolution. */
    public boolean isSlaActive() {
        return status != ComplaintStatus.RESOLVED
                && status != ComplaintStatus.CLOSED
                && status != ComplaintStatus.REJECTED;
    }

    /** True if the complaint is active and past its SLA deadline. */
    public boolean isOverdue() {
        return isSlaActive() && dueAt != null && LocalDateTime.now().isAfter(dueAt);
    }

    /** True if the complaint is active and within 6 hours of its SLA deadline. */
    public boolean isDueSoon() {
        return isSlaActive() && dueAt != null && !isOverdue()
                && LocalDateTime.now().plusHours(6).isAfter(dueAt);
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getComplaintCode() { return complaintCode; }
    public void setComplaintCode(String complaintCode) { this.complaintCode = complaintCode; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public ComplaintCategory getCategory() { return category; }
    public void setCategory(ComplaintCategory category) { this.category = category; }
    public ComplaintStatus getStatus() { return status; }
    public void setStatus(ComplaintStatus status) { this.status = status; }
    public ComplaintPriority getPriority() { return priority; }
    public void setPriority(ComplaintPriority priority) { this.priority = priority; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public String getPhotoPath() { return photoPath; }
    public void setPhotoPath(String photoPath) { this.photoPath = photoPath; }
    public String getResolutionPhotoPath() { return resolutionPhotoPath; }
    public void setResolutionPhotoPath(String resolutionPhotoPath) { this.resolutionPhotoPath = resolutionPhotoPath; }
    public AppUser getCitizen() { return citizen; }
    public void setCitizen(AppUser citizen) { this.citizen = citizen; }
    public AppUser getAssignedOfficer() { return assignedOfficer; }
    public void setAssignedOfficer(AppUser assignedOfficer) { this.assignedOfficer = assignedOfficer; }
    public LocalDateTime getDueAt() { return dueAt; }
    public void setDueAt(LocalDateTime dueAt) { this.dueAt = dueAt; }
    public boolean isSlaBreachedNotified() { return slaBreachedNotified; }
    public void setSlaBreachedNotified(boolean slaBreachedNotified) { this.slaBreachedNotified = slaBreachedNotified; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
