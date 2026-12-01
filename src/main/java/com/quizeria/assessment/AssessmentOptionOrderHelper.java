package com.quizeria.assessment;

import java.util.*;
import java.util.stream.Collectors;

public final class AssessmentOptionOrderHelper {

    public static final AssessmentOptionOrderHelper INSTANCE = new AssessmentOptionOrderHelper();

    private AssessmentOptionOrderHelper() {}

    public List<AssessmentQuestionOption> orderedOptions(AssessmentQuestion question, String assignedOptionOrder) {
        List<AssessmentQuestionOption> original = question.getOptions();
        if (assignedOptionOrder == null || assignedOptionOrder.isBlank()) {
            return original;
        }
        Map<Long, AssessmentQuestionOption> byId = original.stream()
                .collect(Collectors.toMap(AssessmentQuestionOption::getId, o -> o));
        List<AssessmentQuestionOption> ordered = new ArrayList<>();
        for (String idStr : assignedOptionOrder.split(",")) {
            try {
                AssessmentQuestionOption opt = byId.get(Long.parseLong(idStr.trim()));
                if (opt != null) {
                    ordered.add(opt);
                }
            } catch (NumberFormatException ignored) {}
        }
        return ordered.size() == original.size() ? ordered : original;
    }

    public boolean isSelected(com.quizeria.attempt.Response response, Long optionId) {
        if (response == null || response.getSelectedAnswerData() == null) {
            return false;
        }
        String target = String.valueOf(optionId);
        for (String part : response.getSelectedAnswerData().split(",")) {
            if (part.trim().equals(target)) {
                return true;
            }
        }
        return false;
    }
}
