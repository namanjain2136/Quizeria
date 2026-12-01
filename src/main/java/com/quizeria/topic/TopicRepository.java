package com.quizeria.topic;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface TopicRepository extends JpaRepository<Topic, Long> {
    List<Topic> findBySubjectIdOrderByNameAsc(Long subjectId);

    @Query("SELECT t FROM Topic t JOIN FETCH t.subject s WHERE s.faculty.id = :facultyId ORDER BY s.name ASC, t.name ASC")
    List<Topic> findAllByFacultyIdWithSubject(Long facultyId);

    Optional<Topic> findByIdAndSubjectFacultyId(Long id, Long facultyId);
    Optional<Topic> findBySubjectIdAndNameIgnoreCase(Long subjectId, String name);
}
