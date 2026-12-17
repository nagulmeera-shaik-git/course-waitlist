package com.assessment.waitlist.repository;

import com.assessment.waitlist.model.CourseOffering;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public final class InMemoryOfferingRepository implements OfferingRepository {
    private final ConcurrentHashMap<String, CourseOffering> store = new ConcurrentHashMap<>();

    @Override
    public Optional<CourseOffering> findById(String offeringId) {
        if (offeringId == null) return Optional.empty();
        return Optional.ofNullable(store.get(offeringId));
    }

    @Override
    public void save(CourseOffering offering) {
        Objects.requireNonNull(offering, "offering must not be null");
        store.put(offering.getOfferingId(), offering);
    }
}