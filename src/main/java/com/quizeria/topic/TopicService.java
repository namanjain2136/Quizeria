package com.quizeria.topic;

import com.quizeria.subject.Subject;
import com.quizeria.subject.SubjectService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class TopicService {

    private final TopicRepository topicRepository;
    private final SubjectService subjectService;

    public TopicService(TopicRepository topicRepository, SubjectService subjectService) {
        this.topicRepository = topicRepository;
        this.subjectService = subjectService;
    }

    @Transactional(readOnly = true)
    public List<Topic> listBySubject(Long subjectId, Long facultyId) {
        subjectService.requireOwned(subjectId, facultyId);
        return topicRepository.findBySubjectIdOrderByNameAsc(subjectId);
    }

    @Transactional(readOnly = true)
    public List<Topic> listAllForFaculty(Long facultyId) {
        return topicRepository.findAllByFacultyIdWithSubject(facultyId);
    }

    @Transactional
    public Topic create(Long subjectId, Long facultyId, String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Topic name is required.");
        }
        Subject subject = subjectService.requireOwned(subjectId, facultyId);
        String cleanName = name.trim();
        if (topicRepository.findBySubjectIdAndNameIgnoreCase(subjectId, cleanName).isPresent()) {
            throw new IllegalArgumentException("Topic '" + cleanName + "' already exists under this subject.");
        }
        Topic topic = new Topic();
        topic.setSubject(subject);
        topic.setName(cleanName);
        return topicRepository.save(topic);
    }

    @Transactional
    public Topic findOrCreate(Subject subject, String name) {
        String cleanName = name.trim();
        return topicRepository.findBySubjectIdAndNameIgnoreCase(subject.getId(), cleanName)
                .orElseGet(() -> {
                    Topic topic = new Topic();
                    topic.setSubject(subject);
                    topic.setName(cleanName);
                    return topicRepository.save(topic);
                });
    }

    @Transactional(readOnly = true)
    public Topic requireOwned(Long topicId, Long facultyId) {
        return topicRepository.findByIdAndSubjectFacultyId(topicId, facultyId)
                .orElseThrow(() -> new IllegalArgumentException("Topic not found or access denied."));
    }
}
