package com.quizeria.questionimport;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "question_import_rows")
public class QuestionImportRow {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "batch_id", nullable = false)
    private QuestionImportBatch batch;

    @Column(name = "row_number", nullable = false)
    private int rowNumber;

    @Column(name = "question_type", length = 32)
    private String questionType;

    @Column(name = "subject_name", length = 150)
    private String subjectName;

    @Column(name = "topic_name", length = 150)
    private String topicName;

    @Column(name = "question_text", columnDefinition = "TEXT")
    private String questionText;

    @Column(name = "option_a", length = 1000)
    private String optionA;

    @Column(name = "option_b", length = 1000)
    private String optionB;

    @Column(name = "option_c", length = 1000)
    private String optionC;

    @Column(name = "option_d", length = 1000)
    private String optionD;

    @Column(name = "correct_answer", length = 100)
    private String correctAnswer;

    @Column(precision = 6, scale = 2)
    private BigDecimal marks;

    @Column(columnDefinition = "TEXT")
    private String explanation;

    @Enumerated(EnumType.STRING)
    @Column(name = "validation_status", nullable = false, length = 32)
    private RowValidationStatus validationStatus;

    @Column(name = "error_details", columnDefinition = "TEXT")
    private String errorDetails;

    @Column(nullable = false)
    private boolean included = true;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public QuestionImportBatch getBatch() { return batch; }
    public void setBatch(QuestionImportBatch batch) { this.batch = batch; }

    public int getRowNumber() { return rowNumber; }
    public void setRowNumber(int rowNumber) { this.rowNumber = rowNumber; }

    public String getQuestionType() { return questionType; }
    public void setQuestionType(String questionType) { this.questionType = questionType; }

    public String getSubjectName() { return subjectName; }
    public void setSubjectName(String subjectName) { this.subjectName = subjectName; }

    public String getTopicName() { return topicName; }
    public void setTopicName(String topicName) { this.topicName = topicName; }

    public String getQuestionText() { return questionText; }
    public void setQuestionText(String questionText) { this.questionText = questionText; }

    public String getOptionA() { return optionA; }
    public void setOptionA(String optionA) { this.optionA = optionA; }

    public String getOptionB() { return optionB; }
    public void setOptionB(String optionB) { this.optionB = optionB; }

    public String getOptionC() { return optionC; }
    public void setOptionC(String optionC) { this.optionC = optionC; }

    public String getOptionD() { return optionD; }
    public void setOptionD(String optionD) { this.optionD = optionD; }

    public String getCorrectAnswer() { return correctAnswer; }
    public void setCorrectAnswer(String correctAnswer) { this.correctAnswer = correctAnswer; }

    public BigDecimal getMarks() { return marks; }
    public void setMarks(BigDecimal marks) { this.marks = marks; }

    public String getExplanation() { return explanation; }
    public void setExplanation(String explanation) { this.explanation = explanation; }

    public RowValidationStatus getValidationStatus() { return validationStatus; }
    public void setValidationStatus(RowValidationStatus validationStatus) { this.validationStatus = validationStatus; }

    public String getErrorDetails() { return errorDetails; }
    public void setErrorDetails(String errorDetails) { this.errorDetails = errorDetails; }

    public boolean isIncluded() { return included; }
    public void setIncluded(boolean included) { this.included = included; }
}
