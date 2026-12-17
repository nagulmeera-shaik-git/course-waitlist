package com.assessment.waitlist.model;

import java.util.Objects;
import java.util.Optional;

public record OperationResult(
        OperationStatus status,
        String message,
        Optional<String> promotedLearnerId
) {
    public OperationResult {
        Objects.requireNonNull(status, "status must not be null");
        Objects.requireNonNull(message, "message must not be null");
        Objects.requireNonNull(promotedLearnerId, "promotedLearnerId must not be null");
    }

    public static OperationResult of(OperationStatus status, String message) {
        return new OperationResult(status, message, Optional.empty());
    }

    public static OperationResult promoted(String message, String promotedLearnerId) {
        return new OperationResult(
                OperationStatus.DROPPED_AND_PROMOTED,
                message,
                Optional.of(Objects.requireNonNull(promotedLearnerId, "promotedLearnerId must not be null"))
        );
    }
}