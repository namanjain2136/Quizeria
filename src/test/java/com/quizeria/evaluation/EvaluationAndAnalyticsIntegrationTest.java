package com.quizeria.evaluation;

import com.quizeria.admin.SuperAdminService;
import com.quizeria.analytics.AnalyticsService;
import com.quizeria.assessment.*;
import com.quizeria.attempt.*;
import com.quizeria.auth.AuthService;
import com.quizeria.auth.FacultyRegistrationRequest;
import com.quizeria.auth.StudentRegistrationRequest;
import com.quizeria.question.*;
import com.quizeria.security.CustomUserDetails;
import com.quizeria.subject.Subject;
import com.quizeria.subject.SubjectService;
import com.quizeria.topic.Topic;
import com.quizeria.topic.TopicService;
import com.quizeria.user.AccountStatus;
import com.quizeria.user.User;
import com.quizeria.user.UserRepository;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayInputStream;
import java.io.StringReader;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EvaluationAndAnalyticsIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private AuthService authService;
    @Autowired private SuperAdminService superAdminService;
    @Autowired private UserRepository userRepository;
    @Autowired private SubjectService subjectService;
    @Autowired private TopicService topicService;
    @Autowired private QuestionBankService questionBankService;
    @Autowired private AssessmentService assessmentService;
    @Autowired private AttemptService attemptService;
    @Autowired private AttemptRepository attemptRepository;
    @Autowired private EvaluationService evaluationService;
    @Autowired private ResultRepository resultRepository;
    @Autowired private ResultHistoryRepository resultHistoryRepository;
    @Autowired private AnalyticsService analyticsService;

    private User createApprovedFaculty(String prefix) {
        User admin = userRepository.findByEmailIgnoreCase("superadmin@quizeria.local").orElseThrow();
        FacultyRegistrationRequest req = new FacultyRegistrationRequest();
        req.setName("Faculty " + prefix);
        req.setEmail(prefix + "-" + UUID.randomUUID() + "@example.com");
        req.setPassword("Password123!");
        req.setDepartment("CS");
        req.setDesignation("Prof");
        User f = authService.registerFaculty(req);
        superAdminService.approveFaculty(f.getId(), admin.getId());
        return userRepository.findById(f.getId()).orElseThrow();
    }

    private User createActiveStudent(String prefix) {
        StudentRegistrationRequest req = new StudentRegistrationRequest();
        req.setName("Student " + prefix);
        req.setEmail(prefix + "-" + UUID.randomUUID() + "@example.com");
        req.setPassword("Password123!");
        User s = authService.registerStudent(req);
        s.setEmailVerified(true);
        s.setAccountStatus(AccountStatus.ACTIVE);
        return userRepository.save(s);
    }

    private Assessment createThreeTypeAssessment(User faculty, BigDecimal negMarkValue, BigDecimal passingMarks) {
        Subject sub = subjectService.create(faculty.getId(), "Sub-" + UUID.randomUUID());
        Topic top = topicService.create(sub.getId(), faculty.getId(), "Top");

        QuestionFormRequest q1Req = new QuestionFormRequest();
        q1Req.setTopicId(top.getId());
        q1Req.setQuestionType(QuestionType.SINGLE_MCQ);
        q1Req.setQuestionText("2+2=?");
        q1Req.setOptionA("3");
        q1Req.setOptionB("4");
        q1Req.setOptionC("5");
        q1Req.setCorrectAnswers(List.of("B"));
        q1Req.setMarks(BigDecimal.valueOf(2));
        q1Req.setExplanation("Basic addition");
        BankQuestion q1 = questionBankService.create(faculty.getId(), q1Req);

        QuestionFormRequest q2Req = new QuestionFormRequest();
        q2Req.setTopicId(top.getId());
        q2Req.setQuestionType(QuestionType.MULTIPLE_MCQ);
        q2Req.setQuestionText("Even numbers?");
        q2Req.setOptionA("2");
        q2Req.setOptionB("3");
        q2Req.setOptionC("4");
        q2Req.setCorrectAnswers(List.of("A", "C"));
        q2Req.setMarks(BigDecimal.valueOf(3));
        q2Req.setExplanation("2 and 4 are even");
        BankQuestion q2 = questionBankService.create(faculty.getId(), q2Req);

        QuestionFormRequest q3Req = new QuestionFormRequest();
        q3Req.setTopicId(top.getId());
        q3Req.setQuestionType(QuestionType.TRUE_FALSE);
        q3Req.setQuestionText("Sky is blue");
        q3Req.setCorrectAnswers(List.of("TRUE"));
        q3Req.setMarks(BigDecimal.valueOf(1));
        BankQuestion q3 = questionBankService.create(faculty.getId(), q3Req);

        AssessmentFormRequest aReq = new AssessmentFormRequest();
        aReq.setTitle("Eval Test " + UUID.randomUUID());
        aReq.setSubjectId(sub.getId());
        aReq.setDurationMinutes(30);
        aReq.setPassingMarks(passingMarks);
        aReq.setNegativeMarkingEnabled(negMarkValue.compareTo(BigDecimal.ZERO) > 0);
        aReq.setNegativeMarkValue(negMarkValue);
        aReq.setAccessMode(AccessMode.OPEN);
        aReq.setSelectionMode(SelectionMode.MANUAL);
        aReq.setAllowAnswerReview(false);
        Assessment draft = assessmentService.create(faculty.getId(), aReq);
        assessmentService.setManualQuestions(draft.getId(), faculty.getId(), List.of(q1.getId(), q2.getId(), q3.getId()));
        return assessmentService.publish(draft.getId(), faculty.getId());
    }

    @Test
    void scoringMultipleMcqAllOrNothingNegativeMarkingZeroFloorAndIdempotency() {
        User faculty = createApprovedFaculty("eval1");
        User s1 = createActiveStudent("s1");
        User s2 = createActiveStudent("s2");

        Assessment assessment = createThreeTypeAssessment(faculty, BigDecimal.valueOf(1.5), BigDecimal.valueOf(3));
        List<AssessmentQuestion> questions = assessmentService.getSnapshotQuestions(assessment.getId());
        AssessmentQuestion sq1 = questions.get(0); // SINGLE_MCQ (2 marks), correct = B (index 1)
        AssessmentQuestion sq2 = questions.get(1); // MULTIPLE_MCQ (3 marks), correct = A,C (index 0,2)
        AssessmentQuestion sq3 = questions.get(2); // TRUE_FALSE (1 mark), correct = TRUE (index 0)

        // Student 1: Q1 correct (+2), Q2 partial (only A -> 0 - 1.5), Q3 unanswered (0) => raw 0.50, displayed 0.50, FAIL (<3)
        Attempt a1 = attemptService.startOrResumeAttempt(assessment.getId(), s1.getId());
        SaveResponseRequest r1 = new SaveResponseRequest();
        r1.setSelectedOptionIds(List.of(sq1.getOptions().get(1).getId()));
        attemptService.saveResponse(a1.getId(), sq1.getId(), s1.getId(), r1);

        SaveResponseRequest r2 = new SaveResponseRequest();
        r2.setSelectedOptionIds(List.of(sq2.getOptions().get(0).getId())); // missing C -> all-or-nothing fails!
        attemptService.saveResponse(a1.getId(), sq2.getId(), s1.getId(), r2);

        attemptService.submitAttempt(a1.getId(), s1.getId());

        // Event listener AFTER_COMMIT should have created Result automatically
        Result res1 = resultRepository.findByAttemptId(a1.getId()).orElseThrow();
        assertThat(res1.getRawScore()).isEqualByComparingTo("0.50");
        assertThat(res1.getTotalScore()).isEqualByComparingTo("0.50");
        assertThat(res1.getMaxScore()).isEqualByComparingTo("6.00");
        assertThat(res1.getPassed()).isFalse();

        // Idempotency check
        Result res1Again = evaluationService.evaluateAttempt(attemptRepository.findById(a1.getId()).orElseThrow());
        assertThat(res1Again.getId()).isEqualTo(res1.getId());

        // Student 2: Q1 wrong (-1.5), Q2 extra wrong option A,B,C (-1.5), Q3 unanswered (0) => raw -3.00, displayed 0.00!
        Attempt a2 = attemptService.startOrResumeAttempt(assessment.getId(), s2.getId());
        SaveResponseRequest s2r1 = new SaveResponseRequest();
        s2r1.setSelectedOptionIds(List.of(sq1.getOptions().get(0).getId()));
        attemptService.saveResponse(a2.getId(), sq1.getId(), s2.getId(), s2r1);

        SaveResponseRequest s2r2 = new SaveResponseRequest();
        s2r2.setSelectedOptionIds(List.of(
                sq2.getOptions().get(0).getId(),
                sq2.getOptions().get(1).getId(),
                sq2.getOptions().get(2).getId()
        ));
        attemptService.saveResponse(a2.getId(), sq2.getId(), s2.getId(), s2r2);
        attemptService.submitAttempt(a2.getId(), s2.getId());

        Result res2 = resultRepository.findByAttemptId(a2.getId()).orElseThrow();
        assertThat(res2.getRawScore()).isEqualByComparingTo("-3.00");
        assertThat(res2.getTotalScore()).isEqualByComparingTo("0.00");
        assertThat(res2.getPassed()).isFalse();

        // Recovery scan check: simulate a finalized attempt without Result
        User s3 = createActiveStudent("s3");
        Attempt a3 = attemptService.startOrResumeAttempt(assessment.getId(), s3.getId());
        SaveResponseRequest s3r3 = new SaveResponseRequest();
        s3r3.setSelectedOptionIds(List.of(sq3.getOptions().get(0).getId()));
        attemptService.saveResponse(a3.getId(), sq3.getId(), s3.getId(), s3r3);
        a3.setAttemptStatus(AttemptStatus.SUBMITTED);
        a3.setSubmittedAt(LocalDateTime.now());
        attemptRepository.save(a3);
        assertThat(resultRepository.findByAttemptId(a3.getId())).isEmpty();

        evaluationService.processUnevaluatedAttempts();
        Result res3 = resultRepository.findByAttemptId(a3.getId()).orElseThrow();
        assertThat(res3.getTotalScore()).isEqualByComparingTo("1.00");

        // SuperAdmin dashboard stats reflects finalized submissions
        assertThat(superAdminService.getDashboardStats().totalSubmissions()).isGreaterThanOrEqualTo(3L);
    }

    @Test
    void resultReleaseAnswerReviewReEvaluationHistoryAndOwnershipExports() throws Exception {
        User owner = createApprovedFaculty("owner");
        User otherFaculty = createApprovedFaculty("other");
        User student = createActiveStudent("rev");

        Assessment assessment = createThreeTypeAssessment(owner, BigDecimal.ZERO, BigDecimal.valueOf(2));
        List<AssessmentQuestion> questions = assessmentService.getSnapshotQuestions(assessment.getId());
        AssessmentQuestion sq1 = questions.get(0); // 2 marks, key = B

        Attempt attempt = attemptService.startOrResumeAttempt(assessment.getId(), student.getId());
        // Student picks option A (initially wrong)
        SaveResponseRequest req = new SaveResponseRequest();
        req.setSelectedOptionIds(List.of(sq1.getOptions().get(0).getId()));
        attemptService.saveResponse(attempt.getId(), sq1.getId(), student.getId(), req);
        attemptService.submitAttempt(attempt.getId(), student.getId());

        // Before release: student cannot view result
        assertThatThrownBy(() -> evaluationService.getStudentResultView(attempt.getId(), student.getId()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not been released");

        // Release results with allowAnswerReview = false
        assessmentService.releaseResults(assessment.getId(), owner.getId());
        EvaluationService.StudentResultView hiddenReview = evaluationService.getStudentResultView(attempt.getId(), student.getId());
        assertThat(hiddenReview.result().getTotalScore()).isEqualByComparingTo("0.00");
        assertThat(hiddenReview.answerReviewAllowed()).isFalse();
        assertThat(hiddenReview.questionReviews()).isEmpty();

        // Enable answer review
        assessmentService.setAllowAnswerReview(assessment.getId(), owner.getId(), true);
        EvaluationService.StudentResultView visibleReview = evaluationService.getStudentResultView(attempt.getId(), student.getId());
        assertThat(visibleReview.answerReviewAllowed()).isTrue();
        assertThat(visibleReview.questionReviews()).hasSize(3);
        assertThat(visibleReview.questionReviews().get(0).explanation()).isEqualTo("Basic addition");

        // Re-evaluate: owner corrects answer key of Q1 from B to A
        int reEvaluated = evaluationService.correctAnswerKeyAndReEvaluate(
                assessment.getId(),
                owner.getId(),
                sq1.getId(),
                List.of(sq1.getOptions().get(0).getId()),
                "Corrected key to option A",
                owner.getEmail()
        );
        assertThat(reEvaluated).isEqualTo(1);

        Result updated = resultRepository.findByAttemptId(attempt.getId()).orElseThrow();
        assertThat(updated.getTotalScore()).isEqualByComparingTo("2.00");
        assertThat(updated.getPassed()).isTrue();

        List<ResultHistory> history = resultHistoryRepository.findByResultIdOrderByChangedAtDesc(updated.getId());
        assertThat(history).hasSize(1);
        assertThat(history.get(0).getOldTotalScore()).isEqualByComparingTo("0.00");
        assertThat(history.get(0).getNewTotalScore()).isEqualByComparingTo("2.00");
        assertThat(history.get(0).getChangeReason()).isEqualTo("Corrected key to option A");
        assertThat(history.get(0).getChangedBy()).isEqualTo(owner.getEmail());

        // Ownership enforcement: otherFaculty cannot access analytics or exports
        CustomUserDetails otherDetails = new CustomUserDetails(otherFaculty);
        assertThatThrownBy(() -> analyticsService.getAssessmentReport(
                assessment.getId(), otherDetails, null, null, null, "score", "desc"))
                .isInstanceOf(AccessDeniedException.class);

        mockMvc.perform(get("/api/analytics/assessment/" + assessment.getId() + "/export?format=csv")
                        .with(user(otherDetails)))
                .andExpect(status().isForbidden());

        // Owner can fetch JSON report, CSV export, and XLSX export
        CustomUserDetails ownerDetails = new CustomUserDetails(owner);
        mockMvc.perform(get("/api/analytics/assessment/" + assessment.getId())
                        .with(user(ownerDetails)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.submitted").value(1))
                .andExpect(jsonPath("$.summary.passPercentage").value(100.0));

        MvcResult csvRes = mockMvc.perform(get("/api/analytics/assessment/" + assessment.getId() + "/export?format=csv")
                        .with(user(ownerDetails)))
                .andExpect(status().isOk())
                .andReturn();
        try (CSVParser parser = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).build()
                .parse(new StringReader(csvRes.getResponse().getContentAsString()))) {
            List<CSVRecord> records = parser.getRecords();
            assertThat(records).hasSize(1);
            assertThat(records.get(0).get("Student Email")).isEqualTo(student.getEmail());
            assertThat(records.get(0).get("Displayed Score")).isEqualTo("2.00");
            assertThat(records.get(0).get("Pass/Fail")).isEqualTo("PASS");
        }

        MvcResult xlsxRes = mockMvc.perform(get("/api/analytics/assessment/" + assessment.getId() + "/export?format=xlsx")
                        .with(user(ownerDetails)))
                .andExpect(status().isOk())
                .andReturn();
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsxRes.getResponse().getContentAsByteArray()))) {
            assertThat(wb.getSheetAt(0).getRow(1).getCell(1).getStringCellValue()).isEqualTo(student.getEmail());
            assertThat(wb.getSheetAt(0).getRow(1).getCell(4).getNumericCellValue()).isEqualTo(2.0);
        }
    }
}
