package com.quizeria.analytics;

import com.quizeria.security.CustomUserDetails;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;

@Service
public class ExportService {

    private static final String[] HEADERS = {
            "Student Name",
            "Student Email",
            "Attempt Status",
            "Raw Score",
            "Displayed Score",
            "Max Score",
            "Percentage",
            "Pass/Fail",
            "Submitted At",
            "Time Taken (min)"
    };

    private final AnalyticsService analyticsService;

    public ExportService(AnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @Transactional(readOnly = true)
    public byte[] exportCsv(Long assessmentId, CustomUserDetails actor) {
        AnalyticsService.AssessmentReportDto report = analyticsService.getAssessmentReport(
                assessmentId, actor, null, null, null, "score", "desc");

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (OutputStreamWriter writer = new OutputStreamWriter(out, StandardCharsets.UTF_8);
             CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT.builder().setHeader(HEADERS).build())) {
            for (AnalyticsService.StudentAttemptRowDto row : report.rows()) {
                printer.printRecord(
                        row.studentName(),
                        row.studentEmail(),
                        row.attemptStatus(),
                        row.rawScore() != null ? row.rawScore().toPlainString() : "",
                        row.score() != null ? row.score().toPlainString() : "",
                        row.maxScore() != null ? row.maxScore().toPlainString() : "",
                        row.percentage() != null ? row.percentage().toPlainString() + "%" : "",
                        row.passed() != null ? (row.passed() ? "PASS" : "FAIL") : "",
                        row.submittedAt() != null ? row.submittedAt().toString() : "",
                        row.timeTakenMinutes() != null ? row.timeTakenMinutes() : ""
                );
            }
            printer.flush();
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to export CSV report", e);
        }
    }

    @Transactional(readOnly = true)
    public byte[] exportXlsx(Long assessmentId, CustomUserDetails actor) {
        AnalyticsService.AssessmentReportDto report = analyticsService.getAssessmentReport(
                assessmentId, actor, null, null, null, "score", "desc");

        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Assessment Report");
            Row header = sheet.createRow(0);
            for (int i = 0; i < HEADERS.length; i++) {
                header.createCell(i).setCellValue(HEADERS[i]);
            }

            int r = 1;
            for (AnalyticsService.StudentAttemptRowDto item : report.rows()) {
                Row row = sheet.createRow(r++);
                row.createCell(0).setCellValue(item.studentName());
                row.createCell(1).setCellValue(item.studentEmail());
                row.createCell(2).setCellValue(item.attemptStatus());
                if (item.rawScore() != null) row.createCell(3).setCellValue(item.rawScore().doubleValue());
                if (item.score() != null) row.createCell(4).setCellValue(item.score().doubleValue());
                if (item.maxScore() != null) row.createCell(5).setCellValue(item.maxScore().doubleValue());
                if (item.percentage() != null) row.createCell(6).setCellValue(item.percentage().doubleValue());
                row.createCell(7).setCellValue(item.passed() != null ? (item.passed() ? "PASS" : "FAIL") : "");
                row.createCell(8).setCellValue(item.submittedAt() != null ? item.submittedAt().toString() : "");
                if (item.timeTakenMinutes() != null) row.createCell(9).setCellValue(item.timeTakenMinutes());
            }

            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to export XLSX report", e);
        }
    }
}
