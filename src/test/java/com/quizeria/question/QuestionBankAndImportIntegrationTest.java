package com.quizeria.question;

import com.quizeria.auth.AuthService;
import com.quizeria.auth.FacultyRegistrationRequest;
import com.quizeria.questionimport.ImportStatus;
import com.quizeria.questionimport.QuestionImportBatch;
import com.quizeria.questionimport.QuestionImportService;
import com.quizeria.questionimport.RowValidationStatus;
import com.quizeria.subject.Subject;
import com.quizeria.subject.SubjectService;
import com.quizeria.topic.Topic;
import com.quizeria.topic.TopicService;
import com.quizeria.user.User;
import com.quizeria.user.UserRepository;
import com.quizeria.admin.SuperAdminService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class QuestionBankAndImportIntegrationTest {

    @Autowired private AuthService authService;
    @Autowired private SuperAdminService superAdminService;
    @Autowired private UserRepository userRepository;
    @Autowired private SubjectService subjectService;
    @Autowired private TopicService topicService;
    @Autowired private QuestionBankService questionBankService;
    @Autowired private QuestionImportService importService;

    private User facultyA;
    private User facultyB;

    @BeforeEach
    void setUp() {
        User admin = userRepository.findByEmailIgnoreCase("superadmin@quizeria.local").orElseThrow();

        FacultyRegistrationRequest reqA = new FacultyRegistrationRequest();
        reqA.setName("Faculty A");
        reqA.setEmail("facultya@example.com");
        reqA.setPassword("Password123!");
        reqA.setDepartment("CS");
        reqA.setDesignation("Prof");
        facultyA = authService.registerFaculty(reqA);
        superAdminService.approveFaculty(facultyA.getId(), admin.getId());

        FacultyRegistrationRequest reqB = new FacultyRegistrationRequest();
        reqB.setName("Faculty B");
        reqB.setEmail("facultyb@example.com");
        reqB.setPassword("Password123!");
        reqB.setDepartment("Math");
        reqB.setDesignation("Prof");
        facultyB = authService.registerFaculty(reqB);
        superAdminService.approveFaculty(facultyB.getId(), admin.getId());
    }

    @Test
    void facultyOwnershipAndAllThreeQuestionTypesWork() {
        Subject subject = subjectService.create(facultyA.getId(), "Operating Systems");
        Topic topic = topicService.create(subject.getId(), facultyA.getId(), "Scheduling");

        // Faculty B cannot access Faculty A's subject
        assertThatThrownBy(() -> topicService.create(subject.getId(), facultyB.getId(), "Hacked"))
                .isInstanceOf(IllegalArgumentException.class);

        // Single MCQ
        QuestionFormRequest single = new QuestionFormRequest();
        single.setTopicId(topic.getId());
        single.setQuestionType(QuestionType.SINGLE_MCQ);
        single.setQuestionText("Which scheduler selects from ready queue?");
        single.setOptionA("Long-term");
        single.setOptionB("Short-term");
        single.setOptionC("Medium-term");
        single.setCorrectAnswers(List.of("B"));
        single.setMarks(BigDecimal.valueOf(2));
        BankQuestion q1 = questionBankService.create(facultyA.getId(), single);
        assertThat(q1.getOptions()).hasSize(3);

        // Multiple MCQ
        QuestionFormRequest multi = new QuestionFormRequest();
        multi.setTopicId(topic.getId());
        multi.setQuestionType(QuestionType.MULTIPLE_MCQ);
        multi.setQuestionText("Which are preemptive algorithms?");
        multi.setOptionA("Round Robin");
        multi.setOptionB("FCFS");
        multi.setOptionC("SRTF");
        multi.setCorrectAnswers(List.of("A", "C"));
        multi.setMarks(BigDecimal.valueOf(3));
        BankQuestion q2 = questionBankService.create(facultyA.getId(), multi);
        assertThat(q2.getOptions().stream().filter(BankQuestionOption::isCorrect)).hasSize(2);

        // True/False
        QuestionFormRequest tf = new QuestionFormRequest();
        tf.setTopicId(topic.getId());
        tf.setQuestionType(QuestionType.TRUE_FALSE);
        tf.setQuestionText("Deadlock requires mutual exclusion.");
        tf.setCorrectAnswers(List.of("TRUE"));
        tf.setMarks(BigDecimal.ONE);
        BankQuestion q3 = questionBankService.create(facultyA.getId(), tf);
        assertThat(q3.getOptions()).hasSize(2);

        // Invalid SINGLE_MCQ with 2 answers rejected
        single.setCorrectAnswers(List.of("A", "B"));
        assertThatThrownBy(() -> questionBankService.create(facultyA.getId(), single))
                .isInstanceOf(IllegalArgumentException.class);

        // Search & archive
        assertThat(questionBankService.search(facultyA.getId(), subject.getId(), null, null, QuestionStatus.ACTIVE, "scheduler"))
                .hasSize(1);
        questionBankService.archive(q1.getId(), facultyA.getId());
        assertThat(questionBankService.search(facultyA.getId(), null, null, null, QuestionStatus.ARCHIVED, null))
                .hasSize(1);

        // Faculty B cannot view or archive Faculty A's question
        assertThatThrownBy(() -> questionBankService.archive(q2.getId(), facultyB.getId()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void csvImportPreviewValidatesInvalidAndDuplicateRowsAndConfirms() {
        Subject sub = subjectService.create(facultyA.getId(), "Networks");
        Topic top = topicService.create(sub.getId(), facultyA.getId(), "TCP");
        QuestionFormRequest existing = new QuestionFormRequest();
        existing.setTopicId(top.getId());
        existing.setQuestionType(QuestionType.TRUE_FALSE);
        existing.setQuestionText("TCP is connection-oriented.");
        existing.setCorrectAnswers(List.of("TRUE"));
        existing.setMarks(BigDecimal.ONE);
        questionBankService.create(facultyA.getId(), existing);

        String csv = """
                question_type,question,option_a,option_b,option_c,option_d,correct_answer,subject,topic,marks,explanation
                SINGLE_MCQ,What port does HTTPS use?,80,443,21,22,B,Networks,HTTP,2,Standard TLS port
                TRUE_FALSE,TCP is connection-oriented.,True,False,,,TRUE,Networks,TCP,1,Duplicate check
                SINGLE_MCQ,Broken question missing answer,A,B,,,Z,Networks,HTTP,1,Bad option
                """;
        MockMultipartFile file = new MockMultipartFile(
                "file", "questions.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

        QuestionImportBatch batch = importService.previewImport(facultyA.getId(), file);
        assertThat(batch.getTotalRows()).isEqualTo(3);
        assertThat(batch.getValidRows()).isEqualTo(1);
        assertThat(batch.getDuplicateRows()).isEqualTo(1);
        assertThat(batch.getInvalidRows()).isEqualTo(1);
        assertThat(batch.getRows()).anyMatch(r -> r.getValidationStatus() == RowValidationStatus.INVALID
                && r.getErrorDetails().contains("missing/invalid option"));

        // Exclude the duplicate warning row on confirm
        Long dupRowId = batch.getRows().stream()
                .filter(r -> r.getValidationStatus() == RowValidationStatus.DUPLICATE_WARNING)
                .findFirst().orElseThrow().getId();

        int importedCount = importService.confirmImport(batch.getId(), facultyA.getId(), List.of(dupRowId));
        assertThat(importedCount).isEqualTo(1);

        QuestionImportBatch confirmed = importService.getBatchForFaculty(batch.getId(), facultyA.getId());
        assertThat(confirmed.getImportStatus()).isEqualTo(ImportStatus.CONFIRMED);
        assertThat(questionBankService.search(facultyA.getId(), null, null, null, null, "HTTPS")).hasSize(1);
    }

    @Test
    void xlsxTemplateImportWorksEndToEnd() {
        byte[] xlsxBytes = importService.generateXlsxTemplate();
        MockMultipartFile file = new MockMultipartFile(
                "file", "template.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                xlsxBytes);

        QuestionImportBatch batch = importService.previewImport(facultyA.getId(), file);
        assertThat(batch.getTotalRows()).isEqualTo(3);
        assertThat(batch.getValidRows()).isEqualTo(3);
        assertThat(batch.getInvalidRows()).isEqualTo(0);

        int imported = importService.confirmImport(batch.getId(), facultyA.getId(), List.of());
        assertThat(imported).isEqualTo(3);
    }
}
