# CivicTrack - Online Civic Complaint Management System

Java 21 · Spring Boot · Vaadin Flow · Spring Security · Spring Data JPA · MySQL · Flyway · Maven

## Features

- **Role-based authentication & authorization**: `CITIZEN`, `ADMIN`, and `OFFICER` roles with BCrypt passwords, route-level security (`@RolesAllowed`, `@PermitAll`, `@AnonymousAllowed`), and service-layer authorization checks.
- **Citizen workflow**: Self-registration (`/register`), complaint submission (`/submit`) with optional photo evidence upload (JPG, PNG, WebP up to 5 MB), complaint listing & tracking by code (`/my-complaints`), full status timeline + attached photo viewing, and closing or reopening resolved complaints.
- **Administrator workflow**: Live dashboard statistics (`/admin`), full complaint search/filtering, review, reject (with mandatory reason), officer assignment for `UNDER_REVIEW` and `REOPENED` complaints, closing/reopening (`/admin/complaints`), and user management (`/admin/users`) to create officers/admins/citizens and enable or disable accounts.
- **Officer workflow**: Assigned complaints dashboard (`/officer`), start work (`ASSIGNED -> IN_PROGRESS`), and mark resolved with mandatory resolution notes (`IN_PROGRESS -> RESOLVED`).
- **Notifications**: Persistent in-app notifications (`/notifications`) and navbar unread badge triggered on submission and every status transition.
- **Error handling**: Inline client + server validation messages and dedicated `404` (`RouteNotFoundErrorView`) and `403` (`AccessDeniedErrorView`) pages.

## Workflow

```text
REPORTED -> UNDER_REVIEW -> ASSIGNED -> IN_PROGRESS -> RESOLVED -> CLOSED
   |             |             ^                          |
   v             v             |                          v
REJECTED      REJECTED         +---------------------- REOPENED
```

All transition rules are defined in `ComplaintStatus.canTransitionTo`, enforced in `ComplaintService`, and recorded in `complaint_status_history`.

## Pages

| Route | Role | Purpose |
|---|---|---|
| `/login`, `/register` | Public | Sign in / citizen sign-up |
| `/submit` | `CITIZEN` | Submit a complaint with optional photo upload |
| `/my-complaints` | `CITIZEN` | List, track by code, view history/photo, close or reopen resolved complaints |
| `/admin` | `ADMIN` | Dashboard statistics + recent complaints |
| `/admin/complaints` | `ADMIN` | Search/filter, review, reject, assign officer, close or reopen |
| `/admin/users` | `ADMIN` | Search/filter users, create officer/admin/citizen accounts, enable/disable accounts |
| `/officer` | `OFFICER` | Assigned complaints, start work, mark resolved |
| `/notifications` | All authenticated | View status-change notifications, jump to complaints, mark read |

## Run Locally (Development)

### Option A: Zero-setup local `dev` profile (H2 in MySQL compatibility mode — default for `mvnw spring-boot:run`)
`pom.xml` activates the `dev` profile (`src/main/resources/application-dev.properties`) automatically for `spring-boot:run`, storing data locally in `./data/civictrack.mv.db` and seeding demo accounts on first launch:

```powershell
.\mvnw.cmd spring-boot:run
```

Then open `http://localhost:8080`.

### Option B: Run against local MySQL 8+
1. Install MySQL 8+ and make sure it is running (the `civictrack` database is created automatically).
2. Pass `-Dspring-boot.run.profiles=default` along with your MySQL credentials:
   ```powershell
   $env:DB_USERNAME="root"
   $env:DB_PASSWORD="your_password"
   .\mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=default
   ```
3. Open `http://localhost:8080`.

### Demo Accounts

Created automatically on first start when `civictrack.seed-demo-users=true` (enabled in `application-dev.properties` and `application-test.properties`; disabled in `application.properties` and `application-prod.properties`):

| Role | Email | Password |
|---|---|---|
| Administrator | `admin@civictrack.local` | `Admin@123` |
| Officer | `officer1@civictrack.local` / `officer2@civictrack.local` | `Officer@123` |
| Citizen | `citizen@civictrack.local` | `Citizen@123` |

## Testing

Run the full unit, Flyway/JPA integration (H2 in MySQL compatibility mode with Hibernate schema validation), and Vaadin browserless UI test suites:

```powershell
.\mvnw.cmd test
```

## Production Deployment

Production configuration lives in `src/main/resources/application-prod.properties` (`civictrack.seed-demo-users=false`, externalized DB credentials, `spring.jpa.hibernate.ddl-auto=validate`, hardened error output, and configurable `UPLOAD_DIR`).

### Render + Aiven Free MySQL (Cloud Deployment)

1. **Create a free MySQL 8 service on Aiven** (`aiven.io`) and copy the **Host**, **Port**, **User** (`avnadmin`), **Password**, and **Database name** (`defaultdb`).
2. **Deploy via [render.yaml](render.yaml)** on Render (`New + -> Blueprint` or `Web Service -> Docker`) using your GitHub repository.
3. Configure these environment variables on Render:
   - `SPRING_PROFILES_ACTIVE`: `prod`
   - `DB_URL`: `jdbc:mysql://<AIVEN_HOST>:<AIVEN_PORT>/defaultdb?sslMode=REQUIRED&serverTimezone=UTC` *(note: use `sslMode=REQUIRED`, not Aiven's `?ssl-mode=REQUIRED`)*
   - `DB_USERNAME`: `<AIVEN_USER>` (typically `avnadmin`)
   - `DB_PASSWORD`: `<AIVEN_PASSWORD>`
   - `SEED_DEMO_USERS`: `true` on first deploy if you want demo accounts created automatically (recommended to switch back to `false` afterward)
   - `UPLOAD_DIR`: `/app/uploads`

### Docker Compose

1. Copy `.env.example` to `.env` and replace all placeholder passwords.
2. Build and start MySQL + CivicTrack:
   ```bash
   docker compose up -d --build
   ```
3. Access the application at `http://localhost:8080` (or the configured `PORT`).

### Standalone JAR

```bash
./mvnw clean package -DskipTests
java -jar target/civictrack-1.0-SNAPSHOT.jar \
  --spring.profiles.active=prod \
  --DB_URL="jdbc:mysql://localhost:3306/civictrack?useSSL=true&serverTimezone=UTC" \
  --DB_USERNAME=civictrack_user \
  --DB_PASSWORD=strong_password \
  --UPLOAD_DIR=/var/lib/civictrack/uploads
```
