package com.quizeria.attempt;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AttemptQuestionRepository extends JpaRepository<AttemptQuestion, Long> {

    @Query("""
        SELECT DISTINCT aq FROM AttemptQuestion aq
        JOIN FETCH aq.assessmentQuestion q
        LEFT JOIN FETCH q.options
        WHERE aq.attempt.id = :attemptId
        ORDER BY aq.assignedOrder ASC
    """)
    List<AttemptQuestion> findByAttemptIdWithQuestionsAndOptions(@Param("attemptId") Long attemptId);

    Optional<AttemptQuestion> findByAttemptIdAndAssessmentQuestionId(Long attemptId, Long assessmentQuestionId);
}
