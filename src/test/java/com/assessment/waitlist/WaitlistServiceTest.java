package com.assessment.waitlist;

import static org.junit.jupiter.api.Assertions.*;

import com.assessment.waitlist.model.CourseOffering;
import com.assessment.waitlist.model.Learner;
import com.assessment.waitlist.model.OfferingSnapshot;
import com.assessment.waitlist.model.OperationResult;
import com.assessment.waitlist.model.OperationStatus;
import com.assessment.waitlist.repository.InMemoryLearnerRepository;
import com.assessment.waitlist.repository.InMemoryOfferingRepository;
import com.assessment.waitlist.repository.LearnerRepository;
import com.assessment.waitlist.repository.OfferingRepository;
import com.assessment.waitlist.service.WaitlistService;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class WaitlistServiceTest {
    private static final String OFFERING_ID = "FDE-2026-Q4";
    private static final String PREREQ_JAVA = "JAVA-101";
    private static final String PREREQ_DS = "DS-201";

    private OfferingRepository offeringRepo;
    private LearnerRepository learnerRepo;
    private WaitlistService service;

    @BeforeEach
    void setUp() {
        offeringRepo = new InMemoryOfferingRepository();
        learnerRepo = new InMemoryLearnerRepository();
        offeringRepo.save(new CourseOffering(OFFERING_ID, 2, Set.of(PREREQ_JAVA, PREREQ_DS)));
        service = new WaitlistService(offeringRepo, learnerRepo);
    }

    private void addEligibleLearner(String id) {
        learnerRepo.save(new Learner(id, Set.of(PREREQ_JAVA, PREREQ_DS)));
    }

    private void addIneligibleLearner(String id) {
        learnerRepo.save(new Learner(id, Set.of(PREREQ_JAVA)));
    }

    @Test
    void offeringCreation_whenCapacityZeroOrNegative_throwsIllegalArgument() {
        assertThrows(IllegalArgumentException.class, () -> new CourseOffering("X", 0, Set.of()));
        assertThrows(IllegalArgumentException.class, () -> new CourseOffering("X", -3, Set.of()));
    }

    @Test
    void operations_whenIdsInvalidOrUnknown_returnInvalidRequest() {
        addEligibleLearner("a");
        assertEquals(OperationStatus.INVALID_REQUEST, service.enroll(null, "a").status());
        assertEquals(OperationStatus.INVALID_REQUEST, service.enroll("   ", "a").status());
        assertEquals(OperationStatus.INVALID_REQUEST, service.enroll(OFFERING_ID, "").status());
        assertEquals(OperationStatus.INVALID_REQUEST, service.enroll("UNKNOWN", "a").status());
        assertEquals(OperationStatus.INVALID_REQUEST, service.enroll(OFFERING_ID, "UNKNOWN").status());
        assertEquals(OperationStatus.INVALID_REQUEST, service.drop(OFFERING_ID, null).status());
        assertEquals(OperationStatus.INVALID_REQUEST, service.drop("UNKNOWN", "a").status());
    }

    @Test
    void enroll_whenSeatsAvailableAndEligible_enrollsAndUpdatesCapacity() {
        addEligibleLearner("a");
        addEligibleLearner("b");
        assertEquals(OperationStatus.ENROLLED, service.enroll(OFFERING_ID, "a").status());
        assertEquals(1, service.getSnapshot(OFFERING_ID).orElseThrow().freeSeats());
        assertEquals(OperationStatus.ENROLLED, service.enroll(OFFERING_ID, "b").status());
        OfferingSnapshot snap = service.getSnapshot(OFFERING_ID).orElseThrow();
        assertEquals(Set.of("a", "b"), snap.enrolledLearnerIds());
        assertEquals(0, snap.freeSeats());
    }

    @Test
    void enroll_whenFull_waitlistsEligibleAndRejectsIneligible() {
        addEligibleLearner("a"); addEligibleLearner("b"); addEligibleLearner("c"); addIneligibleLearner("d");
        service.enroll(OFFERING_ID, "a");
        service.enroll(OFFERING_ID, "b");
        assertEquals(OperationStatus.WAITLISTED, service.enroll(OFFERING_ID, "c").status());
        assertEquals(OperationStatus.NOT_ELIGIBLE, service.enroll(OFFERING_ID, "d").status());
        assertEquals(List.of("c"), service.getSnapshot(OFFERING_ID).orElseThrow().waitlistOrder());
    }

    @Test
    void drop_whenFrontLearnerIneligible_promotesNextEligibleAndRetainsIneligible() {
        addEligibleLearner("a"); addEligibleLearner("b"); addEligibleLearner("c"); addEligibleLearner("d");
        service.enroll(OFFERING_ID, "a");
        service.enroll(OFFERING_ID, "b");
        service.enroll(OFFERING_ID, "c");
        service.enroll(OFFERING_ID, "d");
        learnerRepo.save(new Learner("c", Set.of(PREREQ_JAVA)));

        OperationResult res = service.drop(OFFERING_ID, "a");
        assertEquals(OperationStatus.DROPPED_AND_PROMOTED, res.status());
        assertEquals("d", res.promotedLearnerId().orElseThrow());
        OfferingSnapshot snap = service.getSnapshot(OFFERING_ID).orElseThrow();
        assertEquals(Set.of("b", "d"), snap.enrolledLearnerIds());
        assertEquals(List.of("c"), snap.waitlistOrder());
    }

    @Test
    void concurrentEnroll_manyThreadsForSmallCapacity_preservesCapacityAndNoDuplicates() throws InterruptedException {
        int threads = 20;
        for (int i = 0; i < threads; i++) addEligibleLearner("L" + i);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        AtomicInteger enrolled = new AtomicInteger();
        AtomicInteger waitlisted = new AtomicInteger();

        for (int i = 0; i < threads; i++) {
            String id = "L" + i;
            pool.submit(() -> {
                try {
                    start.await();
                    OperationStatus s = service.enroll(OFFERING_ID, id).status();
                    if (s == OperationStatus.ENROLLED) enrolled.incrementAndGet();
                    else if (s == OperationStatus.WAITLISTED) waitlisted.incrementAndGet();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
        }
        start.countDown();
        assertTrue(done.await(5, TimeUnit.SECONDS));
        pool.shutdown();

        OfferingSnapshot snap = service.getSnapshot(OFFERING_ID).orElseThrow();
        assertEquals(2, enrolled.get());
        assertEquals(threads - 2, waitlisted.get());
        assertEquals(0, snap.freeSeats());
    }
}