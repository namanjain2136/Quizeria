package com.quizeria.question;

import com.quizeria.assessment.AssessmentQuestionRepository;
import com.quizeria.topic.Topic;
import com.quizeria.topic.TopicService;
import com.quizeria.user.User;
import com.quizeria.user.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class QuestionBankService {

    private final BankQuestionRepository questionRepository;
    private final AssessmentQuestionRepository assessmentQuestionRepository;
    private final TopicService topicService;
    private final UserRepository userRepository;

    public QuestionBankService(BankQuestionRepository questionRepository,
                               AssessmentQuestionRepository assessmentQuestionRepository,
                               TopicService topicService,
                               UserRepository userRepository) {
        this.questionRepository = questionRepository;
        this.assessmentQuestionRepository = assessmentQuestionRepository;
        this.topicService = topicService;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<BankQuestion> search(Long facultyId,
                                     Long subjectId,
                                     Long topicId,
                                     QuestionType questionType,
                                     QuestionStatus status,
                                     String keyword) {
        String cleanKeyword = (keyword == null || keyword.isBlank()) ? null : keyword.trim();
        return questionRepository.searchForFaculty(facultyId, subjectId, topicId, questionType, status, cleanKeyword);
    }

    @Transactional(readOnly = true)
    public BankQuestion getOwned(Long questionId, Long facultyId) {
        return questionRepository.findByIdAndFacultyIdWithDetails(questionId, facultyId)
                .orElseThrow(() -> new IllegalArgumentException("Question not found or access denied."));
    }

    @Transactional
    public BankQuestion create(Long facultyId, QuestionFormRequest req) {
        User faculty = userRepository.findById(facultyId)
                .orElseThrow(() -> new IllegalArgumentException("Faculty not found."));
        Topic topic = topicService.requireOwned(req.getTopicId(), facultyId);

        BankQuestion question = new BankQuestion();
        question.setFaculty(faculty);
        question.setStatus(QuestionStatus.ACTIVE);
        applyFields(question, topic, req);
        return questionRepository.save(question);
    }

    @Transactional
    public BankQuestion update(Long questionId, Long facultyId, QuestionFormRequest req) {
        BankQuestion existing = getOwned(questionId, facultyId);
        Topic topic = topicService.requireOwned(req.getTopicId(), facultyId);
        applyFields(existing, topic, req);
        return questionRepository.save(existing);
    }

    @Transactional
    public void archive(Long questionId, Long facultyId) {
        BankQuestion existing = getOwned(questionId, facultyId);
        existing.setStatus(QuestionStatus.ARCHIVED);
        questionRepository.save(existing);
    }

    @Transactional
    public void restore(Long questionId, Long facultyId) {
        BankQuestion existing = getOwned(questionId, facultyId);
        existing.setStatus(QuestionStatus.ACTIVE);
        questionRepository.save(existing);
    }

    @Transactional
    public void deleteUnused(Long questionId, Long facultyId) {
        BankQuestion existing = getOwned(questionId, facultyId);
        if (assessmentQuestionRepository.existsBySourceQuestionId(questionId)) {
            throw new IllegalStateException("Question is used in an assessment and cannot be deleted. Archive it instead.");
        }
        questionRepository.delete(existing);
    }

    private void applyFields(BankQuestion question, Topic topic, QuestionFormRequest req) {
        question.setTopic(topic);
        question.setQuestionType(req.getQuestionType());
        question.setQuestionText(req.getQuestionText().trim());
        question.setMarks(req.getMarks());
        question.setExplanation(req.getExplanation() != null && !req.getExplanation().isBlank()
                ? req.getExplanation().trim() : null);

        List<BankQuestionOption> options = buildAndValidateOptions(req);
        question.replaceOptions(options);
    }

    private List<BankQuestionOption> buildAndValidateOptions(QuestionFormRequest req) {
        Set<String> normalizedCorrect = req.getCorrectAnswers().stream()
                .filter(Objects::nonNull)
                .map(s -> s.trim().toUpperCase(Locale.ROOT))
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toSet());

        if (req.getQuestionType() == QuestionType.TRUE_FALSE) {
            if (normalizedCorrect.size() != 1) {
                throw new IllegalArgumentException("True/False questions must have exactly one correct answer.");
            }
            String ans = normalizedCorrect.iterator().next();
            boolean trueIsCorrect = ans.equals("TRUE") || ans.equals("T") || ans.equals("A");
            boolean falseIsCorrect = ans.equals("FALSE") || ans.equals("F") || ans.equals("B");
            if (!trueIsCorrect && !falseIsCorrect) {
                throw new IllegalArgumentException("True/False correct answer must be TRUE or FALSE.");
            }
            return List.of(
                    new BankQuestionOption("True", trueIsCorrect, 1),
                    new BankQuestionOption("False", falseIsCorrect, 2)
            );
        }

        Map<String, String> rawOptions = new LinkedHashMap<>();
        rawOptions.put("A", req.getOptionA());
        rawOptions.put("B", req.getOptionB());
        rawOptions.put("C", req.getOptionC());
        rawOptions.put("D", req.getOptionD());

        List<BankQuestionOption> built = new ArrayList<>();
        Set<String> validKeys = new HashSet<>();
        int order = 1;
        for (Map.Entry<String, String> entry : rawOptions.entrySet()) {
            String text = entry.getValue();
            if (text != null && !text.isBlank()) {
                String key = entry.getKey();
                validKeys.add(key);
                built.add(new BankQuestionOption(text.trim(), normalizedCorrect.contains(key), order++));
            }
        }

        if (built.size() < 2) {
            throw new IllegalArgumentException("At least two options (A and B) are required.");
        }

        long correctCount = built.stream().filter(BankQuestionOption::isCorrect).count();
        if (normalizedCorrect.stream().anyMatch(k -> !validKeys.contains(k))) {
            throw new IllegalArgumentException("Correct answer references an empty option.");
        }
        if (req.getQuestionType() == QuestionType.SINGLE_MCQ && correctCount != 1) {
            throw new IllegalArgumentException("Single Correct MCQ must have exactly one correct answer.");
        }
        if (req.getQuestionType() == QuestionType.MULTIPLE_MCQ && correctCount < 1) {
            throw new IllegalArgumentException("Multiple Correct MCQ must have at least one correct answer.");
        }
        return built;
    }
}
