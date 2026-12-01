package com.quizeria.evaluation;

import com.quizeria.assessment.Assessment;
import com.quizeria.assessment.AssessmentQuestion;
import com.quizeria.assessment.AssessmentQuestionOption;
import com.quizeria.assessment.AssessmentQuestionRepository;
import com.quizeria.assessment.AssessmentRepository;
import com.quizeria.attempt.Attempt;
import com.quizeria.attempt.AttemptQuestion;
import com.quizeria.attempt.AttemptQuestionRepository;
import com.quizeria.attempt.AttemptRepository;
import com.quizeria.attempt.AttemptStatus;
import com.quizeria.attempt.Response;
import com.quizeria.attempt.ResponseRepository;
import com.quizeria.question.QuestionType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Service responsible for evaluating finalized Attempts, persisting Results,
 * serving controlled student result/answer-review views, and handling re-evaluation with full history.
 */
@Service
public class EvaluationService {

    private static final Logger log = LoggerFactory.getLogger(EvaluationService.class);

    private final ResultRepository resultRepository;
    private final ResultHistoryRepository historyRepository;
    private final AttemptRepository attemptRepository;
    private final AttemptQuestionRepository attemptQuestionRepository;
    private final AssessmentRepository assessmentRepository;
    private final AssessmentQuestionRepository assessmentQuestionRepository;
    private final ResponseRepository responseRepository;

    public EvaluationService(ResultRepository resultRepository,
                             ResultHistoryRepository historyRepository,
                             AttemptRepository attemptRepository,
                             AttemptQuestionRepository attemptQuestionRepository,
                             AssessmentRepository assessmentRepository,
                             AssessmentQuestionRepository assessmentQuestionRepository,
                             ResponseRepository responseRepository) {
        this.resultRepository = resultRepository;
        this.historyRepository = historyRepository;
        this.attemptRepository = attemptRepository;
        this.attemptQuestionRepository = attemptQuestionRepository;
        this.assessmentRepository = assessmentRepository;
        this.assessmentQuestionRepository = assessmentQuestionRepository;
        this.responseRepository = responseRepository;
    }

    public record ComputedScore(BigDecimal rawScore, BigDecimal displayedScore, BigDecimal maxScore, boolean passed) {}

    public record OptionReviewItem(
            Long optionId,
            String optionText,
            boolean selected,
            Boolean correct
    ) {}

    public record QuestionReviewItem(
            int order,
            Long assessmentQuestionId,
            String questionText,
            QuestionType questionType,
            BigDecimal maxMarks,
            BigDecimal awardedMarks,
            boolean answered,
            boolean correct,
            String explanation,
            List<OptionReviewItem> options
    ) {}

    public record StudentResultView(
            Attempt attempt,
            Assessment assessment,
            Result result,
            BigDecimal percentage,
            boolean answerReviewAllowed,
            List<QuestionReviewItem> questionReviews
    ) {}

    /**
     * Evaluate a finalized attempt and persist its Result.
     * Idempotent: if a Result already exists it is returned unchanged.
     */
    @Transactional
    public Result evaluateAttempt(Attempt attempt) {
        return resultRepository.findByAttemptId(attempt.getId())
                .orElseGet(() -> computeAndPersist(attempt));
    }

    /**
     * Student-facing result view. Never exposes results before release or correct answers/explanations
     * before both resultsReleasedAt and allowAnswerReview are enabled.
     */
    @Transactional
    public StudentResultView getStudentResultView(Long attemptId, Long studentId) {
        Attempt attempt = attemptRepository.findByIdAndStudentIdWithDetails(attemptId, studentId)
                .orElseThrow(() -> new IllegalArgumentException("Attempt not found or access denied."));
        if (!attempt.isFinalized()) {
            throw new IllegalStateException("Attempt has not been submitted yet.");
        }
        Assessment assessment = attempt.getAssessment();
        if (!assessment.isResultsReleased()) {
            throw new IllegalStateException("Results have not been released by your faculty yet.");
        }

        Result result = evaluateAttempt(attempt);
        BigDecimal percentage = calculatePercentage(result.getTotalScore(), result.getMaxScore());

        List<QuestionReviewItem> reviews = assessment.isAllowAnswerReview()
                ? buildQuestionReviewItems(attempt, true)
                : List.of();

        return new StudentResultView(attempt, assessment, result, percentage, assessment.isAllowAnswerReview(), reviews);
    }

    /**
     * Faculty/Admin answer key correction on a snapshot question + automatic re-evaluation of all
     * finalized attempts for that assessment, preserving ResultHistory for each attempt.
     */
    @Transactional
    public int correctAnswerKeyAndReEvaluate(Long assessmentId,
                                             Long facultyId,
                                             Long assessmentQuestionId,
                                             List<Long> correctOptionIds,
                                             String reason,
                                             String actorEmail) {
        Assessment assessment = assessmentRepository.findByIdAndFacultyIdWithDetails(assessmentId, facultyId)
                .orElseThrow(() -> new IllegalArgumentException("Assessment not found or access denied."));
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A reason is required for re-evaluation.");
        }
        if (correctOptionIds == null || correctOptionIds.isEmpty()) {
            throw new IllegalArgumentException("At least one correct option must be selected.");
        }

        AssessmentQuestion question = assessmentQuestionRepository.findByAssessmentIdWithOptions(assessment.getId())
                .stream()
                .filter(q -> q.getId().equals(assessmentQuestionId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Question does not belong to this assessment."));

        Set<Long> newCorrectSet = new HashSet<>(correctOptionIds);
        if ((question.getQuestionTypeSnapshot() == QuestionType.SINGLE_MCQ
                || question.getQuestionTypeSnapshot() == QuestionType.TRUE_FALSE)
                && newCorrectSet.size() != 1) {
            throw new IllegalArgumentException("Single-choice and True/False questions must have exactly one correct option.");
        }

        Set<Long> validOptionIds = question.getOptions().stream()
                .map(AssessmentQuestionOption::getId)
                .collect(Collectors.toSet());
        if (!validOptionIds.containsAll(newCorrectSet)) {
            throw new IllegalArgumentException("Selected option IDs do not belong to this question.");
        }

        for (AssessmentQuestionOption opt : question.getOptions()) {
            opt.setCorrectSnapshot(newCorrectSet.contains(opt.getId()));
        }
        assessmentQuestionRepository.save(question);

        return reEvaluateAssessmentInternal(assessmentId, reason.trim(), actorEmail);
    }

    /**
     * Re-evaluate all finalized attempts for an assessment owned by facultyId.
     */
    @Transactional
    public int reEvaluateAssessment(Long assessmentId, Long facultyId, String reason, String actorEmail) {
        assessmentRepository.findByIdAndFacultyIdWithDetails(assessmentId, facultyId)
                .orElseThrow(() -> new IllegalArgumentException("Assessment not found or access denied."));
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A reason is required for re-evaluation.");
        }
        return reEvaluateAssessmentInternal(assessmentId, reason.trim(), actorEmail);
    }

    /**
     * Re-evaluate a single attempt owned by facultyId.
     */
    @Transactional
    public Result reEvaluateOwnedAttempt(Long attemptId, Long facultyId, String reason, String actorEmail) {
        Attempt attempt = attemptRepository.findById(attemptId)
                .orElseThrow(() -> new IllegalArgumentException("Attempt not found: " + attemptId));
        if (!attempt.getAssessment().getFaculty().getId().equals(facultyId)) {
            throw new IllegalArgumentException("Assessment not found or access denied.");
        }
        return reEvaluate(attemptId, reason, actorEmail);
    }

    /**
     * Re-evaluate an already-scored attempt.
     * Records a ResultHistory entry capturing previous and revised scores, reason, actor, and timestamp.
     */
    @Transactional
    public Result reEvaluate(Long attemptId, String reason, String actorName) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A reason is required for re-evaluation.");
        }
        Attempt attempt = attemptRepository.findById(attemptId)
                .orElseThrow(() -> new IllegalArgumentException("Attempt not found: " + attemptId));
        if (!attempt.isFinalized()) {
            throw new IllegalStateException("Cannot re-evaluate an attempt that is not finalized.");
        }
        Result existing = resultRepository.findByAttemptId(attemptId)
                .orElseGet(() -> computeAndPersist(attempt));

        BigDecimal oldRawScore = existing.getRawScore();
        BigDecimal oldTotalScore = existing.getTotalScore();

        ComputedScore computed = computeScore(attempt);

        existing.setRawScore(computed.rawScore());
        existing.setTotalScore(computed.displayedScore());
        existing.setMaxScore(computed.maxScore());
        existing.setPassed(computed.passed());
        existing.setEvaluatedAt(LocalDateTime.now());
        resultRepository.save(existing);

        ResultHistory history = new ResultHistory();
        history.setResult(existing);
        history.setOldRawScore(oldRawScore);
        history.setNewRawScore(computed.rawScore());
        history.setOldTotalScore(oldTotalScore);
        history.setNewTotalScore(computed.displayedScore());
        history.setChangeReason(reason.trim());
        history.setChangedBy(actorName != null && !actorName.isBlank() ? actorName : "SYSTEM");
        history.setChangedAt(LocalDateTime.now());
        historyRepository.save(history);

        log.info("Re-evaluated attempt {} by {}: {} -> {} ({})",
                attemptId, actorName, oldTotalScore, computed.displayedScore(), reason);
        return existing;
    }

    /**
     * Safety-net: scan for finalized attempts that have no Result and evaluate them.
     */
    @Scheduled(fixedDelay = 300_000)
    @Transactional
    public void processUnevaluatedAttempts() {
        List<Attempt> missing = attemptRepository.findFinalizedWithoutResult(
                List.of(AttemptStatus.SUBMITTED, AttemptStatus.AUTO_SUBMITTED));
        if (missing.isEmpty()) {
            return;
        }
        log.info("Recovery scan: found {} finalized attempt(s) with no Result", missing.size());
        for (Attempt a : missing) {
            try {
                evaluateAttempt(a);
            } catch (Exception ex) {
                log.error("Recovery evaluation failed for attempt {}: {}", a.getId(), ex.getMessage(), ex);
            }
        }
    }

    @Transactional(readOnly = true)
    public List<QuestionReviewItem> buildQuestionReviewItems(Attempt attempt, boolean includeAnswerKey) {
        List<AssessmentQuestion> questions = getQuestionsForAttempt(attempt);
        Map<Long, String> answerByQuestionId = loadAnswerMap(attempt.getId());
        boolean negMarkingEnabled = attempt.getAssessment().isNegativeMarkingEnabled();
        BigDecimal negMarkValue = safeNegMark(attempt.getAssessment());

        List<QuestionReviewItem> items = new ArrayList<>();
        int order = 1;
        for (AssessmentQuestion q : questions) {
            BigDecimal qMarks = q.getMarksSnapshot() != null ? q.getMarksSnapshot() : BigDecimal.ONE;
            Set<Long> correctIds = q.getOptions().stream()
                    .filter(AssessmentQuestionOption::isCorrectSnapshot)
                    .map(AssessmentQuestionOption::getId)
                    .collect(Collectors.toSet());
            Set<Long> selectedIds = parseSelectedIds(answerByQuestionId.get(q.getId()));
            boolean answered = !selectedIds.isEmpty();
            boolean isCorrect = answered && isQuestionCorrect(q.getQuestionTypeSnapshot(), correctIds, selectedIds);

            BigDecimal awarded = BigDecimal.ZERO;
            if (isCorrect) {
                awarded = qMarks;
            } else if (answered && negMarkingEnabled && negMarkValue.compareTo(BigDecimal.ZERO) > 0) {
                awarded = negMarkValue.negate();
            }

            List<OptionReviewItem> optionItems = q.getOptions().stream()
                    .map(opt -> new OptionReviewItem(
                            opt.getId(),
                            opt.getOptionTextSnapshot(),
                            selectedIds.contains(opt.getId()),
                            includeAnswerKey ? opt.isCorrectSnapshot() : null
                    ))
                    .toList();

            items.add(new QuestionReviewItem(
                    order++,
                    q.getId(),
                    q.getQuestionTextSnapshot(),
                    q.getQuestionTypeSnapshot(),
                    qMarks.setScale(2, RoundingMode.HALF_UP),
                    awarded.setScale(2, RoundingMode.HALF_UP),
                    answered,
                    isCorrect,
                    includeAnswerKey ? q.getExplanationSnapshot() : null,
                    optionItems
            ));
        }
        return items;
    }

    public ComputedScore computeScore(Attempt attempt) {
        List<AssessmentQuestion> questions = getQuestionsForAttempt(attempt);
        Map<Long, String> answerByQuestionId = loadAnswerMap(attempt.getId());

        boolean negMarkingEnabled = attempt.getAssessment().isNegativeMarkingEnabled();
        BigDecimal negMarkValue = safeNegMark(attempt.getAssessment());

        BigDecimal rawTotal = BigDecimal.ZERO;
        BigDecimal maxScore = BigDecimal.ZERO;

        for (AssessmentQuestion snapshot : questions) {
            BigDecimal questionMarks = snapshot.getMarksSnapshot() != null
                    ? snapshot.getMarksSnapshot()
                    : BigDecimal.ONE;
            maxScore = maxScore.add(questionMarks);

            Set<Long> correctIds = snapshot.getOptions().stream()
                    .filter(AssessmentQuestionOption::isCorrectSnapshot)
                    .map(AssessmentQuestionOption::getId)
                    .collect(Collectors.toSet());

            Set<Long> selectedIds = parseSelectedIds(answerByQuestionId.get(snapshot.getId()));
            if (selectedIds.isEmpty()) {
                continue;
            }

            if (isQuestionCorrect(snapshot.getQuestionTypeSnapshot(), correctIds, selectedIds)) {
                rawTotal = rawTotal.add(questionMarks);
            } else if (negMarkingEnabled && negMarkValue.compareTo(BigDecimal.ZERO) > 0) {
                rawTotal = rawTotal.subtract(negMarkValue);
            }
        }

        BigDecimal scaledRaw = rawTotal.setScale(2, RoundingMode.HALF_UP);
        BigDecimal displayed = scaledRaw.max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        BigDecimal scaledMax = maxScore.setScale(2, RoundingMode.HALF_UP);
        BigDecimal passingMarks = attempt.getAssessment().getPassingMarks();
        boolean passed = passingMarks == null || displayed.compareTo(passingMarks) >= 0;

        return new ComputedScore(scaledRaw, displayed, scaledMax, passed);
    }

    public static BigDecimal calculatePercentage(BigDecimal score, BigDecimal maxScore) {
        if (score == null || maxScore == null || maxScore.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return score.multiply(BigDecimal.valueOf(100))
                .divide(maxScore, 2, RoundingMode.HALF_UP);
    }

    public static Set<Long> parseSelectedIds(String answerData) {
        if (answerData == null || answerData.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(answerData.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(Long::parseLong)
                .collect(Collectors.toSet());
    }

    private int reEvaluateAssessmentInternal(Long assessmentId, String reason, String actorEmail) {
        List<Attempt> finalized = attemptRepository.findByAssessmentIdWithStudent(assessmentId).stream()
                .filter(Attempt::isFinalized)
                .toList();
        int count = 0;
        for (Attempt attempt : finalized) {
            if (resultRepository.findByAttemptId(attempt.getId()).isPresent()) {
                reEvaluate(attempt.getId(), reason, actorEmail);
            } else {
                evaluateAttempt(attempt);
            }
            count++;
        }
        return count;
    }

    private Result computeAndPersist(Attempt attempt) {
        ComputedScore computed = computeScore(attempt);

        Result result = new Result();
        result.setAttempt(attempt);
        result.setRawScore(computed.rawScore());
        result.setTotalScore(computed.displayedScore());
        result.setMaxScore(computed.maxScore());
        result.setPassed(computed.passed());
        result.setEvaluatedAt(LocalDateTime.now());
        Result saved = resultRepository.save(result);
        log.info("Evaluated attempt {}: raw={}, displayed={}, max={}, passed={}",
                attempt.getId(), computed.rawScore(), computed.displayedScore(), computed.maxScore(), computed.passed());
        return saved;
    }

    private List<AssessmentQuestion> getQuestionsForAttempt(Attempt attempt) {
        List<AttemptQuestion> assigned = attemptQuestionRepository.findByAttemptIdWithQuestionsAndOptions(attempt.getId());
        if (!assigned.isEmpty()) {
            return assigned.stream().map(AttemptQuestion::getAssessmentQuestion).toList();
        }
        return assessmentQuestionRepository.findByAssessmentIdWithOptions(attempt.getAssessment().getId());
    }

    private Map<Long, String> loadAnswerMap(Long attemptId) {
        return responseRepository.findByAttemptId(attemptId).stream()
                .filter(r -> r.getSelectedAnswerData() != null && !r.getSelectedAnswerData().isBlank())
                .collect(Collectors.toMap(
                        r -> r.getAssessmentQuestion().getId(),
                        Response::getSelectedAnswerData));
    }

    private boolean isQuestionCorrect(QuestionType qtype, Set<Long> correctIds, Set<Long> selectedIds) {
        return switch (qtype) {
            case SINGLE_MCQ, TRUE_FALSE ->
                    selectedIds.size() == 1 && correctIds.contains(selectedIds.iterator().next());
            case MULTIPLE_MCQ ->
                    selectedIds.equals(correctIds);
        };
    }

    private BigDecimal safeNegMark(Assessment assessment) {
        return assessment.getNegativeMarkValue() != null ? assessment.getNegativeMarkValue() : BigDecimal.ZERO;
    }
}
