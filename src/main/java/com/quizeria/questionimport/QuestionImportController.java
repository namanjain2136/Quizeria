package com.quizeria.questionimport;

import com.quizeria.security.CustomUserDetails;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
@RequestMapping("/faculty/import")
@PreAuthorize("hasRole('FACULTY')")
public class QuestionImportController {

    private final QuestionImportService importService;

    public QuestionImportController(QuestionImportService importService) {
        this.importService = importService;
    }

    @GetMapping
    public String showImportPage() {
        return "faculty/import";
    }

    @GetMapping("/template.csv")
    public ResponseEntity<byte[]> downloadCsvTemplate() {
        byte[] csv = importService.generateCsvTemplate();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"quizeria-questions-template.csv\"")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(csv);
    }

    @GetMapping("/template.xlsx")
    public ResponseEntity<byte[]> downloadXlsxTemplate() {
        byte[] xlsx = importService.generateXlsxTemplate();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"quizeria-questions-template.xlsx\"")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(xlsx);
    }

    @PostMapping("/preview")
    public String previewImport(@RequestParam("file") MultipartFile file,
                                @AuthenticationPrincipal CustomUserDetails faculty,
                                RedirectAttributes redirectAttributes) {
        try {
            QuestionImportBatch batch = importService.previewImport(faculty.getId(), file);
            return "redirect:/faculty/import/" + batch.getId();
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
            return "redirect:/faculty/import";
        }
    }

    @GetMapping("/{batchId}")
    public String viewPreview(@PathVariable Long batchId,
                              @AuthenticationPrincipal CustomUserDetails faculty,
                              Model model) {
        QuestionImportBatch batch = importService.getBatchForFaculty(batchId, faculty.getId());
        model.addAttribute("batch", batch);
        return "faculty/import-preview";
    }

    @PostMapping("/{batchId}/confirm")
    public String confirmImport(@PathVariable Long batchId,
                                @RequestParam(value = "excludedRowIds", required = false) List<Long> excludedRowIds,
                                @AuthenticationPrincipal CustomUserDetails faculty,
                                RedirectAttributes redirectAttributes) {
        try {
            int count = importService.confirmImport(batchId, faculty.getId(), excludedRowIds);
            redirectAttributes.addFlashAttribute("success", "Imported " + count + " questions into your Question Bank.");
            return "redirect:/faculty/questions";
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
            return "redirect:/faculty/import/" + batchId;
        }
    }
}
