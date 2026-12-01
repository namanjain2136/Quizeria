package com.quizeria.attempt;

import com.quizeria.assessment.Assessment;
import com.quizeria.assessment.AssessmentLifecycleStatus;
import com.quizeria.assessment.AssessmentOptionOrderHelper;
import com.quizeria.evaluation.EvaluationService;
import com.quizeria.security.CustomUserDetails;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/student")
@PreAuthorize("hasRole('STUDENT')")
public class StudentAssessmentController {

    private final AttemptService attemptService;
    private final EvaluationService evaluationService;

    public StudentAssessmentController(AttemptService attemptService, EvaluationService evaluationService) {
        this.attemptService = attemptService;
        this.evaluationService = evaluationService;
    }

    @GetMapping
    public String dashboard(@AuthenticationPrincipal CustomUserDetails student, Model model) {
        List<AttemptService.StudentAssessmentItem> all = attemptService.getStudentAssessments(student.getId());

        List<AttemptService.StudentAssessmentItem> live = all.stream()
                .filter(i -> i.effectiveStatus() == AssessmentLifecycleStatus.LIVE
                        && (i.attempt() == null || !i.attempt().isFinalized()))
                .toList();
        List<AttemptService.StudentAssessmentItem> upcoming = all.stream()
                .filter(i -> i.effectiveStatus() == AssessmentLifecycleStatus.SCHEDULED)
                .toList();
        List<AttemptService.StudentAssessmentItem> completed = all.stream()
                .filter(i -> (i.attempt() != null && i.attempt().isFinalized())
                        || i.effectiveStatus() == AssessmentLifecycleStatus.CLOSED)
                .toList();

        model.addAttribute("liveItems", live);
        model.addAttribute("upcomingItems", upcoming);
        model.addAttribute("completedItems", completed);
        model.addAttribute("studentName", student.getName());
        return "student/dashboard";
    }

    @PostMapping("/assessments/join")
    public String joinByCode(@RequestParam("quizCode") String quizCode,
                             @AuthenticationPrincipal CustomUserDetails student,
                             RedirectAttributes redirectAttributes) {
        try {
            Assessment assessment = attemptService.findEligibleByCode(quizCode, student.getId());
            return "redirect:/student/assessments/" + assessment.getId();
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
            return "redirect:/student";
        }
    }

    @GetMapping("/assessments/code/{quizCode}")
    public String joinByLink(@PathVariable String quizCode,
                             @AuthenticationPrincipal CustomUserDetails student,
                             RedirectAttributes redirectAttributes) {
        try {
            Assessment assessment = attemptService.findEligibleByCode(quizCode, student.getId());
            return "redirect:/student/assessments/" + assessment.getId();
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
            return "redirect:/student";
        }
    }

    @GetMapping("/assessments/{id}")
    public String viewInstructions(@PathVariable Long id,
                                   @AuthenticationPrincipal CustomUserDetails student,
                                   Model model,
                                   RedirectAttributes redirectAttributes) {
        try {
            Assessment assessment = attemptService.findEligibleById(id, student.getId());
            model.addAttribute("assessment", assessment);
            return "student/instructions";
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
            return "redirect:/student";
        }
    }

    @PostMapping("/assessments/{id}/start")
    public String startOrResume(@PathVariable Long id,
                                @AuthenticationPrincipal CustomUserDetails student,
                                RedirectAttributes redirectAttributes) {
        try {
            Attempt attempt = attemptService.startOrResumeAttempt(id, student.getId());
            if (attempt.isFinalized()) {
                return "redirect:/student/attempts/" + attempt.getId() + "/submitted";
            }
            return "redirect:/student/attempts/" + attempt.getId();
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
            return "redirect:/student/assessments/" + id;
        }
    }

    @GetMapping("/attempts/{attemptId}")
    public String takeAssessment(@PathVariable Long attemptId,
                                 @AuthenticationPrincipal CustomUserDetails student,
                                 Model model) {
        Attempt attempt = attemptService.getOwnedAttemptAndSyncExpiry(attemptId, student.getId());
        if (attempt.isFinalized()) {
            return "redirect:/student/attempts/" + attemptId + "/submitted";
        }

        List<AttemptQuestion> assigned = attemptService.getAssignedQuestions(attemptId);
        Map<Long, Response> responses = attemptService.getResponsesByQuestionId(attemptId);
        long remainingSeconds = Math.max(0, Duration.between(LocalDateTime.now(), attempt.getDeadlineAt()).getSeconds());

        model.addAttribute("attempt", attempt);
        model.addAttribute("assessment", attempt.getAssessment());
        model.addAttribute("assignedQuestions", assigned);
        model.addAttribute("responses", responses);
        model.addAttribute("remainingSeconds", remainingSeconds);
        model.addAttribute("optionHelper", AssessmentOptionOrderHelper.INSTANCE);
        return "student/take-assessment";
    }

    @PostMapping("/attempts/{attemptId}/submit")
    public String submitAttempt(@PathVariable Long attemptId,
                                @AuthenticationPrincipal CustomUserDetails student) {
        attemptService.submitAttempt(attemptId, student.getId());
        return "redirect:/student/attempts/" + attemptId + "/submitted";
    }

    @GetMapping("/attempts/{attemptId}/submitted")
    public String submittedPage(@PathVariable Long attemptId,
                                @AuthenticationPrincipal CustomUserDetails student,
                                Model model) {
        Attempt attempt = attemptService.getOwnedAttemptAndSyncExpiry(attemptId, student.getId());
        model.addAttribute("attempt", attempt);
        model.addAttribute("assessment", attempt.getAssessment());
        return "student/submitted";
    }

    @GetMapping("/attempts/{attemptId}/result")
    public String viewResult(@PathVariable Long attemptId,
                             @AuthenticationPrincipal CustomUserDetails student,
                             Model model,
                             RedirectAttributes redirectAttributes) {
        try {
            EvaluationService.StudentResultView view = evaluationService.getStudentResultView(attemptId, student.getId());
            model.addAttribute("resultView", view);
            return "student/result";
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
            return "redirect:/student/attempts/" + attemptId + "/submitted";
        }
    }
}
