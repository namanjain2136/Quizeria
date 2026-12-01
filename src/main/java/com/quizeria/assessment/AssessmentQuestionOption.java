package com.quizeria.assessment;

import jakarta.persistence.*;

@Entity
@Table(name = "assessment_question_options")
public class AssessmentQuestionOption {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "assessment_question_id", nullable = false)
    private AssessmentQuestion assessmentQuestion;

    @Column(name = "option_text_snapshot", nullable = false, length = 1000)
    private String optionTextSnapshot;

    @Column(name = "is_correct_snapshot", nullable = false)
    private boolean correctSnapshot = false;

    @Column(name = "option_order", nullable = false)
    private int optionOrder;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public AssessmentQuestion getAssessmentQuestion() { return assessmentQuestion; }
    public void setAssessmentQuestion(AssessmentQuestion assessmentQuestion) { this.assessmentQuestion = assessmentQuestion; }

    public String getOptionTextSnapshot() { return optionTextSnapshot; }
    public void setOptionTextSnapshot(String optionTextSnapshot) { this.optionTextSnapshot = optionTextSnapshot; }

    public boolean isCorrectSnapshot() { return correctSnapshot; }
    public void setCorrectSnapshot(boolean correctSnapshot) { this.correctSnapshot = correctSnapshot; }

    public int getOptionOrder() { return optionOrder; }
    public void setOptionOrder(int optionOrder) { this.optionOrder = optionOrder; }
}
