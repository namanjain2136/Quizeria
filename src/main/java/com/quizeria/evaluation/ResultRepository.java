package com.quizeria.evaluation;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ResultRepository extends JpaRepository<Result, Long> {

    Optional<Result> findByAttemptId(Long attemptId);

    @Query("SELECT r FROM Result r JOIN FETCH r.attempt a JOIN FETCH a.student WHERE a.assessment.id = :assessmentId")
    List<Result> findByAssessmentIdWithAttemptAndStudent(@Param("assessmentId") Long assessmentId);

    @Query("SELECT r FROM Result r JOIN FETCH r.attempt a JOIN FETCH a.assessment ass JOIN FETCH ass.subject WHERE a.student.id = :studentId ORDER BY r.evaluatedAt DESC")
    List<Result> findByStudentIdWithDetails(@Param("studentId") Long studentId);
}
