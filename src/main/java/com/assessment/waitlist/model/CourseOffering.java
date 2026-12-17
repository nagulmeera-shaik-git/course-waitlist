package com.assessment.waitlist.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;

public final class CourseOffering {
    private final String offeringId;
    private final int capacity;
    private final Set<String> prerequisiteCourseIds;
    private final Set<String> enrolledLearnerIds;
    private final LinkedHashSet<String> waitlist;
    private final ReentrantLock lock;

    public CourseOffering(String offeringId, int capacity, Set<String> prerequisiteCourseIds) {
        if (offeringId == null || offeringId.isBlank()) {
            throw new IllegalArgumentException("offeringId must not be null or blank");
        }
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be greater than zero");
        }
        Objects.requireNonNull(prerequisiteCourseIds, "prerequisiteCourseIds must not be null");

        this.offeringId = offeringId;
        this.capacity = capacity;
        this.prerequisiteCourseIds = Set.copyOf(prerequisiteCourseIds);
        this.enrolledLearnerIds = new HashSet<>();
        this.waitlist = new LinkedHashSet<>();
        this.lock = new ReentrantLock();
    }

    public String getOfferingId() { return offeringId; }
    public int getCapacity() { return capacity; }
    public Set<String> getPrerequisiteCourseIds() { return prerequisiteCourseIds; }
    public void lock() { lock.lock(); }
    public void unlock() { lock.unlock(); }
    public boolean isEnrolled(String learnerId) { return enrolledLearnerIds.contains(learnerId); }
    public boolean isWaitlisted(String learnerId) { return waitlist.contains(learnerId); }
    public boolean hasAvailableSeat() { return enrolledLearnerIds.size() < capacity; }

    public void addEnrolled(String learnerId) {
        if (enrolledLearnerIds.size() >= capacity) {
            throw new IllegalStateException("Cannot enroll learner: offering is at full capacity");
        }
        enrolledLearnerIds.add(learnerId);
    }

    public boolean addToWaitlist(String learnerId) { return waitlist.add(learnerId); }
    public boolean removeEnrolled(String learnerId) { return enrolledLearnerIds.remove(learnerId); }
    public boolean removeFromWaitlist(String learnerId) { return waitlist.remove(learnerId); }
    public Iterator<String> waitlistIterator() { return waitlist.iterator(); }

    public OfferingSnapshot snapshot() {
        lock();
        try {
            int freeSeats = capacity - enrolledLearnerIds.size();
            return new OfferingSnapshot(
                    offeringId,
                    capacity,
                    Collections.unmodifiableSet(new HashSet<>(enrolledLearnerIds)),
                    Collections.unmodifiableList(new ArrayList<>(waitlist)),
                    freeSeats
            );
        } finally {
            unlock();
        }
    }
}