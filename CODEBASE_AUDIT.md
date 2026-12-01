# QUIZERIA — CODEBASE AUDIT REPORT

**Audit Date:** 2026-11-30  
**Repository:** https://github.com/namanjain2136/Quizeria  
**Blueprint Reference:** [PROJECT_BLUEPRINT.md](file:///d:/Projects/Quizeria-main/PROJECT_BLUEPRINT.md)  
**Audit Scope:** Read-only inspection of the entire existing repository (Stage 1–4). No application source code, dependencies, or database schema were modified.

---

## 1. EXECUTIVE SUMMARY

Quizeria is currently a **minimal Spring Boot 3.5.0 MVC + Thymeleaf prototype** with:
- **In-memory authentication** (`admin`/`admin`, `user`/`user` hardcoded in [`SecurityConfig`](file:///d:/Projects/Quizeria-main/src/main/java/com/quizeria/config/SecurityConfig.java)) rather than database-backed users.
- **5 JPA entities** ([`Quiz`](file:///d:/Projects/Quizeria-main/src/main/java/com/quizeria/model/Quiz.java), [`Question`](file:///d:/Projects/Quizeria-main/src/main/java/com/quizeria/model/Question.java), [`User`](file:///d:/Projects/Quizeria-main/src/main/java/com/quizeria/model/User.java), [`Feedback`](file:///d:/Projects/Quizeria-main/src/main/java/com/quizeria/model/Feedback.java), [`Note`](file:///d:/Projects/Quizeria-main/src/main/java/com/quizeria/model/Note.java)) — note that `User` has **no repository, no service, and no getters/setters** and is unused.
- **Ephemeral H2 runtime database** only (no PostgreSQL driver, no Flyway/Liquibase migrations).
- **Basic single-attemptless quiz flow**: admin creates a quiz and 4-option MCQs; user takes a quiz via client-side paginated form and receives an immediate transient score (not persisted to DB).
- **Extra non-blueprint LMS-like features**: Study `Note` management (with local disk file upload to `uploads/notes/`) and quiz `Feedback` submission.
- **No Service layer, no DTOs, no validation annotations, no unit/integration tests beyond `contextLoads()`**, and **CSRF is disabled**.

The existing Spring Boot 3 + Spring Security + Spring Data JPA + Thymeleaf stack **is aligned** with the target architecture in `PROJECT_BLUEPRINT.md`, so **incremental refactoring** on top of the existing codebase is recommended rather than a rewrite.

---

## 2. STAGE 1 — EXISTING CODEBASE AUDIT

### 2.1 Inventory & Verification Matrix

| Area | Current Implementation (Verified in Source) | Status |
|---|---|---|
| **1. Project Structure** | Standard Maven layout (`src/main/java/com/quizeria/{config,controller,model,repository}`, `src/main/resources/templates`, `src/test/java/com/quizeria`). No `service/`, `dto/`, `exception/`, or `static/` directories exist. | Implemented (minimal) |
| **2. `pom.xml` & Dependencies** | Spring Boot `3.5.0`, Java `17`, `spring-boot-starter-data-jpa`, `spring-boot-starter-thymeleaf`, `thymeleaf-layout-dialect`, `spring-boot-starter-web`, `spring-boot-starter-security`, `h2` (`runtime`), `spring-boot-starter-test`. **Missing:** `postgresql`, `spring-boot-starter-validation`, `spring-boot-starter-mail`, `flyway-core`, `poi-ooxml` (Apache POI), `commons-csv` (Apache Commons CSV), `thymeleaf-extras-springsecurity6`. | Partially implemented |
| **3. Application Configuration** | [`application.properties`](file:///d:/Projects/Quizeria-main/src/main/resources/application.properties): sets `spring.application.name=quizeria`, `server.port=${PORT:10000}`, and **exposes full stacktraces & error messages** (`server.error.include-message=always`, `include-binding-errors=always`, `include-stacktrace=always`). No datasource, JPA, mail, or profile configs. | Partially implemented (unsafe for prod) |
| **4. Entities & Relationships** | `Quiz` (1:N `Question`), `Question` (N:1 `Quiz`, fixed `optionA`–`optionD`, `correctOption`), `Feedback` (`quizId`, `feedbackText`, `userName`, `message`, `createdDate`), `Note` (`title`, `description`, `topic`, `videoUrl`, `filePath`, `fileName`, `createdDate`), `User` (`app_user` table, unused, missing getters/setters). | Partially implemented |
| **5. Repositories** | [`QuizRepository`](file:///d:/Projects/Quizeria-main/src/main/java/com/quizeria/repository/QuizRepository.java), [`QuestionRepository`](file:///d:/Projects/Quizeria-main/src/main/java/com/quizeria/repository/QuestionRepository.java) (`findByQuizId`, `countByQuizId`), [`FeedbackRepository`](file:///d:/Projects/Quizeria-main/src/main/java/com/quizeria/repository/FeedbackRepository.java), [`NoteRepository`](file:///d:/Projects/Quizeria-main/src/main/java/com/quizeria/repository/NoteRepository.java). No `UserRepository`. | Partially implemented |
| **6. Services** | **None.** All business logic and repository calls live directly in controllers. | Missing |
| **7. Controllers** | [`HomeController`](file:///d:/Projects/Quizeria-main/src/main/java/com/quizeria/controller/HomeController.java) (`/`, `/login`), [`AdminController`](file:///d:/Projects/Quizeria-main/src/main/java/com/quizeria/controller/AdminController.java) (`/admin/**` — 18 endpoints), [`UserController`](file:///d:/Projects/Quizeria-main/src/main/java/com/quizeria/controller/UserController.java) (`/user/**` — 6 endpoints). | Implemented (needs refactoring) |
| **8. Spring Security Config** | [`SecurityConfig`](file:///d:/Projects/Quizeria-main/src/main/java/com/quizeria/config/SecurityConfig.java): `@EnableMethodSecurity`, `csrf.disable()`, permits `/`, `/login`, `/css/**`, `/js/**`, restricts `/admin/**` to `ADMIN` and `/user/**` to `USER`, form login with role redirect, logout at `/logout`. | Partially implemented (insecure) |
| **9. Auth & Authorization** | `InMemoryUserDetailsManager` with hardcoded `admin`/`admin` (`ROLE_ADMIN`) and `user`/`user` (`ROLE_USER`) using `{noop}` plaintext passwords. No registration, email verification, password reset, faculty approval, or account status checks. | Broken vs Blueprint |
| **10. Thymeleaf Templates** | 18 templates + `layouts/base.html`. Core active templates: `home.html`, `login.html`, `admin-dashboard.html`, `admin-addquiz.html`, `admin-questions.html`, `admin-addquestions.html`, `admin-editquestion.html`, `note-form.html`, `user.html`, `take-quiz.html`, `result.html`, `user-notes.html`. **Broken/Legacy:** `admin-*.html` link to `/home` (no route exists) and `admin-dashboard.html`/`note-form.html`/`user-notes.html` have `<a href="/logout">` GET links (Spring Security default logout expects POST when CSRF is enabled, though works with CSRF disabled if configured, wait — default `LogoutFilter` only accepts POST unless CSRF is disabled, in which case GET `/logout` works, but several templates use POST `/logout` and others GET `/logout`). Legacy templates `quiz-form.html`, `question-form.html`, `questions.html`, `quiz-result.html`, `user-feedback.html`, `feedback-success.html` appear partially superseded. | Partially implemented (inconsistent) |
| **11. CSS, JS & Static Assets** | No `src/main/resources/static/` directory. All CSS/JS is inline inside individual `.html` templates, loading Bootstrap 5.3.0 and Bootstrap Icons from jsDelivr CDN. | Implemented (inline) |
| **12. Database & Migrations** | H2 in-memory default via Spring Boot auto-config (`ddl-auto` default `create-drop`). Data is lost on every restart. No PostgreSQL config, no Flyway/Liquibase. | Missing (production DB) |
| **13. Existing Quiz Functionality** | Admin can create/edit/delete quizzes (note: `editQuiz` only updates `title`, ignoring `description`). User can view all quizzes, take a quiz with client-side JS pagination (`take-quiz.html`), and submit via `POST /user/quiz/{quizId}/submit`. | Partially implemented (no persistence of attempts/results) |
| **14. Existing Question Management** | Questions belong directly to a single `Quiz` (`@ManyToOne Quiz`), not a reusable bank. Only 4-option single-choice MCQ (`A`–`D`) is supported. No subjects, topics, question types, marks, explanations, archiving, or bulk import. | Partially implemented |
| **15. Existing Dashboards** | `admin-dashboard.html` shows counts (quizzes, questions, feedback, notes), quiz list, notes list, and feedback list. `user.html` shows all quizzes and study notes. | Implemented (basic) |
| **16. Docker Configuration** | [`Dockerfile`](file:///d:/Projects/Quizeria-main/Dockerfile): 2-stage build (`maven:3.8.8-eclipse-temurin-17` -> `eclipse-temurin:17-jdk-alpine`), runs `mvn clean package -DskipTests`, exposes `10000`. | Implemented |
| **17. Deployment Configuration** | Render deployment via `Dockerfile` and `PORT` env var (`server.port=${PORT:10000}`). No `render.yaml`, no healthcheck/actuator, no DB env var wiring, no persistent storage for uploaded note files. | Partially implemented |
| **18. Existing Tests** | Only [`QuizeriaApplicationTests.contextLoads()`](file:///d:/Projects/Quizeria-main/src/test/java/com/quizeria/QuizeriaApplicationTests.java). **Test execution status:** `.\mvnw.cmd test` failed on this Windows host because `C:\Users\M S P` contains spaces and `mvnw.cmd` failed with `'C:\Users\M' is not recognized`. Local JDK is `26.0.1` while `pom.xml` targets `17`. | Implemented but NOT verified |

### 2.2 Notable Bugs & Defects Found in Existing Code

1. **CSRF Disabled (`SecurityConfig.java:19`)**: `.csrf(csrf -> csrf.disable())` leaves all state-changing endpoints vulnerable.
2. **Hardcoded Plaintext Credentials (`SecurityConfig.java:54-57`)**: `admin`/`admin` and `user`/`user` with `{noop}`, plus demo credentials displayed on `login.html`.
3. **Destructive GET Endpoints (`AdminController.java:137, 280, 387`)**: `/admin/quiz/{quizId}/delete`, `/admin/quiz/{quizId}/questions/{questionId}/delete`, and `/admin/notes/{id}/delete` use `@GetMapping`.
4. **Incomplete Quiz Edit (`AdminController.java:128-135`)**: `editQuiz` only updates `title` and ignores `description`.
5. **Broken Navigation Links**: `admin-addquiz.html`, `admin-questions.html`, `admin-addquestions.html`, `admin-editquestion.html` link to `/home`, which has no `@GetMapping("/home")` in `HomeController` (only `/`).
6. **Non-persistent Quiz Results & Unlimited Retakes**: `UserController.submitQuiz()` computes `score` in memory, renders `result.html`, and discards it. No attempt record, no one-attempt enforcement, no timer, no negative marking.
7. **Quiz-Tied Questions**: `Question` has `@ManyToOne Quiz` — deleting a quiz cascades (`CascadeType.ALL`) and deletes all its questions.
8. **Unsafe File Upload (`AdminController.java:315-337`)**: Note file upload uses `file.getOriginalFilename()` without path traversal sanitization, extension/MIME validation, or size checks, and writes to ephemeral local `uploads/notes/` (lost on Render redeploy).
9. **Production Stacktrace Exposure (`application.properties:2-4`)**: `server.error.include-stacktrace=always` leaks internal details.
10. **Unused `User` Entity (`User.java`)**: Missing getters/setters and has no repository.

---

## 3. STAGE 2 — MODULE-WISE GAP ANALYSIS

| Module | Requirement | Current Status | Evidence | Required Action |
|---|---|---|---|---|
| **01 — Platform Foundation & Account Management** | Student self-reg + email verification; Faculty self-reg + admin approval; Super Admin role; BCrypt password hashing; password reset tokens; account states (`PENDING_VERIFICATION`, `PENDING_APPROVAL`, `ACTIVE`, `SUSPENDED`, `REJECTED`); rate limiting; backend RBAC | **Missing / Broken** | `SecurityConfig.java` uses `InMemoryUserDetailsManager` (`ADMIN`, `USER`) with `{noop}`; `User.java` is unused; no auth/registration/token entities or controllers exist | Implement DB-backed `User`, `FacultyProfile`, verification/reset tokens, `BCryptPasswordEncoder`, custom `UserDetailsService`, registration/verification/reset flows, Super Admin bootstrap, rate limiting, re-enable CSRF |
| **02 — Question Bank Management** | Subject -> Topic -> Question hierarchy; Single MCQ, Multiple MCQ, True/False; marks & optional explanation; search/filter; archive/soft-delete; reuse across quizzes; XLSX/CSV bulk import with preview, row validation, duplicate warnings | **Missing / Partially Implemented** | `Question.java` only has 4-option Single MCQ (`optionA`–`D`, `correctOption`) tied directly to `Quiz`; no `Subject`, `Topic`, `QuestionOption`, or import classes; no POI/Commons CSV deps | Decouple `Question` from `Quiz`; add `Subject`, `Topic`, `Question`, `QuestionOption`, `QuestionImportBatch/Row`; add Apache POI & Commons CSV; build manual CRUD, search/filter, archive, and 2-step import preview/confirm |
| **03 — Quiz Creation & Publishing** | Assessment config (duration, total/passing marks, negative marking, start/end times, access modes OPEN/RESTRICTED, quiz code/link); manual & random selection; randomization; lifecycle (`DRAFT->SCHEDULED->LIVE->CLOSED->ARCHIVED`); frozen question snapshots | **Partially Implemented (minimal)** | `Quiz.java` only has `id`, `title`, `description`, `questions`; `AdminController` has basic add/edit/delete | Evolve `Quiz` into `Assessment` (or add assessment domain) with lifecycle, scheduling, access control, negative marking, randomization settings, and `AssessmentQuestion`/`AssessmentQuestionOption` snapshot tables |
| **04 — Student Assessment Experience** | Student dashboard (upcoming/live/completed); join via code/link; eligibility check; 1-attempt rule; server-authoritative timer & deadline; immediate autosave with retry & optimistic locking; cross-device recovery; mark for review & palette; tab-switch/fullscreen warnings; transactional submission | **Partially Implemented (basic UI only)** | `user.html` lists all quizzes; `take-quiz.html` has client-side JS pagination & radio buttons; `UserController.submitQuiz` scores in memory without saving | Build `Attempt`, `AttemptQuestion`, `Response` entities with unique `(assessment_id, student_id)` constraint and `@Version` optimistic locking; JSON autosave/status endpoints; server timer/deadline enforcement; recovery & proctoring warning logs |
| **05 — Evaluation & Analytics** | Server-side deterministic evaluation (Single/Multiple MCQ, True/False); negative marking (`max(0, raw)`); `Result` & `ResultHistory`; manual result release; controlled answer review; overall & student-wise analytics; XLSX/CSV export; re-evaluation workflow | **Broken / Missing** | `UserController.submitQuiz` only counts exact-match `A-D` strings and passes `score`/`total` to `result.html` without saving | Implement `EvaluationService`, `Result` & `ResultHistory` entities, manual release workflow, answer review gating, `AnalyticsService`, XLSX/CSV export, and re-evaluation with history preservation |
| **06 — Platform Administration** | Single Super Admin role; admin dashboard stats; user search/view; faculty approve/reject; activate/suspend accounts; ownership transfer; append-only `AdminAuditLog`; last Super Admin safeguard; no unrestricted academic answer access | **Missing** | `AdminController` is a faculty-like content panel (`Quiz`, `Question`, `Note`, `Feedback`); no user management or audit logging exists | Separate `ROLE_SUPER_ADMIN` from `ROLE_FACULTY`; build `/admin/**` user/faculty/ownership management, `AdminAuditLog` service, dashboard metrics, and last-admin/privilege-escalation safeguards |

### Summary of Strategic Decisions Needed on Existing Features
- **Existing `Note` and `Feedback` features:** `PROJECT_BLUEPRINT.md` explicitly states *"Quizeria is an assessment platform, NOT a complete Learning Management System."* Currently, `Note` and `Feedback` exist and work. Per the master instructions (*"Do not delete working features"*), we should **preserve them as-is (or behind a feature/legacy boundary)** during early phases unless you approve deprecating/removing them later.

---

## 4. STAGE 3 — ARCHITECTURE REVIEW

### 4.1 Can the Existing Architecture Support the Blueprint?
**Yes.** The current `Spring Boot 3.5.0 + Spring Security + Spring MVC + Thymeleaf + Spring Data JPA` stack matches Section 10 of `PROJECT_BLUEPRINT.md`. A full rewrite is **not justified**. Incremental refactoring into domain-oriented packages is the right approach.

### 4.2 Architectural Findings & Gaps
1. **Package Organization:** Current flat layers (`controller`, `model`, `repository`, `config`) will not scale for 6 modules. Target domain-oriented packages (`auth`, `user`, `faculty`, `student`, `subject`, `topic`, `question`, `questionimport`, `assessment`, `attempt`, `evaluation`, `analytics`, `admin`, `audit`, `notification`, `common`, `security`) can be introduced incrementally while keeping existing classes working until migrated.
2. **Missing Service & DTO Layers:** Controllers directly inject repositories and bind JPA entities (`@ModelAttribute Quiz`, `@ModelAttribute Question`) directly from web forms — risking mass assignment vulnerabilities and making transactions/testing impossible.
3. **Security Architecture:**
   - Must replace `InMemoryUserDetailsManager` with JPA-backed `UserDetailsService`.
   - Must re-enable CSRF protection (with Thymeleaf `th:action` and CSRF headers for JSON autosave `fetch()` calls).
   - Must enforce account status (`ACTIVE`, `PENDING_VERIFICATION`, `PENDING_APPROVAL`, `SUSPENDED`, `REJECTED`) on login and active session requests (so suspended users are blocked on their next request).
   - Must replace `@GetMapping` delete endpoints with `@PostMapping`/`@DeleteMapping`.
4. **Database & Migrations:**
   - H2 in-memory storage violates blueprint persistence requirements. Must configure PostgreSQL for production and Flyway for version-controlled schema migrations (keeping H2 in PostgreSQL compatibility mode or Testcontainers for tests).
5. **Transaction & Concurrency Handling:**
   - Critical workflows (attempt creation, autosave, submission, evaluation, re-evaluation, faculty approval, ownership transfer) require `@Transactional`, DB unique constraints (`(assessment_id, student_id)`), and JPA `@Version` optimistic locking.
6. **Validation & Error Handling:**
   - No `@Valid` / Bean Validation or `@ControllerAdvice` global exception handler exists. `application.properties` currently leaks stacktraces.
7. **Frontend & Static Assets:**
   - Inline CSS/JS duplicated across 18 templates (e.g., navbar and gradient styles repeated in every file). Should gradually consolidate shared styles/scripts into `src/main/resources/static/` and `layouts/base.html`.
8. **Deployment Readiness:**
   - `Dockerfile` is functional (`eclipse-temurin:17`), but Render deployment needs `DATABASE_URL` / Spring `prod` profile, mail SMTP env vars, initial Super Admin seed env vars, and Actuator `/actuator/health` (or equivalent).

### 4.3 Blueprint Conflicts / Clarifications
- **Admin vs Faculty Role Split:** Currently `ROLE_ADMIN` creates quizzes/questions. In the blueprint, **Faculty** creates/manages assessments and questions, while **Super Admin** manages users/approvals/audit logs without unrestricted access to student answers. During Phase 1, `ROLE_ADMIN` must be cleanly migrated to `ROLE_FACULTY` + `ROLE_SUPER_ADMIN`.
- **Notes & Feedback:** Present in current app, excluded from Blueprint MVP. Retained for now per non-deletion rule until explicitly retired.

---

## 5. STAGE 4 — PHASED IMPLEMENTATION ROADMAP

Development will proceed strictly phase-by-phase after user approval:

### Phase 1 — Platform Foundation, Security & Database Setup
- **Features:** PostgreSQL + Flyway setup; `User`, `FacultyProfile`, `EmailVerificationToken`, `PasswordResetToken`, `AdminAuditLog` entities; `BCryptPasswordEncoder`; DB-backed `UserDetailsService` with status checks; Student registration + email verification; Faculty registration + `PENDING_APPROVAL`; Login/logout; Password reset; Initial Super Admin seeding via env vars; CSRF re-enabled; Rate limiting on auth endpoints; Super Admin dashboard & user/faculty approval/suspension/ownership-transfer/audit-log workflows (Module 01 + Module 06).
- **Files to Create/Modify:** `pom.xml` (add `postgresql`, `flyway-core`, `spring-boot-starter-validation`, `spring-boot-starter-mail`), `application.properties` / `application-prod.properties`, `db/migration/V1__init.sql`, `security/`, `auth/`, `user/`, `admin/`, `audit/`, `notification/`, templates for registration/verify/reset/super-admin.
- **Testing:** Auth, verification tokens, faculty approval, suspension session invalidation, last Super Admin safeguard, RBAC authorization, rate limiting.
- **Completion Criteria:** Roles `SUPER_ADMIN`, `FACULTY`, `STUDENT` work end-to-end with DB persistence, CSRF enabled, and passing security tests.

### Phase 2 — Reusable Question Bank & Bulk Import (Module 02)
- **Features:** `Subject`, `Topic`, `Question` (Single MCQ, Multiple MCQ, True/False), `QuestionOption`, `QuestionImportBatch`, `QuestionImportRow`; Faculty-scoped CRUD, search/filter, archive/soft-delete; Apache POI + Commons CSV bulk import with template download, row-level validation, duplicate warnings, and 2-step preview/confirm.
- **DB Migrations:** `V2__question_bank.sql`.
- **Dependencies:** `org.apache.poi:poi-ooxml`, `org.apache.commons:commons-csv`.
- **Testing:** Ownership checks, all 3 question types, archive vs delete protection, XLSX/CSV parsing, invalid row reporting, duplicate warning behavior.

### Phase 3 — Assessment Creation, Snapshots & Publishing (Module 03)
- **Features:** `Assessment`, `AssessmentQuestion`, `AssessmentQuestionOption`, `AssessmentStudentAccess`; manual & random question selection; randomization modes; lifecycle (`DRAFT -> SCHEDULED -> LIVE -> CLOSED -> ARCHIVED`); open (quiz code/link) & restricted access; negative marking config; immutable question/answer-key snapshots on publish.
- **DB Migrations:** `V3__assessments_and_snapshots.sql`.
- **Testing:** Insufficient question bank validation, snapshot immutability when bank is edited, lifecycle state transitions, access control.

### Phase 4 — Student Assessment Experience & Reliability (Module 04)
- **Features:** Student dashboard (upcoming/live/completed); join by code/link; eligibility & 1-attempt enforcement; `Attempt`, `AttemptQuestion`, `Response` with `@Version`; server-authoritative timer & deadline (`min(start + duration, endAt)`); immediate JSON autosave with pending retry state; cross-device recovery; mark-for-review & question palette; tab-switch/fullscreen warning logging; transactional final submission & auto-finalization of expired attempts.
- **DB Migrations:** `V4__attempts_and_responses.sql`.
- **Testing:** Unique attempt constraint, concurrent tab optimistic locking, autosave retry, cross-device recovery, deadline enforcement, duplicate submission idempotency.

### Phase 5 — Evaluation, Analytics, Exports & Re-evaluation (Module 05)
- **Features:** Deterministic server-side scoring (`Single MCQ`, `Multiple MCQ` all-or-nothing, `True/False`, negative marking `max(0, raw)`); `Result` & `ResultHistory`; manual result release & controlled answer review; overall & student-wise analytics; XLSX/CSV report exports; controlled re-evaluation preserving prior result versions.
- **DB Migrations:** `V5__results_and_history.sql`.
- **Testing:** Scoring edge cases, negative marking floor at 0, answer hiding before release, export ownership checks, re-evaluation history preservation.

### Phase 6 — Hardening, Deployment & Final Verification
- **Features:** Shared static CSS/JS cleanup, responsive UI polish, fix legacy `/home` & GET `/logout` links, production error pages (disable stacktrace exposure), Render + PostgreSQL deployment config, backup documentation, full regression & edge-case test suite.

---

## 6. RISKS & UNKNOWNS

1. **Local Build Environment Mismatch:** Local machine has JDK `26.0.1` (target is Java 17) and `mvnw.cmd` fails due to spaces in `C:\Users\M S P`. Need to verify build/test execution (e.g., via fixed `MAVEN_USER_HOME` or Docker) before Phase 1 coding.
2. **Production Database on Render:** Live app at `https://quizeria.onrender.com` currently runs with H2 in-memory DB (data resets on every container restart). PostgreSQL provisioning on Render must be confirmed before production deployment.
3. **Email Provider for Verification/Reset:** `spring-boot-starter-mail` requires SMTP credentials (e.g., Gmail/SendGrid/Resend) configured via environment variables in production.
4. **Uploaded Notes Storage:** Existing `Note` file uploads write to local filesystem (`uploads/notes/`), which is ephemeral on Render.
5. **Legacy Data Compatibility:** Once PostgreSQL + Flyway is introduced, any existing H2 data is ephemeral and will not migrate automatically (expected, since H2 is in-memory).
