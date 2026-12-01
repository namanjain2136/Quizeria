package com.quizeria.evaluation;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ResultHistoryRepository extends JpaRepository<ResultHistory, Long> {

    List<ResultHistory> findByResultIdOrderByChangedAtDesc(Long resultId);

    @Query("""
        SELECT rh FROM ResultHistory rh
        JOIN FETCH rh.result r
        JOIN FETCH r.attempt a
        JOIN FETCH a.student
        WHERE a.assessment.id = :assessmentId
        ORDER BY rh.changedAt DESC
    """)
    List<ResultHistory> findByAssessmentIdWithDetails(@Param("assessmentId") Long assessmentId);
}
