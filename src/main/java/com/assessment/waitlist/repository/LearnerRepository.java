package com.assessment.waitlist.repository;

import com.assessment.waitlist.model.Learner;
import java.util.Optional;

public interface LearnerRepository {
    Optional<Learner> findById(String learnerId);
    void save(Learner learner);
}