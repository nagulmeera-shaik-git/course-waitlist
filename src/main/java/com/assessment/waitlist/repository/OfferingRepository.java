package com.assessment.waitlist.repository;

import com.assessment.waitlist.model.CourseOffering;
import java.util.Optional;

public interface OfferingRepository {
    Optional<CourseOffering> findById(String offeringId);
    void save(CourseOffering offering);
}