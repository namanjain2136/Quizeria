package com.quizeria.attempt;

public record AttemptStatusResponse(
        String status,
        long remainingSeconds,
        boolean finalized
) {}
