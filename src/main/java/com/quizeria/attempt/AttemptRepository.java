package com.quizeria.attempt;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface AttemptRepository extends JpaRepository<Attempt, Long> {

    @Query("SELECT a FROM Attempt a JOIN FETCH a.assessment ass JOIN FETCH ass.subject JOIN FETCH ass.faculty WHERE a.id = :id AND a.student.id = :studentId")
    Optional<Attempt> findByIdAndStudentIdWithDetails(@Param("id") Long id, @Param("studentId") Long studentId);

    Optional<Attempt> findByAssessmentIdAndStudentId(Long assessmentId, Long studentId);

    @Query("SELECT a FROM Attempt a JOIN FETCH a.assessment ass JOIN FETCH ass.subject WHERE a.student.id = :studentId")
    List<Attempt> findByStudentIdWithAssessment(@Param("studentId") Long studentId);

    @Query("SELECT a FROM Attempt a JOIN FETCH a.student WHERE a.assessment.id = :assessmentId ORDER BY a.startedAt DESC")
    List<Attempt> findByAssessmentIdWithStudent(@Param("assessmentId") Long assessmentId);

    @Query("SELECT a FROM Attempt a WHERE a.attemptStatus = 'IN_PROGRESS' AND a.deadlineAt <= :now")
    List<Attempt> findExpiredInProgress(@Param("now") LocalDateTime now);

    /**
     * Find finalized attempts that have no corresponding Result yet.
     * Used by EvaluationService.processUnevaluatedAttempts() as a safety-net recovery scan.
     */
    @Query("SELECT a FROM Attempt a WHERE a.attemptStatus IN :statuses " +
           "AND NOT EXISTS (SELECT r FROM com.quizeria.evaluation.Result r WHERE r.attempt = a)")
    List<Attempt> findFinalizedWithoutResult(@Param("statuses") List<AttemptStatus> statuses);

    long countByAttemptStatusIn(List<AttemptStatus> statuses);
}
