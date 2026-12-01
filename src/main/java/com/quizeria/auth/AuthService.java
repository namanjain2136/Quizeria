package com.quizeria.auth;

import com.quizeria.notification.EmailService;
import com.quizeria.user.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Optional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final FacultyProfileRepository facultyProfileRepository;
    private final EmailVerificationTokenRepository verificationTokenRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final String baseUrl;

    public AuthService(UserRepository userRepository,
                       FacultyProfileRepository facultyProfileRepository,
                       EmailVerificationTokenRepository verificationTokenRepository,
                       PasswordResetTokenRepository passwordResetTokenRepository,
                       PasswordEncoder passwordEncoder,
                       EmailService emailService,
                       @Value("${quizeria.app.base-url:http://localhost:10000}") String baseUrl) {
        this.userRepository = userRepository;
        this.facultyProfileRepository = facultyProfileRepository;
        this.verificationTokenRepository = verificationTokenRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    @Transactional
    public User registerStudent(StudentRegistrationRequest request) {
        String email = normalizeEmail(request.getEmail());
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new IllegalArgumentException("An account with this email already exists.");
        }

        User user = new User();
        user.setName(request.getName().trim());
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        user.setRole(Role.STUDENT);
        user.setAccountStatus(AccountStatus.PENDING_VERIFICATION);
        user.setEmailVerified(false);
        User saved = userRepository.save(user);

        String rawToken = createVerificationToken(saved);
        emailService.sendVerificationEmail(saved.getEmail(), saved.getName(),
                baseUrl + "/auth/verify-email?token=" + rawToken);
        return saved;
    }

    @Transactional
    public User registerFaculty(FacultyRegistrationRequest request) {
        String email = normalizeEmail(request.getEmail());
        Optional<User> existingOpt = userRepository.findByEmailIgnoreCase(email);

        if (existingOpt.isPresent()) {
            User existing = existingOpt.get();
            if (existing.getRole() == Role.FACULTY && existing.getAccountStatus() == AccountStatus.REJECTED) {
                return reapplyRejectedFaculty(existing, request);
            }
            throw new IllegalArgumentException("An account with this email already exists.");
        }

        User user = new User();
        user.setName(request.getName().trim());
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        user.setRole(Role.FACULTY);
        user.setAccountStatus(AccountStatus.PENDING_APPROVAL);
        user.setEmailVerified(true);
        User savedUser = userRepository.save(user);

        FacultyProfile profile = new FacultyProfile();
        profile.setUser(savedUser);
        applyProfileFields(profile, request);
        profile.setApprovalStatus(ApprovalStatus.PENDING);
        facultyProfileRepository.save(profile);

        return savedUser;
    }

    private User reapplyRejectedFaculty(User existing, FacultyRegistrationRequest request) {
        if (!passwordEncoder.matches(request.getPassword(), existing.getPasswordHash())) {
            throw new IllegalArgumentException("An account with this email already exists.");
        }
        existing.setName(request.getName().trim());
        existing.setAccountStatus(AccountStatus.PENDING_APPROVAL);
        userRepository.save(existing);

        FacultyProfile profile = facultyProfileRepository.findByUserId(existing.getId())
                .orElseGet(() -> {
                    FacultyProfile fp = new FacultyProfile();
                    fp.setUser(existing);
                    return fp;
                });
        applyProfileFields(profile, request);
        profile.setApprovalStatus(ApprovalStatus.PENDING);
        profile.setRejectionReason(null);
        profile.setReviewedBy(null);
        profile.setReviewedAt(null);
        facultyProfileRepository.save(profile);
        return existing;
    }

    private void applyProfileFields(FacultyProfile profile, FacultyRegistrationRequest request) {
        profile.setDepartment(request.getDepartment().trim());
        profile.setDesignation(request.getDesignation().trim());
        profile.setInstitution(request.getInstitution() != null ? request.getInstitution().trim() : null);
        profile.setBio(request.getBio() != null ? request.getBio().trim() : null);
    }

    @Transactional
    public void verifyEmail(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new IllegalArgumentException("Invalid verification token.");
        }
        String hash = TokenHashUtil.sha256Hex(rawToken.trim());
        EmailVerificationToken token = verificationTokenRepository.findByTokenHashWithUser(hash)
                .orElseThrow(() -> new IllegalArgumentException("Invalid verification token."));

        LocalDateTime now = LocalDateTime.now();
        if (!token.isUsable(now)) {
            throw new IllegalArgumentException("Verification token has expired or already been used.");
        }

        token.setUsedAt(now);
        verificationTokenRepository.save(token);

        User user = token.getUser();
        user.setEmailVerified(true);
        if (user.getAccountStatus() == AccountStatus.PENDING_VERIFICATION) {
            user.setAccountStatus(AccountStatus.ACTIVE);
        }
        userRepository.save(user);
    }

    @Transactional
    public void requestPasswordReset(String emailInput) {
        if (emailInput == null || emailInput.isBlank()) {
            return;
        }
        userRepository.findByEmailIgnoreCase(normalizeEmail(emailInput)).ifPresent(user -> {
            if (user.getAccountStatus() == AccountStatus.SUSPENDED) {
                return;
            }
            String rawToken = TokenHashUtil.generateRawToken();
            PasswordResetToken token = new PasswordResetToken();
            token.setUser(user);
            token.setTokenHash(TokenHashUtil.sha256Hex(rawToken));
            token.setExpiresAt(LocalDateTime.now().plusHours(1));
            passwordResetTokenRepository.save(token);

            emailService.sendPasswordResetEmail(user.getEmail(), user.getName(),
                    baseUrl + "/auth/reset-password?token=" + rawToken);
        });
    }

    @Transactional
    public void resetPassword(String rawToken, String newPassword) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new IllegalArgumentException("Invalid password reset token.");
        }
        String hash = TokenHashUtil.sha256Hex(rawToken.trim());
        PasswordResetToken token = passwordResetTokenRepository.findByTokenHashWithUser(hash)
                .orElseThrow(() -> new IllegalArgumentException("Invalid password reset token."));

        LocalDateTime now = LocalDateTime.now();
        if (!token.isUsable(now)) {
            throw new IllegalArgumentException("Password reset token has expired or already been used.");
        }

        token.setUsedAt(now);
        passwordResetTokenRepository.save(token);

        User user = token.getUser();
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);
    }

    private String createVerificationToken(User user) {
        String rawToken = TokenHashUtil.generateRawToken();
        EmailVerificationToken token = new EmailVerificationToken();
        token.setUser(user);
        token.setTokenHash(TokenHashUtil.sha256Hex(rawToken));
        token.setExpiresAt(LocalDateTime.now().plusHours(24));
        verificationTokenRepository.save(token);
        return rawToken;
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
