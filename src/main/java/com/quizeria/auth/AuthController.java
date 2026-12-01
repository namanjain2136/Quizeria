package com.quizeria.auth;

import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping("/register/student")
    public String showStudentRegisterForm(Model model) {
        if (!model.containsAttribute("studentForm")) {
            model.addAttribute("studentForm", new StudentRegistrationRequest());
        }
        return "auth/register-student";
    }

    @PostMapping("/register/student")
    public String registerStudent(@Valid @ModelAttribute("studentForm") StudentRegistrationRequest request,
                                  BindingResult bindingResult,
                                  Model model,
                                  RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            return "auth/register-student";
        }
        try {
            authService.registerStudent(request);
            redirectAttributes.addFlashAttribute("success",
                    "Registration successful! Please check your email to verify your account before signing in.");
            return "redirect:/login";
        } catch (IllegalArgumentException ex) {
            model.addAttribute("error", ex.getMessage());
            return "auth/register-student";
        }
    }

    @GetMapping("/register/faculty")
    public String showFacultyRegisterForm(Model model) {
        if (!model.containsAttribute("facultyForm")) {
            model.addAttribute("facultyForm", new FacultyRegistrationRequest());
        }
        return "auth/register-faculty";
    }

    @PostMapping("/register/faculty")
    public String registerFaculty(@Valid @ModelAttribute("facultyForm") FacultyRegistrationRequest request,
                                  BindingResult bindingResult,
                                  Model model,
                                  RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            return "auth/register-faculty";
        }
        try {
            authService.registerFaculty(request);
            redirectAttributes.addFlashAttribute("success",
                    "Faculty registration submitted! Your account is pending Super Admin approval.");
            return "redirect:/login";
        } catch (IllegalArgumentException ex) {
            model.addAttribute("error", ex.getMessage());
            return "auth/register-faculty";
        }
    }

    @GetMapping("/verify-email")
    public String verifyEmail(@RequestParam("token") String token, Model model) {
        try {
            authService.verifyEmail(token);
            model.addAttribute("verified", true);
            model.addAttribute("message", "Your email has been verified. You can now sign in.");
        } catch (IllegalArgumentException ex) {
            model.addAttribute("verified", false);
            model.addAttribute("message", ex.getMessage());
        }
        return "auth/verify-email";
    }

    @GetMapping("/forgot-password")
    public String showForgotPasswordForm() {
        return "auth/forgot-password";
    }

    @PostMapping("/forgot-password")
    public String handleForgotPassword(@RequestParam("email") String email, RedirectAttributes redirectAttributes) {
        authService.requestPasswordReset(email);
        redirectAttributes.addFlashAttribute("success",
                "If an active account exists for that email, a password reset link has been sent.");
        return "redirect:/auth/forgot-password";
    }

    @GetMapping("/reset-password")
    public String showResetPasswordForm(@RequestParam("token") String token, Model model) {
        PasswordResetRequest form = new PasswordResetRequest();
        form.setToken(token);
        model.addAttribute("resetForm", form);
        return "auth/reset-password";
    }

    @PostMapping("/reset-password")
    public String handleResetPassword(@Valid @ModelAttribute("resetForm") PasswordResetRequest request,
                                      BindingResult bindingResult,
                                      Model model,
                                      RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            return "auth/reset-password";
        }
        try {
            authService.resetPassword(request.getToken(), request.getNewPassword());
            redirectAttributes.addFlashAttribute("success", "Password reset successful. Please sign in.");
            return "redirect:/login";
        } catch (IllegalArgumentException ex) {
            model.addAttribute("error", ex.getMessage());
            return "auth/reset-password";
        }
    }
}
