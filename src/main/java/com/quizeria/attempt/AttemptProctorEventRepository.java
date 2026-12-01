package com.quizeria.attempt;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AttemptProctorEventRepository extends JpaRepository<AttemptProctorEvent, Long> {
    long countByAttemptId(Long attemptId);
}
