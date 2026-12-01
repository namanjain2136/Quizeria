package com.quizeria.attempt;

import com.quizeria.assessment.AssessmentQuestion;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "responses", uniqueConstraints = {
        @UniqueConstraint(name = "uq_resp_attempt_question", columnNames = {"attempt_id", "assessment_question_id"})
})
public class Response {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "attempt_id", nullable = false)
    private Attempt attempt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "assessment_question_id", nullable = false)
    private AssessmentQuestion assessmentQuestion;

    @Column(name = "selected_answer_data", length = 500)
    private String selectedAnswerData;

    @Column(name = "is_marked_for_review", nullable = false)
    private boolean markedForReview = false;

    @Column(name = "saved_at", nullable = false)
    private LocalDateTime savedAt;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Attempt getAttempt() { return attempt; }
    public void setAttempt(Attempt attempt) { this.attempt = attempt; }

    public AssessmentQuestion getAssessmentQuestion() { return assessmentQuestion; }
    public void setAssessmentQuestion(AssessmentQuestion assessmentQuestion) { this.assessmentQuestion = assessmentQuestion; }

    public String getSelectedAnswerData() { return selectedAnswerData; }
    public void setSelectedAnswerData(String selectedAnswerData) { this.selectedAnswerData = selectedAnswerData; }

    public boolean isMarkedForReview() { return markedForReview; }
    public void setMarkedForReview(boolean markedForReview) { this.markedForReview = markedForReview; }

    public LocalDateTime getSavedAt() { return savedAt; }
    public void setSavedAt(LocalDateTime savedAt) { this.savedAt = savedAt; }

    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
}
