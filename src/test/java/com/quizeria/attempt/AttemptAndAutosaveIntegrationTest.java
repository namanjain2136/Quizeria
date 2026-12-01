package com.quizeria.attempt;

import com.quizeria.admin.SuperAdminService;
import com.quizeria.assessment.*;
import com.quizeria.auth.AuthService;
import com.quizeria.auth.FacultyRegistrationRequest;
import com.quizeria.auth.StudentRegistrationRequest;
import com.quizeria.question.*;
import com.quizeria.subject.Subject;
import com.quizeria.subject.SubjectService;
import com.quizeria.topic.Topic;
import com.quizeria.topic.TopicService;
import com.quizeria.user.AccountStatus;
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
class AttemptAndAutosaveIntegrationTest {

    @Autowired private AuthService authService;
    @Autowired private SuperAdminService superAdminService;
    @Autowired private UserRepository userRepository;
    @Autowired private SubjectService subjectService;
    @Autowired private TopicService topicService;
    @Autowired private QuestionBankService questionBankService;
    @Autowired private AssessmentService assessmentService;
    @Autowired private AttemptService attemptService;
    @Autowired private AttemptRepository attemptRepository;

    private User faculty;
    private User student1;
    private User student2;
    private Assessment liveAssessment;
    private AssessmentQuestion snapshotQ1;

    @BeforeEach
    void setUp() {
        User admin = userRepository.findByEmailIgnoreCase("superadmin@quizeria.local").orElseThrow();

        FacultyRegistrationRequest fReq = new FacultyRegistrationRequest();
        fReq.setName("Faculty");
        fReq.setEmail("attfaculty@example.com");
        fReq.setPassword("Password123!");
        fReq.setDepartment("CS");
        fReq.setDesignation("Prof");
        faculty = authService.registerFaculty(fReq);
        superAdminService.approveFaculty(faculty.getId(), admin.getId());

        student1 = createActiveStudent("s1@example.com", "Student One");
        student2 = createActiveStudent("s2@example.com", "Student Two");

        Subject sub = subjectService.create(faculty.getId(), "Networks");
        Topic top = topicService.create(sub.getId(), faculty.getId(), "OSI");

        QuestionFormRequest qReq = new QuestionFormRequest();
        qReq.setTopicId(top.getId());
        qReq.setQuestionType(QuestionType.SINGLE_MCQ);
        qReq.setQuestionText("Which layer handles routing?");
        qReq.setOptionA("Data Link");
        qReq.setOptionB("Network");
        qReq.setOptionC("Transport");
        qReq.setCorrectAnswers(List.of("B"));
        qReq.setMarks(BigDecimal.valueOf(2));
        BankQuestion bq = questionBankService.create(faculty.getId(), qReq);

        AssessmentFormRequest aReq = new AssessmentFormRequest();
        aReq.setTitle("Networking Quiz");
        aReq.setSubjectId(sub.getId());
        aReq.setDurationMinutes(30);
        aReq.setPassingMarks(BigDecimal.ONE);
        aReq.setAccessMode(AccessMode.OPEN);
        aReq.setSelectionMode(SelectionMode.MANUAL);
        Assessment draft = assessmentService.create(faculty.getId(), aReq);
        assessmentService.setManualQuestions(draft.getId(), faculty.getId(), List.of(bq.getId()));
        liveAssessment = assessmentService.publish(draft.getId(), faculty.getId());
        snapshotQ1 = assessmentService.getSnapshotQuestions(liveAssessment.getId()).get(0);
    }

    private User createActiveStudent(String email, String name) {
        StudentRegistrationRequest req = new StudentRegistrationRequest();
        req.setName(name);
        req.setEmail(email);
        req.setPassword("Password123!");
        User u = authService.registerStudent(req);
        u.setEmailVerified(true);
        u.setAccountStatus(AccountStatus.ACTIVE);
        return userRepository.save(u);
    }

    @Test
    void oneAttemptEnforcedAndAutosaveOptimisticLockingPreventsStaleOverwrite() {
        Attempt first = attemptService.startOrResumeAttempt(liveAssessment.getId(), student1.getId());
        Attempt resumed = attemptService.startOrResumeAttempt(liveAssessment.getId(), student1.getId());
        assertThat(resumed.getId()).isEqualTo(first.getId());

        Long optAId = snapshotQ1.getOptions().get(0).getId();
        Long optBId = snapshotQ1.getOptions().get(1).getId();

        // First save
        SaveResponseRequest save1 = new SaveResponseRequest();
        save1.setSelectedOptionIds(List.of(optAId));
        save1.setMarkedForReview(false);
        SaveResponseResult res1 = attemptService.saveResponse(first.getId(), snapshotQ1.getId(), student1.getId(), save1);

        // Second save from active tab
        SaveResponseRequest save2 = new SaveResponseRequest();
        save2.setSelectedOptionIds(List.of(optBId));
        save2.setMarkedForReview(true);
        save2.setExpectedVersion(res1.version());
        SaveResponseResult res2 = attemptService.saveResponse(first.getId(), snapshotQ1.getId(), student1.getId(), save2);
        assertThat(res2.version()).isGreaterThan(res1.version());

        // Stale tab tries to overwrite with old version
        SaveResponseRequest staleSave = new SaveResponseRequest();
        staleSave.setSelectedOptionIds(List.of(optAId));
        staleSave.setExpectedVersion(res1.version());
        assertThatThrownBy(() -> attemptService.saveResponse(first.getId(), snapshotQ1.getId(), student1.getId(), staleSave))
                .isInstanceOf(AttemptConflictException.class);

        // Submit is idempotent and locks further saves
        Attempt submitted1 = attemptService.submitAttempt(first.getId(), student1.getId());
        Attempt submitted2 = attemptService.submitAttempt(first.getId(), student1.getId());
        assertThat(submitted1.getAttemptStatus()).isEqualTo(AttemptStatus.SUBMITTED);
        assertThat(submitted2.getAttemptStatus()).isEqualTo(AttemptStatus.SUBMITTED);

        SaveResponseRequest afterSubmit = new SaveResponseRequest();
        afterSubmit.setSelectedOptionIds(List.of(optAId));
        assertThatThrownBy(() -> attemptService.saveResponse(first.getId(), snapshotQ1.getId(), student1.getId(), afterSubmit))
                .isInstanceOf(AttemptConflictException.class);
    }

    @Test
    void expiredDeadlineAutoFinalizesAndBlocksSaves() {
        Attempt attempt = attemptService.startOrResumeAttempt(liveAssessment.getId(), student1.getId());
        attempt.setDeadlineAt(LocalDateTime.now().minusMinutes(1));
        attemptRepository.saveAndFlush(attempt);

        SaveResponseRequest save = new SaveResponseRequest();
        save.setSelectedOptionIds(List.of(snapshotQ1.getOptions().get(0).getId()));

        assertThatThrownBy(() -> attemptService.saveResponse(attempt.getId(), snapshotQ1.getId(), student1.getId(), save))
                .isInstanceOf(AttemptConflictException.class);

        Attempt reloaded = attemptRepository.findById(attempt.getId()).orElseThrow();
        assertThat(reloaded.getAttemptStatus()).isEqualTo(AttemptStatus.AUTO_SUBMITTED);
    }

    @Test
    void restrictedAssessmentBlocksUnapprovedStudent() {
        liveAssessment.setAccessMode(AccessMode.RESTRICTED);
        assessmentService.grantStudentAccess(liveAssessment.getId(), faculty.getId(), student1.getEmail());

        assertThatThrownBy(() -> attemptService.startOrResumeAttempt(liveAssessment.getId(), student2.getId()))
                .isInstanceOf(SecurityException.class);

        Attempt ok = attemptService.startOrResumeAttempt(liveAssessment.getId(), student1.getId());
        assertThat(ok.getId()).isNotNull();
    }
}
