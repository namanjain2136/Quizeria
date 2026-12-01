package com.quizeria.evaluation;

import com.quizeria.attempt.Attempt;
import com.quizeria.attempt.AttemptFinalizedEvent;
import com.quizeria.attempt.AttemptRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Listens for {@link AttemptFinalizedEvent} after the attempt finalization transaction commits
 * and delegates evaluation to {@link EvaluationService}.
 *
 * <p>Runs AFTER_COMMIT in a NEW transaction so that:
 * <ul>
 *   <li>The finalized {@link Attempt} is committed and visible.</li>
 *   <li>An evaluation failure never rolls back the student's finalized submission.</li>
 *   <li>Any failure is logged and recovered by {@link EvaluationService#processUnevaluatedAttempts()}.</li>
 * </ul>
 */
@Component
public class EvaluationListener {

    private static final Logger log = LoggerFactory.getLogger(EvaluationListener.class);

    private final EvaluationService evaluationService;
    private final AttemptRepository attemptRepository;

    public EvaluationListener(EvaluationService evaluationService, AttemptRepository attemptRepository) {
        this.evaluationService = evaluationService;
        this.attemptRepository = attemptRepository;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onAttemptFinalized(AttemptFinalizedEvent event) {
        Long attemptId = event.attemptId();
        try {
            Attempt attempt = attemptRepository.findById(attemptId)
                    .orElseThrow(() -> new IllegalArgumentException("Attempt not found: " + attemptId));
            evaluationService.evaluateAttempt(attempt);
        } catch (Exception ex) {
            log.error("EvaluationListener failed for attempt {}: {}", attemptId, ex.getMessage(), ex);
        }
    }
}
