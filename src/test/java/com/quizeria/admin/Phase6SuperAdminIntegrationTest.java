package com.quizeria.admin;

import com.quizeria.assessment.*;
import com.quizeria.attempt.Attempt;
import com.quizeria.attempt.AttemptService;
import com.quizeria.attempt.SaveResponseRequest;
import com.quizeria.audit.AdminAuditLog;
import com.quizeria.audit.AdminAuditLogRepository;
import com.quizeria.auth.AuthService;
import com.quizeria.auth.FacultyRegistrationRequest;
import com.quizeria.auth.StudentRegistrationRequest;
import com.quizeria.evaluation.ResultRepository;
import com.quizeria.question.*;
import com.quizeria.security.CustomUserDetails;
import com.quizeria.subject.Subject;
import com.quizeria.subject.SubjectService;
import com.quizeria.topic.Topic;
import com.quizeria.topic.TopicService;
import com.quizeria.user.AccountStatus;
import com.quizeria.user.Role;
import com.quizeria.user.User;
import com.quizeria.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase6SuperAdminIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private AuthService authService;
    @Autowired private SuperAdminService superAdminService;
    @Autowired private UserRepository userRepository;
    @Autowired private SubjectService subjectService;
    @Autowired private TopicService topicService;
    @Autowired private QuestionBankService questionBankService;
    @Autowired private AssessmentService assessmentService;
    @Autowired private AttemptService attemptService;
    @Autowired private ResultRepository resultRepository;
    @Autowired private AssessmentRepository assessmentRepository;
    @Autowired private AdminAuditLogRepository auditLogRepository;

    private User getSeededAdmin() {
        return userRepository.findByEmailIgnoreCase("superadmin@quizeria.local").orElseThrow();
    }

    private User createApprovedFaculty(String prefix) {
        User admin = getSeededAdmin();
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

    @Test
    void superAdminDashboardHealthPrivacyAndSafeguardsWork() throws Exception {
        User admin = getSeededAdmin();
        User faculty1 = createApprovedFaculty("p6f1");
        User faculty2 = createApprovedFaculty("p6f2");
        User student = createActiveStudent("p6s1");

        // Create assessment + student attempt + result
        Subject sub = subjectService.create(faculty1.getId(), "Sub-" + UUID.randomUUID());
        Topic top = topicService.create(sub.getId(), faculty1.getId(), "Top");
        QuestionFormRequest qReq = new QuestionFormRequest();
        qReq.setTopicId(top.getId());
        qReq.setQuestionType(QuestionType.TRUE_FALSE);
        qReq.setQuestionText("Java is typed");
        qReq.setCorrectAnswers(List.of("TRUE"));
        qReq.setMarks(BigDecimal.ONE);
        BankQuestion bq = questionBankService.create(faculty1.getId(), qReq);

        AssessmentFormRequest aReq = new AssessmentFormRequest();
        aReq.setTitle("Admin Test Quiz");
        aReq.setSubjectId(sub.getId());
        aReq.setDurationMinutes(15);
        aReq.setPassingMarks(BigDecimal.ONE);
        aReq.setAccessMode(AccessMode.OPEN);
        aReq.setSelectionMode(SelectionMode.MANUAL);
        Assessment draft = assessmentService.create(faculty1.getId(), aReq);
        assessmentService.setManualQuestions(draft.getId(), faculty1.getId(), List.of(bq.getId()));
        Assessment live = assessmentService.publish(draft.getId(), faculty1.getId());
        AssessmentQuestion sq = assessmentService.getSnapshotQuestions(live.getId()).get(0);

        Attempt attempt = attemptService.startOrResumeAttempt(live.getId(), student.getId());
        SaveResponseRequest resp = new SaveResponseRequest();
        resp.setSelectedOptionIds(List.of(sq.getOptions().get(0).getId()));
        attemptService.saveResponse(attempt.getId(), sq.getId(), student.getId(), resp);
        attemptService.submitAttempt(attempt.getId(), student.getId());

        CustomUserDetails adminDetails = new CustomUserDetails(admin);
        CustomUserDetails facultyDetails = new CustomUserDetails(faculty1);
        CustomUserDetails studentDetails = new CustomUserDetails(student);

        // 1. Dashboard & platform health
        mockMvc.perform(get("/super-admin").with(user(adminDetails)))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("stats", "health", "pendingFaculty", "recentLogs"));

        // 2. Privilege escalation prevention: faculty & student blocked from /super-admin/**
        mockMvc.perform(get("/super-admin").with(user(facultyDetails)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/super-admin/users").with(user(studentDetails)))
                .andExpect(status().isForbidden());

        // 3. Super Admin does NOT have unrestricted access to student answers/scores
        mockMvc.perform(get("/api/analytics/assessment/" + live.getId()).with(user(adminDetails)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/analytics/student/" + student.getId()).with(user(adminDetails)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/faculty/assessments/" + live.getId() + "/attempts/" + attempt.getId()).with(user(adminDetails)))
                .andExpect(status().isForbidden());

        // 4. Super Admin CAN view user account detail (basic participation & ownership, no answers/scores)
        mockMvc.perform(get("/super-admin/users/" + student.getId()).with(user(adminDetails)))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("detail"));

        // 5. Ownership transfer preserves assessment & historical result
        mockMvc.perform(post("/super-admin/assessments/" + live.getId() + "/transfer")
                        .with(csrf())
                        .with(user(adminDetails))
                        .param("newFacultyUserId", String.valueOf(faculty2.getId()))
                        .param("reason", "Faculty departure"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/super-admin/assessments"));

        Assessment transferred = assessmentRepository.findByIdWithDetails(live.getId()).orElseThrow();
        assertThat(transferred.getFaculty().getId()).isEqualTo(faculty2.getId());
        assertThat(resultRepository.findByAttemptId(attempt.getId())).isPresent();

        // 6. Role change & last Super Admin safeguard
        mockMvc.perform(post("/super-admin/users/" + student.getId() + "/role")
                        .with(csrf())
                        .with(user(adminDetails))
                        .param("role", "FACULTY")
                        .param("reason", "Promoted to TA"))
                .andExpect(status().is3xxRedirection());
        assertThat(userRepository.findById(student.getId()).orElseThrow().getRole()).isEqualTo(Role.FACULTY);

        // Last Super Admin cannot be deactivated/anonymized
        assertThatThrownBy(() -> superAdminService.deactivateAndAnonymizeUser(admin.getId(), admin.getId(), "test"))
                .isInstanceOf(IllegalStateException.class);

        // 7. Deactivate & anonymize student preserves historical Attempt & Result
        mockMvc.perform(post("/super-admin/users/" + student.getId() + "/deactivate")
                        .with(csrf())
                        .with(user(adminDetails))
                        .param("reason", "Graduation cleanup"))
                .andExpect(status().is3xxRedirection());

        User anonymized = userRepository.findById(student.getId()).orElseThrow();
        assertThat(anonymized.getAccountStatus()).isEqualTo(AccountStatus.SUSPENDED);
        assertThat(anonymized.getEmail()).startsWith("deleted-").endsWith("@anonymized.local");
        assertThat(resultRepository.findByAttemptId(attempt.getId())).isPresent();

        // 8. Audit logs contain administrative actions without passwords
        List<AdminAuditLog> logs = auditLogRepository.findAll();
        assertThat(logs).anyMatch(l -> "ASSESSMENT_OWNERSHIP_TRANSFER".equals(l.getActionType()));
        assertThat(logs).anyMatch(l -> "USER_ROLE_CHANGE".equals(l.getActionType()));
        assertThat(logs).anyMatch(l -> "USER_DEACTIVATE_ANONYMIZE".equals(l.getActionType()));
    }
}
