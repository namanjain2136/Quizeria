package com.quizeria.assessment;

import com.quizeria.subject.Subject;
import com.quizeria.topic.Topic;
import com.quizeria.user.User;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "assessments")
public class Assessment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "faculty_id", nullable = false)
    private User faculty;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "subject_id", nullable = false)
    private Subject subject;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(columnDefinition = "TEXT")
    private String instructions;

    @Column(name = "quiz_code", nullable = false, unique = true, length = 16)
    private String quizCode;

    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes;

    @Column(name = "total_marks", nullable = false, precision = 8, scale = 2)
    private BigDecimal totalMarks = BigDecimal.ZERO;

    @Column(name = "passing_marks", nullable = false, precision = 8, scale = 2)
    private BigDecimal passingMarks = BigDecimal.ZERO;

    @Column(name = "negative_marking_enabled", nullable = false)
    private boolean negativeMarkingEnabled = false;

    @Column(name = "negative_mark_value", nullable = false, precision = 6, scale = 2)
    private BigDecimal negativeMarkValue = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "access_mode", nullable = false, length = 32)
    private AccessMode accessMode = AccessMode.OPEN;

    @Enumerated(EnumType.STRING)
    @Column(name = "selection_mode", nullable = false, length = 32)
    private SelectionMode selectionMode = SelectionMode.MANUAL;

    @Column(name = "random_question_count")
    private Integer randomQuestionCount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "random_topic_id")
    private Topic randomTopic;

    @Enumerated(EnumType.STRING)
    @Column(name = "randomization_mode", nullable = false, length = 32)
    private RandomizationMode randomizationMode = RandomizationMode.SAME_SET_FOR_ALL;

    @Column(name = "shuffle_questions", nullable = false)
    private boolean shuffleQuestions = false;

    @Column(name = "shuffle_options", nullable = false)
    private boolean shuffleOptions = false;

    @Column(name = "allow_answer_review", nullable = false)
    private boolean allowAnswerReview = false;

    @Column(name = "start_at")
    private LocalDateTime startAt;

    @Column(name = "end_at")
    private LocalDateTime endAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "lifecycle_status", nullable = false, length = 32)
    private AssessmentLifecycleStatus lifecycleStatus = AssessmentLifecycleStatus.DRAFT;

    @Column(name = "results_released_at")
    private LocalDateTime resultsReleasedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @OneToMany(mappedBy = "assessment", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("questionOrder ASC")
    private List<AssessmentQuestion> questions = new ArrayList<>();

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public boolean isEditable() {
        return lifecycleStatus == AssessmentLifecycleStatus.DRAFT;
    }

    public boolean isResultsReleased() {
        return resultsReleasedAt != null;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public User getFaculty() { return faculty; }
    public void setFaculty(User faculty) { this.faculty = faculty; }

    public Subject getSubject() { return subject; }
    public void setSubject(Subject subject) { this.subject = subject; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getInstructions() { return instructions; }
    public void setInstructions(String instructions) { this.instructions = instructions; }

    public String getQuizCode() { return quizCode; }
    public void setQuizCode(String quizCode) { this.quizCode = quizCode; }

    public int getDurationMinutes() { return durationMinutes; }
    public void setDurationMinutes(int durationMinutes) { this.durationMinutes = durationMinutes; }

    public BigDecimal getTotalMarks() { return totalMarks; }
    public void setTotalMarks(BigDecimal totalMarks) { this.totalMarks = totalMarks; }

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

    public Topic getRandomTopic() { return randomTopic; }
    public void setRandomTopic(Topic randomTopic) { this.randomTopic = randomTopic; }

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

    public AssessmentLifecycleStatus getLifecycleStatus() { return lifecycleStatus; }
    public void setLifecycleStatus(AssessmentLifecycleStatus lifecycleStatus) { this.lifecycleStatus = lifecycleStatus; }

    public LocalDateTime getResultsReleasedAt() { return resultsReleasedAt; }
    public void setResultsReleasedAt(LocalDateTime resultsReleasedAt) { this.resultsReleasedAt = resultsReleasedAt; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }

    public List<AssessmentQuestion> getQuestions() { return questions; }
    public void setQuestions(List<AssessmentQuestion> questions) { this.questions = questions; }
}
