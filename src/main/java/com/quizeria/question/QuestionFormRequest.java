package com.quizeria.question;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public class QuestionFormRequest {

    @NotNull(message = "Topic is required")
    private Long topicId;

    @NotNull(message = "Question type is required")
    private QuestionType questionType = QuestionType.SINGLE_MCQ;

    @NotBlank(message = "Question text is required")
    private String questionText;

    @NotNull(message = "Marks are required")
    @DecimalMin(value = "0.25", message = "Marks must be greater than 0")
    private BigDecimal marks = BigDecimal.ONE;

    private String explanation;

    private String optionA;
    private String optionB;
    private String optionC;
    private String optionD;

    /**
     * Option identifiers marked correct: e.g. ["A"] for SINGLE_MCQ, ["A","C"] for MULTIPLE_MCQ,
     * ["TRUE"] or ["FALSE"] (or ["A"]/["B"]) for TRUE_FALSE.
     */
    private List<String> correctAnswers = new ArrayList<>();

    public Long getTopicId() { return topicId; }
    public void setTopicId(Long topicId) { this.topicId = topicId; }

    public QuestionType getQuestionType() { return questionType; }
    public void setQuestionType(QuestionType questionType) { this.questionType = questionType; }

    public String getQuestionText() { return questionText; }
    public void setQuestionText(String questionText) { this.questionText = questionText; }

    public BigDecimal getMarks() { return marks; }
    public void setMarks(BigDecimal marks) { this.marks = marks; }

    public String getExplanation() { return explanation; }
    public void setExplanation(String explanation) { this.explanation = explanation; }

    public String getOptionA() { return optionA; }
    public void setOptionA(String optionA) { this.optionA = optionA; }

    public String getOptionB() { return optionB; }
    public void setOptionB(String optionB) { this.optionB = optionB; }

    public String getOptionC() { return optionC; }
    public void setOptionC(String optionC) { this.optionC = optionC; }

    public String getOptionD() { return optionD; }
    public void setOptionD(String optionD) { this.optionD = optionD; }

    public List<String> getCorrectAnswers() { return correctAnswers; }
    public void setCorrectAnswers(List<String> correctAnswers) {
        this.correctAnswers = correctAnswers != null ? correctAnswers : new ArrayList<>();
    }
}
