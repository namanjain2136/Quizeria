package com.quizeria.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class SmtpEmailService implements EmailService {

    private static final Logger log = LoggerFactory.getLogger(SmtpEmailService.class);

    private final JavaMailSender mailSender;
    private final String fromAddress;
    private final boolean mailConfigured;

    public SmtpEmailService(ObjectProvider<JavaMailSender> mailSenderProvider,
                            @Value("${quizeria.mail.from:noreply@quizeria.local}") String fromAddress,
                            @Value("${spring.mail.host:}") String mailHost) {
        this.mailSender = mailSenderProvider.getIfAvailable();
        this.fromAddress = fromAddress;
        this.mailConfigured = this.mailSender != null && mailHost != null && !mailHost.isBlank();
    }

    @Override
    public void sendVerificationEmail(String toEmail, String name, String verificationUrl) {
        String subject = "Verify your Quizeria account";
        String body = """
                Hello %s,

                Welcome to Quizeria! Please verify your email address by clicking the link below:
                %s

                This link expires in 24 hours and can only be used once.
                """.formatted(name, verificationUrl);
        dispatch(toEmail, subject, body);
    }

    @Override
    public void sendPasswordResetEmail(String toEmail, String name, String resetUrl) {
        String subject = "Reset your Quizeria password";
        String body = """
                Hello %s,

                We received a request to reset your Quizeria password. Use the link below to set a new password:
                %s

                This link expires in 1 hour and can only be used once. If you did not request this, ignore this email.
                """.formatted(name, resetUrl);
        dispatch(toEmail, subject, body);
    }

    @Override
    public void sendFacultyStatusEmail(String toEmail, String name, boolean approved, String reason) {
        String subject = approved
                ? "Your Quizeria faculty account has been approved"
                : "Update on your Quizeria faculty registration";
        String body = approved
                ? "Hello %s,\n\nYour faculty account has been approved. You can now sign in and create assessments.".formatted(name)
                : "Hello %s,\n\nYour faculty registration was not approved.%s".formatted(
                        name, (reason != null && !reason.isBlank()) ? "\nReason: " + reason : "");
        dispatch(toEmail, subject, body);
    }

    private void dispatch(String toEmail, String subject, String body) {
        if (!mailConfigured) {
            log.info("[DEV MAIL FALLBACK] To: {} | Subject: {} | Body:\n{}", toEmail, subject, body);
            return;
        }
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromAddress);
            message.setTo(toEmail);
            message.setSubject(subject);
            message.setText(body);
            mailSender.send(message);
        } catch (Exception ex) {
            log.error("Failed to send email to {}: {}", toEmail, ex.getMessage());
        }
    }
}
