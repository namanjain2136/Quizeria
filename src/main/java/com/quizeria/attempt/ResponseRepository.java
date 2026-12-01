package com.quizeria.attempt;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ResponseRepository extends JpaRepository<Response, Long> {
    List<Response> findByAttemptId(Long attemptId);
    Optional<Response> findByAttemptIdAndAssessmentQuestionId(Long attemptId, Long assessmentQuestionId);
}
