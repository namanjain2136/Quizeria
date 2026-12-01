package com.quizeria.assessment;

import com.quizeria.evaluation.EvaluationService;
import com.quizeria.question.BankQuestion;
import com.quizeria.question.QuestionBankService;
import com.quizeria.question.QuestionStatus;
import com.quizeria.security.CustomUserDetails;
import com.quizeria.subject.SubjectService;
import com.quizeria.topic.TopicService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/faculty/assessments")
@PreAuthorize("hasRole('FACULTY')")
public class AssessmentController {

    private final AssessmentService assessmentService;
    private final SubjectService subjectService;
    private final TopicService topicService;
    private final QuestionBankService questionBankService;
    private final EvaluationService evaluationService;

    public AssessmentController(AssessmentService assessmentService,
                                SubjectService subjectService,
                                TopicService topicService,
                                QuestionBankService questionBankService,
                                EvaluationService evaluationService) {
        this.assessmentService = assessmentService;
        this.subjectService = subjectService;
        this.topicService = topicService;
        this.questionBankService = questionBankService;
        this.evaluationService = evaluationService;
    }

    @GetMapping
    public String listAssessments(@AuthenticationPrincipal CustomUserDetails faculty, Model model) {
        model.addAttribute("assessments", assessmentService.listForFaculty(faculty.getId()));
        return "faculty/assessments/list";
    }

    @GetMapping("/new")
    public String newAssessmentForm(@AuthenticationPrincipal CustomUserDetails faculty, Model model) {
        model.addAttribute("form", new AssessmentFormRequest());
        populateFormOptions(faculty.getId(), model, false, null);
        return "faculty/assessments/form";
    }

    @PostMapping
    public String createAssessment(@Valid @ModelAttribute("form") AssessmentFormRequest form,
                                   BindingResult bindingResult,
                                   @AuthenticationPrincipal CustomUserDetails faculty,
                                   Model model,
                                   RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            populateFormOptions(faculty.getId(), model, false, null);
            return "faculty/assessments/form";
        }
        try {
            Assessment created = assessmentService.create(faculty.getId(), form);
            redirectAttributes.addFlashAttribute("success", "Assessment draft created.");
            return "redirect:/faculty/assessments/" + created.getId();
        } catch (RuntimeException ex) {
            model.addAttribute("error", ex.getMessage());
            populateFormOptions(faculty.getId(), model, false, null);
            return "faculty/assessments/form";
        }
    }

    @GetMapping("/{id}")
    public String viewAssessment(@PathVariable Long id,
                                 @AuthenticationPrincipal CustomUserDetails faculty,
                                 Model model) {
        Assessment assessment = assessmentService.getOwned(id, faculty.getId());
        List<AssessmentQuestion> snapshots = assessmentService.getSnapshotQuestions(id);
        List<BankQuestion> bankQuestions = questionBankService.search(
                faculty.getId(), assessment.getSubject().getId(), null, null, QuestionStatus.ACTIVE, null);
        Set<Long> selectedIds = snapshots.stream()
                .map(AssessmentQuestion::getSourceQuestionId)
                .collect(Collectors.toSet());

        model.addAttribute("assessment", assessment);
        model.addAttribute("snapshots", snapshots);
        model.addAttribute("bankQuestions", bankQuestions);
        model.addAttribute("selectedIds", selectedIds);
        model.addAttribute("studentAccessList", assessmentService.getStudentAccessList(id));
        return "faculty/assessments/detail";
    }

    @PostMapping("/{id}/questions")
    public String saveManualQuestions(@PathVariable Long id,
                                      @RequestParam(value = "questionIds", required = false) List<Long> questionIds,
                                      @AuthenticationPrincipal CustomUserDetails faculty,
                                      RedirectAttributes redirectAttributes) {
        try {
            assessmentService.setManualQuestions(id, faculty.getId(), questionIds);
            redirectAttributes.addFlashAttribute("success", "Assessment questions updated.");
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/faculty/assessments/" + id;
    }

    @PostMapping("/{id}/publish")
    public String publish(@PathVariable Long id,
                          @AuthenticationPrincipal CustomUserDetails faculty,
                          RedirectAttributes redirectAttributes) {
        try {
            assessmentService.publish(id, faculty.getId());
            redirectAttributes.addFlashAttribute("success", "Assessment published with frozen question snapshots.");
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/faculty/assessments/" + id;
    }

    @PostMapping("/{id}/close")
    public String close(@PathVariable Long id,
                        @AuthenticationPrincipal CustomUserDetails faculty,
                        RedirectAttributes redirectAttributes) {
        try {
            assessmentService.close(id, faculty.getId());
            redirectAttributes.addFlashAttribute("success", "Assessment closed. Results remain unreleased until you release them.");
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/faculty/assessments/" + id;
    }

    @PostMapping("/{id}/archive")
    public String archive(@PathVariable Long id,
                          @AuthenticationPrincipal CustomUserDetails faculty,
                          RedirectAttributes redirectAttributes) {
        try {
            assessmentService.archive(id, faculty.getId());
            redirectAttributes.addFlashAttribute("success", "Assessment archived.");
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/faculty/assessments/" + id;
    }

    @PostMapping("/{id}/results/release")
    public String releaseResults(@PathVariable Long id,
                                 @AuthenticationPrincipal CustomUserDetails faculty,
                                 RedirectAttributes redirectAttributes) {
        try {
            assessmentService.releaseResults(id, faculty.getId());
            redirectAttributes.addFlashAttribute("success", "Results released to students.");
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/faculty/assessments/" + id;
    }

    @PostMapping("/{id}/results/unrelease")
    public String unreleaseResults(@PathVariable Long id,
                                   @AuthenticationPrincipal CustomUserDetails faculty,
                                   RedirectAttributes redirectAttributes) {
        try {
            assessmentService.unreleaseResults(id, faculty.getId());
            redirectAttributes.addFlashAttribute("success", "Results hidden from students.");
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/faculty/assessments/" + id;
    }

    @PostMapping("/{id}/answer-review")
    public String toggleAnswerReview(@PathVariable Long id,
                                     @RequestParam("allow") boolean allow,
                                     @AuthenticationPrincipal CustomUserDetails faculty,
                                     RedirectAttributes redirectAttributes) {
        try {
            assessmentService.setAllowAnswerReview(id, faculty.getId(), allow);
            redirectAttributes.addFlashAttribute("success",
                    allow ? "Answer review enabled for students." : "Answer review disabled for students.");
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/faculty/assessments/" + id;
    }

    @PostMapping("/{id}/questions/{questionId}/re-evaluate")
    public String correctAnswerKeyAndReEvaluate(@PathVariable Long id,
                                                @PathVariable Long questionId,
                                                @RequestParam("correctOptionIds") List<Long> correctOptionIds,
                                                @RequestParam("reason") String reason,
                                                @AuthenticationPrincipal CustomUserDetails faculty,
                                                RedirectAttributes redirectAttributes) {
        try {
            int count = evaluationService.correctAnswerKeyAndReEvaluate(
                    id, faculty.getId(), questionId, correctOptionIds, reason, faculty.getUsername());
            redirectAttributes.addFlashAttribute("success",
                    "Answer key updated and " + count + " finalized attempt(s) re-evaluated.");
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/faculty/assessments/" + id + "/analytics";
    }

    @PostMapping("/{id}/re-evaluate")
    public String reEvaluateAll(@PathVariable Long id,
                                @RequestParam("reason") String reason,
                                @AuthenticationPrincipal CustomUserDetails faculty,
                                RedirectAttributes redirectAttributes) {
        try {
            int count = evaluationService.reEvaluateAssessment(id, faculty.getId(), reason, faculty.getUsername());
            redirectAttributes.addFlashAttribute("success",
                    "Re-evaluated " + count + " finalized attempt(s).");
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/faculty/assessments/" + id + "/analytics";
    }

    @PostMapping("/{id}/access/grant")
    public String grantAccess(@PathVariable Long id,
                              @RequestParam("studentEmail") String studentEmail,
                              @AuthenticationPrincipal CustomUserDetails faculty,
                              RedirectAttributes redirectAttributes) {
        try {
            assessmentService.grantStudentAccess(id, faculty.getId(), studentEmail);
            redirectAttributes.addFlashAttribute("success", "Student access granted.");
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/faculty/assessments/" + id;
    }

    @PostMapping("/{id}/access/{studentId}/revoke")
    public String revokeAccess(@PathVariable Long id,
                               @PathVariable Long studentId,
                               @AuthenticationPrincipal CustomUserDetails faculty,
                               RedirectAttributes redirectAttributes) {
        try {
            assessmentService.revokeStudentAccess(id, faculty.getId(), studentId);
            redirectAttributes.addFlashAttribute("success", "Student access revoked.");
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/faculty/assessments/" + id;
    }

    private void populateFormOptions(Long facultyId, Model model, boolean isEdit, Long assessmentId) {
        model.addAttribute("subjects", subjectService.listForFaculty(facultyId));
        model.addAttribute("topics", topicService.listAllForFaculty(facultyId));
        model.addAttribute("accessModes", AccessMode.values());
        model.addAttribute("selectionModes", SelectionMode.values());
        model.addAttribute("randomizationModes", RandomizationMode.values());
        model.addAttribute("isEdit", isEdit);
        model.addAttribute("assessmentId", assessmentId);
    }
}
