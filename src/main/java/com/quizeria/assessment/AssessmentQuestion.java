package com.quizeria.assessment;

import com.quizeria.question.QuestionType;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "assessment_questions")
public class AssessmentQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "assessment_id", nullable = false)
    private Assessment assessment;

    @Column(name = "source_question_id")
    private Long sourceQuestionId;

    @Column(name = "question_text_snapshot", nullable = false, columnDefinition = "TEXT")
    private String questionTextSnapshot;

    @Enumerated(EnumType.STRING)
    @Column(name = "question_type_snapshot", nullable = false, length = 32)
    private QuestionType questionTypeSnapshot;

    @Column(name = "marks_snapshot", nullable = false, precision = 6, scale = 2)
    private BigDecimal marksSnapshot;

    @Column(name = "explanation_snapshot", columnDefinition = "TEXT")
    private String explanationSnapshot;

    @Column(name = "question_order", nullable = false)
    private int questionOrder;

    @OneToMany(mappedBy = "assessmentQuestion", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("optionOrder ASC")
    private List<AssessmentQuestionOption> options = new ArrayList<>();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Assessment getAssessment() { return assessment; }
    public void setAssessment(Assessment assessment) { this.assessment = assessment; }

    public Long getSourceQuestionId() { return sourceQuestionId; }
    public void setSourceQuestionId(Long sourceQuestionId) { this.sourceQuestionId = sourceQuestionId; }

    public String getQuestionTextSnapshot() { return questionTextSnapshot; }
    public void setQuestionTextSnapshot(String questionTextSnapshot) { this.questionTextSnapshot = questionTextSnapshot; }

    public QuestionType getQuestionTypeSnapshot() { return questionTypeSnapshot; }
    public void setQuestionTypeSnapshot(QuestionType questionTypeSnapshot) { this.questionTypeSnapshot = questionTypeSnapshot; }

    public BigDecimal getMarksSnapshot() { return marksSnapshot; }
    public void setMarksSnapshot(BigDecimal marksSnapshot) { this.marksSnapshot = marksSnapshot; }

    public String getExplanationSnapshot() { return explanationSnapshot; }
    public void setExplanationSnapshot(String explanationSnapshot) { this.explanationSnapshot = explanationSnapshot; }

    public int getQuestionOrder() { return questionOrder; }
    public void setQuestionOrder(int questionOrder) { this.questionOrder = questionOrder; }

    public List<AssessmentQuestionOption> getOptions() { return options; }
    public void setOptions(List<AssessmentQuestionOption> options) { this.options = options; }
}
