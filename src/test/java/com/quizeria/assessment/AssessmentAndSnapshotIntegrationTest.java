package com.quizeria.assessment;

import com.quizeria.admin.SuperAdminService;
import com.quizeria.audit.AdminAuditLogRepository;
import com.quizeria.auth.AuthService;
import com.quizeria.auth.FacultyRegistrationRequest;
import com.quizeria.question.*;
import com.quizeria.subject.Subject;
import com.quizeria.subject.SubjectService;
import com.quizeria.topic.Topic;
import com.quizeria.topic.TopicService;
import com.quizeria.user.User;
import com.quizeria.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class AssessmentAndSnapshotIntegrationTest {

    @Autowired private AuthService authService;
    @Autowired private SuperAdminService superAdminService;
    @Autowired private UserRepository userRepository;
    @Autowired private SubjectService subjectService;
    @Autowired private TopicService topicService;
    @Autowired private QuestionBankService questionBankService;
    @Autowired private AssessmentService assessmentService;
    @Autowired private AdminAuditLogRepository auditLogRepository;

    private User admin;
    private User facultyA;
    private User facultyB;
    private Subject subject;
    private Topic topic;

    @BeforeEach
    void setUp() {
        admin = userRepository.findByEmailIgnoreCase("superadmin@quizeria.local").orElseThrow();

        FacultyRegistrationRequest reqA = new FacultyRegistrationRequest();
        reqA.setName("Prof A");
        reqA.setEmail("profa@example.com");
        reqA.setPassword("Password123!");
        reqA.setDepartment("CS");
        reqA.setDesignation("Prof");
        facultyA = authService.registerFaculty(reqA);
        superAdminService.approveFaculty(facultyA.getId(), admin.getId());

        FacultyRegistrationRequest reqB = new FacultyRegistrationRequest();
        reqB.setName("Prof B");
        reqB.setEmail("profb@example.com");
        reqB.setPassword("Password123!");
        reqB.setDepartment("CS");
        reqB.setDesignation("Prof");
        facultyB = authService.registerFaculty(reqB);
        superAdminService.approveFaculty(facultyB.getId(), admin.getId());

        subject = subjectService.create(facultyA.getId(), "Databases");
        topic = topicService.create(subject.getId(), facultyA.getId(), "SQL");
    }

    private BankQuestion createSampleQuestion(String text, BigDecimal marks) {
        QuestionFormRequest req = new QuestionFormRequest();
        req.setTopicId(topic.getId());
        req.setQuestionType(QuestionType.TRUE_FALSE);
        req.setQuestionText(text);
        req.setCorrectAnswers(List.of("TRUE"));
        req.setMarks(marks);
        return questionBankService.create(facultyA.getId(), req);
    }

    @Test
    void publishedAssessmentFreezesSnapshotAndPreventsBankDeletion() {
        BankQuestion q1 = createSampleQuestion("SQL stands for Structured Query Language.", BigDecimal.valueOf(2));

        AssessmentFormRequest form = new AssessmentFormRequest();
        form.setTitle("Midterm SQL");
        form.setSubjectId(subject.getId());
        form.setDurationMinutes(30);
        form.setPassingMarks(BigDecimal.ONE);
        form.setSelectionMode(SelectionMode.MANUAL);
        Assessment draft = assessmentService.create(facultyA.getId(), form);

        assessmentService.setManualQuestions(draft.getId(), facultyA.getId(), List.of(q1.getId()));
        Assessment published = assessmentService.publish(draft.getId(), facultyA.getId());
        assertThat(published.getLifecycleStatus()).isEqualTo(AssessmentLifecycleStatus.LIVE);
        assertThat(published.getTotalMarks()).isEqualByComparingTo("2");

        // Modify source bank question after publish
        QuestionFormRequest updateReq = new QuestionFormRequest();
        updateReq.setTopicId(topic.getId());
        updateReq.setQuestionType(QuestionType.TRUE_FALSE);
        updateReq.setQuestionText("MODIFIED BANK TEXT");
        updateReq.setCorrectAnswers(List.of("FALSE"));
        updateReq.setMarks(BigDecimal.TEN);
        questionBankService.update(q1.getId(), facultyA.getId(), updateReq);

        // Snapshot remains unchanged
        List<AssessmentQuestion> snapshots = assessmentService.getSnapshotQuestions(published.getId());
        assertThat(snapshots).hasSize(1);
        assertThat(snapshots.get(0).getQuestionTextSnapshot()).isEqualTo("SQL stands for Structured Query Language.");
        assertThat(snapshots.get(0).getMarksSnapshot()).isEqualByComparingTo("2");

        // Cannot delete bank question referenced by assessment
        assertThatThrownBy(() -> questionBankService.deleteUnused(q1.getId(), facultyA.getId()))
                .isInstanceOf(IllegalStateException.class);

        // Close does not release results
        Assessment closed = assessmentService.close(published.getId(), facultyA.getId());
        assertThat(closed.getLifecycleStatus()).isEqualTo(AssessmentLifecycleStatus.CLOSED);
        assertThat(closed.isResultsReleased()).isFalse();
    }

    @Test
    void randomSelectionValidatesPoolSizeAndSchedulesFutureAssessment() {
        createSampleQuestion("Q1", BigDecimal.ONE);

        AssessmentFormRequest form = new AssessmentFormRequest();
        form.setTitle("Random Quiz");
        form.setSubjectId(subject.getId());
        form.setDurationMinutes(20);
        form.setSelectionMode(SelectionMode.RANDOM);
        form.setRandomQuestionCount(3);
        form.setStartAt(LocalDateTime.now().plusDays(1));
        form.setEndAt(LocalDateTime.now().plusDays(2));
        Assessment draft = assessmentService.create(facultyA.getId(), form);

        // Fails with only 1 question in bank
        assertThatThrownBy(() -> assessmentService.publish(draft.getId(), facultyA.getId()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Insufficient active questions");

        createSampleQuestion("Q2", BigDecimal.ONE);
        createSampleQuestion("Q3", BigDecimal.ONE);

        Assessment scheduled = assessmentService.publish(draft.getId(), facultyA.getId());
        assertThat(scheduled.getLifecycleStatus()).isEqualTo(AssessmentLifecycleStatus.SCHEDULED);
        assertThat(assessmentService.getSnapshotQuestions(scheduled.getId())).hasSize(3);
    }

    @Test
    void superAdminCanTransferAssessmentOwnershipWithAuditLog() {
        createSampleQuestion("Q1", BigDecimal.ONE);
        AssessmentFormRequest form = new AssessmentFormRequest();
        form.setTitle("Transferable Quiz");
        form.setSubjectId(subject.getId());
        form.setDurationMinutes(15);
        Assessment draft = assessmentService.create(facultyA.getId(), form);

        superAdminService.transferAssessmentOwnership(draft.getId(), facultyB.getId(), admin.getId(), "Faculty departure");

        Assessment transferred = assessmentService.getOwned(draft.getId(), facultyB.getId());
        assertThat(transferred.getFaculty().getId()).isEqualTo(facultyB.getId());
        assertThat(auditLogRepository.findAll())
                .anyMatch(l -> "ASSESSMENT_OWNERSHIP_TRANSFER".equals(l.getActionType())
                        && draft.getId().equals(l.getEntityId()));
    }
}
