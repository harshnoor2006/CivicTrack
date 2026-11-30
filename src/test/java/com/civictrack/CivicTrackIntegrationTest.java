package com.civictrack;

import com.civictrack.domain.*;
import com.civictrack.repository.ComplaintRepository;
import com.civictrack.repository.NotificationRepository;
import com.civictrack.repository.UserRepository;
import com.civictrack.security.DemoAccountSeeder;
import com.civictrack.service.*;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Full Spring Boot + Flyway (V1-V5) + Hibernate schema validation + Spring Security + Service workflow tests.
 */
@SpringBootTest
@ActiveProfiles("test")
class CivicTrackIntegrationTest {

    @Autowired ComplaintService complaintService;
    @Autowired NotificationService notificationService;
    @Autowired SlaMonitorService slaMonitorService;
    @Autowired UserService userService;
    @Autowired PhotoStorageService photoStorage;
    @Autowired UserRepository userRepository;
    @Autowired ComplaintRepository complaintRepository;
    @Autowired NotificationRepository notificationRepository;
    @Autowired UserDetailsService userDetailsService;
    @Autowired WebApplicationContext wac;
    @Autowired @Qualifier("springSecurityFilterChain") Filter springSecurityFilterChain;

    @Test
    void demoUsersAreSeededAndEndToEndWorkflowWithReopenCloseNotificationsAndPhotosWorks() {
        assertTrue(userRepository.existsByEmailIgnoreCase("admin@civictrack.local"));
        assertTrue(userRepository.existsByEmailIgnoreCase("officer1@civictrack.local"));
        assertTrue(userRepository.existsByEmailIgnoreCase("officer2@civictrack.local"));
        assertTrue(userRepository.existsByEmailIgnoreCase("citizen@civictrack.local"));

        AppUser officer1 = userRepository.findByEmailIgnoreCase("officer1@civictrack.local").orElseThrow();
        AppUser officer2 = userRepository.findByEmailIgnoreCase("officer2@civictrack.local").orElseThrow();

        // 1. Citizen uploads photo & submits complaint
        loginAs("citizen@civictrack.local", UserRoles.CITIZEN);
        byte[] pngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4};
        String photoPath = photoStorage.store("pothole.png", "image/png", pngBytes);
        Complaint created = complaintService.submitComplaint(
                "Large pothole on Main Road",
                "Deep pothole near bus stop causing traffic hazard.",
                ComplaintCategory.ROADS,
                "Main Road, Sector 4",
                photoPath);
        assertEquals(ComplaintStatus.REPORTED, created.getStatus());
        assertEquals(photoPath, created.getPhotoPath());
        assertTrue(photoStorage.load(created.getPhotoPath()).isPresent());

        // Admin received notification for new complaint
        loginAs("admin@civictrack.local", UserRoles.ADMIN);
        assertTrue(notificationService.getUnreadCount() >= 1);
        notificationService.markAllAsRead();
        assertEquals(0, notificationService.getUnreadCount());

        // 2. Admin reviews & assigns officer1
        complaintService.reviewComplaint(created.getId());
        complaintService.assignOfficer(created.getId(), officer1.getId());

        // Officer1 starts & resolves
        loginAs("officer1@civictrack.local", UserRoles.OFFICER);
        assertTrue(notificationService.getUnreadCount() >= 1);
        complaintService.startWork(created.getId());
        complaintService.resolveComplaint(created.getId(), "Temporary patch applied.");

        // Officer2 cannot act on officer1's complaint
        loginAs("officer2@civictrack.local", UserRoles.OFFICER);
        assertThrows(AccessDeniedException.class, () -> complaintService.startWork(created.getId()));
        assertThrows(ComplaintServiceException.class, () -> complaintService.trackByCode(created.getComplaintCode()));

        // 3. Citizen sees notifications, reopens complaint
        loginAs("citizen@civictrack.local", UserRoles.CITIZEN);
        assertTrue(notificationService.getUnreadCount() >= 3);
        notificationService.markAllAsRead();
        Complaint reopened = complaintService.reopenComplaint(created.getId(), "Patch washed away after rain.");
        assertEquals(ComplaintStatus.REOPENED, reopened.getStatus());

        // 4. Admin sees reopened notification & reassigns to officer2
        loginAs("admin@civictrack.local", UserRoles.ADMIN);
        assertTrue(notificationService.getUnreadCount() >= 1);
        assertTrue(complaintService.getDashboardStats().reopened() >= 1);
        complaintService.assignOfficer(created.getId(), officer2.getId());

        // 5. Officer2 starts & resolves permanently
        loginAs("officer2@civictrack.local", UserRoles.OFFICER);
        complaintService.startWork(created.getId());
        complaintService.resolveComplaint(created.getId(), "Resurfaced with hot-mix asphalt.");

        // 6. Citizen closes complaint & verifies complete audit trail
        loginAs("citizen@civictrack.local", UserRoles.CITIZEN);
        Complaint closed = complaintService.closeComplaint(created.getId(), "Looks solid now, thank you.");
        assertEquals(ComplaintStatus.CLOSED, closed.getStatus());

        List<ComplaintStatusHistory> trail = complaintService.getHistory(created.getId());
        assertEquals(10, trail.size());
        assertEquals(ComplaintStatus.REPORTED, trail.get(0).getNewStatus());
        assertEquals(ComplaintStatus.REOPENED, trail.get(5).getNewStatus());
        assertEquals(ComplaintStatus.CLOSED, trail.get(9).getNewStatus());

        // Cannot modify closed complaint
        assertThrows(ComplaintServiceException.class, () -> complaintService.reopenComplaint(created.getId(), "Again"));

        // Verify category breakdown & paged admin complaint search queries against H2/JPA
        loginAs("admin@civictrack.local", UserRoles.ADMIN);
        DashboardStatsDto stats = complaintService.getDashboardStats();
        assertTrue(stats.byCategory().get(ComplaintCategory.ROADS) >= 1);
        assertEquals(1, complaintService.searchComplaints("pothole", ComplaintStatus.CLOSED, PageRequest.of(0, 10)).size());
        assertEquals(1L, complaintService.countComplaints("pothole", ComplaintStatus.CLOSED));

        SecurityContextHolder.clearContext();
        photoStorage.deleteQuietly(photoPath);
    }

    @Test
    void adminUserManagementAndDisabledAccountEnforcementWork() {
        loginAs("admin@civictrack.local", UserRoles.ADMIN);
        AppUser newOfficer = userService.createUserByAdmin(
                "Officer Priya", "priya@civictrack.local", "Officer@123", UserRoles.OFFICER);
        assertTrue(newOfficer.isEnabled());
        assertTrue(userDetailsService.loadUserByUsername("priya@civictrack.local").isEnabled());

        userService.setUserEnabled(newOfficer.getId(), false);
        assertFalse(userDetailsService.loadUserByUsername("priya@civictrack.local").isEnabled());

        // Disabled user cannot access service layer even with an existing auth token
        loginAs("priya@civictrack.local", UserRoles.OFFICER);
        assertThrows(AccessDeniedException.class, () -> complaintService.getAssignedComplaints());

        // Verify paged user search & count queries against H2/JPA
        loginAs("admin@civictrack.local", UserRoles.ADMIN);
        assertEquals(1, userService.listUsers("priya", UserRoles.OFFICER, PageRequest.of(0, 10)).size());
        assertEquals(1L, userService.countUsers("priya", UserRoles.OFFICER));

        // Citizen cannot create officers or disable users
        loginAs("citizen@civictrack.local", UserRoles.CITIZEN);
        assertThrows(AccessDeniedException.class,
                () -> userService.createUserByAdmin("Hacker", "h@c.local", "Password@123", UserRoles.ADMIN));
        assertThrows(AccessDeniedException.class, () -> userService.setUserEnabled(newOfficer.getId(), true));

        SecurityContextHolder.clearContext();
    }

    @Test
    void prioritySlaOverdueCommentsAndResolutionProofPhotoWorkEndToEnd() {
        AppUser officer1 = userRepository.findByEmailIgnoreCase("officer1@civictrack.local").orElseThrow();

        // 1. Citizen submits URGENT complaint
        loginAs("citizen@civictrack.local", UserRoles.CITIZEN);
        Complaint created = complaintService.submitComplaint(
                "Exposed electrical box",
                "Open live junction box outside school gate.",
                ComplaintCategory.PUBLIC_SAFETY,
                "School Road",
                null,
                ComplaintPriority.URGENT);
        assertEquals(ComplaintPriority.URGENT, created.getPriority());
        assertNotNull(created.getDueAt());

        // 2. Admin filters by priority, adjusts priority, reviews & assigns
        loginAs("admin@civictrack.local", UserRoles.ADMIN);
        assertTrue(complaintService.searchComplaints("electrical", null, ComplaintPriority.URGENT, PageRequest.of(0, 10)).size() >= 1);
        complaintService.updatePriority(created.getId(), ComplaintPriority.HIGH);
        complaintService.reviewComplaint(created.getId());
        complaintService.assignOfficer(created.getId(), officer1.getId());

        // 3. Simulate past SLA deadline and verify SLA monitor alerts admin & officer
        Complaint persisted = complaintRepository.findById(created.getId()).orElseThrow();
        persisted.setDueAt(java.time.LocalDateTime.now().minusHours(3));
        complaintRepository.saveAndFlush(persisted);
        assertTrue(complaintService.getDashboardStats().overdue() >= 1);
        assertEquals(1, slaMonitorService.processOverdueComplaints());
        assertEquals(0, slaMonitorService.processOverdueComplaints());

        // 4. Two-way comments between citizen and assigned officer
        loginAs("citizen@civictrack.local", UserRoles.CITIZEN);
        complaintService.addComment(created.getId(), "Right next to the main crosswalk.");
        loginAs("officer1@civictrack.local", UserRoles.OFFICER);
        complaintService.addComment(created.getId(), "On my way with isolation cover.");
        assertEquals(2, complaintService.getComments(created.getId()).size());

        // 5. Officer starts work and resolves with Before/After proof photo
        byte[] pngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 9, 8, 7, 6};
        String afterPhoto = photoStorage.store("fixed.png", "image/png", pngBytes);
        complaintService.startWork(created.getId());
        Complaint resolved = complaintService.resolveComplaint(created.getId(), "Installed new lockable cover.", afterPhoto);
        assertEquals(afterPhoto, resolved.getResolutionPhotoPath());
        assertTrue(photoStorage.load(resolved.getResolutionPhotoPath()).isPresent());

        SecurityContextHolder.clearContext();
        photoStorage.deleteQuietly(afterPhoto);
    }

    @Test
    void demoSampleComplaintsWorkloadAndCsvExportWork() {
        loginAs("admin@civictrack.local", UserRoles.ADMIN);
        assertTrue(complaintRepository.count() >= 9);

        List<OfficerWorkloadDto> workloads = complaintService.getOfficerWorkloads();
        assertTrue(workloads.size() >= 2);

        AdminDashboardSnapshot snapshot = complaintService.getAdminDashboardSnapshot();
        assertTrue(snapshot.stats().total() >= 9);
        assertEquals(5, snapshot.recent().size());
        assertNotNull(snapshot.recent().get(0).getCitizen().getFullName());
        assertTrue(snapshot.workloads().size() >= 2);

        String csv = complaintService.exportComplaintsCsv(null, null, null);
        assertTrue(csv.startsWith("Tracking ID,Title,"));
        assertTrue(csv.contains("CT-DM1001"));

        SecurityContextHolder.clearContext();
    }

    @Test
    void httpFormLoginWorksForDemoCitizenOfficerAndAdmin() throws Exception {
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(wac)
                .addFilters(springSecurityFilterChain)
                .build();

        assertDemoHttpLogin(mvc, DemoAccountSeeder.DEMO_CITIZEN_EMAIL, DemoAccountSeeder.DEMO_CITIZEN_PASSWORD);
        assertDemoHttpLogin(mvc, DemoAccountSeeder.DEMO_OFFICER_EMAIL, DemoAccountSeeder.DEMO_OFFICER_PASSWORD);
        assertDemoHttpLogin(mvc, DemoAccountSeeder.DEMO_ADMIN_EMAIL, DemoAccountSeeder.DEMO_ADMIN_PASSWORD);

        AppUser selfCitizen = userService.registerAccount(
                "Self Registered Citizen", "selfcitizen@civictrack.local", "SelfCit@123", UserRoles.CITIZEN);
        AppUser selfOfficer = userService.registerAccount(
                "Self Registered Officer", "selfofficer@civictrack.local", "SelfOff@123", UserRoles.OFFICER);
        assertEquals(UserRoles.CITIZEN, selfCitizen.getRole());
        assertEquals(UserRoles.OFFICER, selfOfficer.getRole());

        assertDemoHttpLogin(mvc, "selfcitizen@civictrack.local", "SelfCit@123");
        assertDemoHttpLogin(mvc, "selfofficer@civictrack.local", "SelfOff@123");

        MvcResult badLogin = mvc.perform(post("/login")
                        .param("username", DemoAccountSeeder.DEMO_CITIZEN_EMAIL)
                        .param("password", "WrongPass@123"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        assertEquals("/login?error", badLogin.getResponse().getRedirectedUrl());
    }

    private void assertDemoHttpLogin(MockMvc mvc, String email, String password) throws Exception {
        // POST /login is handled directly by Spring Security's UsernamePasswordAuthenticationFilter
        // before DispatcherServlet/VaadinServlet forwarding occurs.
        MvcResult result = mvc.perform(post("/login")
                        .param("username", email)
                        .param("password", password))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        assertEquals("/", result.getResponse().getRedirectedUrl());
    }

    private void loginAs(String email, String role) {
        var auth = new UsernamePasswordAuthenticationToken(
                email, "N/A", List.of(new SimpleGrantedAuthority("ROLE_" + role)));
        SecurityContextHolder.getContext().setAuthentication(auth);
    }
}
