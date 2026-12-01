package com.quizeria.evaluation;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Audit record for each re-evaluation of a {@link Result}.
 * Captures old/new raw and displayed scores, actor, reason, and timestamp.
 */
@Entity
@Table(name = "result_history")
public class ResultHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "result_id", nullable = false)
    private Result result;

    @Column(name = "changed_at", nullable = false)
    private LocalDateTime changedAt;

    @Column(name = "old_raw_score", nullable = false, precision = 10, scale = 2)
    private BigDecimal oldRawScore;

    @Column(name = "new_raw_score", nullable = false, precision = 10, scale = 2)
    private BigDecimal newRawScore;

    @Column(name = "old_total_score", nullable = false, precision = 10, scale = 2)
    private BigDecimal oldTotalScore;

    @Column(name = "new_total_score", nullable = false, precision = 10, scale = 2)
    private BigDecimal newTotalScore;

    @Column(name = "change_reason", nullable = false, length = 255)
    private String changeReason;

    @Column(name = "changed_by", nullable = false, length = 255)
    private String changedBy;

    @PrePersist
    protected void onCreate() {
        if (changedAt == null) {
            changedAt = LocalDateTime.now();
        }
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Result getResult() { return result; }
    public void setResult(Result result) { this.result = result; }

    public LocalDateTime getChangedAt() { return changedAt; }
    public void setChangedAt(LocalDateTime changedAt) { this.changedAt = changedAt; }

    public BigDecimal getOldRawScore() { return oldRawScore; }
    public void setOldRawScore(BigDecimal oldRawScore) { this.oldRawScore = oldRawScore; }

    public BigDecimal getNewRawScore() { return newRawScore; }
    public void setNewRawScore(BigDecimal newRawScore) { this.newRawScore = newRawScore; }

    public BigDecimal getOldTotalScore() { return oldTotalScore; }
    public void setOldTotalScore(BigDecimal oldTotalScore) { this.oldTotalScore = oldTotalScore; }

    public BigDecimal getNewTotalScore() { return newTotalScore; }
    public void setNewTotalScore(BigDecimal newTotalScore) { this.newTotalScore = newTotalScore; }

    public String getChangeReason() { return changeReason; }
    public void setChangeReason(String changeReason) { this.changeReason = changeReason; }

    public String getChangedBy() { return changedBy; }
    public void setChangedBy(String changedBy) { this.changedBy = changedBy; }
}
