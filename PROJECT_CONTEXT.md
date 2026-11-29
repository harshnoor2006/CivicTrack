# CivicTrack — Complete Project Context & Technical Explanation

CivicTrack is a full-stack **Online Civic Complaint Management System** built with **Spring Boot**, **Vaadin Flow**, **Spring Security**, **Spring Data JPA**, **MySQL**, and **Flyway**. It enables citizens to report public infrastructure issues with photographic evidence, allows municipal administrators to triage and assign cases to field officers based on active workload, and gives officers a structured workflow to resolve complaints with a complete, immutable audit trail and real-time notifications.

---

## Table of Contents

1. [Tech Stack & Dependencies](#1-tech-stack--dependencies)
2. [User Roles & Core Capabilities](#2-user-roles--core-capabilities)
3. [System Architecture](#3-system-architecture)
4. [Complete Repository & Source File Guide](#4-complete-repository--source-file-guide)
5. [Database Schema & Flyway Migrations](#5-database-schema--flyway-migrations)
6. [Complaint Lifecycle & State Machine](#6-complaint-lifecycle--state-machine)
7. [Security Architecture & Access Control](#7-security-architecture--access-control)
8. [Service Layer & Core Workflows](#8-service-layer--core-workflows)
9. [UI Routes, Views & Styling](#9-ui-routes-views--styling)
10. [Configuration, Environments & Deployment](#10-configuration-environments--deployment)
11. [Testing Suite & Verification](#11-testing-suite--verification)
12. [Build Artifacts Note (`target/` & `surefire-reports/`)](#12-build-artifacts-note-target--surefire-reports)

---

## 1. Tech Stack & Dependencies

Defined in [pom.xml](pom.xml):

| Layer | Technology / Dependency | Version / Details |
|---|---|---|
| Language | Java | **Java 21** target (`<java.version>21</java.version>`) |
| Framework | Spring Boot (`spring-boot-starter-parent`) | **4.1.2** |
| Web UI | Vaadin Flow (`vaadin`, `vaadin-spring-boot-starter`, Aura Theme, `@Push`) | **25.3.5** |
| Security | Spring Security (`spring-boot-starter-security`) + Vaadin Security (`VaadinSecurityConfigurer`) | BCrypt hashing, role-based access |
| Persistence | Spring Data JPA / Hibernate (`spring-boot-starter-data-jpa`) | `open-in-view=false`, JPQL search & pagination |
| Database (Prod/Dev) | MySQL (`mysql-connector-j`) | MySQL 8.0 in Docker Compose |
| Schema Migrations | Flyway (`spring-boot-starter-flyway`, `flyway-mysql`) | Versioned SQL migrations `V1`–`V5` |
| Email | Spring Mail (`spring-boot-starter-mail`) | Async SMTP notifications (`@EnableAsync`) |
| Testing | Spring Boot Test, Mockito, H2 (MySQL mode), Vaadin `browserless-test-spring` | Unit, integration, and UI test suites |
| Build / Container | Maven Wrapper (`mvnw` / `mvnw.cmd`), `vaadin-maven-plugin`, Docker + Docker Compose | Layered JAR image on `eclipse-temurin:21-jre-alpine` |

---

## 2. User Roles & Core Capabilities

Role constants are defined in `com.civictrack.domain.UserRoles` (`CITIZEN`, `ADMIN`, `OFFICER`). Spring Security automatically prefixes these with `ROLE_`.

### Citizen (`CITIZEN`)
- **Self-registration & authentication**: Can sign up publicly on `/register` and sign in on `/login`.
- **Submit complaints (`/submit`)**: Report civic issues across 8 categories (`ROADS`, `WATER_SUPPLY`, `SANITATION`, `DRAINAGE`, `STREETLIGHTS`, `ELECTRICITY`, `PUBLIC_SAFETY`, `OTHER`) with priority selection (`LOW`/`MEDIUM`/`HIGH`/`URGENT`, auto-suggested by category with SLA targets) and optional photo evidence (JPG, PNG, or WebP up to 5 MB). Receives a unique tracking code in format `CT-XXXXXXXX`.
- **Track & manage own complaints (`/my-complaints`)**: View submitted complaints with Priority and SLA status badges, look up own complaint by tracking code, inspect full status timeline, **Before/After photos**, and **two-way comment thread**, and either **Close** (`RESOLVED -> CLOSED`) or **Reopen** (`RESOLVED -> REOPENED`, reason required) resolved complaints.

### Field Officer (`OFFICER`)
- **Assigned workload dashboard (`/officer`)**: View KPI summary cards (`Assigned to me`, `To start`, `In progress`, `Resolved`, `Overdue SLA`) and complaints specifically assigned to them with Priority & SLA indicators.
- **Work execution & comments**: Move `ASSIGNED` complaints to `IN_PROGRESS` (`Start work`), post/read complaint comments, and resolve `IN_PROGRESS` complaints (`Mark resolved`) with a mandatory resolution note plus an optional **After (resolution proof) photo**.

### Administrator (`ADMIN`)
- **Executive dashboard (`/admin`)**: View overall status & SLA summary cards (`Total complaints`, `Reported`, `Under review`, `In progress`, `Resolved`, `Reopened`, `Overdue SLA`), complaint counts broken down by all 8 categories, and the 5 most recent complaints.
- **Complaint triage & dispatch (`/admin/complaints`)**: Lazy-paginated, searchable/filterable table of all complaints (filtered by text, status, and priority). Admins can adjust complaint priority (recalculating SLA deadlines), move `REPORTED -> UNDER_REVIEW`, reject `REPORTED`/`UNDER_REVIEW` complaints with a mandatory reason, assign `UNDER_REVIEW` or `REOPENED` complaints to active officers (seeing each officer's current active complaint workload inline), comment on complaints, close resolved complaints, or reopen resolved complaints.
- **User management (`/admin/users`)**: Lazy-paginated, searchable/filterable user table. Admins can create new `OFFICER`, `ADMIN`, or `CITIZEN` accounts, and enable/disable user accounts (prevented from disabling their own account).

### All Authenticated Users
- **Real-time Push & In-app Notifications (`/notifications`)**: Persistent notification inbox + live `@Push` navbar counter badge & toast alerts (`LiveNotificationBroadcaster`) triggered immediately on status changes, new comments, and SLA deadline breaches.
- **Change password (`/change-password`)**: Self-service password update requiring verification of the current password and enforcing the password complexity policy.

---

## 3. System Architecture

CivicTrack follows a clean layered monolithic architecture where Vaadin server-side Java views interact exclusively with Spring `@Service` beans—never directly with JPA repositories.

```mermaid
flowchart LR
    Browser["Web Browser (Vaadin Client + WebSocket Push)"] -->|HTTP / Push| Vaadin["Vaadin Flow UI / Spring MVC (VaadinAppShell)"]
    Vaadin --> Security["Spring Security Filter Chain (SecurityConfig + @RolesAllowed)"]
    Security --> Views["Role-Organized Vaadin Views (admin / citizen / officer / shared)"]
    Views --> Services["Transactional Service Layer (ComplaintService, UserService, NotificationService, PhotoStorageService)"]
    Services --> AuthCheck["CurrentUserService (DB-backed RBAC & enabled check)"]
    Services --> Repos["Spring Data JPA Repositories (JPQL + Pageable)"]
    Repos --> DB[("MySQL 8 / H2 Test DB (Schema owned by Flyway V1–V5)")]
    Services --> Disk["Local File Storage (PhotoStorageService -> UPLOAD_DIR)"]
    Services --> AsyncMail["EmailNotificationService (@Async JavaMailSender / SMTP)"]
```

---

## 4. Complete Repository & Source File Guide

### Root Configuration & Build Files
- `pom.xml`: Maven build descriptor, Vaadin BOM, Spring Boot 4.1.2 parent, `vaadin-maven-plugin` (`build-frontend`), MySQL, Flyway, Mail, and test dependencies.
- `mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties`: Maven Wrapper (3.3.2 / Apache Maven 3.9.12) so builds work without pre-installing Maven.
- `Dockerfile`: Multi-stage Docker build extracting Spring Boot layers onto `eclipse-temurin:21-jre-alpine`, running as non-root `app` user with `--spring.profiles.active=prod`.
- `docker-compose.yml`: Orchestrates a `mysql:8.0` service (with healthcheck and `mysql_data` volume) and the CivicTrack `app` service (with `upload_data` volume mounted at `/app/uploads`).
- `.env.example`: Template environment variable file for Docker Compose / production deployment.
- `README.md`: Quick-start overview, routes, local dev commands, and deployment guide.

### Java Application Source (`src/main/java/com/civictrack/`)

#### Application Root
| File | Responsibility |
|---|---|
| `Application.java` | Spring Boot entry point annotated with `@SpringBootApplication`, `@EnableAsync`, and `@EnableScheduling` (enabling async email delivery and periodic SLA deadline checks). |
| `VaadinAppShell.java` | Implements Vaadin's `AppShellConfigurator`. Loads `Aura.STYLESHEET`, custom `styles.css`, and enables `@Push` for WebSocket updates. |

#### `domain/` — JPA Entities, Enums & Constants
| File | Responsibility |
|---|---|
| `AppUser.java` | JPA entity mapped to `users` table (`id`, `fullName`, `email`, BCrypt `password`, `role`, `enabled`, `createdAt`). Provides case-insensitive `hasRole(roleName)`. |
| `UserRoles.java` | Final constants class defining `CITIZEN`, `ADMIN`, and `OFFICER`. |
| `Complaint.java` | JPA entity mapped to `complaints` (`id`, `complaintCode`, `title`, `description`, `category`, `priority`, `status`, `location`, `photoPath`, `resolutionPhotoPath`, `dueAt`, `slaBreachedNotified`, `citizen`, nullable `assignedOfficer`, `createdAt`, `updatedAt`). Provides `isSlaActive()`, `isOverdue()`, and `isDueSoon()`. |
| `ComplaintPriority.java` | Enum of 4 priority levels (`LOW` 168h, `MEDIUM` 120h, `HIGH` 48h, `URGENT` 24h) with category-based `defaultFor(...)`. |
| `ComplaintCategory.java` | Enum of 8 civic issue categories with human-readable labels (`Roads & potholes`, `Water supply`, `Sanitation & garbage`, `Drainage & sewage`, `Street lights`, `Electricity`, `Public safety`, `Other`). |
| `ComplaintStatus.java` | Enum of 8 workflow states with labels and the `canTransitionTo(ComplaintStatus next)` state machine method. |
| `ComplaintStatusHistory.java` | JPA entity mapped to `complaint_status_history` storing immutable audit entries (`complaint`, `previousStatus`, `newStatus`, `changedBy`, `description`, `changedAt`). |
| `ComplaintComment.java` | JPA entity mapped to `complaint_comments` storing two-way comment thread messages (`complaint`, `author`, `body`, `createdAt`). |
| `AppNotification.java` | JPA entity mapped to `notifications` (`recipient`, optional `complaint`, `title`, `message`, `read`, `createdAt`). |

#### `repository/` — Spring Data JPA Data Access
| File | Responsibility |
|---|---|
| `UserRepository.java` | Lookup by email (`findByEmailIgnoreCase`, `existsByEmailIgnoreCase`), active role query (`findByRoleAndEnabledTrue`), and JPQL `searchUsers` (list + `Pageable` + `countSearchUsers`) filtering by role and name/email. |
| `ComplaintRepository.java` | Lookups by tracking code, citizen, or assigned officer; status/category/overdue SLA counts; `findOverdueUnnotified`; `countByAssignedOfficerIdAndStatusIn`; `findTop5ByOrderByCreatedAtDesc`; and JPQL `searchComplaints` (list + `Pageable` + `countSearchComplaints`) filtering by status, priority, and code/title/location. |
| `ComplaintStatusHistoryRepository.java` | Loads ordered timeline via `findByComplaintIdOrderByChangedAtAscIdAsc`. |
| `ComplaintCommentRepository.java` | Loads ordered comment thread via `findByComplaintIdOrderByCreatedAtAscIdAsc`. |
| `NotificationRepository.java` | Loads user notifications (`findByRecipientIdOrderByCreatedAtDescIdDesc`), counts unread items (`countByRecipientIdAndReadFalse`), and scoped lookup. |

#### `security/` — Authentication, Authorization & Seeding
| File | Responsibility |
|---|---|
| `SecurityConfig.java` | Configures Spring Security via `VaadinSecurityConfigurer`, sets `LoginView` as login route, and registers `BCryptPasswordEncoder` bean. |
| `AppUserDetailsService.java` | Implements Spring Security's `UserDetailsService`; loads `AppUser` by case-insensitive email, sets role authority and `disabled(!u.isEnabled())`. |
| `DemoAccountSeeder.java` | `CommandLineRunner` guarded by `@ConditionalOnProperty(name = "civictrack.seed-demo-users", havingValue = "true")`. Seeds 4 demo users using `PasswordEncoder.encode(...)` if not already present. Disabled (`false`) by default in `application.properties` and `application-prod.properties`. |

#### `service/` — Transactional Business Logic & Helpers
| File | Responsibility |
|---|---|
| `CurrentUserService.java` | Resolves current `SecurityContextHolder` principal against the database (`findCurrent`, `requireCurrent`, `requireRole`). Rejects anonymous or disabled users with `AccessDeniedException`. |
| `ComplaintService.java` | Core workflow service: submission (`CT-XXXXXXXX` + priority/SLA calculation), role-scoped tracking (`trackByCode`), history & comments (`getComments`/`addComment`), priority updates (`updatePriority`), review/reject/assign/startWork/resolve (with proof photo)/close/reopen transitions, officer workload, JPQL search & pagination, and dashboard/overdue statistics. |
| `UserService.java` | Citizen self-registration, admin user creation, paged/filtered user listing, account enable/disable (blocking self-disable), and authenticated `changePassword`. |
| `NotificationService.java` | Creates persistent `AppNotification` rows on status changes, comments, and SLA breaches, exposes inbox/read APIs, pushes live UI events via `LiveNotificationBroadcaster`, and triggers async SMTP emails. |
| `LiveNotificationBroadcaster.java` | Thread-safe `@Push` broadcaster delivering post-commit live toast + badge refresh events per user via `UI.access(...)`. |
| `SlaMonitorService.java` | `@Scheduled` monitor detecting active complaints past `dueAt` and dispatching one-time SLA breach notifications. |
| `EmailNotificationService.java` | `@Async` SMTP sender using `ObjectProvider<JavaMailSender>` and immutable `EmailContext` record. Sends emails on `ASSIGNED`, `RESOLVED`, and `REJECTED` when `civictrack.email.enabled=true`, catching `MailException` cleanly. |
| `PhotoStorageService.java` | Validates photo size (`MAX_PHOTO_BYTES = 5 MB`) and binary magic bytes (JPEG, PNG, WebP), writes UUID filenames under normalized `civictrack.upload-dir`, blocks path traversal (`..`, `/`, `\`), and provides `load` & `deleteQuietly`. |
| `DashboardStatsDto.java` | Immutable Java `record` carrying dashboard counts (`total`, `reported`, `underReview`, `inProgress`, `resolved`, `reopened`, `overdue`, and `Map<ComplaintCategory, Long> byCategory`). |
| `ValidationUtils.java` | Shared email regex (`EMAIL`) and `validatePasswordStrength` helper (`MIN_PASSWORD_LENGTH = 8`, no whitespace, uppercase, lowercase, digit, special character). |
| `ComplaintServiceException.java` | `RuntimeException` representing safe, user-displayable validation or business-rule errors. |

#### `views/` — Role-Organized Vaadin Flow UI
| Sub-package | Files & Responsibility |
|---|---|
| `views/shared/` | `MainLayout.java` (navbar with initials avatar pill, theme toggle, live `@Push` unread badge, custom SVG drawer header), `HomeView.java`, `LoginView.java` (split-screen hero `/login`), `RegisterView.java` (split-screen hero `/register`), `ChangePasswordView.java`, `NotificationsView.java`, `AccessDeniedErrorView.java`, `RouteNotFoundErrorView.java`. |
| `views/citizen/` | `SubmitComplaintView.java` (`/submit` form card + priority selector + `PhotoUploadField`), `MyComplaintsView.java` (`/my-complaints` table card, overdue highlights, tracking lookup, close/reopen). |
| `views/officer/` | `OfficerDashboardView.java` (`/officer` icon KPI cards, overdue row highlight, start work & resolve-with-proof-photo dialogs). |
| `views/admin/` | `AdminDashboardView.java` (`/admin` icon KPI cards, resolution pipeline bar, proportional category progress cards, clickable recent complaints), `AdminComplaintsView.java` (`/admin/complaints` lazy-paged grid, search/status/priority filters, workload selector, workflow/priority actions), `AdminUsersView.java` (`/admin/users` lazy-paged grid, role/text filters, create user, enable/disable). |
| `views/components/` | `BrandLogo.java` (custom SVG shield emblem + wordmark), `ViewHelper.java` (badges, icon KPI cards, empty states, split auth shell, `localStorage` light/dark toggle, toasts), `PhotoUploadField.java` (reusable upload + preview), `ComplaintDetailsDialog.java` (Priority/SLA metadata, Before/After photos, timeline, comment thread), `ComplaintWorkflowDialogs.java` (reusable note/reason modal). |

#### Resources (`src/main/resources/`)
- `application.properties`, `application-dev.properties`, `application-prod.properties`: Spring Boot, MySQL / local H2 dev DB, JPA, Flyway, SLA scheduler, SMTP email, upload path, and Vaadin configuration.
- `META-INF/resources/styles.css`: Modern `light-dark()` CSS design system supporting both OS preference and manual toggle across cards, pipeline bars, category progress bars, overdue grid row highlights, split auth pages, Before/After photos, comments, and badges.
- `db/migration/V1__create_users_table.sql` through `V6__add_priority_sla_comments_and_resolution_photo.sql`: Flyway DDL scripts.

---

## 5. Database Schema & Flyway Migrations

Database DDL is owned exclusively by Flyway (`spring.jpa.hibernate.ddl-auto=none` in default `application.properties`; `validate` in `dev`, `prod`, and `test` profiles).

```mermaid
erDiagram
    users ||--o{ complaints : "submits (citizen_id)"
    users ||--o{ complaints : "assigned to (assigned_officer_id)"
    users ||--o{ complaint_status_history : "changed_by"
    users ||--o{ complaint_comments : "author_id"
    users ||--o{ notifications : "recipient_id"
    complaints ||--o{ complaint_status_history : "tracks"
    complaints ||--o{ complaint_comments : "discusses"
    complaints ||--o{ notifications : "references (optional)"

    users {
        BIGINT id PK
        VARCHAR_120 full_name
        VARCHAR_150 email UK
        VARCHAR_100 password
        VARCHAR_20 role
        BOOLEAN enabled
        DATETIME_6 created_at
    }

    complaints {
        BIGINT id PK
        VARCHAR_20 complaint_code UK
        VARCHAR_150 title
        TEXT description
        VARCHAR_40 category
        VARCHAR_20 priority
        VARCHAR_20 status
        VARCHAR_255 location
        VARCHAR_255 photo_path
        VARCHAR_255 resolution_photo_path
        BIGINT citizen_id FK
        BIGINT assigned_officer_id FK
        DATETIME_6 due_at
        BOOLEAN sla_breached_notified
        DATETIME_6 created_at
        DATETIME_6 updated_at
    }

    complaint_comments {
        BIGINT id PK
        BIGINT complaint_id FK
        BIGINT author_id FK
        VARCHAR_1000 body
        DATETIME_6 created_at
    }

    complaint_status_history {
        BIGINT id PK
        BIGINT complaint_id FK
        VARCHAR_20 previous_status
        VARCHAR_20 new_status
        BIGINT changed_by FK
        VARCHAR_600 description
        DATETIME_6 changed_at
    }

    notifications {
        BIGINT id PK
        BIGINT recipient_id FK
        BIGINT complaint_id FK
        VARCHAR_150 title
        VARCHAR_600 message
        BOOLEAN is_read
        DATETIME_6 created_at
    }
```

### Migration History (`src/main/resources/db/migration/`)
1. **`V1__create_users_table.sql`**: Creates `users` InnoDB table with unique email constraint `uk_users_email` and composite index `idx_users_role_enabled (role, enabled)`.
2. **`V2__create_complaints_table.sql`**: Creates `complaints` table with `uk_complaints_code`, `fk_complaints_citizen`, `idx_complaints_status`, and `idx_complaints_citizen`.
3. **`V3__create_complaint_status_history.sql`**: Creates `complaint_status_history` table with FKs to `complaints` and `users`, plus index `idx_history_complaint (complaint_id, changed_at)`.
4. **`V4__add_officer_assignment.sql`**: Alters `complaints` to add nullable `assigned_officer_id`, FK `fk_complaints_assigned_officer`, and index `idx_complaints_officer`.
5. **`V5__add_notifications.sql`**: Creates `notifications` table with FKs to `users` and `complaints`, plus composite index `idx_notifications_recipient_read (recipient_id, is_read, created_at)`.
6. **`V6__add_priority_sla_comments_and_resolution_photo.sql`**: Adds `priority`, `due_at`, `sla_breached_notified`, and `resolution_photo_path` (plus indexes) to `complaints`, and creates `complaint_comments` table with FKs to `complaints` and `users`.

---

## 6. Complaint Lifecycle & State Machine

All valid status transitions are enforced in **one place** (`ComplaintStatus.canTransitionTo(ComplaintStatus next)`), invoked inside `ComplaintService.changeStatus(...)`, and logged in `complaint_status_history`.

```mermaid
stateDiagram-v2
    [*] --> REPORTED : Citizen submits complaint
    REPORTED --> UNDER_REVIEW : Admin starts review
    REPORTED --> REJECTED : Admin rejects (reason required)
    UNDER_REVIEW --> REJECTED : Admin rejects (reason required)
    UNDER_REVIEW --> ASSIGNED : Admin assigns active officer
    ASSIGNED --> IN_PROGRESS : Assigned officer starts work
    IN_PROGRESS --> RESOLVED : Assigned officer resolves (note required)
    RESOLVED --> CLOSED : Citizen owner or Admin closes
    RESOLVED --> REOPENED : Citizen owner or Admin reopens (reason required)
    REOPENED --> ASSIGNED : Admin reassigns active officer
    CLOSED --> [*]
    REJECTED --> [*]
```

| Status | Label | Allowed Next States | Actor(s) |
|---|---|---|---|
| `REPORTED` | Reported | `UNDER_REVIEW`, `REJECTED` | Admin |
| `UNDER_REVIEW` | Under review | `ASSIGNED`, `REJECTED` | Admin |
| `ASSIGNED` | Assigned | `IN_PROGRESS` | Assigned Officer |
| `IN_PROGRESS` | In progress | `RESOLVED` | Assigned Officer |
| `RESOLVED` | Resolved | `CLOSED`, `REOPENED` | Owning Citizen or Admin |
| `REOPENED` | Reopened | `ASSIGNED` | Admin |
| `CLOSED` | Closed | *(terminal — none)* | — |
| `REJECTED` | Rejected | *(terminal — none)* | — |

---

## 7. Security Architecture & Access Control

CivicTrack uses **defense in depth** across both the Vaadin UI layer and the Spring service layer:

1. **Authentication & Passwords**:
   - `SecurityConfig` configures `VaadinSecurityConfigurer` with `LoginView` (`/login`) and `BCryptPasswordEncoder`.
   - `AppUserDetailsService` loads users case-insensitively by email and marks `disabled(!u.isEnabled())` so disabled accounts cannot log in.
   - `ValidationUtils.validatePasswordStrength(...)` enforces minimum 8 characters, no whitespace, at least 1 uppercase letter, 1 lowercase letter, 1 digit, and 1 special character across `RegisterView`, `AdminUsersView`, `ChangePasswordView`, and `UserService`.
2. **Route Protection**:
   - Views use Jakarta/Vaadin security annotations: `@AnonymousAllowed` (`LoginView`, `RegisterView`, `RouteNotFoundErrorView`), `@PermitAll` (`HomeView`, `NotificationsView`, `ChangePasswordView`, `AccessDeniedErrorView`), and `@RolesAllowed` (`UserRoles.CITIZEN`, `UserRoles.OFFICER`, `UserRoles.ADMIN`).
   - `HomeView` checks `currentUser.findCurrent()` safely so unauthenticated visitors forward cleanly to `/login` rather than hitting a `403` error page.
3. **Service-Layer Authorization (`CurrentUserService`)**:
   - Every service method checks `currentUser.requireCurrent()` or `currentUser.requireRole(...)`, which **re-queries the database** for the logged-in user and throws `AccessDeniedException` immediately if the user is missing or has been disabled mid-session.
   - Object-level ownership checks: Officers can only start/resolve complaints assigned specifically to them (`requireAssignedTo`); Citizens can only close, reopen, view history, or track their own complaints; Users can only mark their own notifications read.
   - **Anti-enumeration**: `ComplaintService.trackByCode` and `getHistory` throw the same generic `"No complaint found for that tracking code."` error whether a tracking code does not exist or belongs to someone else.
4. **File Upload Hardening (`PhotoStorageService`)**:
   - Enforces a 5 MB limit (`MAX_PHOTO_BYTES`).
   - Verifies actual **file magic bytes** (not just file extension/MIME header) for JPEG (`FF D8 FF`), PNG (`89 50 4E 47 0D 0A 1A 0A`), and WebP (`RIFF` + `WEBP`).
   - Replaces user filenames with random `UUID` filenames and verifies normalized paths stay inside `rootDir` (rejecting `/`, `\`, and `..`).
   - If complaint persistence fails after writing a photo, `SubmitComplaintView` calls `photoStorage.deleteQuietly(...)` to prevent orphan files.

---

## 8. Service Layer & Core Workflows

### Notification & Async Email Flow
- On complaint creation and every status change, `NotificationService.notifyStatusChange(...)` runs inside the active transaction:
  - **`REPORTED`**: Notifies all active `ADMIN` users.
  - **`UNDER_REVIEW` / `IN_PROGRESS` / `RESOLVED` / `REJECTED`**: Notifies the submitting `CITIZEN`.
  - **`ASSIGNED`**: Notifies both the `CITIZEN` and the `assignedOfficer`.
  - **`CLOSED`**: Notifies whichever of `CITIZEN` / `assignedOfficer` did not trigger the action.
  - **`REOPENED`**: Notifies active `ADMIN` users, `assignedOfficer`, and `CITIZEN` (excluding the actor).
- Next, it creates an immutable `EmailNotificationService.EmailContext` DTO from the entities while still inside the transaction and calls `@Async sendStatusChangeEmail(ctx)`:
  - Because `EmailContext` only holds primitive Strings and enums, the async thread never touches detached Hibernate proxies (safe with `spring.jpa.open-in-view=false`).
  - Emails are sent only when `civictrack.email.enabled=true` and only for `ASSIGNED` (citizen + officer), `RESOLVED` (citizen + resolution note), and `REJECTED` (citizen + rejection reason).

### Lazy Grid Pagination & Search Queries
- `AdminComplaintsView` and `AdminUsersView` bind Vaadin `Grid` directly to `VaadinSpringDataHelpers.toSpringPageRequest(query)` (`pageSize = 25`), executing parameterized JPQL `searchComplaints` / `countSearchComplaints` and `searchUsers` / `countSearchUsers` queries directly in SQL rather than loading full tables into memory.

---

## 9. UI Routes, Views & Styling

| Route | View Class | Security | Main Purpose |
|---|---|---|---|
| `/` | `views.shared.HomeView` | `@PermitAll` | Redirects by role (`ADMIN -> /admin`, `OFFICER -> /officer`, `CITIZEN -> /my-complaints`) or to `/login`. |
| `/login` | `views.shared.LoginView` | `@AnonymousAllowed` | Vaadin `LoginForm` with custom labels and `?error` indicator. |
| `/register` | `views.shared.RegisterView` | `@AnonymousAllowed` | Citizen sign-up form with validation & link back to login. |
| `/submit` | `views.citizen.SubmitComplaintView` | `@RolesAllowed(CITIZEN)` | New complaint form + single-image `Upload` with live preview & remove control. |
| `/my-complaints` | `views.citizen.MyComplaintsView` | `@RolesAllowed(CITIZEN)` | Citizen complaint table, `CT-XXXXXXXX` tracking lookup, details modal, close/reopen modals. |
| `/officer` | `views.officer.OfficerDashboardView` | `@RolesAllowed(OFFICER)` | Officer KPI cards + assigned complaints table with `Start work` and `Mark resolved`. |
| `/admin` | `views.admin.AdminDashboardView` | `@RolesAllowed(ADMIN)` | Status stat cards, 8-category breakdown grid, and 5 most recent complaints. |
| `/admin/complaints` | `views.admin.AdminComplaintsView` | `@RolesAllowed(ADMIN)` | Lazy-paged complaint management grid, search/status filter, officer workload selector, workflow actions. |
| `/admin/users` | `views.admin.AdminUsersView` | `@RolesAllowed(ADMIN)` | Lazy-paged user management grid, text/role filters, create user dialog, enable/disable toggle. |
| `/notifications` | `views.shared.NotificationsView` | `@PermitAll` | Unread summary, `Mark all as read`, per-row `View complaint` and `Mark read`, updates navbar badge. |
| `/change-password` | `views.shared.ChangePasswordView` | `@PermitAll` | Authenticated password update form enforcing complexity rules. |
| *(403 / 404)* | `AccessDeniedErrorView` / `RouteNotFoundErrorView` | `@PermitAll` / `@AnonymousAllowed` | Styled error cards with navigation home. |

### Styling & Light/Dark Theme (`styles.css`)
- Uses `:root { color-scheme: light dark; }` paired with `:root[data-theme="light"]` / `:root[data-theme="dark"]` and CSS `light-dark(...)` tokens synced with Vaadin Aura theme (`Aura.STYLESHEET`) and persisted via `localStorage` from the navbar theme toggle.
- Styles elevated `.section-card` / `.form-card` containers, `.auth-split` hero panels, icon KPI `.stat-card`s, `.pipeline-bar` / `.category-bar-fill` analytics, `vaadin-grid::part(overdue-row)` highlights, `.empty-state` placeholders, Before/After `.photo-compare-grid`, `.comment-item` cards, and pill badges for status, priority, SLA, and roles.

---

## 10. Configuration, Environments & Deployment

### Profiles
- **Default (`application.properties`)**:
  - Connects to local MySQL (`jdbc:mysql://localhost:3306/civictrack?createDatabaseIfNotExist=true...`).
  - `spring.jpa.hibernate.ddl-auto=none`, `spring.jpa.open-in-view=false`.
  - `civictrack.seed-demo-users=false` by default (can be overridden to `true` via CLI/env when needed).
  - `civictrack.email.enabled=false` by default (`EMAIL_ENABLED`).
  - `vaadin.launch-browser=true`.
- **Local Dev (`application-dev.properties`, automatically enabled for `mvnw spring-boot:run` via `<spring-boot.run.profiles>dev</spring-boot.run.profiles>` in `pom.xml`)**:
  - Uses file-backed **H2 in MySQL compatibility mode** (`jdbc:h2:file:./data/civictrack;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE`), persisted in `./data/`.
  - Runs Flyway `V1`–`V5`, sets `spring.jpa.hibernate.ddl-auto=validate`, and enables `civictrack.seed-demo-users=true`.
  - Standalone JAR / Docker runs do **not** activate `dev` unless explicitly requested.
- **Production (`application-prod.properties`, activate with `--spring.profiles.active=prod`)**:
  - Requires external `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`.
  - Sets `civictrack.seed-demo-users=false`, `spring.jpa.hibernate.ddl-auto=validate`, `civictrack.upload-dir=${UPLOAD_DIR:/app/uploads}`.
  - Disables browser launch (`vaadin.launch-browser=false`) and suppresses stacktraces, messages, and binding errors in HTTP error responses.
- **Test (`application-test.properties`, active under `@ActiveProfiles("test")`)**:
  - Uses in-memory **H2 in MySQL compatibility mode** (`jdbc:h2:mem:civictrack_test;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE`).
  - Runs Flyway `V1`–`V5` against H2 and enforces `spring.jpa.hibernate.ddl-auto=validate`.
  - Enables `civictrack.seed-demo-users=true` and writes test uploads to `${java.io.tmpdir}/civictrack-test-uploads`.

### Environment Variables Reference

| Variable | Default (`application.properties`) | Purpose |
|---|---|---|
| `PORT` | `8080` | HTTP server port |
| `DB_URL` | `jdbc:mysql://localhost:3306/civictrack?...` | JDBC MySQL URL (required in `prod`) |
| `DB_USERNAME` | `root` | MySQL username (required in `prod`) |
| `DB_PASSWORD` | *(empty)* | MySQL password (required in `prod` / Docker) |
| `DB_NAME` | `civictrack` | Used by `docker-compose.yml` MySQL container |
| `MYSQL_ROOT_PASSWORD` | *(none)* | Required by `docker-compose.yml` |
| `UPLOAD_DIR` | `uploads` (`/app/uploads` in `prod`/Docker) | Directory where evidence photos are persisted |
| `EMAIL_ENABLED` | `false` | Enables async SMTP emails (`true` / `false`) |
| `EMAIL_FROM` | `noreply@civictrack.local` | Sender address for outbound emails |
| `MAIL_HOST` | `localhost` | SMTP server host |
| `MAIL_PORT` | `1025` | SMTP server port |
| `MAIL_USERNAME` / `MAIL_PASSWORD` | *(empty)* | SMTP credentials |
| `MAIL_AUTH` / `MAIL_STARTTLS` | `false` | SMTP auth & STARTTLS flags |

### Demo Accounts (Only Created When `civictrack.seed-demo-users=true`)
All seeded via `DemoAccountSeeder` using `PasswordEncoder`:
- **Admin**: `admin@civictrack.local` / `Admin@123`
- **Officers**: `officer1@civictrack.local`, `officer2@civictrack.local` / `Officer@123`
- **Citizen**: `citizen@civictrack.local` / `Citizen@123`

### Local Development & Docker Commands
```powershell
# Local run using embedded H2 dev profile (automatic with spring-boot:run; persists in ./data/)
.\mvnw.cmd spring-boot:run

# Local run against local MySQL instead of H2
$env:DB_USERNAME="root"
$env:DB_PASSWORD="your_password"
.\mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=default "-Dspring-boot.run.arguments=--civictrack.seed-demo-users=true"
```

```bash
# Production deployment with Docker Compose
cp .env.example .env   # edit credentials first
docker compose up -d --build
```

---

## 11. Testing Suite & Verification

### Test Inventory (`src/test/java/com/civictrack/`)

| Test Class | Type | Tests | Coverage |
|---|---|---|---|
| `ComplaintStatusTest` | Unit | 2 | Verifies every valid state transition and rejects shortcuts / moves out of terminal `CLOSED` and `REJECTED`. |
| `ComplaintServiceTest` | Unit (Mockito) | 15 | Tests review, reject reason validation, assign validation & role checks, priority defaults/updates, resolution proof photo validation, comment thread rules, officer start/resolve ownership, close/reopen permissions, tracking privacy, and submission validation. |
| `UserServiceTest` | Unit (Mockito) | 5 | Tests citizen registration, BCrypt encoding, password complexity rules, `changePassword`, admin creation, paged/filtered user search, self-disable guard, and RBAC denial. |
| `NotificationServiceTest` | Unit (Mockito) | 4 | Tests notification fan-out, excluding actor from notifications, comment & SLA breach alerts, live push delegation, ownership enforcement on `markAsRead`, and `EmailContext` dispatch. |
| `LiveNotificationBroadcasterTest` | Unit (Mockito) | 1 | Tests user UI registration, `UI.access(...)` live payload delivery, and clean detach unregistration. |
| `SlaMonitorServiceTest` | Unit (Mockito) | 2 | Tests overdue un-notified complaint detection/flagging and scheduler enable flag guard. |
| `EmailNotificationServiceTest` | Unit (Mockito) | 3 | Tests disabled flag no-op, dual email on `ASSIGNED`, `RESOLVED`/`REJECTED` emails with notes, and graceful `MailSendException` handling. |
| `PhotoStorageServiceTest` | Unit (`@TempDir`) | 2 | Tests PNG/JPEG magic-byte storage & loading, oversized/empty rejection, spoofed file rejection, and path-traversal checks. |
| `CivicTrackIntegrationTest` | Spring Boot Integration | 3 | Full Spring context + Flyway (`V1`–`V6`) + Hibernate schema validation on H2 (MySQL mode): end-to-end complaint lifecycle, priority/SLA overdue alerting, two-way comments, Before/After proof photos, category stats, paged JPQL queries, and disabled-account blocking. |
| `CivicTrackBrowserlessUiTest` | Vaadin Browserless UI | 4 | Exercises Vaadin Flow route navigation and role-based access enforcement (`403` / `404` / role dashboards) for anonymous, citizen, admin, and officer roles. |

### Latest Observed Verification
- **Command**: Full Maven test suite (`mvnw test`, running all 10 test classes without exclusions or extra environment variables).
- **Compilation**: 49 main Java source files and 10 test Java source files compiled cleanly (`release 21`).
- **Test Result**: **41 tests run, 0 failures, 0 errors, 0 skipped — `BUILD SUCCESS`**.

---

## 12. Build Artifacts Note (`target/` & `surefire-reports/`)

When Maven runs builds or tests, it generates files inside `target/` (ignored by `.gitignore` and `.dockerignore`):
- `target/classes/` and `target/test-classes/`: Compiled `.class` bytecode files.
- `target/surefire-reports/`: Automatically generated test reports named by Maven Surefire convention:
  - `com.civictrack...Test.txt`: Plain-text summary & console output per test class.
  - `TEST-com.civictrack...Test.xml`: JUnit XML report for IDEs and CI/CD pipelines.

These files are generated build output, not editable project source code, and are recreated automatically on every `mvnw test` run.
