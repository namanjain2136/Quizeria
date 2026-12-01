package com.quizeria.admin;

import com.quizeria.security.CustomUserDetails;
import com.quizeria.user.AccountStatus;
import com.quizeria.user.Role;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/super-admin")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class SuperAdminController {

    private final SuperAdminService superAdminService;

    public SuperAdminController(SuperAdminService superAdminService) {
        this.superAdminService = superAdminService;
    }

    @GetMapping
    public String dashboard(Model model) {
        model.addAttribute("stats", superAdminService.getDashboardStats());
        model.addAttribute("health", superAdminService.getPlatformHealth());
        model.addAttribute("pendingFaculty", superAdminService.getPendingFacultyApprovals());
        model.addAttribute("recentLogs", superAdminService.getRecentAuditLogs(10));
        return "super-admin/dashboard";
    }

    @GetMapping("/users")
    public String listUsers(@RequestParam(value = "role", required = false) Role role,
                            @RequestParam(value = "status", required = false) AccountStatus status,
                            @RequestParam(value = "q", required = false) String q,
                            Model model) {
        model.addAttribute("users", superAdminService.searchUsers(role, status, q));
        model.addAttribute("selectedRole", role);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("query", q);
        model.addAttribute("roles", Role.values());
        model.addAttribute("statuses", AccountStatus.values());
        return "super-admin/users";
    }

    @GetMapping("/faculty")
    public String listFacultyApprovals(Model model) {
        model.addAttribute("facultyProfiles", superAdminService.getAllFacultyProfiles());
        return "super-admin/faculty-approvals";
    }

    @PostMapping("/faculty/{userId}/approve")
    public String approveFaculty(@PathVariable Long userId,
                                 @AuthenticationPrincipal CustomUserDetails admin,
                                 RedirectAttributes redirectAttributes) {
        try {
            superAdminService.approveFaculty(userId, admin.getId());
            redirectAttributes.addFlashAttribute("success", "Faculty account approved.");
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/super-admin/faculty";
    }

    @PostMapping("/faculty/{userId}/reject")
    public String rejectFaculty(@PathVariable Long userId,
                                @RequestParam(value = "reason", required = false) String reason,
                                @AuthenticationPrincipal CustomUserDetails admin,
                                RedirectAttributes redirectAttributes) {
        try {
            superAdminService.rejectFaculty(userId, admin.getId(), reason);
            redirectAttributes.addFlashAttribute("success", "Faculty application rejected.");
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/super-admin/faculty";
    }

    @PostMapping("/users/{userId}/suspend")
    public String suspendUser(@PathVariable Long userId,
                              @RequestParam(value = "reason", required = false) String reason,
                              @AuthenticationPrincipal CustomUserDetails admin,
                              RedirectAttributes redirectAttributes) {
        try {
            superAdminService.suspendUser(userId, admin.getId(), reason);
            redirectAttributes.addFlashAttribute("success", "User account suspended.");
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/super-admin/users";
    }

    @PostMapping("/users/{userId}/activate")
    public String activateUser(@PathVariable Long userId,
                               @AuthenticationPrincipal CustomUserDetails admin,
                               RedirectAttributes redirectAttributes) {
        try {
            superAdminService.activateUser(userId, admin.getId());
            redirectAttributes.addFlashAttribute("success", "User account activated.");
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/super-admin/users";
    }

    @GetMapping("/audit-logs")
    public String viewAuditLogs(Model model) {
        model.addAttribute("logs", superAdminService.getRecentAuditLogs(100));
        return "super-admin/audit-logs";
    }

    @GetMapping("/users/{userId}")
    public String viewUserDetail(@PathVariable Long userId, Model model) {
        model.addAttribute("detail", superAdminService.getUserAccountDetail(userId));
        model.addAttribute("roles", Role.values());
        return "super-admin/user-detail";
    }

    @PostMapping("/users/{userId}/role")
    public String changeUserRole(@PathVariable Long userId,
                                 @RequestParam("role") Role role,
                                 @RequestParam(value = "reason", required = false) String reason,
                                 @AuthenticationPrincipal CustomUserDetails admin,
                                 RedirectAttributes redirectAttributes) {
        try {
            superAdminService.changeUserRole(userId, role, admin.getId(), reason);
            redirectAttributes.addFlashAttribute("success", "User role updated.");
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/super-admin/users/" + userId;
    }

    @PostMapping("/users/{userId}/deactivate")
    public String deactivateAndAnonymize(@PathVariable Long userId,
                                         @RequestParam(value = "reason", required = false) String reason,
                                         @AuthenticationPrincipal CustomUserDetails admin,
                                         RedirectAttributes redirectAttributes) {
        try {
            superAdminService.deactivateAndAnonymizeUser(userId, admin.getId(), reason);
            redirectAttributes.addFlashAttribute("success", "User deactivated and anonymized; historical records preserved.");
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/super-admin/users/" + userId;
    }

    @GetMapping("/assessments")
    public String listAssessments(Model model) {
        model.addAttribute("assessments", superAdminService.listAllAssessmentsForAdmin());
        model.addAttribute("activeFaculty", superAdminService.listActiveFaculty());
        return "super-admin/assessments";
    }

    @PostMapping("/assessments/{assessmentId}/transfer")
    public String transferAssessmentOwnership(@PathVariable Long assessmentId,
                                              @RequestParam("newFacultyUserId") Long newFacultyUserId,
                                              @RequestParam(value = "reason", required = false) String reason,
                                              @AuthenticationPrincipal CustomUserDetails admin,
                                              RedirectAttributes redirectAttributes) {
        try {
            superAdminService.transferAssessmentOwnership(assessmentId, newFacultyUserId, admin.getId(), reason);
            redirectAttributes.addFlashAttribute("success", "Assessment ownership transferred.");
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/super-admin/assessments";
    }
}
