package com.assessment.waitlist.model;

import java.util.Objects;
import java.util.Set;

public record Learner(String learnerId, Set<String> completedCourseIds) {
    public Learner {
        if (learnerId == null || learnerId.isBlank()) {
            throw new IllegalArgumentException("learnerId must not be null or blank");
        }
        Objects.requireNonNull(completedCourseIds, "completedCourseIds must not be null");
        completedCourseIds = Set.copyOf(completedCourseIds);
    }

    public boolean meetsPrerequisites(Set<String> requiredPrerequisites) {
        Objects.requireNonNull(requiredPrerequisites, "requiredPrerequisites must not be null");
        return completedCourseIds.containsAll(requiredPrerequisites);
    }
}