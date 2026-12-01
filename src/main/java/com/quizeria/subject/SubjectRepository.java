package com.quizeria.subject;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SubjectRepository extends JpaRepository<Subject, Long> {
    List<Subject> findByFacultyIdOrderByNameAsc(Long facultyId);
    Optional<Subject> findByIdAndFacultyId(Long id, Long facultyId);
    Optional<Subject> findByFacultyIdAndNameIgnoreCase(Long facultyId, String name);
}
