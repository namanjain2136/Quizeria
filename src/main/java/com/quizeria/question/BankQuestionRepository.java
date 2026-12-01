package com.quizeria.question;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface BankQuestionRepository extends JpaRepository<BankQuestion, Long> {

    @Query("""
        SELECT DISTINCT q FROM BankQuestion q
        JOIN FETCH q.topic t
        JOIN FETCH t.subject s
        LEFT JOIN FETCH q.options
        WHERE q.faculty.id = :facultyId
          AND (:subjectId IS NULL OR s.id = :subjectId)
          AND (:topicId IS NULL OR t.id = :topicId)
          AND (:questionType IS NULL OR q.questionType = :questionType)
          AND (:status IS NULL OR q.status = :status)
          AND (:keyword IS NULL OR LOWER(q.questionText) LIKE LOWER(CONCAT('%', :keyword, '%')))
        ORDER BY q.updatedAt DESC
    """)
    List<BankQuestion> searchForFaculty(@Param("facultyId") Long facultyId,
                                        @Param("subjectId") Long subjectId,
                                        @Param("topicId") Long topicId,
                                        @Param("questionType") QuestionType questionType,
                                        @Param("status") QuestionStatus status,
                                        @Param("keyword") String keyword);

    @Query("SELECT q FROM BankQuestion q JOIN FETCH q.topic t JOIN FETCH t.subject LEFT JOIN FETCH q.options WHERE q.id = :id AND q.faculty.id = :facultyId")
    Optional<BankQuestion> findByIdAndFacultyIdWithDetails(@Param("id") Long id, @Param("facultyId") Long facultyId);

    boolean existsByFacultyIdAndQuestionTextIgnoreCase(Long facultyId, String questionText);
}
