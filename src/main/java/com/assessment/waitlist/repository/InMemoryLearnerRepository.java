package com.assessment.waitlist.repository;

import com.assessment.waitlist.model.Learner;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public final class InMemoryLearnerRepository implements LearnerRepository {
    private final ConcurrentHashMap<String, Learner> store = new ConcurrentHashMap<>();

    @Override
    public Optional<Learner> findById(String learnerId) {
        if (learnerId == null) return Optional.empty();
        return Optional.ofNullable(store.get(learnerId));
    }

    @Override
    public void save(Learner learner) {
        Objects.requireNonNull(learner, "learner must not be null");
        store.put(learner.learnerId(), learner);
    }
}