package com.civictrack.security;

import com.civictrack.domain.AppNotification;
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
import com.civictrack.repository.NotificationRepository;
import com.civictrack.repository.UserRepository;
import com.civictrack.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * Seeds one demo account per role plus realistic sample civic complaints when enabled.
 * Disabled by default; enabled in local dev and test profiles.
 */
@Component
@ConditionalOnProperty(name = "civictrack.seed-demo-users", havingValue = "true")
public class DemoAccountSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoAccountSeeder.class);

    public static final String DEMO_ADMIN_EMAIL = "admin@civictrack.local";
    public static final String DEMO_ADMIN_PASSWORD = "Admin@123";
    public static final String DEMO_OFFICER_EMAIL = "officer1@civictrack.local";
    public static final String DEMO_OFFICER_PASSWORD = "Officer@123";
    public static final String DEMO_CITIZEN_EMAIL = "citizen@civictrack.local";
    public static final String DEMO_CITIZEN_PASSWORD = "Citizen@123";

    private final UserRepository users;
    private final UserService userService;
    private final PasswordEncoder encoder;
    private final ComplaintRepository complaints;
    private final ComplaintStatusHistoryRepository history;
    private final ComplaintCommentRepository comments;
    private final NotificationRepository notifications;

    public DemoAccountSeeder(UserRepository users,
                             UserService userService,
                             PasswordEncoder encoder,
                             ComplaintRepository complaints,
                             ComplaintStatusHistoryRepository history,
                             ComplaintCommentRepository comments,
                             NotificationRepository notifications) {
        this.users = users;
        this.userService = userService;
        this.encoder = encoder;
        this.complaints = complaints;
        this.history = history;
        this.comments = comments;
        this.notifications = notifications;
    }

    @Override
    @Transactional
    public void run(String... args) {
        AppUser admin = seedUser("System Administrator", DEMO_ADMIN_EMAIL, DEMO_ADMIN_PASSWORD, UserRoles.ADMIN);
        AppUser officer1 = seedUser("Officer Gurpreet Singh", DEMO_OFFICER_EMAIL, DEMO_OFFICER_PASSWORD, UserRoles.OFFICER);
        AppUser officer2 = seedUser("Officer Simran Kaur", "officer2@civictrack.local", DEMO_OFFICER_PASSWORD, UserRoles.OFFICER);
        AppUser citizen = seedUser("Demo Citizen", DEMO_CITIZEN_EMAIL, DEMO_CITIZEN_PASSWORD, UserRoles.CITIZEN);

        if (complaints.count() == 0) {
            seedSampleComplaints(admin, officer1, officer2, citizen);
        }
    }

    private AppUser seedUser(String name, String email, String rawPassword, String role) {
        return users.findByEmailIgnoreCase(email).orElseGet(() -> {
            // Always BCrypt-encode the password before persisting
            AppUser created = userService.create(name, email, encoder.encode(rawPassword), role);
            log.warn("Created demo {} account {} – change or disable before deploying.", role, email);
            return created;
        });
    }

    private void seedSampleComplaints(AppUser admin, AppUser officer1, AppUser officer2, AppUser citizen) {
        LocalDateTime now = LocalDateTime.now();

        // 1. Overdue URGENT safety issue assigned to officer1 (marked already alerted so tests stay deterministic)
        Complaint c1 = saveComplaint("CT-DM1001", "Broken Traffic Signal at Sector 4 Crossing",
                "Northbound red signal is stuck off during peak school hours, causing near misses.",
                ComplaintCategory.PUBLIC_SAFETY, ComplaintPriority.URGENT, ComplaintStatus.IN_PROGRESS,
                "Sector 4 Main Crossing", citizen, officer1, now.minusHours(10), true);
        addHistory(c1, null, ComplaintStatus.REPORTED, citizen, "Complaint submitted (Urgent priority)", now.minusHours(34));
        addHistory(c1, ComplaintStatus.REPORTED, ComplaintStatus.UNDER_REVIEW, admin, "Verified high-traffic junction", now.minusHours(32));
        addHistory(c1, ComplaintStatus.UNDER_REVIEW, ComplaintStatus.ASSIGNED, admin, "Assigned to officer " + officer1.getFullName(), now.minusHours(30));
        addHistory(c1, ComplaintStatus.ASSIGNED, ComplaintStatus.IN_PROGRESS, officer1, "Dispatched electrical unit for controller inspection", now.minusHours(20));
        addComment(c1, citizen, "Traffic police are manually directing cars right now.", now.minusHours(18));
        addComment(c1, officer1, "Replacement relay module ordered; installing this afternoon.", now.minusHours(6));
        addNotification(officer1, c1, "SLA overdue: CT-DM1001", "Complaint CT-DM1001 (Urgent priority) has exceeded its SLA deadline.", false);
        addNotification(admin, c1, "SLA overdue: CT-DM1001", "Complaint CT-DM1001 (Urgent priority) has exceeded its SLA deadline.", false);

        // 2. HIGH water issue assigned to officer1 (To start)
        Complaint c2 = saveComplaint("CT-DM1002", "Burst Water Main Near Community Hall",
                "Continuous clean water leak flooding the east footpath since early morning.",
                ComplaintCategory.WATER_SUPPLY, ComplaintPriority.HIGH, ComplaintStatus.ASSIGNED,
                "Maple Street & Community Hall", citizen, officer1, now.plusHours(30), false);
        addHistory(c2, null, ComplaintStatus.REPORTED, citizen, "Complaint submitted (High priority)", now.minusHours(18));
        addHistory(c2, ComplaintStatus.REPORTED, ComplaintStatus.UNDER_REVIEW, admin, "Complaint moved to review by administrator", now.minusHours(16));
        addHistory(c2, ComplaintStatus.UNDER_REVIEW, ComplaintStatus.ASSIGNED, admin, "Assigned to officer " + officer1.getFullName(), now.minusHours(14));
        addNotification(officer1, c2, "New complaint assigned", "Complaint CT-DM1002 (Burst Water Main Near Community Hall) has been assigned to you.", false);

        // 3. HIGH electricity issue in progress by officer2 (due soon)
        Complaint c3 = saveComplaint("CT-DM1003", "Sparking Transformer Box by Elm Park",
                "Outer protective door latch is broken and sparks appear whenever wind blows.",
                ComplaintCategory.ELECTRICITY, ComplaintPriority.HIGH, ComplaintStatus.IN_PROGRESS,
                "Elm Park East Gate", citizen, officer2, now.plusHours(4), false);
        addHistory(c3, null, ComplaintStatus.REPORTED, citizen, "Complaint submitted (High priority)", now.minusHours(44));
        addHistory(c3, ComplaintStatus.REPORTED, ComplaintStatus.UNDER_REVIEW, admin, "Escalated to electrical crew", now.minusHours(40));
        addHistory(c3, ComplaintStatus.UNDER_REVIEW, ComplaintStatus.ASSIGNED, admin, "Assigned to officer " + officer2.getFullName(), now.minusHours(36));
        addHistory(c3, ComplaintStatus.ASSIGNED, ComplaintStatus.IN_PROGRESS, officer2, "Power isolated, replacing corroded fuse housing", now.minusHours(12));

        // 4. MEDIUM sanitation assigned to officer2 (To start)
        Complaint c4 = saveComplaint("CT-DM1004", "Overflowing Garbage Bins on Market Lane",
                "Three commercial waste bins have not been cleared in four days.",
                ComplaintCategory.SANITATION, ComplaintPriority.MEDIUM, ComplaintStatus.ASSIGNED,
                "Market Lane, Block B", citizen, officer2, now.plusDays(3), false);
        addHistory(c4, null, ComplaintStatus.REPORTED, citizen, "Complaint submitted (Medium priority)", now.minusDays(2));
        addHistory(c4, ComplaintStatus.REPORTED, ComplaintStatus.UNDER_REVIEW, admin, "Complaint moved to review by administrator", now.minusDays(1));
        addHistory(c4, ComplaintStatus.UNDER_REVIEW, ComplaintStatus.ASSIGNED, admin, "Assigned to officer " + officer2.getFullName(), now.minusHours(10));
        addNotification(officer2, c4, "New complaint assigned", "Complaint CT-DM1004 (Overflowing Garbage Bins on Market Lane) has been assigned to you.", false);

        // 5. MEDIUM streetlight issue awaiting admin review
        Complaint c5 = saveComplaint("CT-DM1005", "Unlit Streetlamps Along College Road",
                "Five consecutive LED poles are completely dark between blocks 2 and 4.",
                ComplaintCategory.STREETLIGHTS, ComplaintPriority.MEDIUM, ComplaintStatus.REPORTED,
                "College Road, Block 3", citizen, null, now.plusDays(4), false);
        addHistory(c5, null, ComplaintStatus.REPORTED, citizen, "Complaint submitted (Medium priority)", now.minusHours(8));
        addNotification(admin, c5, "New complaint submitted", "New complaint CT-DM1005: Unlit Streetlamps Along College Road", false);

        // 6. HIGH drainage under review awaiting officer assignment
        Complaint c6 = saveComplaint("CT-DM1006", "Blocked Storm Drain Near Metro Gate",
                "Standing rainwater pools across the pedestrian crossing after light showers.",
                ComplaintCategory.DRAINAGE, ComplaintPriority.HIGH, ComplaintStatus.UNDER_REVIEW,
                "Central Metro Exit 2", citizen, null, now.plusHours(32), false);
        addHistory(c6, null, ComplaintStatus.REPORTED, citizen, "Complaint submitted (High priority)", now.minusHours(16));
        addHistory(c6, ComplaintStatus.REPORTED, ComplaintStatus.UNDER_REVIEW, admin, "Confirmed backlog in storm line", now.minusHours(5));

        // 7. MEDIUM roads reopened needing reassignment
        Complaint c7 = saveComplaint("CT-DM1007", "Uneven Road Surface Outside Bus Depot",
                "Asphalt patch settled into a dip causing heavy vehicles to splash water.",
                ComplaintCategory.ROADS, ComplaintPriority.MEDIUM, ComplaintStatus.REOPENED,
                "City Bus Depot Entrance", citizen, officer1, now.plusHours(20), false);
        addHistory(c7, null, ComplaintStatus.REPORTED, citizen, "Complaint submitted (Medium priority)", now.minusDays(5));
        addHistory(c7, ComplaintStatus.REPORTED, ComplaintStatus.UNDER_REVIEW, admin, "Approved for road crew", now.minusDays(4));
        addHistory(c7, ComplaintStatus.UNDER_REVIEW, ComplaintStatus.ASSIGNED, admin, "Assigned to officer " + officer1.getFullName(), now.minusDays(4));
        addHistory(c7, ComplaintStatus.ASSIGNED, ComplaintStatus.IN_PROGRESS, officer1, "Cold patch applied", now.minusDays(3));
        addHistory(c7, ComplaintStatus.IN_PROGRESS, ComplaintStatus.RESOLVED, officer1, "Surface leveled temporarily", now.minusDays(2));
        addHistory(c7, ComplaintStatus.RESOLVED, ComplaintStatus.REOPENED, citizen, "Patch sank again after rain", now.minusHours(12));
        addNotification(admin, c7, "Complaint reopened", "Complaint CT-DM1007 was reopened: Patch sank again after rain", false);

        // 8. LOW resolved awaiting citizen close/reopen confirmation
        Complaint c8 = saveComplaint("CT-DM1008", "Damaged Footpath Railing on River Walk",
                "Two loose guardrails along the riverside walkway pose a tripping risk.",
                ComplaintCategory.OTHER, ComplaintPriority.LOW, ComplaintStatus.RESOLVED,
                "River Walk Promenade", citizen, officer1, now.plusDays(2), false);
        addHistory(c8, null, ComplaintStatus.REPORTED, citizen, "Complaint submitted (Low priority)", now.minusDays(4));
        addHistory(c8, ComplaintStatus.REPORTED, ComplaintStatus.UNDER_REVIEW, admin, "Reviewed", now.minusDays(4));
        addHistory(c8, ComplaintStatus.UNDER_REVIEW, ComplaintStatus.ASSIGNED, admin, "Assigned to officer " + officer1.getFullName(), now.minusDays(3));
        addHistory(c8, ComplaintStatus.ASSIGNED, ComplaintStatus.IN_PROGRESS, officer1, "Welding new brackets", now.minusDays(2));
        addHistory(c8, ComplaintStatus.IN_PROGRESS, ComplaintStatus.RESOLVED, officer1, "Replaced broken railing bolts and repainted guard.", now.minusHours(7));
        addNotification(citizen, c8, "Complaint resolved", "Your complaint CT-DM1008 was marked resolved: Replaced broken railing bolts and repainted guard.", false);

        // 9. MEDIUM closed drainage fix
        Complaint c9 = saveComplaint("CT-DM1009", "Damaged Drain Grate on Green Avenue",
                "Cracked cast-iron storm grate creating a hazard for cyclists.",
                ComplaintCategory.DRAINAGE, ComplaintPriority.MEDIUM, ComplaintStatus.CLOSED,
                "Green Avenue West", citizen, officer2, now.plusDays(1), false);
        addHistory(c9, null, ComplaintStatus.REPORTED, citizen, "Complaint submitted (Medium priority)", now.minusDays(6));
        addHistory(c9, ComplaintStatus.REPORTED, ComplaintStatus.UNDER_REVIEW, admin, "Verified location", now.minusDays(6));
        addHistory(c9, ComplaintStatus.UNDER_REVIEW, ComplaintStatus.ASSIGNED, admin, "Assigned to officer " + officer2.getFullName(), now.minusDays(5));
        addHistory(c9, ComplaintStatus.ASSIGNED, ComplaintStatus.IN_PROGRESS, officer2, "Installing heavy-duty grate", now.minusDays(4));
        addHistory(c9, ComplaintStatus.IN_PROGRESS, ComplaintStatus.RESOLVED, officer2, "Installed reinforced drain grate and cleared silt.", now.minusDays(3));
        addHistory(c9, ComplaintStatus.RESOLVED, ComplaintStatus.CLOSED, citizen, "Resolution confirmed and closed by citizen", now.minusDays(2));
    }

    private Complaint saveComplaint(String code, String title, String description,
                                    ComplaintCategory category, ComplaintPriority priority,
                                    ComplaintStatus status, String location,
                                    AppUser citizen, AppUser officer,
                                    LocalDateTime dueAt, boolean slaNotified) {
        Complaint c = new Complaint();
        c.setComplaintCode(code);
        c.setTitle(title);
        c.setDescription(description);
        c.setCategory(category);
        c.setPriority(priority);
        c.setStatus(status);
        c.setLocation(location);
        c.setCitizen(citizen);
        c.setAssignedOfficer(officer);
        c.setDueAt(dueAt);
        c.setSlaBreachedNotified(slaNotified);
        return complaints.save(c);
    }

    private void addHistory(Complaint c, ComplaintStatus prev, ComplaintStatus next,
                            AppUser actor, String desc, LocalDateTime at) {
        ComplaintStatusHistory h = new ComplaintStatusHistory();
        h.setComplaint(c);
        h.setPreviousStatus(prev);
        h.setNewStatus(next);
        h.setChangedBy(actor);
        h.setDescription(desc);
        h.setChangedAt(at);
        history.save(h);
    }

    private void addComment(Complaint c, AppUser author, String body, LocalDateTime at) {
        ComplaintComment cm = new ComplaintComment();
        cm.setComplaint(c);
        cm.setAuthor(author);
        cm.setBody(body);
        cm.setCreatedAt(at);
        comments.save(cm);
    }

    private void addNotification(AppUser recipient, Complaint c, String title, String message, boolean read) {
        AppNotification n = new AppNotification();
        n.setRecipient(recipient);
        n.setComplaint(c);
        n.setTitle(title);
        n.setMessage(message);
        n.setRead(read);
        notifications.save(n);
    }
}
