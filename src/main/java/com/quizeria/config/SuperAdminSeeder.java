package com.quizeria.config;

import com.quizeria.user.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Component
public class SuperAdminSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SuperAdminSeeder.class);

    private final UserRepository userRepository;
    private final FacultyProfileRepository facultyProfileRepository;
    private final PasswordEncoder passwordEncoder;
    private final String superAdminEmail;
    private final String superAdminPassword;
    private final String superAdminName;
    private final boolean seedDemoUsers;

    public SuperAdminSeeder(UserRepository userRepository,
                            FacultyProfileRepository facultyProfileRepository,
                            PasswordEncoder passwordEncoder,
                            @Value("${quizeria.seed.super-admin.email:superadmin@quizeria.local}") String superAdminEmail,
                            @Value("${quizeria.seed.super-admin.password:Admin@123456}") String superAdminPassword,
                            @Value("${quizeria.seed.super-admin.name:Super Admin}") String superAdminName,
                            @Value("${quizeria.seed.demo-users:false}") boolean seedDemoUsers) {
        this.userRepository = userRepository;
        this.facultyProfileRepository = facultyProfileRepository;
        this.passwordEncoder = passwordEncoder;
        this.superAdminEmail = superAdminEmail.trim().toLowerCase(Locale.ROOT);
        this.superAdminPassword = superAdminPassword;
        this.superAdminName = superAdminName.trim();
        this.seedDemoUsers = seedDemoUsers;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (userRepository.countByRole(Role.SUPER_ADMIN) == 0 && !superAdminEmail.isBlank() && !superAdminPassword.isBlank()) {
            User admin = new User();
            admin.setName(superAdminName);
            admin.setEmail(superAdminEmail);
            admin.setPasswordHash(passwordEncoder.encode(superAdminPassword));
            admin.setRole(Role.SUPER_ADMIN);
            admin.setAccountStatus(AccountStatus.ACTIVE);
            admin.setEmailVerified(true);
            userRepository.save(admin);
            log.info("Seeded initial Super Admin account: {}", superAdminEmail);
        }

        if (seedDemoUsers) {
            seedDemoFacultyIfAbsent();
            seedDemoStudentIfAbsent();
        }
    }

    private void seedDemoFacultyIfAbsent() {
        String email = "faculty@quizeria.local";
        if (!userRepository.existsByEmailIgnoreCase(email)) {
            User faculty = new User();
            faculty.setName("Demo Faculty");
            faculty.setEmail(email);
            faculty.setPasswordHash(passwordEncoder.encode("Faculty@123"));
            faculty.setRole(Role.FACULTY);
            faculty.setAccountStatus(AccountStatus.ACTIVE);
            faculty.setEmailVerified(true);
            User saved = userRepository.save(faculty);

            FacultyProfile profile = new FacultyProfile();
            profile.setUser(saved);
            profile.setDepartment("Computer Science");
            profile.setDesignation("Assistant Professor");
            profile.setInstitution("Quizeria Demo");
            profile.setApprovalStatus(ApprovalStatus.APPROVED);
            facultyProfileRepository.save(profile);
        }
    }

    private void seedDemoStudentIfAbsent() {
        String email = "student@quizeria.local";
        if (!userRepository.existsByEmailIgnoreCase(email)) {
            User student = new User();
            student.setName("Demo Student");
            student.setEmail(email);
            student.setPasswordHash(passwordEncoder.encode("Student@123"));
            student.setRole(Role.STUDENT);
            student.setAccountStatus(AccountStatus.ACTIVE);
            student.setEmailVerified(true);
            userRepository.save(student);
        }
    }
}
