package com.quizeria.assessment;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AssessmentStudentAccessRepository extends JpaRepository<AssessmentStudentAccess, Long> {
    Optional<AssessmentStudentAccess> findByAssessmentIdAndStudentId(Long assessmentId, Long studentId);

    @Query("SELECT asa FROM AssessmentStudentAccess asa JOIN FETCH asa.student WHERE asa.assessment.id = :assessmentId ORDER BY asa.student.name ASC")
    List<AssessmentStudentAccess> findByAssessmentIdWithStudent(@Param("assessmentId") Long assessmentId);

    long countByAssessmentIdAndAccessStatus(Long assessmentId, StudentAccessStatus status);
}
