# QUIZERIA — COMPLETE PRODUCT BLUEPRINT

**Product:** Quizeria  
**Product category:** Quiz & Assessment Management Platform  
**Document type:** Product Requirements & Technical Blueprint  
**Status:** Approved product scope — Modules 01–06  
**Primary users:** Faculty, Students, Super Admin

---

# 1. PRODUCT VISION

Quizeria is a web-based quiz and assessment management platform that enables faculty to create, publish, conduct, evaluate, and analyse assessments while providing students with a reliable, responsive examination experience.

### Core problem

Faculty often manage assessments through disconnected tools, manually distribute questions, evaluate submissions, calculate marks, and track student performance.

Quizeria brings these workflows into one platform.

### Product objectives

- Simplify assessment creation and management.
- Maintain a reusable question bank.
- Conduct secure, timed online assessments.
- Prevent loss of student answers.
- Automate evaluation and scoring.
- Provide meaningful assessment analytics.
- Provide secure platform administration.

### Product positioning

Quizeria is an assessment platform, NOT a complete Learning Management System.

The MVP should focus on doing assessments exceptionally well rather than introducing unnecessary features.

---

# 2. USER ROLES

Three roles:

1. Super Admin
2. Faculty
3. Student

## 2.1 Super Admin

One Super Admin role only.

Responsibilities:
- Manage platform users.
- Approve or reject faculty registrations.
- Activate and suspend accounts.
- Monitor platform statistics.
- Transfer assessment ownership.
- Review administrative audit logs.

Restrictions:
- No automatic access to individual student answers.
- No unrestricted access to academic records.
- No public Super Admin registration.

## 2.2 Faculty

Faculty can:
- Register and await approval.
- Manage subjects and topics.
- Create and manage questions.
- Import questions using Excel and CSV.
- Create and publish assessments.
- Configure access and scoring.
- Monitor submissions.
- Evaluate and analyse results.
- Export reports.
- Release results.
- Request and perform controlled re-evaluation.

Faculty must only access resources they own or have explicitly been granted access to.

## 2.3 Student

Students can:
- Register using email verification.
- Log in.
- Join assessments through codes or links.
- View available and upcoming assessments.
- Attempt timed assessments.
- Resume active attempts from another device.
- View released results.
- Review answers when permitted by faculty.

---

# 3. MODULE 01 — PLATFORM FOUNDATION & ACCOUNT MANAGEMENT

## Authentication

Implement:
- Registration.
- Login.
- Logout.
- Password hashing.
- Password reset.
- Email verification.
- Role-based access control.
- Account status validation.
- Secure session handling.

## Faculty registration

1. Faculty submits registration.
2. Account is created with PENDING_APPROVAL status.
3. Super Admin reviews the application.
4. Admin approves or rejects.
5. Approved faculty can access faculty features.

## Student registration

1. Student registers.
2. Verification email is sent.
3. Student verifies their email.
4. Account becomes eligible for login.

## Account states

- PENDING_VERIFICATION
- PENDING_APPROVAL
- ACTIVE
- SUSPENDED
- REJECTED

Use appropriate states depending on account role.

## Security requirements

- Unique email addresses.
- Secure password storage.
- Single-use, expiring verification tokens.
- Single-use, expiring password reset tokens.
- Login and registration rate limiting.
- No public role selection for Super Admin.
- Secure initial Super Admin provisioning.
- Backend authorization, not frontend-only restrictions.

---

# 4. MODULE 02 — QUESTION BANK MANAGEMENT

## Question types

MVP supports:

1. Single Correct MCQ
2. Multiple Correct MCQ
3. True/False

AI question generation is deferred.

## Organization

Subject → Topic → Questions

Example:

Computer Networks:
- OSI Model
- TCP/IP
- Routing

Operating Systems:
- Process Management
- CPU Scheduling
- Memory Management

## Question management

Faculty can:
- Add questions manually.
- Edit questions.
- Search and filter.
- Organize by subject and topic.
- Archive questions.
- Delete unused questions.
- Reuse questions across assessments.
- Select questions manually or randomly.

## Question fields

- Question text
- Question type
- Subject
- Topic
- Options
- Correct answer(s)
- Marks
- Explanation (optional)
- Status
- Created and updated timestamps

## Bulk import

Supported formats:
- XLSX
- CSV

Import workflow:

1. Download standardized template.
2. Upload completed file.
3. Parse the file.
4. Validate every row.
5. Display valid, invalid, and duplicate rows.
6. Allow correction or exclusion.
7. Faculty confirms import.
8. Save valid confirmed questions.

Never silently discard invalid rows.

## Suggested import fields

| Field | Requirement |
|---|---|
| question_type | Required |
| question | Required |
| option_a | Required |
| option_b | Required |
| option_c | Optional where applicable |
| option_d | Optional where applicable |
| correct_answer | Required |
| subject | Required |
| topic | Required |
| marks | Required |
| explanation | Optional |

Multiple-correct questions support multiple correct option identifiers.

True/False questions use fixed options.

## Validation

Validate:
- File type and size.
- Required columns.
- Question text.
- Options.
- Correct answers.
- Question type.
- Marks.
- Empty rows.
- Duplicate questions.
- Subject/topic consistency.

Use:
- Apache POI for Excel.
- Apache Commons CSV for CSV.

Duplicates should generate warnings, not automatic deletion.

Questions used in historical assessments must not be destructively deleted.

---

# 5. MODULE 03 — QUIZ CREATION & PUBLISHING

## Assessment configuration

Faculty can configure:
- Title.
- Description.
- Subject.
- Instructions.
- Duration.
- Questions.
- Total marks.
- Passing marks.
- Optional negative marking.
- Start time.
- Closing time.
- Access mode.
- Question selection mode.
- Randomization.
- Answer review permissions.
- Result release settings.

## Access modes

### Open access
Registered students can join using a quiz code or shareable link, subject to assessment rules.

### Restricted access
Only students approved or assigned by faculty can join.

Both modes are configurable per assessment.

## Question selection

- Manual selection.
- Random selection from the question bank.

Validate that sufficient eligible questions exist before publishing.

## Randomization

Faculty can select:

- Same question set for all students.
- Different randomized question sets per student.

Optional:
- Shuffle question order.
- Shuffle options.

The assigned question set must be generated once and stored for each attempt.

Refreshing or reopening must not generate a new question set.

## Assessment lifecycle

DRAFT → SCHEDULED → LIVE → CLOSED → ARCHIVED

Result release is a separate state/action.

An assessment can be CLOSED while results remain unreleased.

## Attempt rules

- One attempt per student.
- No late joining after closing time.
- Refresh/reconnect resumes the same attempt.
- Cross-device recovery supported.
- Server clock is authoritative.
- Attempt deadline is the earlier of attempt start + duration or assessment closing time.
- Auto-finalize expired attempts.

Example: A 30-minute assessment closes at 11:00. A student starting at 10:45 has an 11:00 deadline.

## Published assessment integrity

- Freeze question and answer-key snapshots.
- Changes to question bank must not change published assessments.
- Changes to settings must not silently modify active attempts.
- Preserve historical assessment data.

## Negative marking

Optional and faculty-configurable.

Raw score = Correct marks − Wrong-answer penalties

Displayed score = Maximum of 0 and raw score.

Unanswered questions receive zero.

---

# 6. MODULE 04 — STUDENT ASSESSMENT EXPERIENCE

## Student dashboard

Display:
- Upcoming assessments.
- Available/live assessments.
- Completed assessments.
- Subject.
- Faculty.
- Duration.
- Question count.
- Marks.
- Start and end times.
- Attempt status.
- Join/result action.

## Student workflow

1. Login.
2. Open assessment or enter code.
3. Validate eligibility.
4. View instructions.
5. Start or resume attempt.
6. Answer questions.
7. Answers autosave immediately.
8. Navigate and mark for review.
9. Review submission summary.
10. Confirm submission.
11. Receive confirmation.
12. View results after release.

## Assessment interface

Top bar:
- Assessment title.
- Timer.
- Autosave status.
- Submit button.

Main area:
- Question text.
- Answer options.
- Previous/next.
- Mark for review.

Question palette:
- Not visited.
- Answered.
- Review.
- Unanswered.
- Answered + Review.

Support:
- Single MCQ radio buttons.
- Multiple MCQ checkboxes.
- True/False options.

Free navigation is supported.

Students can change and clear answers before submission.

## Autosave

Save immediately after every answer change.

Show:
- Saving.
- Saved.
- Save failed.

Never display Saved before backend confirmation.

Failed saves must remain pending and retry safely.

## Cross-device recovery

Restore:
- Assigned questions.
- Saved answers.
- Review flags.
- Remaining time.
- Attempt state.

Attempt belongs to the student account, not the browser.

Use version checks to prevent stale browser tabs from overwriting newer answers.

## Timer

The browser timer is display-only.

Backend controls:
- Start time.
- Deadline.
- Remaining time.
- Expiration.

## Tab switching and fullscreen

Warn when students:
- Switch tabs.
- Leave the assessment page.
- Exit fullscreen when fullscreen is enabled.

Log events where appropriate.

Do not automatically disqualify students based on browser visibility events.

## Submission

Before early submission show:
- Answered count.
- Unanswered count.
- Marked-for-review count.

Allow submission after confirmation even with unanswered questions.

After submission:
- Lock answers.
- Reject further saves.
- Process final submission only once.

## Reliability

Handle:
- Browser refresh.
- Network failure.
- Logout and re-login.
- Device switching.
- Multiple tabs.
- Simultaneous submissions.
- Server restart.
- Deadline during connection loss.

---

# 7. MODULE 05 — EVALUATION & ANALYTICS

## Evaluation rules

| Question type | Evaluation |
|---|---|
| Single MCQ | Exact match |
| Multiple MCQ | All-or-nothing exact set match |
| True/False | Exact match |

Multiple MCQ:
- All correct selected: full marks.
- Missing correct option: zero.
- Extra incorrect option: zero.
- Partial marks are not supported in MVP.

Wrong answers receive configured negative marking.

Unanswered questions receive zero.

## Score formula

Raw score = Sum(correct marks) − Sum(wrong-answer penalties)

Displayed score = max(0, raw score)

Keep raw and displayed scores separately.

## Evaluation integrity

- Server-side evaluation.
- Frozen question and answer-key snapshots.
- Deterministic scoring.
- Idempotent evaluation.
- One current result per finalized attempt.
- Preserve historical result versions.
- Not Attempted is not equivalent to zero marks.

## Analytics

MVP includes:

### Overall assessment report
- Total eligible students.
- Started.
- Submitted.
- Not attempted.
- Average.
- Highest.
- Lowest.
- Pass percentage.
- Score distribution.

### Student-wise report
- Student name.
- Score.
- Percentage.
- Pass/fail.
- Attempt status.
- Submission timestamp.
- Time taken.

Support searching, sorting, filtering, and individual submission inspection.

Question-wise and topic-wise analytics are deferred.

## Answer review

Faculty controls whether students can review answers.

Possible review data:
- Selected answers.
- Correct answers.
- Marks awarded.
- Explanations.

Correct answers must remain hidden until permitted release.

## Result release

Faculty manually releases results.

Closing an assessment does not automatically release results.

## Re-evaluation

1. Faculty identifies incorrect answer key.
2. Faculty corrects it with a reason.
3. System identifies affected attempts.
4. System recalculates results.
5. Previous results are preserved.
6. Faculty reviews revised results.
7. Faculty releases revised results.

## Exports

Support:
- XLSX.
- CSV.

Respect faculty ownership and access permissions.

---

# 8. MODULE 06 — PLATFORM ADMINISTRATION

## Confirmed decisions

| Area | Decision |
|---|---|
| Admin roles | One Super Admin role |
| Faculty registration | Self-registration with admin approval |
| Student registration | Self-registration with email verification |
| Suspension | Block new logins and preserve records |
| Audit logs | Administrative actions only |

## Super Admin dashboard

Display:
- Total users.
- Active faculty.
- Pending faculty approvals.
- Active students.
- Total assessments.
- Total submissions.
- Recent administrative activity.
- Basic platform health.

## User management

Super Admin can:
- Search users.
- View accounts.
- Approve/reject faculty.
- Activate/suspend accounts.
- Manage roles with safeguards.

## Faculty management

- View faculty accounts.
- View basic assessment ownership.
- Suspend/reactivate.
- Transfer assessment ownership.

## Student management

- View and search student accounts.
- Activate/suspend.
- View basic participation information.

Do not provide unrestricted access to answers or scores.

## Administrative audit logs

Record only administrative actions.

Each log should include:
- Actor/admin ID.
- Action type.
- Target entity.
- Entity ID.
- Timestamp.
- Before/after metadata where appropriate.
- Reason where applicable.

Examples:
- Faculty approval/rejection.
- Account suspension/reactivation.
- Role changes.
- Ownership transfer.
- Administrative account changes.

Never log passwords, verification tokens, or sensitive answer contents.

Audit records should be append-only through normal application operations.

## Safeguards

- Last Super Admin cannot be deleted, suspended, or demoted.
- Prevent privilege escalation.
- Preserve historical data on suspension.
- Transfer ownership without destroying assessment history.
- Prefer deactivation/anonymization to hard deletion of records linked to attempts/results.

---

# 9. EDGE-CASE POLICIES

Recommended implementation defaults:

1. Suspension immediately blocks new logins and revokes existing sessions on their next authenticated request.
2. Faculty rejection preserves the account record and permits controlled reapplication.
3. Faculty departure results in suspension and ownership transfer where needed.
4. Student deletion should deactivate or anonymize records linked to historical assessments.
5. Concurrent answer updates use optimistic locking/version checks.
6. Early closure stops new attempts but allows existing attempts to finish under their original deadlines unless explicitly terminated.
7. Network loss at deadline uses the last successfully saved responses.
8. Revised results retain previous versions and require controlled release.
9. Import failures must be visible row by row.
10. Duplicate accounts must not be merged automatically.
11. Administrative academic access is not granted by default.

---

# 10. TECHNICAL ARCHITECTURE

## Architecture

Browser → Spring Security → Spring MVC Controllers → Service Layer → Spring Data JPA → PostgreSQL

Use Thymeleaf for server-rendered pages and small JSON endpoints for dynamic operations such as autosave.

Do not rewrite into React without a strong technical reason.

## Technology stack

| Layer | Technology |
|---|---|
| Language | Java 17 |
| Backend | Spring Boot 3 |
| Web | Spring MVC |
| Frontend | Thymeleaf, HTML, CSS, JavaScript |
| Security | Spring Security |
| ORM | Spring Data JPA / Hibernate |
| Database | PostgreSQL for production |
| Local/testing | H2 where appropriate |
| Build | Maven |
| XLSX | Apache POI |
| CSV | Apache Commons CSV |
| Deployment | Docker + Render |
| Version control | Git + GitHub |

Use persistent production database storage. Do not rely on in-memory database state or ephemeral deployment storage for assessment records.

## Suggested package structure

com.quizeria
- config
- security
- auth
- user
- faculty
- student
- subject
- topic
- question
- questionimport
- assessment
- attempt
- evaluation
- analytics
- admin
- audit
- notification
- common

Keep business logic in services.

---

# 11. PROPOSED DATABASE DESIGN

This is a target logical design, not a statement about the current database.

## Identity

users:
- id
- name
- email
- password_hash
- role
- account_status
- email_verified
- created_at
- updated_at

faculty_profiles:
- id
- user_id
- profile information
- approval_status
- reviewed_by
- reviewed_at

email_verification_tokens:
- id
- user_id
- token_hash
- expires_at
- used_at

password_reset_tokens:
- id
- user_id
- token_hash
- expires_at
- used_at

## Question bank

subjects:
- id
- name
- faculty_id
- created_at

topics:
- id
- subject_id
- name
- created_at

questions:
- id
- topic_id
- question_type
- question_text
- marks
- explanation
- status
- created_at
- updated_at

question_options:
- id
- question_id
- option_text
- is_correct
- option_order

question_import_batches:
- id
- faculty_id
- file_name
- total_rows
- valid_rows
- invalid_rows
- import_status
- created_at

question_import_rows:
- id
- batch_id
- row_number
- parsed_data
- validation_status
- error_details

## Assessments

assessments:
- id
- faculty_id
- title
- description
- subject_id
- duration_minutes
- total_marks
- passing_marks
- negative_marking_enabled
- negative_mark_value
- access_mode
- selection_mode
- randomization_settings
- start_at
- end_at
- lifecycle_status
- results_released_at
- created_at
- updated_at

assessment_questions:
- id
- assessment_id
- source_question_id
- question_text_snapshot
- question_type_snapshot
- marks_snapshot
- explanation_snapshot
- question_order

assessment_question_options:
- id
- assessment_question_id
- option_text_snapshot
- is_correct_snapshot
- option_order

assessment_student_access:
- id
- assessment_id
- student_id
- access_status

## Attempts

attempts:
- id
- assessment_id
- student_id
- started_at
- deadline_at
- submitted_at
- attempt_status
- version
- created_at

attempt_questions:
- id
- attempt_id
- assessment_question_id
- assigned_order

responses:
- id
- attempt_id
- assessment_question_id
- selected_answer_data
- is_marked_for_review
- saved_at
- version

## Results

results:
- id
- attempt_id
- raw_score
- final_score
- percentage
- pass_status
- evaluated_at
- result_version

result_history:
- id
- result_id
- previous_score
- revised_score
- revision_reason
- revised_by
- revised_at

## Administration

admin_audit_logs:
- id
- actor_user_id
- action_type
- entity_type
- entity_id
- before_metadata
- after_metadata
- reason
- created_at

## Key relationships

- Faculty owns subjects.
- Subject contains topics.
- Topic contains questions.
- Question contains options.
- Faculty creates assessments.
- Assessment contains frozen question snapshots.
- Student has at most one attempt per assessment.
- Attempt contains assigned questions and responses.
- Finalized attempt produces a result.
- Result history preserves revisions.
- Administrative actions create audit logs.

Use database constraints and transactions for critical rules.

---

# 12. PROPOSED API DESIGN

These are proposed routes. Audit existing routes before creating or changing them.

Authentication:
- POST /auth/register/student
- POST /auth/register/faculty
- POST /auth/verify-email
- POST /auth/login
- POST /auth/logout
- POST /auth/forgot-password
- POST /auth/reset-password

Faculty administration:
- GET /admin/faculty/pending
- POST /admin/faculty/{id}/approve
- POST /admin/faculty/{id}/reject
- POST /admin/users/{id}/suspend
- POST /admin/users/{id}/activate

Question bank:
- GET /api/subjects
- POST /api/subjects
- POST /api/subjects/{id}/topics
- GET /api/topics/{id}/questions
- POST /api/questions
- PUT /api/questions/{id}
- DELETE /api/questions/{id}

Import:
- POST /api/questions/import/preview
- POST /api/questions/import/confirm
- GET /api/questions/import/{batchId}

Assessments:
- POST /api/assessments
- GET /api/assessments
- GET /api/assessments/{id}
- PUT /api/assessments/{id}
- POST /api/assessments/{id}/publish
- POST /api/assessments/{id}/close
- POST /api/assessments/{id}/release-results

Attempts:
- POST /api/assessments/join
- POST /api/assessments/{id}/start
- GET /api/attempts/{id}
- PUT /api/attempts/{id}/responses/{questionId}
- POST /api/attempts/{id}/submit
- GET /api/attempts/{id}/status

Evaluation and analytics:
- GET /api/assessments/{id}/results
- GET /api/assessments/{id}/analytics
- GET /api/assessments/{id}/results/export
- POST /api/assessments/{id}/reevaluate

All endpoints require appropriate authentication, authorization, ownership validation, and lifecycle checks.

---

# 13. SECURITY AND QUALITY

Security:
- Secure password hashing.
- Backend role and ownership checks.
- Correct answers hidden before permitted release.
- CSRF protection where applicable.
- File upload validation.
- Rate limiting.
- Environment-based secrets.
- Safe error messages.

Data integrity:
- Transactional submission.
- Unique attempt constraint.
- Optimistic locking for concurrent writes.
- Frozen assessment snapshots.
- Historical result preservation.
- Idempotent submission and evaluation.

Reliability:
- Persistent active attempts.
- Server-side deadlines.
- Safe autosave retries.
- Cross-device recovery.
- Database backup strategy.

Testing:
- Authentication and verification.
- Faculty approval.
- Authorization and ownership.
- Question creation/import.
- Assessment publishing.
- Randomization persistence.
- One-attempt enforcement.
- Deadline handling.
- Autosave and recovery.
- Concurrent updates.
- Duplicate submission prevention.
- Scoring and negative marking.
- Result release.
- Re-evaluation.
- Export permissions.
- Audit logs.

---

# 14. MVP SCOPE

## Included

- Student registration and email verification.
- Faculty registration and approval.
- One Super Admin.
- Role-based authentication.
- Subject/topic management.
- Manual question editor.
- Excel and CSV imports.
- Three question types.
- Reusable question bank.
- Manual and random question selection.
- Assessment creation and publishing.
- Quiz code and shareable link.
- Open and restricted access.
- Timed assessments.
- One attempt per student.
- Immediate autosave.
- Cross-device recovery.
- Free navigation and review marking.
- Tab-switch/fullscreen warnings.
- Automated evaluation.
- Negative marking.
- Manual result release.
- Student-wise and overall analytics.
- Excel and CSV exports.
- Administrative user management.
- Administrative audit logs.

## Deferred

- AI question generation.
- Question-wise/topic-wise analytics.
- Predictive analytics.
- Full LMS features.
- Billing/subscriptions.
- Multiple admin levels.
- Institution-level multi-tenancy.
- Advanced remote proctoring.
- Native mobile applications.
- Partial marking for multiple MCQs.

---

# 15. IMPLEMENTATION ROADMAP

Phase 0 — Existing codebase audit:
Inspect architecture, functionality, database, security, deployment, and identify gaps.

Phase 1 — Platform foundation:
Authentication, accounts, email verification, faculty approval, authorization, admin dashboard.

Phase 2 — Question bank:
Subjects, topics, manual editor, import, validation, search, archive.

Phase 3 — Assessment creation:
Configuration, question selection, snapshots, access, scheduling, publishing.

Phase 4 — Student assessment:
Dashboard, join, attempts, timer, autosave, recovery, submission.

Phase 5 — Evaluation:
Scoring, negative marking, results, analytics, release, exports, re-evaluation.

Phase 6 — Hardening:
Security, tests, responsive design, database backups, Docker, deployment.

---

# 16. ACCEPTANCE CRITERIA

The MVP is complete only when:

1. Faculty can register and be approved.
2. Faculty can create subjects and topics.
3. Faculty can manually create and bulk import questions.
4. Faculty can publish assessments.
5. Students can register and verify email.
6. Students can join assessments.
7. One-attempt rules are enforced.
8. Answers autosave.
9. Students can recover attempts across devices.
10. Timers and deadlines are enforced by the backend.
11. Submissions are finalized reliably.
12. Scoring is correct for all question types.
13. Negative marking works.
14. Faculty can review analytics.
15. Faculty can release results.
16. Students can access permitted results.
17. Reports can be exported.
18. Admin can manage accounts.
19. Administrative actions are logged.
20. Security and edge-case tests pass.

---

# 17. RESUME POSITIONING

Potential resume bullets after implementation and verification:

- Engineered a role-based quiz and assessment management platform using Java, Spring Boot, Spring Security, Thymeleaf, and relational database technologies.
- Implemented reusable question banks, bulk Excel/CSV imports, configurable assessments, and randomized question assignment.
- Built reliable timed assessment workflows with server-side timing, immediate autosave, cross-device recovery, and transactional submission handling.
- Developed automated evaluation, negative marking, result management, and student-wise performance analytics.
- Designed relational data models and secure backend workflows to preserve assessment snapshots, submission integrity, and historical results.

Only claim functionality that has actually been implemented and tested.

---

# FINAL PRODUCT PRINCIPLE

Quizeria should be a reliable assessment platform first.

Its strongest engineering value lies in:
1. Secure role-based workflows.
2. Reusable question bank and validated imports.
3. Immutable assessment snapshots.
4. Reliable timed attempts with autosave and recovery.
5. Deterministic evaluation and result versioning.

Preserve existing working functionality. Audit first. Plan second. Implement incrementally.