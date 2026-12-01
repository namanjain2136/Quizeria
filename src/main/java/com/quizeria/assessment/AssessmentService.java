package com.quizeria.assessment;

import com.quizeria.question.BankQuestion;
import com.quizeria.question.BankQuestionOption;
import com.quizeria.question.BankQuestionRepository;
import com.quizeria.question.QuestionStatus;
import com.quizeria.subject.Subject;
import com.quizeria.subject.SubjectService;
import com.quizeria.topic.Topic;
import com.quizeria.topic.TopicService;
import com.quizeria.user.Role;
import com.quizeria.user.User;
import com.quizeria.user.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Service
public class AssessmentService {

    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AssessmentRepository assessmentRepository;
    private final AssessmentQuestionRepository assessmentQuestionRepository;
    private final AssessmentStudentAccessRepository accessRepository;
    private final BankQuestionRepository bankQuestionRepository;
    private final SubjectService subjectService;
    private final TopicService topicService;
    private final UserRepository userRepository;

    public AssessmentService(AssessmentRepository assessmentRepository,
                             AssessmentQuestionRepository assessmentQuestionRepository,
                             AssessmentStudentAccessRepository accessRepository,
                             BankQuestionRepository bankQuestionRepository,
                             SubjectService subjectService,
                             TopicService topicService,
                             UserRepository userRepository) {
        this.assessmentRepository = assessmentRepository;
        this.assessmentQuestionRepository = assessmentQuestionRepository;
        this.accessRepository = accessRepository;
        this.bankQuestionRepository = bankQuestionRepository;
        this.subjectService = subjectService;
        this.topicService = topicService;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<Assessment> listForFaculty(Long facultyId) {
        return assessmentRepository.findByFacultyIdWithSubject(facultyId);
    }

    @Transactional(readOnly = true)
    public Assessment getOwned(Long assessmentId, Long facultyId) {
        return assessmentRepository.findByIdAndFacultyIdWithDetails(assessmentId, facultyId)
                .orElseThrow(() -> new IllegalArgumentException("Assessment not found or access denied."));
    }

    @Transactional(readOnly = true)
    public List<AssessmentQuestion> getSnapshotQuestions(Long assessmentId) {
        return assessmentQuestionRepository.findByAssessmentIdWithOptions(assessmentId);
    }

    @Transactional(readOnly = true)
    public List<AssessmentStudentAccess> getStudentAccessList(Long assessmentId) {
        return accessRepository.findByAssessmentIdWithStudent(assessmentId);
    }

    @Transactional
    public Assessment create(Long facultyId, AssessmentFormRequest req) {
        User faculty = userRepository.findById(facultyId)
                .orElseThrow(() -> new IllegalArgumentException("Faculty not found."));
        Subject subject = subjectService.requireOwned(req.getSubjectId(), facultyId);

        Assessment assessment = new Assessment();
        assessment.setFaculty(faculty);
        assessment.setQuizCode(generateUniqueCode());
        assessment.setLifecycleStatus(AssessmentLifecycleStatus.DRAFT);
        applyConfig(assessment, subject, facultyId, req);
        return assessmentRepository.save(assessment);
    }

    @Transactional
    public Assessment update(Long assessmentId, Long facultyId, AssessmentFormRequest req) {
        Assessment existing = getOwned(assessmentId, facultyId);
        if (!existing.isEditable()) {
            throw new IllegalStateException("Only DRAFT assessments can be edited.");
        }
        Subject subject = subjectService.requireOwned(req.getSubjectId(), facultyId);
        applyConfig(existing, subject, facultyId, req);
        return assessmentRepository.save(existing);
    }

    @Transactional
    public void setManualQuestions(Long assessmentId, Long facultyId, List<Long> questionIds) {
        Assessment assessment = getOwned(assessmentId, facultyId);
        if (!assessment.isEditable()) {
            throw new IllegalStateException("Questions cannot be modified after publishing.");
        }
        if (assessment.getSelectionMode() != SelectionMode.MANUAL) {
            throw new IllegalStateException("Manual question selection is only available in MANUAL mode.");
        }

        List<BankQuestion> selected = new ArrayList<>();
        if (questionIds != null) {
            for (Long qId : questionIds) {
                BankQuestion q = bankQuestionRepository.findByIdAndFacultyIdWithDetails(qId, facultyId)
                        .orElseThrow(() -> new IllegalArgumentException("Question #" + qId + " not found or access denied."));
                if (q.getStatus() != QuestionStatus.ACTIVE) {
                    throw new IllegalArgumentException("Archived question #" + qId + " cannot be added.");
                }
                selected.add(q);
            }
        }
        replaceSnapshots(assessment, selected);
        assessment.setTotalMarks(sumMarks(selected));
        assessmentRepository.save(assessment);
    }

    @Transactional
    public Assessment publish(Long assessmentId, Long facultyId) {
        Assessment assessment = getOwned(assessmentId, facultyId);
        if (assessment.getLifecycleStatus() != AssessmentLifecycleStatus.DRAFT) {
            throw new IllegalStateException("Only DRAFT assessments can be published.");
        }
        if (assessment.getStartAt() != null && assessment.getEndAt() != null
                && !assessment.getEndAt().isAfter(assessment.getStartAt())) {
            throw new IllegalArgumentException("Closing time must be after start time.");
        }

        if (assessment.getSelectionMode() == SelectionMode.MANUAL) {
            List<AssessmentQuestion> existing = assessmentQuestionRepository.findByAssessmentIdWithOptions(assessmentId);
            if (existing.isEmpty()) {
                throw new IllegalStateException("Select at least one question before publishing.");
            }
        } else {
            Integer count = assessment.getRandomQuestionCount();
            if (count == null || count < 1) {
                throw new IllegalArgumentException("Random question count must be at least 1.");
            }
            Long topicId = assessment.getRandomTopic() != null ? assessment.getRandomTopic().getId() : null;
            List<BankQuestion> eligible = bankQuestionRepository.searchForFaculty(
                    facultyId, assessment.getSubject().getId(), topicId, null, QuestionStatus.ACTIVE, null);

            if (eligible.size() < count) {
                throw new IllegalStateException("Insufficient active questions in bank: need " + count + ", found " + eligible.size() + ".");
            }

            List<BankQuestion> pool = new ArrayList<>(eligible);
            Collections.shuffle(pool, RANDOM);
            List<BankQuestion> toSnapshot = (assessment.getRandomizationMode() == RandomizationMode.SAME_SET_FOR_ALL)
                    ? pool.subList(0, count)
                    : pool;

            replaceSnapshots(assessment, toSnapshot);
            BigDecimal total = (assessment.getRandomizationMode() == RandomizationMode.SAME_SET_FOR_ALL)
                    ? sumMarks(toSnapshot)
                    : sumMarks(toSnapshot.subList(0, count));
            assessment.setTotalMarks(total);
        }

        if (assessment.getPassingMarks().compareTo(assessment.getTotalMarks()) > 0) {
            throw new IllegalArgumentException("Passing marks cannot exceed total marks (" + assessment.getTotalMarks() + ").");
        }

        LocalDateTime now = LocalDateTime.now();
        if (assessment.getStartAt() != null && assessment.getStartAt().isAfter(now)) {
            assessment.setLifecycleStatus(AssessmentLifecycleStatus.SCHEDULED);
        } else {
            assessment.setLifecycleStatus(AssessmentLifecycleStatus.LIVE);
        }
        return assessmentRepository.save(assessment);
    }

    @Transactional
    public Assessment close(Long assessmentId, Long facultyId) {
        Assessment assessment = getOwned(assessmentId, facultyId);
        if (assessment.getLifecycleStatus() != AssessmentLifecycleStatus.LIVE
                && assessment.getLifecycleStatus() != AssessmentLifecycleStatus.SCHEDULED) {
            throw new IllegalStateException("Only SCHEDULED or LIVE assessments can be closed.");
        }
        assessment.setLifecycleStatus(AssessmentLifecycleStatus.CLOSED);
        return assessmentRepository.save(assessment);
    }

    @Transactional
    public Assessment archive(Long assessmentId, Long facultyId) {
        Assessment assessment = getOwned(assessmentId, facultyId);
        if (assessment.getLifecycleStatus() == AssessmentLifecycleStatus.LIVE) {
            throw new IllegalStateException("Close a LIVE assessment before archiving it.");
        }
        assessment.setLifecycleStatus(AssessmentLifecycleStatus.ARCHIVED);
        return assessmentRepository.save(assessment);
    }

    @Transactional
    public Assessment releaseResults(Long assessmentId, Long facultyId) {
        Assessment assessment = getOwned(assessmentId, facultyId);
        if (assessment.getLifecycleStatus() == AssessmentLifecycleStatus.DRAFT) {
            throw new IllegalStateException("Cannot release results for a DRAFT assessment.");
        }
        if (assessment.getResultsReleasedAt() == null) {
            assessment.setResultsReleasedAt(LocalDateTime.now());
        }
        return assessmentRepository.save(assessment);
    }

    @Transactional
    public Assessment unreleaseResults(Long assessmentId, Long facultyId) {
        Assessment assessment = getOwned(assessmentId, facultyId);
        assessment.setResultsReleasedAt(null);
        return assessmentRepository.save(assessment);
    }

    @Transactional
    public Assessment setAllowAnswerReview(Long assessmentId, Long facultyId, boolean allow) {
        Assessment assessment = getOwned(assessmentId, facultyId);
        assessment.setAllowAnswerReview(allow);
        return assessmentRepository.save(assessment);
    }

    @Transactional
    public void grantStudentAccess(Long assessmentId, Long facultyId, String studentEmail) {
        Assessment assessment = getOwned(assessmentId, facultyId);
        if (studentEmail == null || studentEmail.isBlank()) {
            throw new IllegalArgumentException("Student email is required.");
        }
        User student = userRepository.findByEmailIgnoreCase(studentEmail.trim())
                .orElseThrow(() -> new IllegalArgumentException("No student found with email: " + studentEmail));
        if (student.getRole() != Role.STUDENT) {
            throw new IllegalArgumentException("User is not a student account.");
        }

        AssessmentStudentAccess access = accessRepository.findByAssessmentIdAndStudentId(assessmentId, student.getId())
                .orElseGet(() -> {
                    AssessmentStudentAccess a = new AssessmentStudentAccess();
                    a.setAssessment(assessment);
                    a.setStudent(student);
                    return a;
                });
        access.setAccessStatus(StudentAccessStatus.APPROVED);
        accessRepository.save(access);
    }

    @Transactional
    public void revokeStudentAccess(Long assessmentId, Long facultyId, Long studentId) {
        getOwned(assessmentId, facultyId);
        AssessmentStudentAccess access = accessRepository.findByAssessmentIdAndStudentId(assessmentId, studentId)
                .orElseThrow(() -> new IllegalArgumentException("Student access record not found."));
        access.setAccessStatus(StudentAccessStatus.REVOKED);
        accessRepository.save(access);
    }

    public AssessmentLifecycleStatus resolveEffectiveStatus(Assessment a, LocalDateTime now) {
        if (a.getLifecycleStatus() == AssessmentLifecycleStatus.CLOSED
                || a.getLifecycleStatus() == AssessmentLifecycleStatus.ARCHIVED
                || a.getLifecycleStatus() == AssessmentLifecycleStatus.DRAFT) {
            return a.getLifecycleStatus();
        }
        if (a.getEndAt() != null && !now.isBefore(a.getEndAt())) {
            return AssessmentLifecycleStatus.CLOSED;
        }
        if (a.getStartAt() != null && now.isBefore(a.getStartAt())) {
            return AssessmentLifecycleStatus.SCHEDULED;
        }
        return AssessmentLifecycleStatus.LIVE;
    }

    private void applyConfig(Assessment assessment, Subject subject, Long facultyId, AssessmentFormRequest req) {
        if (req.getStartAt() != null && req.getEndAt() != null && !req.getEndAt().isAfter(req.getStartAt())) {
            throw new IllegalArgumentException("Closing time must be after start time.");
        }
        assessment.setSubject(subject);
        assessment.setTitle(req.getTitle().trim());
        assessment.setDescription(req.getDescription() != null ? req.getDescription().trim() : null);
        assessment.setInstructions(req.getInstructions() != null ? req.getInstructions().trim() : null);
        assessment.setDurationMinutes(req.getDurationMinutes());
        assessment.setPassingMarks(req.getPassingMarks());
        assessment.setNegativeMarkingEnabled(req.isNegativeMarkingEnabled());
        assessment.setNegativeMarkValue(req.isNegativeMarkingEnabled() ? req.getNegativeMarkValue() : BigDecimal.ZERO);
        assessment.setAccessMode(req.getAccessMode());
        assessment.setSelectionMode(req.getSelectionMode());
        assessment.setRandomQuestionCount(req.getSelectionMode() == SelectionMode.RANDOM ? req.getRandomQuestionCount() : null);

        if (req.getSelectionMode() == SelectionMode.RANDOM && req.getRandomTopicId() != null) {
            Topic topic = topicService.requireOwned(req.getRandomTopicId(), facultyId);
            assessment.setRandomTopic(topic);
        } else {
            assessment.setRandomTopic(null);
        }

        assessment.setRandomizationMode(req.getRandomizationMode());
        assessment.setShuffleQuestions(req.isShuffleQuestions());
        assessment.setShuffleOptions(req.isShuffleOptions());
        assessment.setAllowAnswerReview(req.isAllowAnswerReview());
        assessment.setStartAt(req.getStartAt());
        assessment.setEndAt(req.getEndAt());
    }

    private void replaceSnapshots(Assessment assessment, List<BankQuestion> sourceQuestions) {
        assessment.getQuestions().clear();
        int order = 1;
        for (BankQuestion src : sourceQuestions) {
            AssessmentQuestion aq = new AssessmentQuestion();
            aq.setAssessment(assessment);
            aq.setSourceQuestionId(src.getId());
            aq.setQuestionTextSnapshot(src.getQuestionText());
            aq.setQuestionTypeSnapshot(src.getQuestionType());
            aq.setMarksSnapshot(src.getMarks());
            aq.setExplanationSnapshot(src.getExplanation());
            aq.setQuestionOrder(order++);

            for (BankQuestionOption srcOpt : src.getOptions()) {
                AssessmentQuestionOption aqo = new AssessmentQuestionOption();
                aqo.setAssessmentQuestion(aq);
                aqo.setOptionTextSnapshot(srcOpt.getOptionText());
                aqo.setCorrectSnapshot(srcOpt.isCorrect());
                aqo.setOptionOrder(srcOpt.getOptionOrder());
                aq.getOptions().add(aqo);
            }
            assessment.getQuestions().add(aq);
        }
    }

    private BigDecimal sumMarks(List<BankQuestion> questions) {
        return questions.stream()
                .map(BankQuestion::getMarks)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private String generateUniqueCode() {
        for (int attempt = 0; attempt < 20; attempt++) {
            StringBuilder sb = new StringBuilder(8);
            for (int i = 0; i < 8; i++) {
                sb.append(CODE_CHARS.charAt(RANDOM.nextInt(CODE_CHARS.length())));
            }
            String code = sb.toString();
            if (!assessmentRepository.existsByQuizCode(code)) {
                return code;
            }
        }
        throw new IllegalStateException("Unable to generate unique quiz code.");
    }
}
