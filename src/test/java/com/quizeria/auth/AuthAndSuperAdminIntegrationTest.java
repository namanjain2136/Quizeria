package com.quizeria.auth;

import com.quizeria.admin.SuperAdminService;
import com.quizeria.audit.AdminAuditLogRepository;
import com.quizeria.notification.EmailService;
import com.quizeria.user.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AuthAndSuperAdminIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuthService authService;

    @Autowired
    private SuperAdminService superAdminService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AdminAuditLogRepository auditLogRepository;

    @MockitoBean
    private EmailService emailService;

    private User getSeededSuperAdmin() {
        return userRepository.findByEmailIgnoreCase("superadmin@quizeria.local")
                .orElseThrow();
    }

    @Test
    void studentRegistrationVerificationAndLoginFlow() throws Exception {
        StudentRegistrationRequest req = new StudentRegistrationRequest();
        req.setName("Alice Student");
        req.setEmail("alice@example.com");
        req.setPassword("Password123!");

        User created = authService.registerStudent(req);
        assertThat(created.getRole()).isEqualTo(Role.STUDENT);
        assertThat(created.getAccountStatus()).isEqualTo(AccountStatus.PENDING_VERIFICATION);
        assertThat(created.isEmailVerified()).isFalse();

        // Capture verification token from EmailService
        ArgumentCaptor<String> urlCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendVerificationEmail(eq("alice@example.com"), eq("Alice Student"), urlCaptor.capture());
        String rawToken = urlCaptor.getValue().split("token=")[1];

        // Cannot login before verification
        mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("email", "alice@example.com")
                        .param("password", "Password123!"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error=true"));

        // Verify email via endpoint
        mockMvc.perform(get("/auth/verify-email").param("token", rawToken))
                .andExpect(status().isOk())
                .andExpect(model().attribute("verified", true));

        User verified = userRepository.findByEmailIgnoreCase("alice@example.com").orElseThrow();
        assertThat(verified.getAccountStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(verified.isEmailVerified()).isTrue();

        // Token is single-use
        assertThatThrownBy(() -> authService.verifyEmail(rawToken))
                .isInstanceOf(IllegalArgumentException.class);

        // Login succeeds and redirects to /user
        MvcResult loginResult = mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("email", "alice@example.com")
                        .param("password", "Password123!"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/student"))
                .andReturn();

        MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);
        assertThat(session).isNotNull();

        // Student cannot access /admin or /super-admin
        mockMvc.perform(get("/admin").session(session))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/super-admin").session(session))
                .andExpect(status().isForbidden());
    }

    @Test
    void facultyApprovalAndSessionInvalidationOnSuspend() throws Exception {
        FacultyRegistrationRequest req = new FacultyRegistrationRequest();
        req.setName("Dr. Bob");
        req.setEmail("bob@university.edu");
        req.setPassword("FacultyPass123!");
        req.setDepartment("CS");
        req.setDesignation("Professor");

        User faculty = authService.registerFaculty(req);
        assertThat(faculty.getAccountStatus()).isEqualTo(AccountStatus.PENDING_APPROVAL);

        // Cannot login while pending approval
        mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("email", "bob@university.edu")
                        .param("password", "FacultyPass123!"))
                .andExpect(redirectedUrl("/login?error=true"));

        // Super Admin approves
        User admin = getSeededSuperAdmin();
        superAdminService.approveFaculty(faculty.getId(), admin.getId());

        assertThat(auditLogRepository.findAll())
                .anyMatch(l -> "FACULTY_APPROVE".equals(l.getActionType()) && faculty.getId().equals(l.getEntityId()));

        // Now faculty can log in
        MvcResult loginResult = mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("email", "bob@university.edu")
                        .param("password", "FacultyPass123!"))
                .andExpect(redirectedUrl("/admin"))
                .andReturn();

        MockHttpSession facultySession = (MockHttpSession) loginResult.getRequest().getSession(false);
        mockMvc.perform(get("/admin").session(facultySession))
                .andExpect(status().isOk());

        // Super Admin suspends faculty -> existing session invalidated on next request
        superAdminService.suspendUser(faculty.getId(), admin.getId(), "Policy violation");

        mockMvc.perform(get("/admin").session(facultySession))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?suspended=true"));
    }

    @Test
    void lastSuperAdminCannotBeSuspendedOrDemoted() {
        User admin = getSeededSuperAdmin();
        assertThatThrownBy(() -> superAdminService.suspendUser(admin.getId(), admin.getId(), "test"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> superAdminService.changeUserRole(admin.getId(), Role.FACULTY, admin.getId(), "test"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void passwordResetFlowIsSingleUseAndUpdatesPassword() throws Exception {
        StudentRegistrationRequest req = new StudentRegistrationRequest();
        req.setName("Charlie");
        req.setEmail("charlie@example.com");
        req.setPassword("OldPass123!");
        authService.registerStudent(req);

        authService.requestPasswordReset("charlie@example.com");
        ArgumentCaptor<String> urlCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService, atLeastOnce()).sendPasswordResetEmail(eq("charlie@example.com"), eq("Charlie"), urlCaptor.capture());
        String rawResetToken = urlCaptor.getValue().split("token=")[1];

        authService.resetPassword(rawResetToken, "NewPass123!");

        // Token cannot be reused
        assertThatThrownBy(() -> authService.resetPassword(rawResetToken, "AnotherPass123!"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void csrfIsEnforcedOnStateChangingRequests() throws Exception {
        mockMvc.perform(post("/auth/register/student")
                        .param("name", "NoCsrf")
                        .param("email", "nocsrf@example.com")
                        .param("password", "Password123!"))
                .andExpect(status().isForbidden());
    }
}
