package com.quizeria.question;

import com.quizeria.security.CustomUserDetails;
import com.quizeria.subject.SubjectService;
import com.quizeria.topic.Topic;
import com.quizeria.topic.TopicService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.ArrayList;
import java.util.List;

@Controller
@RequestMapping("/faculty")
@PreAuthorize("hasRole('FACULTY')")
public class QuestionBankController {

    private final SubjectService subjectService;
    private final TopicService topicService;
    private final QuestionBankService questionBankService;

    public QuestionBankController(SubjectService subjectService,
                                  TopicService topicService,
                                  QuestionBankService questionBankService) {
        this.subjectService = subjectService;
        this.topicService = topicService;
        this.questionBankService = questionBankService;
    }

    @GetMapping("/subjects")
    public String listSubjects(@AuthenticationPrincipal CustomUserDetails faculty, Model model) {
        model.addAttribute("subjects", subjectService.listForFaculty(faculty.getId()));
        model.addAttribute("topics", topicService.listAllForFaculty(faculty.getId()));
        return "faculty/subjects";
    }

    @PostMapping("/subjects")
    public String createSubject(@RequestParam("name") String name,
                                @AuthenticationPrincipal CustomUserDetails faculty,
                                RedirectAttributes redirectAttributes) {
        try {
            subjectService.create(faculty.getId(), name);
            redirectAttributes.addFlashAttribute("success", "Subject created.");
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/faculty/subjects";
    }

    @PostMapping("/subjects/{subjectId}/topics")
    public String createTopic(@PathVariable Long subjectId,
                              @RequestParam("name") String name,
                              @AuthenticationPrincipal CustomUserDetails faculty,
                              RedirectAttributes redirectAttributes) {
        try {
            topicService.create(subjectId, faculty.getId(), name);
            redirectAttributes.addFlashAttribute("success", "Topic created.");
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/faculty/subjects";
    }

    @GetMapping("/questions")
    public String listQuestions(@RequestParam(value = "subjectId", required = false) Long subjectId,
                                @RequestParam(value = "topicId", required = false) Long topicId,
                                @RequestParam(value = "type", required = false) QuestionType type,
                                @RequestParam(value = "status", required = false) QuestionStatus status,
                                @RequestParam(value = "q", required = false) String q,
                                @AuthenticationPrincipal CustomUserDetails faculty,
                                Model model) {
        model.addAttribute("questions", questionBankService.search(faculty.getId(), subjectId, topicId, type, status, q));
        model.addAttribute("subjects", subjectService.listForFaculty(faculty.getId()));
        model.addAttribute("topics", topicService.listAllForFaculty(faculty.getId()));
        model.addAttribute("questionTypes", QuestionType.values());
        model.addAttribute("statuses", QuestionStatus.values());
        model.addAttribute("selectedSubjectId", subjectId);
        model.addAttribute("selectedTopicId", topicId);
        model.addAttribute("selectedType", type);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("query", q);
        return "faculty/questions";
    }

    @GetMapping("/questions/new")
    public String newQuestionForm(@AuthenticationPrincipal CustomUserDetails faculty, Model model) {
        model.addAttribute("questionForm", new QuestionFormRequest());
        model.addAttribute("topics", topicService.listAllForFaculty(faculty.getId()));
        model.addAttribute("questionTypes", QuestionType.values());
        model.addAttribute("isEdit", false);
        return "faculty/question-form";
    }

    @PostMapping("/questions")
    public String createQuestion(@Valid @ModelAttribute("questionForm") QuestionFormRequest form,
                                 BindingResult bindingResult,
                                 @AuthenticationPrincipal CustomUserDetails faculty,
                                 Model model,
                                 RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            populateFormModel(faculty.getId(), model, false, null);
            return "faculty/question-form";
        }
        try {
            questionBankService.create(faculty.getId(), form);
            redirectAttributes.addFlashAttribute("success", "Question added to question bank.");
            return "redirect:/faculty/questions";
        } catch (IllegalArgumentException ex) {
            model.addAttribute("error", ex.getMessage());
            populateFormModel(faculty.getId(), model, false, null);
            return "faculty/question-form";
        }
    }

    @GetMapping("/questions/{id}/edit")
    public String editQuestionForm(@PathVariable Long id,
                                   @AuthenticationPrincipal CustomUserDetails faculty,
                                   Model model) {
        BankQuestion q = questionBankService.getOwned(id, faculty.getId());
        QuestionFormRequest form = toFormRequest(q);
        model.addAttribute("questionForm", form);
        populateFormModel(faculty.getId(), model, true, id);
        return "faculty/question-form";
    }

    @PostMapping("/questions/{id}")
    public String updateQuestion(@PathVariable Long id,
                                 @Valid @ModelAttribute("questionForm") QuestionFormRequest form,
                                 BindingResult bindingResult,
                                 @AuthenticationPrincipal CustomUserDetails faculty,
                                 Model model,
                                 RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            populateFormModel(faculty.getId(), model, true, id);
            return "faculty/question-form";
        }
        try {
            questionBankService.update(id, faculty.getId(), form);
            redirectAttributes.addFlashAttribute("success", "Question updated.");
            return "redirect:/faculty/questions";
        } catch (IllegalArgumentException ex) {
            model.addAttribute("error", ex.getMessage());
            populateFormModel(faculty.getId(), model, true, id);
            return "faculty/question-form";
        }
    }

    @PostMapping("/questions/{id}/archive")
    public String archiveQuestion(@PathVariable Long id,
                                  @AuthenticationPrincipal CustomUserDetails faculty,
                                  RedirectAttributes redirectAttributes) {
        questionBankService.archive(id, faculty.getId());
        redirectAttributes.addFlashAttribute("success", "Question archived.");
        return "redirect:/faculty/questions";
    }

    @PostMapping("/questions/{id}/restore")
    public String restoreQuestion(@PathVariable Long id,
                                  @AuthenticationPrincipal CustomUserDetails faculty,
                                  RedirectAttributes redirectAttributes) {
        questionBankService.restore(id, faculty.getId());
        redirectAttributes.addFlashAttribute("success", "Question restored.");
        return "redirect:/faculty/questions";
    }

    @PostMapping("/questions/{id}/delete")
    public String deleteQuestion(@PathVariable Long id,
                                 @AuthenticationPrincipal CustomUserDetails faculty,
                                 RedirectAttributes redirectAttributes) {
        try {
            questionBankService.deleteUnused(id, faculty.getId());
            redirectAttributes.addFlashAttribute("success", "Question deleted.");
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/faculty/questions";
    }

    private void populateFormModel(Long facultyId, Model model, boolean isEdit, Long questionId) {
        List<Topic> topics = topicService.listAllForFaculty(facultyId);
        model.addAttribute("topics", topics);
        model.addAttribute("questionTypes", QuestionType.values());
        model.addAttribute("isEdit", isEdit);
        model.addAttribute("questionId", questionId);
    }

    private QuestionFormRequest toFormRequest(BankQuestion q) {
        QuestionFormRequest form = new QuestionFormRequest();
        form.setTopicId(q.getTopic().getId());
        form.setQuestionType(q.getQuestionType());
        form.setQuestionText(q.getQuestionText());
        form.setMarks(q.getMarks());
        form.setExplanation(q.getExplanation());

        List<BankQuestionOption> opts = q.getOptions();
        List<String> correct = new ArrayList<>();
        String[] letters = {"A", "B", "C", "D"};
        for (int i = 0; i < opts.size() && i < 4; i++) {
            BankQuestionOption opt = opts.get(i);
            switch (i) {
                case 0 -> form.setOptionA(opt.getOptionText());
                case 1 -> form.setOptionB(opt.getOptionText());
                case 2 -> form.setOptionC(opt.getOptionText());
                case 3 -> form.setOptionD(opt.getOptionText());
            }
            if (opt.isCorrect()) {
                if (q.getQuestionType() == QuestionType.TRUE_FALSE) {
                    correct.add(i == 0 ? "TRUE" : "FALSE");
                } else {
                    correct.add(letters[i]);
                }
            }
        }
        form.setCorrectAnswers(correct);
        return form;
    }
}
