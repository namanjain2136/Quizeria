package com.quizeria.attempt;

import com.quizeria.assessment.AssessmentQuestion;
import jakarta.persistence.*;

@Entity
@Table(name = "attempt_questions", uniqueConstraints = {
        @UniqueConstraint(name = "uq_attq_attempt_question", columnNames = {"attempt_id", "assessment_question_id"})
})
public class AttemptQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "attempt_id", nullable = false)
    private Attempt attempt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "assessment_question_id", nullable = false)
    private AssessmentQuestion assessmentQuestion;

    @Column(name = "assigned_order", nullable = false)
    private int assignedOrder;

    @Column(name = "assigned_option_order", length = 500)
    private String assignedOptionOrder;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Attempt getAttempt() { return attempt; }
    public void setAttempt(Attempt attempt) { this.attempt = attempt; }

    public AssessmentQuestion getAssessmentQuestion() { return assessmentQuestion; }
    public void setAssessmentQuestion(AssessmentQuestion assessmentQuestion) { this.assessmentQuestion = assessmentQuestion; }

    public int getAssignedOrder() { return assignedOrder; }
    public void setAssignedOrder(int assignedOrder) { this.assignedOrder = assignedOrder; }

    public String getAssignedOptionOrder() { return assignedOptionOrder; }
    public void setAssignedOptionOrder(String assignedOptionOrder) { this.assignedOptionOrder = assignedOptionOrder; }
}
