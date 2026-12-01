package com.quizeria.attempt;

import com.quizeria.assessment.*;
import com.quizeria.user.User;
import com.quizeria.user.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class AttemptService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final AttemptRepository attemptRepository;
    private final AttemptQuestionRepository attemptQuestionRepository;
    private final ResponseRepository responseRepository;
    private final AttemptProctorEventRepository proctorEventRepository;
    private final AssessmentRepository assessmentRepository;
    private final AssessmentQuestionRepository assessmentQuestionRepository;
    private final AssessmentStudentAccessRepository accessRepository;
    private final AssessmentService assessmentService;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;

    public AttemptService(AttemptRepository attemptRepository,
                          AttemptQuestionRepository attemptQuestionRepository,
                          ResponseRepository responseRepository,
                          AttemptProctorEventRepository proctorEventRepository,
                          AssessmentRepository assessmentRepository,
                          AssessmentQuestionRepository assessmentQuestionRepository,
                          AssessmentStudentAccessRepository accessRepository,
                          AssessmentService assessmentService,
                          UserRepository userRepository,
                          ApplicationEventPublisher eventPublisher) {
        this.attemptRepository = attemptRepository;
        this.attemptQuestionRepository = attemptQuestionRepository;
        this.responseRepository = responseRepository;
        this.proctorEventRepository = proctorEventRepository;
        this.assessmentRepository = assessmentRepository;
        this.assessmentQuestionRepository = assessmentQuestionRepository;
        this.accessRepository = accessRepository;
        this.assessmentService = assessmentService;
        this.userRepository = userRepository;
        this.eventPublisher = eventPublisher;
    }

    public record StudentAssessmentItem(
            Assessment assessment,
            AssessmentLifecycleStatus effectiveStatus,
            Attempt attempt
    ) {}

    @Transactional(readOnly = true)
    public List<StudentAssessmentItem> getStudentAssessments(Long studentId) {
        List<Assessment> published = assessmentRepository.findByLifecycleStatusInWithDetails(List.of(
                AssessmentLifecycleStatus.SCHEDULED,
                AssessmentLifecycleStatus.LIVE,
                AssessmentLifecycleStatus.CLOSED
        ));
        Map<Long, Attempt> attemptsByAssessment = attemptRepository.findByStudentIdWithAssessment(studentId).stream()
                .collect(Collectors.toMap(a -> a.getAssessment().getId(), a -> a));

        LocalDateTime now = LocalDateTime.now();
        List<StudentAssessmentItem> result = new ArrayList<>();
        for (Assessment a : published) {
            Attempt att = attemptsByAssessment.get(a.getId());
            if (a.getAccessMode() == AccessMode.RESTRICTED && att == null) {
                boolean approved = accessRepository.findByAssessmentIdAndStudentId(a.getId(), studentId)
                        .map(acc -> acc.getAccessStatus() == StudentAccessStatus.APPROVED)
                        .orElse(false);
                if (!approved) {
                    continue;
                }
            }
            result.add(new StudentAssessmentItem(a, assessmentService.resolveEffectiveStatus(a, now), att));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public Assessment findEligibleByCode(String quizCode, Long studentId) {
        if (quizCode == null || quizCode.isBlank()) {
            throw new IllegalArgumentException("Quiz code is required.");
        }
        Assessment assessment = assessmentRepository.findByQuizCodeIgnoreCaseWithDetails(quizCode.trim())
                .orElseThrow(() -> new IllegalArgumentException("Invalid quiz code."));
        validateEligibilityForViewing(assessment, studentId);
        return assessment;
    }

    @Transactional(readOnly = true)
    public Assessment findEligibleById(Long assessmentId, Long studentId) {
        Assessment assessment = assessmentRepository.findByIdWithDetails(assessmentId)
                .orElseThrow(() -> new IllegalArgumentException("Assessment not found."));
        validateEligibilityForViewing(assessment, studentId);
        return assessment;
    }

    @Transactional
    public Attempt startOrResumeAttempt(Long assessmentId, Long studentId) {
        Optional<Attempt> existingOpt = attemptRepository.findByAssessmentIdAndStudentId(assessmentId, studentId);
        LocalDateTime now = LocalDateTime.now();

        if (existingOpt.isPresent()) {
            Attempt existing = existingOpt.get();
            if (existing.getAttemptStatus() == AttemptStatus.IN_PROGRESS && !now.isBefore(existing.getDeadlineAt())) {
                return finalizeInternal(existing, AttemptStatus.AUTO_SUBMITTED, existing.getDeadlineAt());
            }
            return existing;
        }

        Assessment assessment = assessmentRepository.findByIdWithDetails(assessmentId)
                .orElseThrow(() -> new IllegalArgumentException("Assessment not found."));
        validateEligibilityForViewing(assessment, studentId);

        AssessmentLifecycleStatus effective = assessmentService.resolveEffectiveStatus(assessment, now);
        if (effective != AssessmentLifecycleStatus.LIVE) {
            throw new IllegalStateException("This assessment is not currently live (" + effective + ").");
        }
        if (assessment.getEndAt() != null && !now.isBefore(assessment.getEndAt())) {
            throw new IllegalStateException("Assessment closing time has passed. Late joining is not allowed.");
        }

        User student = userRepository.findById(studentId)
                .orElseThrow(() -> new IllegalArgumentException("Student not found."));

        LocalDateTime durationEnd = now.plusMinutes(assessment.getDurationMinutes());
        LocalDateTime deadline = (assessment.getEndAt() != null && durationEnd.isAfter(assessment.getEndAt()))
                ? assessment.getEndAt()
                : durationEnd;

        Attempt attempt = new Attempt();
        attempt.setAssessment(assessment);
        attempt.setStudent(student);
        attempt.setStartedAt(now);
        attempt.setDeadlineAt(deadline);
        attempt.setAttemptStatus(AttemptStatus.IN_PROGRESS);
        Attempt savedAttempt = attemptRepository.save(attempt);

        assignQuestionsOnce(savedAttempt, assessment);
        return savedAttempt;
    }

    @Transactional
    public Attempt getOwnedAttemptAndSyncExpiry(Long attemptId, Long studentId) {
        Attempt attempt = attemptRepository.findByIdAndStudentIdWithDetails(attemptId, studentId)
                .orElseThrow(() -> new IllegalArgumentException("Attempt not found or access denied."));
        LocalDateTime now = LocalDateTime.now();
        if (attempt.getAttemptStatus() == AttemptStatus.IN_PROGRESS && !now.isBefore(attempt.getDeadlineAt())) {
            return finalizeInternal(attempt, AttemptStatus.AUTO_SUBMITTED, attempt.getDeadlineAt());
        }
        return attempt;
    }

    @Transactional(readOnly = true)
    public List<AttemptQuestion> getAssignedQuestions(Long attemptId) {
        return attemptQuestionRepository.findByAttemptIdWithQuestionsAndOptions(attemptId);
    }

    @Transactional(readOnly = true)
    public Map<Long, Response> getResponsesByQuestionId(Long attemptId) {
        return responseRepository.findByAttemptId(attemptId).stream()
                .collect(Collectors.toMap(r -> r.getAssessmentQuestion().getId(), r -> r));
    }

    @Transactional
    public SaveResponseResult saveResponse(Long attemptId,
                                             Long assessmentQuestionId,
                                             Long studentId,
                                             SaveResponseRequest req) {
        Attempt attempt = attemptRepository.findByIdAndStudentIdWithDetails(attemptId, studentId)
                .orElseThrow(() -> new IllegalArgumentException("Attempt not found or access denied."));

        if (attempt.isFinalized()) {
            throw new AttemptConflictException("Attempt is already finalized. Answers are locked.");
        }

        LocalDateTime now = LocalDateTime.now();
        if (!now.isBefore(attempt.getDeadlineAt())) {
            finalizeInternal(attempt, AttemptStatus.AUTO_SUBMITTED, attempt.getDeadlineAt());
            throw new AttemptConflictException("Attempt deadline has expired. Your saved answers have been submitted.");
        }

        AttemptQuestion aq = attemptQuestionRepository.findByAttemptIdAndAssessmentQuestionId(attemptId, assessmentQuestionId)
                .orElseThrow(() -> new IllegalArgumentException("Question is not assigned to this attempt."));

        AssessmentQuestion question = aq.getAssessmentQuestion();
        Set<Long> validOptionIds = question.getOptions().stream()
                .map(AssessmentQuestionOption::getId)
                .collect(Collectors.toSet());

        List<Long> selectedIds = req.getSelectedOptionIds() != null ? req.getSelectedOptionIds() : List.of();
        for (Long optId : selectedIds) {
            if (!validOptionIds.contains(optId)) {
                throw new IllegalArgumentException("Invalid option ID for this question.");
            }
        }

        Response response = responseRepository.findByAttemptIdAndAssessmentQuestionId(attemptId, assessmentQuestionId)
                .orElseGet(() -> {
                    Response r = new Response();
                    r.setAttempt(attempt);
                    r.setAssessmentQuestion(question);
                    r.setSavedAt(now);
                    return r;
                });

        if (req.getExpectedVersion() != null && response.getId() != null
                && !req.getExpectedVersion().equals(response.getVersion())) {
            throw new AttemptConflictException("Stale response version. Please refresh to load your latest saved answers.");
        }

        String serialized = selectedIds.stream()
                .distinct()
                .sorted()
                .map(String::valueOf)
                .collect(Collectors.joining(","));

        response.setSelectedAnswerData(serialized.isEmpty() ? null : serialized);
        response.setMarkedForReview(req.isMarkedForReview());
        response.setSavedAt(now);

        Response saved = responseRepository.saveAndFlush(response);
        long remainingSeconds = Math.max(0, Duration.between(now, attempt.getDeadlineAt()).getSeconds());
        return new SaveResponseResult(assessmentQuestionId, saved.getVersion(), saved.getSavedAt(), remainingSeconds);
    }

    @Transactional
    public Attempt submitAttempt(Long attemptId, Long studentId) {
        Attempt attempt = attemptRepository.findByIdAndStudentIdWithDetails(attemptId, studentId)
                .orElseThrow(() -> new IllegalArgumentException("Attempt not found or access denied."));

        if (attempt.isFinalized()) {
            return attempt; // Idempotent
        }

        LocalDateTime now = LocalDateTime.now();
        boolean expired = !now.isBefore(attempt.getDeadlineAt());
        AttemptStatus status = expired ? AttemptStatus.AUTO_SUBMITTED : AttemptStatus.SUBMITTED;
        LocalDateTime submittedAt = expired ? attempt.getDeadlineAt() : now;
        return finalizeInternal(attempt, status, submittedAt);
    }

    @Transactional
    public AttemptStatusResponse getStatus(Long attemptId, Long studentId) {
        Attempt attempt = getOwnedAttemptAndSyncExpiry(attemptId, studentId);
        long remaining = attempt.isFinalized()
                ? 0
                : Math.max(0, Duration.between(LocalDateTime.now(), attempt.getDeadlineAt()).getSeconds());
        return new AttemptStatusResponse(attempt.getAttemptStatus().name(), remaining, attempt.isFinalized());
    }

    @Transactional
    public void logProctorEvent(Long attemptId, Long studentId, String eventType, String details) {
        Attempt attempt = attemptRepository.findByIdAndStudentIdWithDetails(attemptId, studentId)
                .orElseThrow(() -> new IllegalArgumentException("Attempt not found or access denied."));
        if (attempt.isFinalized()) {
            return;
        }
        AttemptProctorEvent evt = new AttemptProctorEvent();
        evt.setAttempt(attempt);
        evt.setEventType(eventType != null ? eventType.trim().toUpperCase(Locale.ROOT) : "UNKNOWN");
        evt.setDetails(details);
        proctorEventRepository.save(evt);
    }

    @Scheduled(fixedDelay = 30000)
    @Transactional
    public void autoFinalizeExpiredAttempts() {
        LocalDateTime now = LocalDateTime.now();
        List<Attempt> expired = attemptRepository.findExpiredInProgress(now);
        for (Attempt attempt : expired) {
            finalizeInternal(attempt, AttemptStatus.AUTO_SUBMITTED, attempt.getDeadlineAt());
        }
    }

    private Attempt finalizeInternal(Attempt attempt, AttemptStatus status, LocalDateTime submittedAt) {
        attempt.setAttemptStatus(status);
        attempt.setSubmittedAt(submittedAt);
        Attempt saved = attemptRepository.save(attempt);
        eventPublisher.publishEvent(new AttemptFinalizedEvent(saved.getId()));
        return saved;
    }

    private void assignQuestionsOnce(Attempt attempt, Assessment assessment) {
        List<AssessmentQuestion> snapshots = new ArrayList<>(assessmentQuestionRepository.findByAssessmentIdWithOptions(assessment.getId()));

        if (assessment.getSelectionMode() == SelectionMode.RANDOM
                && assessment.getRandomizationMode() == RandomizationMode.DIFFERENT_SET_PER_STUDENT
                && assessment.getRandomQuestionCount() != null
                && snapshots.size() > assessment.getRandomQuestionCount()) {
            Collections.shuffle(snapshots, RANDOM);
            snapshots = new ArrayList<>(snapshots.subList(0, assessment.getRandomQuestionCount()));
        } else if (assessment.isShuffleQuestions()) {
            Collections.shuffle(snapshots, RANDOM);
        }

        int order = 1;
        for (AssessmentQuestion q : snapshots) {
            AttemptQuestion aq = new AttemptQuestion();
            aq.setAttempt(attempt);
            aq.setAssessmentQuestion(q);
            aq.setAssignedOrder(order++);

            if (assessment.isShuffleOptions() && q.getQuestionTypeSnapshot() != com.quizeria.question.QuestionType.TRUE_FALSE) {
                List<Long> optIds = q.getOptions().stream()
                        .map(AssessmentQuestionOption::getId)
                        .collect(Collectors.toCollection(ArrayList::new));
                Collections.shuffle(optIds, RANDOM);
                aq.setAssignedOptionOrder(optIds.stream().map(String::valueOf).collect(Collectors.joining(",")));
            }
            attemptQuestionRepository.save(aq);
        }
    }

    private void validateEligibilityForViewing(Assessment assessment, Long studentId) {
        if (assessment.getLifecycleStatus() == AssessmentLifecycleStatus.DRAFT
                || assessment.getLifecycleStatus() == AssessmentLifecycleStatus.ARCHIVED) {
            throw new IllegalStateException("This assessment is not available.");
        }
        if (assessment.getAccessMode() == AccessMode.RESTRICTED) {
            boolean approved = accessRepository.findByAssessmentIdAndStudentId(assessment.getId(), studentId)
                    .map(acc -> acc.getAccessStatus() == StudentAccessStatus.APPROVED)
                    .orElse(false);
            if (!approved) {
                throw new SecurityException("You do not have access to this restricted assessment.");
            }
        }
    }
}
