package com.assessment.waitlist;

import com.assessment.waitlist.model.CourseOffering;
import com.assessment.waitlist.model.Learner;
import com.assessment.waitlist.model.OfferingSnapshot;
import com.assessment.waitlist.model.OperationResult;
import com.assessment.waitlist.repository.InMemoryLearnerRepository;
import com.assessment.waitlist.repository.InMemoryOfferingRepository;
import com.assessment.waitlist.repository.LearnerRepository;
import com.assessment.waitlist.repository.OfferingRepository;
import com.assessment.waitlist.service.WaitlistService;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Comprehensive CLI demo covering Validation & Negative Scenarios, Enrollment & Capacity,
 * Drop & Promotion (reusing the same FDE-2026-Q4 offering), and Concurrency scenarios.
 */
public final class Main {

    private static final String OFFERING_ID = "FDE-2026-Q4";
    private static final String PREREQ_JAVA = "JAVA-101";
    private static final String PREREQ_DS = "DS-201";
    private static final Set<String> REQUIRED_PREREQS = Set.of(PREREQ_JAVA, PREREQ_DS);

    /**
     * Private constructor to prevent instantiation of utility entry point.
     */
    private Main() {
    }

    /**
     * Runs all demo scenarios sequentially.
     *
     * @param args unused command-line arguments
     * @throws Exception if a concurrent demo task is interrupted or fails
     */
    public static void main(String[] args) throws Exception {
        OfferingRepository offeringRepo = new InMemoryOfferingRepository();
        LearnerRepository learnerRepo = new InMemoryLearnerRepository();
        offeringRepo.save(new CourseOffering(OFFERING_ID, 2, REQUIRED_PREREQS));

        WaitlistService service = new WaitlistService(offeringRepo, learnerRepo);

        demoValidationAndNegativeScenarios(service, learnerRepo, OFFERING_ID);
        demoEnrollmentAndCapacity(service, learnerRepo, OFFERING_ID);
        demoDropAndPromotion(service, learnerRepo, OFFERING_ID);
        demoConcurrency();
    }

    private static void demoValidationAndNegativeScenarios(
            WaitlistService service,
            LearnerRepository learnerRepo,
            String offeringId
    ) {
        header("0. VALIDATION AND NEGATIVE SCENARIOS");

        // Invalid capacity at offering creation
        try {
            new CourseOffering("FDE-INVALID-ZERO", 0, REQUIRED_PREREQS);
        } catch (IllegalArgumentException e) {
            System.out.println("- Create offering with capacity 0 => " + e.getClass().getSimpleName() + ": " + e.getMessage());
        }
        try {
            new CourseOffering("FDE-INVALID-NEG", -5, REQUIRED_PREREQS);
        } catch (IllegalArgumentException e) {
            System.out.println("- Create offering with capacity -5 => " + e.getClass().getSimpleName() + ": " + e.getMessage());
        }

        // Null, empty, and blank IDs on enroll
        learnerRepo.save(new Learner("alice", REQUIRED_PREREQS));
        log("Enroll with null offeringId", service.enroll(null, "alice"));
        log("Enroll with blank offeringId", service.enroll("   ", "alice"));
        log("Enroll with empty learnerId", service.enroll(offeringId, ""));
        log("Enroll with blank learnerId", service.enroll(offeringId, "  "));

        // Unknown offering and unknown learner
        log("Enroll with unknown offeringId", service.enroll("UNKNOWN-COURSE", "alice"));
        log("Enroll with unknown learnerId", service.enroll(offeringId, "ghost-user"));

        // Invalid / unknown IDs on drop
        log("Drop with null learnerId", service.drop(offeringId, null));
        log("Drop with unknown offeringId", service.drop("UNKNOWN-COURSE", "alice"));

        // Snapshot lookup for blank/unknown offering
        System.out.println("- Snapshot with blank offeringId => " + service.getSnapshot("  "));
        System.out.println("- Snapshot with unknown offeringId => " + service.getSnapshot("UNKNOWN-COURSE"));
    }

    private static void demoEnrollmentAndCapacity(
            WaitlistService service,
            LearnerRepository learnerRepo,
            String offeringId
    ) {
        header("1. ENROLLMENT AND CAPACITY (" + offeringId + ", capacity = 2)");
        learnerRepo.save(new Learner("alice", REQUIRED_PREREQS));
        learnerRepo.save(new Learner("bob", REQUIRED_PREREQS));
        learnerRepo.save(new Learner("charlie", REQUIRED_PREREQS));
        learnerRepo.save(new Learner("dave", REQUIRED_PREREQS));
        learnerRepo.save(new Learner("eve", Set.of(PREREQ_JAVA))); // Missing DS-201

        log("Seat free & ineligible (eve)", service.enroll(offeringId, "eve"));
        log("Seat free & eligible (alice)", service.enroll(offeringId, "alice"));
        log("Last remaining seat (bob)", service.enroll(offeringId, "bob"));
        log("Full & eligible -> waitlist (charlie)", service.enroll(offeringId, "charlie"));
        log("Full & ineligible -> rejected (eve)", service.enroll(offeringId, "eve"));
        log("Duplicate enroll - already enrolled (alice)", service.enroll(offeringId, "alice"));
        log("Duplicate enroll - already waitlisted (charlie)", service.enroll(offeringId, "charlie"));
        log("Enrolled requests joinWaitlist (bob)", service.joinWaitlist(offeringId, "bob"));
        log("Waitlisted requests enroll (charlie)", service.enroll(offeringId, "charlie"));
        log("Second eligible waitlisted (dave)", service.enroll(offeringId, "dave"));

        printSnapshot(service, offeringId);
    }

    private static void demoDropAndPromotion(
            WaitlistService service,
            LearnerRepository learnerRepo,
            String offeringId
    ) {
        header("2. DROP AND PROMOTION (existing " + offeringId + ")");
        learnerRepo.save(new Learner("frank", REQUIRED_PREREQS));
        log("Add frank to existing waitlist", service.enroll(offeringId, "frank"));
        printSnapshot(service, offeringId);

        learnerRepo.save(new Learner("charlie", Set.of(PREREQ_JAVA)));
        log("Drop alice (front 'charlie' ineligible -> promotes 'dave')", service.drop(offeringId, "alice"));
        printSnapshot(service, offeringId);

        log("Sequential drop bob (skips 'charlie' -> promotes 'frank')", service.drop(offeringId, "bob"));
        printSnapshot(service, offeringId);

        log("Drop dave (all waitlisted ineligible -> seat stays free)", service.drop(offeringId, "dave"));
        printSnapshot(service, offeringId);

        log("Drop learner not enrolled ('unknown')", service.drop(offeringId, "unknown"));
        log("Duplicate drop ('dave' again)", service.drop(offeringId, "dave"));
        printSnapshot(service, offeringId);

        log("Drop waitlisted learner ('charlie')", service.drop(offeringId, "charlie"));
        log("Drop with empty waitlist ('frank')", service.drop(offeringId, "frank"));
        printSnapshot(service, offeringId);
    }

    private static void demoConcurrency() throws Exception {
        header("3. CONCURRENCY SCENARIOS");
        runLastSeatRace();
        runDuplicateEnrollRace();
        runDropAndEnrollRace();
        runDuplicateDropRace();
    }

    private static void runLastSeatRace() throws Exception {
        OfferingRepository offeringRepo = new InMemoryOfferingRepository();
        LearnerRepository learnerRepo = new InMemoryLearnerRepository();
        String id = "FDE-RACE-SEAT";
        offeringRepo.save(new CourseOffering(id, 1, REQUIRED_PREREQS));
        learnerRepo.save(new Learner("u1", REQUIRED_PREREQS));
        learnerRepo.save(new Learner("u2", REQUIRED_PREREQS));
        WaitlistService service = new WaitlistService(offeringRepo, learnerRepo);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch gate = new CountDownLatch(1);
        Future<OperationResult> f1 = pool.submit(() -> { gate.await(); return service.enroll(id, "u1"); });
        Future<OperationResult> f2 = pool.submit(() -> { gate.await(); return service.enroll(id, "u2"); });
        gate.countDown();
        OperationResult r1 = f1.get(5, TimeUnit.SECONDS);
        OperationResult r2 = f2.get(5, TimeUnit.SECONDS);
        pool.shutdown();

        System.out.println("[3A] Two enrolls for last seat: u1=" + r1.status() + ", u2=" + r2.status());
        printSnapshot(service, id);
    }

    private static void runDuplicateEnrollRace() throws Exception {
        OfferingRepository offeringRepo = new InMemoryOfferingRepository();
        LearnerRepository learnerRepo = new InMemoryLearnerRepository();
        String id = "FDE-RACE-DUP";
        offeringRepo.save(new CourseOffering(id, 2, REQUIRED_PREREQS));
        learnerRepo.save(new Learner("u1", REQUIRED_PREREQS));
        WaitlistService service = new WaitlistService(offeringRepo, learnerRepo);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch gate = new CountDownLatch(1);
        Future<OperationResult> f1 = pool.submit(() -> { gate.await(); return service.enroll(id, "u1"); });
        Future<OperationResult> f2 = pool.submit(() -> { gate.await(); return service.enroll(id, "u1"); });
        gate.countDown();
        OperationResult r1 = f1.get(5, TimeUnit.SECONDS);
        OperationResult r2 = f2.get(5, TimeUnit.SECONDS);
        pool.shutdown();

        System.out.println("[3B] Simultaneous duplicate enroll: t1=" + r1.status() + ", t2=" + r2.status());
        printSnapshot(service, id);
    }

    private static void runDropAndEnrollRace() throws Exception {
        OfferingRepository offeringRepo = new InMemoryOfferingRepository();
        LearnerRepository learnerRepo = new InMemoryLearnerRepository();
        String id = "FDE-RACE-DROP-ENROLL";
        offeringRepo.save(new CourseOffering(id, 1, REQUIRED_PREREQS));
        learnerRepo.save(new Learner("u1", REQUIRED_PREREQS));
        learnerRepo.save(new Learner("u2", REQUIRED_PREREQS));
        learnerRepo.save(new Learner("u3", REQUIRED_PREREQS));
        WaitlistService service = new WaitlistService(offeringRepo, learnerRepo);
        service.enroll(id, "u1");
        service.enroll(id, "u2");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch gate = new CountDownLatch(1);
        Future<OperationResult> dropF = pool.submit(() -> { gate.await(); return service.drop(id, "u1"); });
        Future<OperationResult> enrollF = pool.submit(() -> { gate.await(); return service.enroll(id, "u3"); });
        gate.countDown();
        OperationResult dropRes = dropF.get(5, TimeUnit.SECONDS);
        OperationResult enrollRes = enrollF.get(5, TimeUnit.SECONDS);
        pool.shutdown();

        System.out.println("[3C] Simultaneous drop(u1) & enroll(u3): drop=" + dropRes.status()
                + " (promoted=" + dropRes.promotedLearnerId().orElse("none") + "), enroll=" + enrollRes.status());
        printSnapshot(service, id);
    }

    private static void runDuplicateDropRace() throws Exception {
        OfferingRepository offeringRepo = new InMemoryOfferingRepository();
        LearnerRepository learnerRepo = new InMemoryLearnerRepository();
        String id = "FDE-RACE-DUP-DROP";
        offeringRepo.save(new CourseOffering(id, 1, REQUIRED_PREREQS));
        learnerRepo.save(new Learner("u1", REQUIRED_PREREQS));
        learnerRepo.save(new Learner("u2", REQUIRED_PREREQS));
        WaitlistService service = new WaitlistService(offeringRepo, learnerRepo);
        service.enroll(id, "u1");
        service.enroll(id, "u2");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch gate = new CountDownLatch(1);
        Future<OperationResult> d1 = pool.submit(() -> { gate.await(); return service.drop(id, "u1"); });
        Future<OperationResult> d2 = pool.submit(() -> { gate.await(); return service.drop(id, "u1"); });
        gate.countDown();
        OperationResult r1 = d1.get(5, TimeUnit.SECONDS);
        OperationResult r2 = d2.get(5, TimeUnit.SECONDS);
        pool.shutdown();

        System.out.println("[3D] Simultaneous duplicate drop(u1): t1=" + r1.status() + ", t2=" + r2.status());
        printSnapshot(service, id);
    }

    private static void header(String title) {
        System.out.println("\n=== " + title + " ===");
    }

    private static void log(String label, OperationResult result) {
        String promo = result.promotedLearnerId().map(id -> " [promoted=" + id + "]").orElse("");
        System.out.println("- " + label + " => " + result.status() + promo);
    }

    private static void printSnapshot(WaitlistService service, String offeringId) {
        OfferingSnapshot snap = service.getSnapshot(offeringId).orElseThrow();
        System.out.println("  State: enrolled=" + snap.enrolledLearnerIds()
                + ", waitlist=" + snap.waitlistOrder() + ", freeSeats=" + snap.freeSeats());
    }
}