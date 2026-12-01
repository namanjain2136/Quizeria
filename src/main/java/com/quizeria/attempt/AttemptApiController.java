package com.quizeria.attempt;

import com.quizeria.security.CustomUserDetails;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/attempts")
@PreAuthorize("hasRole('STUDENT')")
public class AttemptApiController {

    private final AttemptService attemptService;

    public AttemptApiController(AttemptService attemptService) {
        this.attemptService = attemptService;
    }

    @PutMapping("/{attemptId}/responses/{questionId}")
    public ResponseEntity<?> saveResponse(@PathVariable Long attemptId,
                                          @PathVariable Long questionId,
                                          @RequestBody SaveResponseRequest request,
                                          @AuthenticationPrincipal CustomUserDetails student) {
        try {
            SaveResponseResult result = attemptService.saveResponse(attemptId, questionId, student.getId(), request);
            return ResponseEntity.ok(result);
        } catch (AttemptConflictException ex) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", ex.getMessage()));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    @GetMapping("/{attemptId}/status")
    public ResponseEntity<AttemptStatusResponse> getStatus(@PathVariable Long attemptId,
                                                           @AuthenticationPrincipal CustomUserDetails student) {
        return ResponseEntity.ok(attemptService.getStatus(attemptId, student.getId()));
    }

    @PostMapping("/{attemptId}/proctor-event")
    public ResponseEntity<Void> logProctorEvent(@PathVariable Long attemptId,
                                                @RequestBody Map<String, String> body,
                                                @AuthenticationPrincipal CustomUserDetails student) {
        attemptService.logProctorEvent(attemptId, student.getId(),
                body.get("eventType"), body.get("details"));
        return ResponseEntity.ok().build();
    }
}
