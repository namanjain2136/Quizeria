package com.quizeria.questionimport;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface QuestionImportBatchRepository extends JpaRepository<QuestionImportBatch, Long> {
    @Query("SELECT b FROM QuestionImportBatch b LEFT JOIN FETCH b.rows WHERE b.id = :id AND b.faculty.id = :facultyId")
    Optional<QuestionImportBatch> findByIdAndFacultyIdWithRows(@Param("id") Long id, @Param("facultyId") Long facultyId);
}
