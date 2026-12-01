package com.quizeria.questionimport;

import com.quizeria.question.*;
import com.quizeria.subject.Subject;
import com.quizeria.subject.SubjectService;
import com.quizeria.topic.Topic;
import com.quizeria.topic.TopicService;
import com.quizeria.user.User;
import com.quizeria.user.UserRepository;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Service
public class QuestionImportService {

    private static final long MAX_FILE_SIZE_BYTES = 5L * 1024 * 1024; // 5 MB
    private static final List<String> REQUIRED_HEADERS = List.of(
            "question_type", "question", "option_a", "option_b",
            "correct_answer", "subject", "topic", "marks"
    );
    private static final String[] ALL_HEADERS = {
            "question_type", "question", "option_a", "option_b", "option_c", "option_d",
            "correct_answer", "subject", "topic", "marks", "explanation"
    };

    private final QuestionImportBatchRepository batchRepository;
    private final BankQuestionRepository questionRepository;
    private final SubjectService subjectService;
    private final TopicService topicService;
    private final QuestionBankService questionBankService;
    private final UserRepository userRepository;

    public QuestionImportService(QuestionImportBatchRepository batchRepository,
                                 BankQuestionRepository questionRepository,
                                 SubjectService subjectService,
                                 TopicService topicService,
                                 QuestionBankService questionBankService,
                                 UserRepository userRepository) {
        this.batchRepository = batchRepository;
        this.questionRepository = questionRepository;
        this.subjectService = subjectService;
        this.topicService = topicService;
        this.questionBankService = questionBankService;
        this.userRepository = userRepository;
    }

    public byte[] generateCsvTemplate() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (OutputStreamWriter writer = new OutputStreamWriter(out, StandardCharsets.UTF_8);
             CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT.builder().setHeader(ALL_HEADERS).build())) {
            printer.printRecord("SINGLE_MCQ", "What is the time complexity of binary search?", "O(n)", "O(log n)", "O(n^2)", "O(1)", "B", "Algorithms", "Searching", "2", "Halves search space each step");
            printer.printRecord("MULTIPLE_MCQ", "Which are Java primitive types?", "int", "String", "boolean", "List", "A,C", "Java", "Fundamentals", "2", "String and List are reference types");
            printer.printRecord("TRUE_FALSE", "HTTP is a stateless protocol.", "True", "False", "", "", "TRUE", "Computer Networks", "HTTP", "1", "HTTP requests are independent");
            printer.flush();
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to generate CSV template", e);
        }
    }

    public byte[] generateXlsxTemplate() {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Questions");
            Row header = sheet.createRow(0);
            for (int i = 0; i < ALL_HEADERS.length; i++) {
                header.createCell(i).setCellValue(ALL_HEADERS[i]);
            }
            Object[][] samples = {
                    {"SINGLE_MCQ", "What is the time complexity of binary search?", "O(n)", "O(log n)", "O(n^2)", "O(1)", "B", "Algorithms", "Searching", 2, "Halves search space each step"},
                    {"MULTIPLE_MCQ", "Which are Java primitive types?", "int", "String", "boolean", "List", "A,C", "Java", "Fundamentals", 2, "String and List are reference types"},
                    {"TRUE_FALSE", "HTTP is a stateless protocol.", "True", "False", "", "", "TRUE", "Computer Networks", "HTTP", 1, "HTTP requests are independent"}
            };
            for (int r = 0; r < samples.length; r++) {
                Row row = sheet.createRow(r + 1);
                for (int c = 0; c < samples[r].length; c++) {
                    Object val = samples[r][c];
                    if (val instanceof Number num) {
                        row.createCell(c).setCellValue(num.doubleValue());
                    } else {
                        row.createCell(c).setCellValue(String.valueOf(val));
                    }
                }
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to generate XLSX template", e);
        }
    }

    @Transactional
    public QuestionImportBatch previewImport(Long facultyId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Please upload a non-empty CSV or XLSX file.");
        }
        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new IllegalArgumentException("File exceeds maximum allowed size of 5 MB.");
        }
        String originalName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "upload";
        String lower = originalName.toLowerCase(Locale.ROOT);
        if (!lower.endsWith(".csv") && !lower.endsWith(".xlsx")) {
            throw new IllegalArgumentException("Unsupported file format. Only .csv and .xlsx files are allowed.");
        }

        User faculty = userRepository.findById(facultyId)
                .orElseThrow(() -> new IllegalArgumentException("Faculty not found."));

        List<Map<String, String>> rawRows = lower.endsWith(".csv") ? parseCsv(file) : parseXlsx(file);
        if (rawRows.isEmpty()) {
            throw new IllegalArgumentException("The uploaded file contains no data rows.");
        }

        QuestionImportBatch batch = new QuestionImportBatch();
        batch.setFaculty(faculty);
        batch.setFileName(originalName);
        batch.setImportStatus(ImportStatus.PREVIEW);

        Set<String> seenInBatch = new HashSet<>();
        int validCount = 0;
        int invalidCount = 0;
        int dupCount = 0;

        for (int i = 0; i < rawRows.size(); i++) {
            Map<String, String> data = rawRows.get(i);
            int rowNum = i + 2; // 1-based + header row
            QuestionImportRow row = validateRow(facultyId, rowNum, data, seenInBatch);
            row.setBatch(batch);
            batch.getRows().add(row);

            switch (row.getValidationStatus()) {
                case VALID -> validCount++;
                case INVALID -> invalidCount++;
                case DUPLICATE_WARNING -> dupCount++;
            }
        }

        batch.setTotalRows(rawRows.size());
        batch.setValidRows(validCount);
        batch.setInvalidRows(invalidCount);
        batch.setDuplicateRows(dupCount);

        return batchRepository.save(batch);
    }

    @Transactional(readOnly = true)
    public QuestionImportBatch getBatchForFaculty(Long batchId, Long facultyId) {
        return batchRepository.findByIdAndFacultyIdWithRows(batchId, facultyId)
                .orElseThrow(() -> new IllegalArgumentException("Import batch not found or access denied."));
    }

    @Transactional
    public int confirmImport(Long batchId, Long facultyId, List<Long> excludedRowIds) {
        QuestionImportBatch batch = getBatchForFaculty(batchId, facultyId);
        if (batch.getImportStatus() != ImportStatus.PREVIEW) {
            throw new IllegalStateException("This import batch has already been processed.");
        }

        Set<Long> excluded = excludedRowIds != null ? new HashSet<>(excludedRowIds) : Set.of();
        int imported = 0;

        for (QuestionImportRow row : batch.getRows()) {
            if (excluded.contains(row.getId())) {
                row.setIncluded(false);
                continue;
            }
            if (row.getValidationStatus() == RowValidationStatus.INVALID || !row.isIncluded()) {
                continue;
            }

            Subject subject = subjectService.findOrCreate(facultyId, row.getSubjectName());
            Topic topic = topicService.findOrCreate(subject, row.getTopicName());

            QuestionFormRequest req = new QuestionFormRequest();
            req.setTopicId(topic.getId());
            req.setQuestionType(QuestionType.valueOf(row.getQuestionType()));
            req.setQuestionText(row.getQuestionText());
            req.setOptionA(row.getOptionA());
            req.setOptionB(row.getOptionB());
            req.setOptionC(row.getOptionC());
            req.setOptionD(row.getOptionD());
            req.setMarks(row.getMarks());
            req.setExplanation(row.getExplanation());
            req.setCorrectAnswers(Arrays.stream(row.getCorrectAnswer().split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .toList());

            questionBankService.create(facultyId, req);
            imported++;
        }

        batch.setImportStatus(ImportStatus.CONFIRMED);
        batchRepository.save(batch);
        return imported;
    }

    private QuestionImportRow validateRow(Long facultyId,
                                          int rowNumber,
                                          Map<String, String> data,
                                          Set<String> seenInBatch) {
        QuestionImportRow row = new QuestionImportRow();
        row.setRowNumber(rowNumber);

        String qTypeStr = clean(data.get("question_type"));
        String qText = clean(data.get("question"));
        String optA = clean(data.get("option_a"));
        String optB = clean(data.get("option_b"));
        String optC = clean(data.get("option_c"));
        String optD = clean(data.get("option_d"));
        String correctAns = clean(data.get("correct_answer"));
        String subject = clean(data.get("subject"));
        String topic = clean(data.get("topic"));
        String marksStr = clean(data.get("marks"));
        String explanation = clean(data.get("explanation"));

        row.setQuestionType(qTypeStr != null ? qTypeStr.toUpperCase(Locale.ROOT) : null);
        row.setQuestionText(qText);
        row.setOptionA(optA);
        row.setOptionB(optB);
        row.setOptionC(optC);
        row.setOptionD(optD);
        row.setCorrectAnswer(correctAns != null ? correctAns.toUpperCase(Locale.ROOT) : null);
        row.setSubjectName(subject);
        row.setTopicName(topic);
        row.setExplanation(explanation);

        List<String> errors = new ArrayList<>();

        QuestionType parsedType = null;
        if (qTypeStr == null) {
            errors.add("question_type is required");
        } else {
            try {
                parsedType = QuestionType.valueOf(qTypeStr.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                errors.add("Invalid question_type (use SINGLE_MCQ, MULTIPLE_MCQ, or TRUE_FALSE)");
            }
        }

        if (qText == null) errors.add("question is required");
        if (subject == null) errors.add("subject is required");
        if (topic == null) errors.add("topic is required");

        BigDecimal marks = null;
        if (marksStr == null) {
            errors.add("marks is required");
        } else {
            try {
                marks = new BigDecimal(marksStr);
                if (marks.compareTo(BigDecimal.ZERO) <= 0) {
                    errors.add("marks must be > 0");
                }
            } catch (NumberFormatException ex) {
                errors.add("marks must be a valid number");
            }
        }
        row.setMarks(marks);

        if (parsedType != null) {
            if (parsedType == QuestionType.TRUE_FALSE) {
                if (correctAns == null || !(correctAns.equalsIgnoreCase("TRUE") || correctAns.equalsIgnoreCase("FALSE"))) {
                    errors.add("TRUE_FALSE correct_answer must be TRUE or FALSE");
                }
            } else {
                if (optA == null || optB == null) {
                    errors.add("option_a and option_b are required");
                }
                if (correctAns == null) {
                    errors.add("correct_answer is required");
                } else {
                    List<String> tokens = Arrays.stream(correctAns.toUpperCase(Locale.ROOT).split(","))
                            .map(String::trim).filter(s -> !s.isEmpty()).toList();
                    if (parsedType == QuestionType.SINGLE_MCQ && tokens.size() != 1) {
                        errors.add("SINGLE_MCQ must have exactly one correct_answer (e.g. A)");
                    }
                    if (tokens.isEmpty()) {
                        errors.add("correct_answer is required");
                    }
                    for (String t : tokens) {
                        boolean validKey = switch (t) {
                            case "A" -> optA != null;
                            case "B" -> optB != null;
                            case "C" -> optC != null;
                            case "D" -> optD != null;
                            default -> false;
                        };
                        if (!validKey) {
                            errors.add("correct_answer '" + t + "' references missing/invalid option");
                        }
                    }
                }
            }
        }

        if (!errors.isEmpty()) {
            row.setValidationStatus(RowValidationStatus.INVALID);
            row.setErrorDetails(String.join("; ", errors));
            row.setIncluded(false);
            return row;
        }

        String normalizedKey = qText.toLowerCase(Locale.ROOT);
        boolean isDuplicate = seenInBatch.contains(normalizedKey)
                || questionRepository.existsByFacultyIdAndQuestionTextIgnoreCase(facultyId, qText);
        seenInBatch.add(normalizedKey);

        if (isDuplicate) {
            row.setValidationStatus(RowValidationStatus.DUPLICATE_WARNING);
            row.setErrorDetails("Duplicate question text detected in bank or current file.");
        } else {
            row.setValidationStatus(RowValidationStatus.VALID);
        }
        return row;
    }

    private List<Map<String, String>> parseCsv(MultipartFile file) {
        try (Reader reader = new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8);
             CSVParser parser = CSVFormat.DEFAULT.builder()
                     .setHeader()
                     .setSkipHeaderRecord(true)
                     .setIgnoreHeaderCase(true)
                     .setTrim(true)
                     .build()
                     .parse(reader)) {
            validateHeaders(parser.getHeaderNames());
            List<Map<String, String>> rows = new ArrayList<>();
            for (CSVRecord record : parser) {
                Map<String, String> row = new HashMap<>();
                for (String h : ALL_HEADERS) {
                    if (record.isMapped(h)) {
                        row.put(h, record.get(h));
                    }
                }
                rows.add(row);
            }
            return rows;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (IOException e) {
            throw new IllegalArgumentException("Failed to parse CSV file: " + e.getMessage());
        }
    }

    private List<Map<String, String>> parseXlsx(MultipartFile file) {
        try (InputStream is = file.getInputStream(); Workbook workbook = WorkbookFactory.create(is)) {
            Sheet sheet = workbook.getSheetAt(0);
            Iterator<Row> rowIter = sheet.iterator();
            if (!rowIter.hasNext()) {
                throw new IllegalArgumentException("Excel sheet is empty.");
            }
            Row headerRow = rowIter.next();
            DataFormatter formatter = new DataFormatter();
            Map<Integer, String> colMap = new HashMap<>();
            List<String> headerNames = new ArrayList<>();
            for (Cell cell : headerRow) {
                String name = formatter.formatCellValue(cell).trim().toLowerCase(Locale.ROOT);
                if (!name.isEmpty()) {
                    colMap.put(cell.getColumnIndex(), name);
                    headerNames.add(name);
                }
            }
            validateHeaders(headerNames);

            List<Map<String, String>> rows = new ArrayList<>();
            while (rowIter.hasNext()) {
                Row r = rowIter.next();
                Map<String, String> rowData = new HashMap<>();
                boolean anyValue = false;
                for (Map.Entry<Integer, String> entry : colMap.entrySet()) {
                    Cell cell = r.getCell(entry.getKey());
                    String val = cell != null ? formatter.formatCellValue(cell).trim() : "";
                    if (!val.isEmpty()) {
                        anyValue = true;
                    }
                    rowData.put(entry.getValue(), val);
                }
                if (anyValue) {
                    rows.add(rowData);
                }
            }
            return rows;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("Failed to parse Excel file: " + e.getMessage());
        }
    }

    private void validateHeaders(Collection<String> actualHeaders) {
        Set<String> normalized = new HashSet<>();
        for (String h : actualHeaders) {
            if (h != null) normalized.add(h.trim().toLowerCase(Locale.ROOT));
        }
        List<String> missing = REQUIRED_HEADERS.stream().filter(req -> !normalized.contains(req)).toList();
        if (!missing.isEmpty()) {
            throw new IllegalArgumentException("Missing required columns: " + String.join(", ", missing));
        }
    }

    private String clean(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
