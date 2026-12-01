package com.quizeria.assessment;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AssessmentRepository extends JpaRepository<Assessment, Long> {

    @Query("SELECT a FROM Assessment a JOIN FETCH a.subject WHERE a.faculty.id = :facultyId ORDER BY a.updatedAt DESC")
    List<Assessment> findByFacultyIdWithSubject(@Param("facultyId") Long facultyId);

    @Query("SELECT a FROM Assessment a JOIN FETCH a.subject JOIN FETCH a.faculty WHERE a.id = :id AND a.faculty.id = :facultyId")
    Optional<Assessment> findByIdAndFacultyIdWithDetails(@Param("id") Long id, @Param("facultyId") Long facultyId);

    @Query("SELECT a FROM Assessment a JOIN FETCH a.subject JOIN FETCH a.faculty WHERE a.quizCode = :quizCode")
    Optional<Assessment> findByQuizCodeIgnoreCaseWithDetails(@Param("quizCode") String quizCode);

    @Query("SELECT a FROM Assessment a JOIN FETCH a.subject JOIN FETCH a.faculty WHERE a.id = :id")
    Optional<Assessment> findByIdWithDetails(@Param("id") Long id);

    @Query("""
        SELECT a FROM Assessment a
        JOIN FETCH a.subject
        JOIN FETCH a.faculty
        WHERE a.lifecycleStatus IN :statuses
        ORDER BY a.startAt ASC
    """)
    List<Assessment> findByLifecycleStatusInWithDetails(@Param("statuses") List<AssessmentLifecycleStatus> statuses);

    @Query("SELECT a FROM Assessment a JOIN FETCH a.subject JOIN FETCH a.faculty ORDER BY a.updatedAt DESC")
    List<Assessment> findAllWithDetails();

    boolean existsByQuizCode(String quizCode);
}
