package com.quizeria.subject;

import com.quizeria.user.User;
import com.quizeria.user.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class SubjectService {

    private final SubjectRepository subjectRepository;
    private final UserRepository userRepository;

    public SubjectService(SubjectRepository subjectRepository, UserRepository userRepository) {
        this.subjectRepository = subjectRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<Subject> listForFaculty(Long facultyId) {
        return subjectRepository.findByFacultyIdOrderByNameAsc(facultyId);
    }

    @Transactional
    public Subject create(Long facultyId, String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Subject name is required.");
        }
        String cleanName = name.trim();
        if (subjectRepository.findByFacultyIdAndNameIgnoreCase(facultyId, cleanName).isPresent()) {
            throw new IllegalArgumentException("Subject '" + cleanName + "' already exists.");
        }
        User faculty = userRepository.findById(facultyId)
                .orElseThrow(() -> new IllegalArgumentException("Faculty not found."));
        Subject subject = new Subject();
        subject.setFaculty(faculty);
        subject.setName(cleanName);
        return subjectRepository.save(subject);
    }

    @Transactional
    public Subject findOrCreate(Long facultyId, String name) {
        String cleanName = name.trim();
        return subjectRepository.findByFacultyIdAndNameIgnoreCase(facultyId, cleanName)
                .orElseGet(() -> create(facultyId, cleanName));
    }

    @Transactional(readOnly = true)
    public Subject requireOwned(Long subjectId, Long facultyId) {
        return subjectRepository.findByIdAndFacultyId(subjectId, facultyId)
                .orElseThrow(() -> new IllegalArgumentException("Subject not found or access denied."));
    }
}
