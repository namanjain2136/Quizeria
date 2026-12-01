package com.quizeria.notification;

public interface EmailService {
    void sendVerificationEmail(String toEmail, String name, String verificationUrl);
    void sendPasswordResetEmail(String toEmail, String name, String resetUrl);
    void sendFacultyStatusEmail(String toEmail, String name, boolean approved, String reason);
}
