package com.quizeria.admin;

import com.quizeria.assessment.Assessment;
import com.quizeria.assessment.AssessmentRepository;
import com.quizeria.attempt.Attempt;
import com.quizeria.attempt.AttemptRepository;
import com.quizeria.attempt.AttemptStatus;
import com.quizeria.audit.AdminAuditLog;
import com.quizeria.audit.AdminAuditLogRepository;
import com.quizeria.audit.AuditService;
import com.quizeria.notification.EmailService;
import com.quizeria.user.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class SuperAdminService {

    private final UserRepository userRepository;
    private final FacultyProfileRepository facultyProfileRepository;
    private final AssessmentRepository assessmentRepository;
    private final AttemptRepository attemptRepository;
    private final AdminAuditLogRepository auditLogRepository;
    private final AuditService auditService;
    private final EmailService emailService;

    public SuperAdminService(UserRepository userRepository,
                             FacultyProfileRepository facultyProfileRepository,
                             AssessmentRepository assessmentRepository,
                             AttemptRepository attemptRepository,
                             AdminAuditLogRepository auditLogRepository,
                             AuditService auditService,
                             EmailService emailService) {
        this.userRepository = userRepository;
        this.facultyProfileRepository = facultyProfileRepository;
        this.assessmentRepository = assessmentRepository;
        this.attemptRepository = attemptRepository;
        this.auditLogRepository = auditLogRepository;
        this.auditService = auditService;
        this.emailService = emailService;
    }

    public record DashboardStats(
            long totalUsers,
            long activeFaculty,
            long pendingFacultyApprovals,
            long activeStudents,
            long totalAssessments,
            long totalSubmissions
    ) {}

    public record PlatformHealthDto(
            String status,
            String database,
            long auditLogCount,
            LocalDateTime checkedAt
    ) {}

    public record UserAccountDetailDto(
            User user,
            FacultyProfile facultyProfile,
            List<Assessment> ownedAssessments,
            long attemptsStarted,
            long attemptsSubmitted,
            LocalDateTime lastActivityAt
    ) {}

    @Transactional(readOnly = true)
    public DashboardStats getDashboardStats() {
        return new DashboardStats(
                userRepository.count(),
                userRepository.countByRoleAndAccountStatus(Role.FACULTY, AccountStatus.ACTIVE),
                userRepository.countByRoleAndAccountStatus(Role.FACULTY, AccountStatus.PENDING_APPROVAL),
                userRepository.countByRoleAndAccountStatus(Role.STUDENT, AccountStatus.ACTIVE),
                assessmentRepository.count(),
                attemptRepository.countByAttemptStatusIn(List.of(AttemptStatus.SUBMITTED, AttemptStatus.AUTO_SUBMITTED))
        );
    }

    @Transactional(readOnly = true)
    public List<User> searchUsers(Role role, AccountStatus status, String query) {
        String normalizedQuery = (query == null || query.isBlank()) ? null : query.trim();
        return userRepository.searchUsers(role, status, normalizedQuery);
    }

    @Transactional(readOnly = true)
    public List<FacultyProfile> getPendingFacultyApprovals() {
        return facultyProfileRepository.findByApprovalStatusWithUser(ApprovalStatus.PENDING);
    }

    @Transactional(readOnly = true)
    public List<FacultyProfile> getAllFacultyProfiles() {
        return facultyProfileRepository.findAllWithUser();
    }

    @Transactional(readOnly = true)
    public List<AdminAuditLog> getRecentAuditLogs(int limit) {
        return auditService.findRecent(limit);
    }

    @Transactional(readOnly = true)
    public PlatformHealthDto getPlatformHealth() {
        long auditCount = auditLogRepository.count();
        return new PlatformHealthDto("UP", "CONNECTED", auditCount, LocalDateTime.now());
    }

    @Transactional(readOnly = true)
    public UserAccountDetailDto getUserAccountDetail(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found."));
        FacultyProfile profile = facultyProfileRepository.findByUserId(userId).orElse(null);
        List<Assessment> ownedAssessments = user.getRole() == Role.FACULTY
                ? assessmentRepository.findByFacultyIdWithSubject(userId)
                : List.of();

        long started = 0L;
        long submitted = 0L;
        LocalDateTime lastActivity = null;
        if (user.getRole() == Role.STUDENT) {
            List<Attempt> attempts = attemptRepository.findByStudentIdWithAssessment(userId);
            started = attempts.size();
            submitted = attempts.stream().filter(Attempt::isFinalized).count();
            lastActivity = attempts.stream()
                    .map(a -> a.getSubmittedAt() != null ? a.getSubmittedAt() : a.getStartedAt())
                    .max(LocalDateTime::compareTo)
                    .orElse(null);
        }
        return new UserAccountDetailDto(user, profile, ownedAssessments, started, submitted, lastActivity);
    }

    @Transactional(readOnly = true)
    public List<Assessment> listAllAssessmentsForAdmin() {
        return assessmentRepository.findAllWithDetails();
    }

    @Transactional(readOnly = true)
    public List<User> listActiveFaculty() {
        return userRepository.searchUsers(Role.FACULTY, AccountStatus.ACTIVE, null);
    }

    @Transactional
    public void approveFaculty(Long facultyUserId, Long actorUserId) {
        User actor = requireSuperAdmin(actorUserId);
        User faculty = userRepository.findById(facultyUserId)
                .orElseThrow(() -> new IllegalArgumentException("Faculty user not found."));
        if (faculty.getRole() != Role.FACULTY) {
            throw new IllegalArgumentException("Target user is not a faculty account.");
        }

        FacultyProfile profile = facultyProfileRepository.findByUserId(facultyUserId)
                .orElseThrow(() -> new IllegalArgumentException("Faculty profile not found."));

        String before = "accountStatus=" + faculty.getAccountStatus() + ",approvalStatus=" + profile.getApprovalStatus();
        faculty.setAccountStatus(AccountStatus.ACTIVE);
        userRepository.save(faculty);

        profile.setApprovalStatus(ApprovalStatus.APPROVED);
        profile.setRejectionReason(null);
        profile.setReviewedBy(actor);
        profile.setReviewedAt(LocalDateTime.now());
        facultyProfileRepository.save(profile);

        String after = "accountStatus=" + faculty.getAccountStatus() + ",approvalStatus=" + profile.getApprovalStatus();
        auditService.log(actor, "FACULTY_APPROVE", "USER", faculty.getId(), before, after, null);
        emailService.sendFacultyStatusEmail(faculty.getEmail(), faculty.getName(), true, null);
    }

    @Transactional
    public void rejectFaculty(Long facultyUserId, Long actorUserId, String reason) {
        User actor = requireSuperAdmin(actorUserId);
        User faculty = userRepository.findById(facultyUserId)
                .orElseThrow(() -> new IllegalArgumentException("Faculty user not found."));
        if (faculty.getRole() != Role.FACULTY) {
            throw new IllegalArgumentException("Target user is not a faculty account.");
        }

        FacultyProfile profile = facultyProfileRepository.findByUserId(facultyUserId)
                .orElseThrow(() -> new IllegalArgumentException("Faculty profile not found."));

        String cleanReason = (reason != null && !reason.isBlank()) ? reason.trim() : "Application rejected by Super Admin";
        String before = "accountStatus=" + faculty.getAccountStatus() + ",approvalStatus=" + profile.getApprovalStatus();

        faculty.setAccountStatus(AccountStatus.REJECTED);
        userRepository.save(faculty);

        profile.setApprovalStatus(ApprovalStatus.REJECTED);
        profile.setRejectionReason(cleanReason);
        profile.setReviewedBy(actor);
        profile.setReviewedAt(LocalDateTime.now());
        facultyProfileRepository.save(profile);

        String after = "accountStatus=" + faculty.getAccountStatus() + ",approvalStatus=" + profile.getApprovalStatus();
        auditService.log(actor, "FACULTY_REJECT", "USER", faculty.getId(), before, after, cleanReason);
        emailService.sendFacultyStatusEmail(faculty.getEmail(), faculty.getName(), false, cleanReason);
    }

    @Transactional
    public void suspendUser(Long targetUserId, Long actorUserId, String reason) {
        User actor = requireSuperAdmin(actorUserId);
        User target = userRepository.findById(targetUserId)
                .orElseThrow(() -> new IllegalArgumentException("User not found."));

        if (target.getId().equals(actor.getId())) {
            throw new IllegalStateException("You cannot suspend your own Super Admin account.");
        }
        if (target.getRole() == Role.SUPER_ADMIN && target.getAccountStatus() == AccountStatus.ACTIVE) {
            long activeSuperAdmins = userRepository.countByRoleAndAccountStatus(Role.SUPER_ADMIN, AccountStatus.ACTIVE);
            if (activeSuperAdmins <= 1) {
                throw new IllegalStateException("Cannot suspend the last active Super Admin.");
            }
        }

        String before = "accountStatus=" + target.getAccountStatus();
        target.setAccountStatus(AccountStatus.SUSPENDED);
        userRepository.save(target);
        String after = "accountStatus=" + target.getAccountStatus();

        auditService.log(actor, "USER_SUSPEND", "USER", target.getId(), before, after,
                reason != null ? reason.trim() : null);
    }

    @Transactional
    public void activateUser(Long targetUserId, Long actorUserId) {
        User actor = requireSuperAdmin(actorUserId);
        User target = userRepository.findById(targetUserId)
                .orElseThrow(() -> new IllegalArgumentException("User not found."));

        String before = "accountStatus=" + target.getAccountStatus();
        target.setAccountStatus(AccountStatus.ACTIVE);
        if (target.getRole() == Role.STUDENT) {
            target.setEmailVerified(true);
        }
        userRepository.save(target);
        String after = "accountStatus=" + target.getAccountStatus();

        auditService.log(actor, "USER_ACTIVATE", "USER", target.getId(), before, after, null);
    }

    @Transactional
    public void changeUserRole(Long targetUserId, Role newRole, Long actorUserId, String reason) {
        User actor = requireSuperAdmin(actorUserId);
        User target = userRepository.findById(targetUserId)
                .orElseThrow(() -> new IllegalArgumentException("User not found."));

        if (target.getRole() == Role.SUPER_ADMIN && newRole != Role.SUPER_ADMIN) {
            long activeSuperAdmins = userRepository.countByRoleAndAccountStatus(Role.SUPER_ADMIN, AccountStatus.ACTIVE);
            if (activeSuperAdmins <= 1) {
                throw new IllegalStateException("Cannot demote the last active Super Admin.");
            }
        }

        String before = "role=" + target.getRole();
        target.setRole(newRole);
        userRepository.save(target);
        String after = "role=" + target.getRole();

        auditService.log(actor, "USER_ROLE_CHANGE", "USER", target.getId(), before, after,
                reason != null ? reason.trim() : null);
    }

    @Transactional
    public void deactivateAndAnonymizeUser(Long targetUserId, Long actorUserId, String reason) {
        User actor = requireSuperAdmin(actorUserId);
        User target = userRepository.findById(targetUserId)
                .orElseThrow(() -> new IllegalArgumentException("User not found."));

        if (target.getId().equals(actor.getId())) {
            throw new IllegalStateException("You cannot deactivate your own Super Admin account.");
        }
        if (target.getRole() == Role.SUPER_ADMIN && target.getAccountStatus() == AccountStatus.ACTIVE) {
            long activeSuperAdmins = userRepository.countByRoleAndAccountStatus(Role.SUPER_ADMIN, AccountStatus.ACTIVE);
            if (activeSuperAdmins <= 1) {
                throw new IllegalStateException("Cannot deactivate the last active Super Admin.");
            }
        }

        String before = "accountStatus=" + target.getAccountStatus() + ",email=" + target.getEmail();
        target.setName("Deleted User #" + target.getId());
        target.setEmail("deleted-" + target.getId() + "@anonymized.local");
        target.setEmailVerified(false);
        target.setAccountStatus(AccountStatus.SUSPENDED);
        userRepository.save(target);
        String after = "accountStatus=" + target.getAccountStatus() + ",email=" + target.getEmail();

        auditService.log(actor, "USER_DEACTIVATE_ANONYMIZE", "USER", target.getId(), before, after,
                reason != null && !reason.isBlank() ? reason.trim() : "Account deactivated and anonymized");
    }

    @Transactional
    public void transferAssessmentOwnership(Long assessmentId, Long newFacultyUserId, Long actorUserId, String reason) {
        User actor = requireSuperAdmin(actorUserId);
        Assessment assessment = assessmentRepository.findByIdWithDetails(assessmentId)
                .orElseThrow(() -> new IllegalArgumentException("Assessment not found."));
        User newOwner = userRepository.findById(newFacultyUserId)
                .orElseThrow(() -> new IllegalArgumentException("Target faculty user not found."));
        if (newOwner.getRole() != Role.FACULTY || newOwner.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new IllegalArgumentException("Target owner must be an ACTIVE faculty account.");
        }

        String before = "facultyId=" + assessment.getFaculty().getId() + ",email=" + assessment.getFaculty().getEmail();
        assessment.setFaculty(newOwner);
        assessmentRepository.save(assessment);
        String after = "facultyId=" + newOwner.getId() + ",email=" + newOwner.getEmail();

        auditService.log(actor, "ASSESSMENT_OWNERSHIP_TRANSFER", "ASSESSMENT", assessment.getId(),
                before, after, reason != null ? reason.trim() : null);
    }

    private User requireSuperAdmin(Long actorUserId) {
        User actor = userRepository.findById(actorUserId)
                .orElseThrow(() -> new IllegalStateException("Authenticated admin user not found."));
        if (actor.getRole() != Role.SUPER_ADMIN || actor.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new SecurityException("Super Admin privileges required.");
        }
        return actor;
    }
}
