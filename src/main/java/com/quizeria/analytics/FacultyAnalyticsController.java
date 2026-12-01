package com.quizeria.analytics;

import com.quizeria.assessment.Assessment;
import com.quizeria.assessment.AssessmentService;
import com.quizeria.security.CustomUserDetails;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/faculty/assessments")
@PreAuthorize("hasRole('FACULTY')")
public class FacultyAnalyticsController {

    private final AnalyticsService analyticsService;
    private final ExportService exportService;
    private final AssessmentService assessmentService;

    public FacultyAnalyticsController(AnalyticsService analyticsService,
                                      ExportService exportService,
                                      AssessmentService assessmentService) {
        this.analyticsService = analyticsService;
        this.exportService = exportService;
        this.assessmentService = assessmentService;
    }

    @GetMapping("/{id}/analytics")
    public String assessmentAnalytics(@PathVariable Long id,
                                      @RequestParam(value = "q", required = false) String query,
                                      @RequestParam(value = "status", required = false) String status,
                                      @RequestParam(value = "passFail", required = false) String passFail,
                                      @RequestParam(value = "sortBy", required = false, defaultValue = "score") String sortBy,
                                      @RequestParam(value = "sortDir", required = false, defaultValue = "desc") String sortDir,
                                      @AuthenticationPrincipal CustomUserDetails actor,
                                      Model model) {
        Assessment assessment = analyticsService.verifyAssessmentAccess(id, actor);
        AnalyticsService.AssessmentReportDto report = analyticsService.getAssessmentReport(
                id, actor, query, status, passFail, sortBy, sortDir);

        model.addAttribute("assessment", assessment);
        model.addAttribute("report", report);
        model.addAttribute("snapshots", assessmentService.getSnapshotQuestions(id));
        model.addAttribute("historyList", analyticsService.getAssessmentHistory(id, actor));
        model.addAttribute("q", query);
        model.addAttribute("status", status);
        model.addAttribute("passFail", passFail);
        model.addAttribute("sortBy", sortBy);
        model.addAttribute("sortDir", sortDir);
        return "faculty/assessments/analytics";
    }

    @GetMapping("/{id}/attempts/{attemptId}")
    public String inspectSubmission(@PathVariable Long id,
                                    @PathVariable Long attemptId,
                                    @AuthenticationPrincipal CustomUserDetails actor,
                                    Model model) {
        AnalyticsService.SubmissionInspectionDto inspection = analyticsService.getSubmissionInspection(id, attemptId, actor);
        model.addAttribute("inspection", inspection);
        return "faculty/assessments/submission-detail";
    }

    @GetMapping("/{id}/export")
    public ResponseEntity<byte[]> exportReport(@PathVariable Long id,
                                               @RequestParam(value = "format", defaultValue = "csv") String format,
                                               @AuthenticationPrincipal CustomUserDetails actor) {
        if ("xlsx".equalsIgnoreCase(format)) {
            byte[] data = exportService.exportXlsx(id, actor);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=assessment-" + id + "-report.xlsx")
                    .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .body(data);
        }
        byte[] data = exportService.exportCsv(id, actor);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=assessment-" + id + "-report.csv")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(data);
    }
}
