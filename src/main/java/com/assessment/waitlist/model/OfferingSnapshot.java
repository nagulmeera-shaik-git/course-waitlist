package com.assessment.waitlist.model;

import java.util.List;
import java.util.Objects;
import java.util.Set;

public record OfferingSnapshot(
        String offeringId,
        int capacity,
        Set<String> enrolledLearnerIds,
        List<String> waitlistOrder,
        int freeSeats
) {
    public OfferingSnapshot {
        Objects.requireNonNull(offeringId, "offeringId must not be null");
        Objects.requireNonNull(enrolledLearnerIds, "enrolledLearnerIds must not be null");
        Objects.requireNonNull(waitlistOrder, "waitlistOrder must not be null");
        enrolledLearnerIds = Set.copyOf(enrolledLearnerIds);
        waitlistOrder = List.copyOf(waitlistOrder);
    }
}