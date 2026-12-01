package com.quizeria.assessment;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface AssessmentQuestionRepository extends JpaRepository<AssessmentQuestion, Long> {

    @Query("SELECT DISTINCT aq FROM AssessmentQuestion aq LEFT JOIN FETCH aq.options WHERE aq.assessment.id = :assessmentId ORDER BY aq.questionOrder ASC")
    List<AssessmentQuestion> findByAssessmentIdWithOptions(@Param("assessmentId") Long assessmentId);

    boolean existsBySourceQuestionId(Long sourceQuestionId);
}
