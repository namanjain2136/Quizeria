package com.quizeria.analytics;

import com.quizeria.assessment.*;
import com.quizeria.attempt.Attempt;
import com.quizeria.attempt.AttemptRepository;
import com.quizeria.attempt.AttemptStatus;
import com.quizeria.evaluation.*;
import com.quizeria.security.CustomUserDetails;
import com.quizeria.user.AccountStatus;
import com.quizeria.user.Role;
import com.quizeria.user.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class AnalyticsService {

    private final AssessmentRepository assessmentRepository;
    private final AssessmentStudentAccessRepository accessRepository;
    private final AttemptRepository attemptRepository;
    private final ResultRepository resultRepository;
    private final ResultHistoryRepository historyRepository;
    private final UserRepository userRepository;
    private final EvaluationService evaluationService;

    public AnalyticsService(AssessmentRepository assessmentRepository,
                            AssessmentStudentAccessRepository accessRepository,
                            AttemptRepository attemptRepository,
                            ResultRepository resultRepository,
                            ResultHistoryRepository historyRepository,
                            UserRepository userRepository,
                            EvaluationService evaluationService) {
        this.assessmentRepository = assessmentRepository;
        this.accessRepository = accessRepository;
        this.attemptRepository = attemptRepository;
        this.resultRepository = resultRepository;
        this.historyRepository = historyRepository;
        this.userRepository = userRepository;
        this.evaluationService = evaluationService;
    }

    public record AssessmentSummaryDto(
            long totalEligible,
            long started,
            long submitted,
            long notAttempted,
            BigDecimal averageScore,
            BigDecimal highestScore,
            BigDecimal lowestScore,
            BigDecimal passPercentage,
            Map<String, Long> scoreDistribution
    ) {}

    public record StudentAttemptRowDto(
            Long attemptId,
            Long studentId,
            String studentName,
            String studentEmail,
            BigDecimal rawScore,
            BigDecimal score,
            BigDecimal maxScore,
            BigDecimal percentage,
            Boolean passed,
            String attemptStatus,
            LocalDateTime startedAt,
            LocalDateTime submittedAt,
            Long timeTakenMinutes,
            LocalDateTime evaluatedAt
    ) {}

    public record AssessmentReportDto(
            Long assessmentId,
            String assessmentTitle,
            AssessmentSummaryDto summary,
            List<StudentAttemptRowDto> rows
    ) {}

    public record SubmissionInspectionDto(
            Assessment assessment,
            Attempt attempt,
            Result result,
            BigDecimal percentage,
            Long timeTakenMinutes,
            List<EvaluationService.QuestionReviewItem> questionReviews,
            List<ResultHistory> history
    ) {}

    public record StudentResultRowDto(
            Long attemptId,
            Long assessmentId,
            String assessmentTitle,
            String subjectName,
            BigDecimal rawScore,
            BigDecimal score,
            BigDecimal maxScore,
            BigDecimal percentage,
            boolean passed,
            LocalDateTime submittedAt,
            LocalDateTime evaluatedAt,
            boolean resultsReleased
    ) {}

    public Assessment verifyAssessmentAccess(Long assessmentId, CustomUserDetails actor) {
        Assessment assessment = assessmentRepository.findByIdWithDetails(assessmentId)
                .orElseThrow(() -> new IllegalArgumentException("Assessment not found."));
        if (actor.getRole() == Role.FACULTY && assessment.getFaculty().getId().equals(actor.getId())) {
            return assessment;
        }
        throw new AccessDeniedException("You do not have permission to access this assessment's analytics.");
    }

    @Transactional(readOnly = true)
    public AssessmentReportDto getAssessmentReport(Long assessmentId,
                                                     CustomUserDetails actor,
                                                     String query,
                                                     String attemptStatus,
                                                     String passFail,
                                                     String sortBy,
                                                     String sortDir) {
        Assessment assessment = verifyAssessmentAccess(assessmentId, actor);

        List<Attempt> attempts = attemptRepository.findByAssessmentIdWithStudent(assessmentId);
        Map<Long, Result> resultsByAttemptId = resultRepository.findByAssessmentIdWithAttemptAndStudent(assessmentId)
                .stream()
                .collect(Collectors.toMap(r -> r.getAttempt().getId(), r -> r));

        long totalEligible = resolveTotalEligible(assessment, attempts.size());
        long started = attempts.size();
        long submitted = attempts.stream().filter(Attempt::isFinalized).count();
        long notAttempted = Math.max(0, totalEligible - started);

        List<Result> allResults = new ArrayList<>(resultsByAttemptId.values());
        BigDecimal avgScore = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal highest = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal lowest = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal passPct = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        Map<String, Long> distribution = new LinkedHashMap<>();
        distribution.put("0-20%", 0L);
        distribution.put("21-40%", 0L);
        distribution.put("41-60%", 0L);
        distribution.put("61-80%", 0L);
        distribution.put("81-100%", 0L);

        if (!allResults.isEmpty()) {
            BigDecimal sum = BigDecimal.ZERO;
            BigDecimal max = allResults.get(0).getTotalScore();
            BigDecimal min = allResults.get(0).getTotalScore();
            long passCount = 0;

            for (Result r : allResults) {
                BigDecimal s = r.getTotalScore();
                sum = sum.add(s);
                if (s.compareTo(max) > 0) max = s;
                if (s.compareTo(min) < 0) min = s;
                if (Boolean.TRUE.equals(r.getPassed())) passCount++;

                BigDecimal pct = EvaluationService.calculatePercentage(s, r.getMaxScore());
                String bucket = resolveBucket(pct);
                distribution.put(bucket, distribution.get(bucket) + 1);
            }

            avgScore = sum.divide(BigDecimal.valueOf(allResults.size()), 2, RoundingMode.HALF_UP);
            highest = max.setScale(2, RoundingMode.HALF_UP);
            lowest = min.setScale(2, RoundingMode.HALF_UP);
            passPct = BigDecimal.valueOf(passCount)
                    .multiply(BigDecimal.valueOf(100))
                    .divide(BigDecimal.valueOf(allResults.size()), 2, RoundingMode.HALF_UP);
        }

        List<StudentAttemptRowDto> rows = new ArrayList<>();
        for (Attempt a : attempts) {
            Result r = resultsByAttemptId.get(a.getId());
            BigDecimal raw = r != null ? r.getRawScore() : null;
            BigDecimal score = r != null ? r.getTotalScore() : null;
            BigDecimal maxScore = r != null ? r.getMaxScore() : assessment.getTotalMarks();
            BigDecimal pct = r != null ? EvaluationService.calculatePercentage(score, maxScore) : null;
            Boolean passed = r != null ? r.getPassed() : null;
            Long timeTaken = computeTimeTakenMinutes(a);

            rows.add(new StudentAttemptRowDto(
                    a.getId(),
                    a.getStudent().getId(),
                    a.getStudent().getName(),
                    a.getStudent().getEmail(),
                    raw,
                    score,
                    maxScore,
                    pct,
                    passed,
                    a.getAttemptStatus().name(),
                    a.getStartedAt(),
                    a.getSubmittedAt(),
                    timeTaken,
                    r != null ? r.getEvaluatedAt() : null
            ));
        }

        // Filter
        String normalizedQ = (query != null && !query.isBlank()) ? query.trim().toLowerCase(Locale.ROOT) : null;
        String normalizedStatus = (attemptStatus != null && !attemptStatus.isBlank()) ? attemptStatus.trim().toUpperCase(Locale.ROOT) : null;
        String normalizedPassFail = (passFail != null && !passFail.isBlank()) ? passFail.trim().toUpperCase(Locale.ROOT) : null;

        List<StudentAttemptRowDto> filtered = rows.stream()
                .filter(row -> normalizedQ == null
                        || row.studentName().toLowerCase(Locale.ROOT).contains(normalizedQ)
                        || row.studentEmail().toLowerCase(Locale.ROOT).contains(normalizedQ))
                .filter(row -> normalizedStatus == null || row.attemptStatus().equals(normalizedStatus))
                .filter(row -> {
                    if (normalizedPassFail == null) return true;
                    if ("PASS".equals(normalizedPassFail)) return Boolean.TRUE.equals(row.passed());
                    if ("FAIL".equals(normalizedPassFail)) return Boolean.FALSE.equals(row.passed());
                    return true;
                })
                .collect(Collectors.toCollection(ArrayList::new));

        // Sort
        Comparator<StudentAttemptRowDto> comparator = buildComparator(sortBy);
        if ("asc".equalsIgnoreCase(sortDir)) {
            filtered.sort(comparator);
        } else {
            filtered.sort(comparator.reversed());
        }

        AssessmentSummaryDto summary = new AssessmentSummaryDto(
                totalEligible, started, submitted, notAttempted,
                avgScore, highest, lowest, passPct, distribution
        );
        return new AssessmentReportDto(assessment.getId(), assessment.getTitle(), summary, filtered);
    }

    @Transactional(readOnly = true)
    public SubmissionInspectionDto getSubmissionInspection(Long assessmentId, Long attemptId, CustomUserDetails actor) {
        Assessment assessment = verifyAssessmentAccess(assessmentId, actor);
        Attempt attempt = attemptRepository.findById(attemptId)
                .orElseThrow(() -> new IllegalArgumentException("Attempt not found."));
        if (!attempt.getAssessment().getId().equals(assessment.getId())) {
            throw new IllegalArgumentException("Attempt does not belong to this assessment.");
        }
        Result result = resultRepository.findByAttemptId(attemptId).orElse(null);
        BigDecimal pct = result != null
                ? EvaluationService.calculatePercentage(result.getTotalScore(), result.getMaxScore())
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        List<EvaluationService.QuestionReviewItem> reviews = evaluationService.buildQuestionReviewItems(attempt, true);
        List<ResultHistory> history = result != null
                ? historyRepository.findByResultIdOrderByChangedAtDesc(result.getId())
                : List.of();

        return new SubmissionInspectionDto(
                assessment,
                attempt,
                result,
                pct,
                computeTimeTakenMinutes(attempt),
                reviews,
                history
        );
    }

    @Transactional(readOnly = true)
    public List<ResultHistory> getAssessmentHistory(Long assessmentId, CustomUserDetails actor) {
        verifyAssessmentAccess(assessmentId, actor);
        return historyRepository.findByAssessmentIdWithDetails(assessmentId);
    }

    @Transactional(readOnly = true)
    public List<StudentResultRowDto> getStudentReport(Long studentId, CustomUserDetails actor) {
        if (actor.getRole() == Role.STUDENT && !actor.getId().equals(studentId)) {
            throw new AccessDeniedException("Students can only view their own results.");
        }
        if (actor.getRole() == Role.SUPER_ADMIN) {
            throw new AccessDeniedException("Super Admin does not have unrestricted access to student scores or answers.");
        }
        List<Result> results = resultRepository.findByStudentIdWithDetails(studentId);
        return results.stream()
                .filter(r -> {
                    Assessment ass = r.getAttempt().getAssessment();
                    if (actor.getRole() == Role.FACULTY) return ass.getFaculty().getId().equals(actor.getId());
                    return ass.isResultsReleased();
                })
                .map(r -> {
                    Attempt a = r.getAttempt();
                    Assessment ass = a.getAssessment();
                    return new StudentResultRowDto(
                            a.getId(),
                            ass.getId(),
                            ass.getTitle(),
                            ass.getSubject().getName(),
                            r.getRawScore(),
                            r.getTotalScore(),
                            r.getMaxScore(),
                            EvaluationService.calculatePercentage(r.getTotalScore(), r.getMaxScore()),
                            Boolean.TRUE.equals(r.getPassed()),
                            a.getSubmittedAt(),
                            r.getEvaluatedAt(),
                            ass.isResultsReleased()
                    );
                })
                .toList();
    }

    private long resolveTotalEligible(Assessment assessment, int startedCount) {
        if (assessment.getAccessMode() == AccessMode.RESTRICTED) {
            long approved = accessRepository.findByAssessmentIdWithStudent(assessment.getId()).stream()
                    .filter(a -> a.getAccessStatus() == StudentAccessStatus.APPROVED)
                    .count();
            return Math.max(approved, startedCount);
        }
        long activeStudents = userRepository.countByRoleAndAccountStatus(Role.STUDENT, AccountStatus.ACTIVE);
        return Math.max(activeStudents, startedCount);
    }

    private Long computeTimeTakenMinutes(Attempt a) {
        if (a.getStartedAt() == null) return null;
        LocalDateTime end = a.getSubmittedAt() != null ? a.getSubmittedAt() : LocalDateTime.now();
        return Math.max(0L, Duration.between(a.getStartedAt(), end).toMinutes());
    }

    private String resolveBucket(BigDecimal pct) {
        double v = pct.doubleValue();
        if (v <= 20.0) return "0-20%";
        if (v <= 40.0) return "21-40%";
        if (v <= 60.0) return "41-60%";
        if (v <= 80.0) return "61-80%";
        return "81-100%";
    }

    private Comparator<StudentAttemptRowDto> buildComparator(String sortBy) {
        if (sortBy == null) {
            return Comparator.comparing(StudentAttemptRowDto::score, Comparator.nullsFirst(Comparator.naturalOrder()));
        }
        return switch (sortBy.toLowerCase(Locale.ROOT)) {
            case "name" -> Comparator.comparing(StudentAttemptRowDto::studentName, String.CASE_INSENSITIVE_ORDER);
            case "percentage" -> Comparator.comparing(StudentAttemptRowDto::percentage, Comparator.nullsFirst(Comparator.naturalOrder()));
            case "submittedat" -> Comparator.comparing(StudentAttemptRowDto::submittedAt, Comparator.nullsFirst(Comparator.naturalOrder()));
            case "timetaken" -> Comparator.comparing(StudentAttemptRowDto::timeTakenMinutes, Comparator.nullsFirst(Comparator.naturalOrder()));
            default -> Comparator.comparing(StudentAttemptRowDto::score, Comparator.nullsFirst(Comparator.naturalOrder()));
        };
    }
}
