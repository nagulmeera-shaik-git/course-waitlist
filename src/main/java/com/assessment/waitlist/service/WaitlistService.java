package com.assessment.waitlist.service;

import com.assessment.waitlist.model.CourseOffering;
import com.assessment.waitlist.model.Learner;
import com.assessment.waitlist.model.OfferingSnapshot;
import com.assessment.waitlist.model.OperationResult;
import com.assessment.waitlist.model.OperationStatus;
import com.assessment.waitlist.repository.LearnerRepository;
import com.assessment.waitlist.repository.OfferingRepository;
import java.util.Iterator;
import java.util.Objects;
import java.util.Optional;

/**
 * Manages course enrollment, waitlist joining, drops, and FIFO waitlist promotion.
 *
 * <p>Core rules applied to every operation:
 * <ul>
 *   <li>A learner must complete all prerequisite courses to be eligible.</li>
 *   <li>Ineligible learners are rejected immediately and never added to the waitlist.</li>
 *   <li>If a waitlisted learner at the front is ineligible during promotion, they are
 *       skipped but kept in their original position while the next eligible learner is promoted.</li>
 *   <li>New enrollments can never take an open seat ahead of an eligible waitlisted learner.</li>
 *   <li>Dropping a waitlisted learner removes them from the queue without promoting anyone.</li>
 * </ul>
 */
public class WaitlistService {

    private final OfferingRepository offeringRepository;
    private final LearnerRepository learnerRepository;

    /**
     * Creates a new {@code WaitlistService} using the given repositories.
     *
     * @param offeringRepository repository used to look up course offerings
     * @param learnerRepository  repository used to look up learners and their completed courses
     * @throws NullPointerException if either repository is {@code null}
     */
    public WaitlistService(OfferingRepository offeringRepository, LearnerRepository learnerRepository) {
        this.offeringRepository = Objects.requireNonNull(offeringRepository, "offeringRepository must not be null");
        this.learnerRepository = Objects.requireNonNull(learnerRepository, "learnerRepository must not be null");
    }

    /**
     * Enrolls a learner into a course offering, or adds them to the back of the FIFO waitlist
     * if the offering is full or an eligible learner is already waiting.
     *
     * <p>All checks and state updates happen atomically under the offering's lock.
     *
     * @param offeringId the ID of the course offering
     * @param learnerId  the ID of the learner trying to enroll
     * @return an {@link OperationResult} describing whether the learner was enrolled,
     *         waitlisted, already present, ineligible, or rejected due to invalid input
     */
    public OperationResult enroll(String offeringId, String learnerId) {
        Optional<String> validationError = validateIds(offeringId, learnerId);
        if (validationError.isPresent()) {
            return OperationResult.of(OperationStatus.INVALID_REQUEST, validationError.get());
        }

        Optional<CourseOffering> offeringOpt = offeringRepository.findById(offeringId);
        if (offeringOpt.isEmpty()) {
            return OperationResult.of(OperationStatus.INVALID_REQUEST, "Unknown offering: " + offeringId);
        }

        Optional<Learner> learnerOpt = learnerRepository.findById(learnerId);
        if (learnerOpt.isEmpty()) {
            return OperationResult.of(OperationStatus.INVALID_REQUEST, "Unknown learner: " + learnerId);
        }

        CourseOffering offering = offeringOpt.get();
        Learner learner = learnerOpt.get();

        // Lock the offering so capacity, prerequisite, and waitlist checks cannot race.
        offering.lock();
        try {
            if (offering.isEnrolled(learnerId)) {
                return OperationResult.of(OperationStatus.ALREADY_ENROLLED, "Learner is already enrolled");
            }
            if (offering.isWaitlisted(learnerId)) {
                return OperationResult.of(OperationStatus.ALREADY_WAITLISTED, "Learner is already waitlisted");
            }
            if (!isEligible(learner, offering)) {
                return OperationResult.of(OperationStatus.NOT_ELIGIBLE, "Learner does not meet prerequisites");
            }

            // Fairness check: do not let a new learner skip ahead of an eligible waitlisted learner.
            if (offering.hasAvailableSeat() && !hasEligibleWaitlistedLearner(offering)) {
                offering.addEnrolled(learnerId);
                return OperationResult.of(OperationStatus.ENROLLED, "Learner enrolled successfully");
            }

            offering.addToWaitlist(learnerId);
            return OperationResult.of(OperationStatus.WAITLISTED, "Offering full or waitlist active; learner waitlisted");
        } finally {
            offering.unlock();
        }
    }

    /**
     * Requests adding a learner to the waitlist for a course offering.
     *
     * <p>Follows the exact same validation, eligibility, duplicate, and fairness rules as
     * {@link #enroll(String, String)}.
     *
     * @param offeringId the ID of the course offering
     * @param learnerId  the ID of the learner requesting to join the waitlist
     * @return an {@link OperationResult} describing the outcome
     */
    public OperationResult joinWaitlist(String offeringId, String learnerId) {
        return enroll(offeringId, learnerId);
    }

    /**
     * Drops a learner from a course offering.
     *
     * <p>Behavior depends on the learner's current state:
     * <ul>
     *   <li>If enrolled: removes the learner, frees the seat, and promotes the earliest
     *       eligible learner from the waitlist (if one exists).</li>
     *   <li>If waitlisted: removes the learner from the waitlist without promoting anyone.</li>
     *   <li>If neither: makes no state change and returns {@link OperationStatus#NOT_ENROLLED}.</li>
     * </ul>
     *
     * @param offeringId the ID of the course offering
     * @param learnerId  the ID of the learner to drop
     * @return an {@link OperationResult}, including the promoted learner ID when a promotion occurs
     */
    public OperationResult drop(String offeringId, String learnerId) {
        Optional<String> validationError = validateIds(offeringId, learnerId);
        if (validationError.isPresent()) {
            return OperationResult.of(OperationStatus.INVALID_REQUEST, validationError.get());
        }

        Optional<CourseOffering> offeringOpt = offeringRepository.findById(offeringId);
        if (offeringOpt.isEmpty()) {
            return OperationResult.of(OperationStatus.INVALID_REQUEST, "Unknown offering: " + offeringId);
        }

        CourseOffering offering = offeringOpt.get();

        // Lock the offering so removing the learner and promoting the next eligible one is atomic.
        offering.lock();
        try {
            if (offering.removeEnrolled(learnerId)) {
                Optional<String> promoted = promoteNextEligible(offering);
                if (promoted.isPresent()) {
                    return OperationResult.promoted(
                            "Learner dropped; promoted next eligible waitlisted learner",
                            promoted.get()
                    );
                }
                return OperationResult.of(OperationStatus.DROPPED, "Learner dropped; no eligible waitlisted learner");
            }

            if (offering.removeFromWaitlist(learnerId)) {
                return OperationResult.of(OperationStatus.REMOVED_FROM_WAITLIST, "Learner removed from waitlist");
            }

            return OperationResult.of(OperationStatus.NOT_ENROLLED, "Learner is neither enrolled nor waitlisted");
        } finally {
            offering.unlock();
        }
    }

    /**
     * Returns a read-only, thread-safe snapshot of the offering's current state, including
     * enrolled learners, waitlist order, capacity, and remaining free seats.
     *
     * @param offeringId the ID of the course offering
     * @return an {@link Optional} containing the snapshot, or empty if the ID is blank or unknown
     */
    public Optional<OfferingSnapshot> getSnapshot(String offeringId) {
        if (offeringId == null || offeringId.isBlank()) {
            return Optional.empty();
        }
        return offeringRepository.findById(offeringId).map(CourseOffering::snapshot);
    }

    /**
     * Checks that both the offering ID and learner ID are not {@code null} or blank.
     *
     * @param offeringId the offering ID to check
     * @param learnerId  the learner ID to check
     * @return an {@link Optional} error message if invalid, or empty if both IDs are valid
     */
    private Optional<String> validateIds(String offeringId, String learnerId) {
        if (offeringId == null || offeringId.isBlank()) {
            return Optional.of("Offering ID must not be null or blank");
        }
        if (learnerId == null || learnerId.isBlank()) {
            return Optional.of("Learner ID must not be null or blank");
        }
        return Optional.empty();
    }

    /**
     * Checks whether the learner has completed all required prerequisite courses for the offering.
     *
     * @param learner  the learner to check
     * @param offering the course offering whose prerequisites apply
     * @return {@code true} if the learner meets all prerequisites; {@code false} otherwise
     */
    private boolean isEligible(Learner learner, CourseOffering offering) {
        return learner.meetsPrerequisites(offering.getPrerequisiteCourseIds());
    }

    /**
     * Checks whether at least one learner currently on the waitlist meets the offering's prerequisites.
     *
     * <p>The caller must already hold the offering's lock.
     *
     * @param offering the course offering to inspect
     * @return {@code true} if an eligible learner is waiting; {@code false} otherwise
     */
    private boolean hasEligibleWaitlistedLearner(CourseOffering offering) {
        Iterator<String> iterator = offering.waitlistIterator();
        while (iterator.hasNext()) {
            Optional<Learner> candidate = learnerRepository.findById(iterator.next());
            if (candidate.isPresent() && isEligible(candidate.get(), offering)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Finds the earliest eligible learner on the waitlist (FIFO order), removes them from the
     * waitlist once, and enrolls them into the open seat. Ineligible learners are skipped and
     * left in their original waitlist position.
     *
     * <p>The caller must already hold the offering's lock.
     *
     * @param offering the course offering that has an open seat
     * @return an {@link Optional} containing the promoted learner's ID, or empty if none are eligible
     */
    private Optional<String> promoteNextEligible(CourseOffering offering) {
        Iterator<String> iterator = offering.waitlistIterator();
        while (iterator.hasNext()) {
            String candidateId = iterator.next();
            Optional<Learner> candidate = learnerRepository.findById(candidateId);
            if (candidate.isPresent() && isEligible(candidate.get(), offering)) {
                // Use iterator.remove() so the promoted learner is removed exactly once.
                iterator.remove();
                offering.addEnrolled(candidateId);
                return Optional.of(candidateId);
            }
        }
        return Optional.empty();
    }
}