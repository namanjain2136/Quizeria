package com.quizeria.analytics;

import com.quizeria.security.CustomUserDetails;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/analytics")
@PreAuthorize("hasAnyRole('FACULTY', 'STUDENT')")
public class AnalyticsApiController {

    private final AnalyticsService analyticsService;
    private final ExportService exportService;

    public AnalyticsApiController(AnalyticsService analyticsService, ExportService exportService) {
        this.analyticsService = analyticsService;
        this.exportService = exportService;
    }

    @GetMapping("/assessment/{id}")
    @PreAuthorize("hasRole('FACULTY')")
    public AnalyticsService.AssessmentReportDto getAssessmentReport(
            @PathVariable Long id,
            @RequestParam(value = "q", required = false) String query,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "passFail", required = false) String passFail,
            @RequestParam(value = "sortBy", required = false, defaultValue = "score") String sortBy,
            @RequestParam(value = "sortDir", required = false, defaultValue = "desc") String sortDir,
            @AuthenticationPrincipal CustomUserDetails actor) {
        return analyticsService.getAssessmentReport(id, actor, query, status, passFail, sortBy, sortDir);
    }

    @GetMapping("/student/{id}")
    public List<AnalyticsService.StudentResultRowDto> getStudentReport(
            @PathVariable Long id,
            @AuthenticationPrincipal CustomUserDetails actor) {
        return analyticsService.getStudentReport(id, actor);
    }

    @GetMapping("/assessment/{id}/export")
    @PreAuthorize("hasRole('FACULTY')")
    public ResponseEntity<byte[]> exportAssessmentReport(
            @PathVariable Long id,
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
