package com.quizeria.assessment;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class AssessmentFormRequest {

    @NotBlank(message = "Title is required")
    private String title;

    private String description;
    private String instructions;

    @NotNull(message = "Subject is required")
    private Long subjectId;

    @Min(value = 1, message = "Duration must be at least 1 minute")
    private int durationMinutes = 30;

    @NotNull
    @DecimalMin(value = "0.00", message = "Passing marks cannot be negative")
    private BigDecimal passingMarks = BigDecimal.ZERO;

    private boolean negativeMarkingEnabled = false;

    @NotNull
    @DecimalMin(value = "0.00")
    private BigDecimal negativeMarkValue = BigDecimal.ZERO;

    @NotNull
    private AccessMode accessMode = AccessMode.OPEN;

    @NotNull
    private SelectionMode selectionMode = SelectionMode.MANUAL;

    private Integer randomQuestionCount;
    private Long randomTopicId;

    @NotNull
    private RandomizationMode randomizationMode = RandomizationMode.SAME_SET_FOR_ALL;

    private boolean shuffleQuestions = false;
    private boolean shuffleOptions = false;
    private boolean allowAnswerReview = false;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime startAt;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime endAt;

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getInstructions() { return instructions; }
    public void setInstructions(String instructions) { this.instructions = instructions; }

    public Long getSubjectId() { return subjectId; }
    public void setSubjectId(Long subjectId) { this.subjectId = subjectId; }

    public int getDurationMinutes() { return durationMinutes; }
    public void setDurationMinutes(int durationMinutes) { this.durationMinutes = durationMinutes; }

    public BigDecimal getPassingMarks() { return passingMarks; }
    public void setPassingMarks(BigDecimal passingMarks) { this.passingMarks = passingMarks; }

    public boolean isNegativeMarkingEnabled() { return negativeMarkingEnabled; }
    public void setNegativeMarkingEnabled(boolean negativeMarkingEnabled) { this.negativeMarkingEnabled = negativeMarkingEnabled; }

    public BigDecimal getNegativeMarkValue() { return negativeMarkValue; }
    public void setNegativeMarkValue(BigDecimal negativeMarkValue) { this.negativeMarkValue = negativeMarkValue; }

    public AccessMode getAccessMode() { return accessMode; }
    public void setAccessMode(AccessMode accessMode) { this.accessMode = accessMode; }

    public SelectionMode getSelectionMode() { return selectionMode; }
    public void setSelectionMode(SelectionMode selectionMode) { this.selectionMode = selectionMode; }

    public Integer getRandomQuestionCount() { return randomQuestionCount; }
    public void setRandomQuestionCount(Integer randomQuestionCount) { this.randomQuestionCount = randomQuestionCount; }

    public Long getRandomTopicId() { return randomTopicId; }
    public void setRandomTopicId(Long randomTopicId) { this.randomTopicId = randomTopicId; }

    public RandomizationMode getRandomizationMode() { return randomizationMode; }
    public void setRandomizationMode(RandomizationMode randomizationMode) { this.randomizationMode = randomizationMode; }

    public boolean isShuffleQuestions() { return shuffleQuestions; }
    public void setShuffleQuestions(boolean shuffleQuestions) { this.shuffleQuestions = shuffleQuestions; }

    public boolean isShuffleOptions() { return shuffleOptions; }
    public void setShuffleOptions(boolean shuffleOptions) { this.shuffleOptions = shuffleOptions; }

    public boolean isAllowAnswerReview() { return allowAnswerReview; }
    public void setAllowAnswerReview(boolean allowAnswerReview) { this.allowAnswerReview = allowAnswerReview; }

    public LocalDateTime getStartAt() { return startAt; }
    public void setStartAt(LocalDateTime startAt) { this.startAt = startAt; }

    public LocalDateTime getEndAt() { return endAt; }
    public void setEndAt(LocalDateTime endAt) { this.endAt = endAt; }
}
