package com.quizeria.attempt;

import java.time.LocalDateTime;

public record SaveResponseResult(
        Long assessmentQuestionId,
        Long version,
        LocalDateTime savedAt,
        long remainingSeconds
) {}
