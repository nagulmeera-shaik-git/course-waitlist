PS D:\course-waitlist> mvn compile exec:java
[INFO] Scanning for projects...
[INFO]
[INFO] -------------------< com.assessment:course-waitlist >-------------------
[INFO] Building course-waitlist 1.0.0
[INFO]   from pom.xml
[INFO] --------------------------------[ jar ]---------------------------------
[INFO]
[INFO] --- resources:3.4.0:resources (default-resources) @ course-waitlist ---
[INFO] skip non existing resourceDirectory D:\course-waitlist\src\main\resources
[INFO]
[INFO] --- compiler:3.15.0:compile (default-compile) @ course-waitlist ---
[INFO] Nothing to compile - all classes are up to date.
[INFO]
[INFO] --- exec:3.2.0:java (default-cli) @ course-waitlist ---

=== 0. VALIDATION AND NEGATIVE SCENARIOS ===
- Create offering with capacity 0 => IllegalArgumentException: capacity must be greater than zero
- Create offering with capacity -5 => IllegalArgumentException: capacity must be greater than zero
- Enroll with null offeringId => INVALID_REQUEST
- Enroll with blank offeringId => INVALID_REQUEST
- Enroll with empty learnerId => INVALID_REQUEST
- Enroll with blank learnerId => INVALID_REQUEST
- Enroll with unknown offeringId => INVALID_REQUEST
- Enroll with unknown learnerId => INVALID_REQUEST
- Drop with null learnerId => INVALID_REQUEST
- Drop with unknown offeringId => INVALID_REQUEST
- Snapshot with blank offeringId => Optional.empty
- Snapshot with unknown offeringId => Optional.empty

=== 1. ENROLLMENT AND CAPACITY (FDE-2026-Q4, capacity = 2) ===
- Seat free & ineligible (eve) => NOT_ELIGIBLE
- Seat free & eligible (alice) => ENROLLED
- Last remaining seat (bob) => ENROLLED
- Full & eligible -> waitlist (charlie) => WAITLISTED
- Full & ineligible -> rejected (eve) => NOT_ELIGIBLE
- Duplicate enroll - already enrolled (alice) => ALREADY_ENROLLED
- Duplicate enroll - already waitlisted (charlie) => ALREADY_WAITLISTED
- Enrolled requests joinWaitlist (bob) => ALREADY_ENROLLED
- Waitlisted requests enroll (charlie) => ALREADY_WAITLISTED
- Second eligible waitlisted (dave) => WAITLISTED
  State: enrolled=[alice, bob], waitlist=[charlie, dave], freeSeats=0

=== 2. DROP AND PROMOTION (existing FDE-2026-Q4) ===
- Add frank to existing waitlist => WAITLISTED
  State: enrolled=[alice, bob], waitlist=[charlie, dave, frank], freeSeats=0
- Drop alice (front 'charlie' ineligible -> promotes 'dave') => DROPPED_AND_PROMOTED [promoted=dave]
  State: enrolled=[bob, dave], waitlist=[charlie, frank], freeSeats=0
- Sequential drop bob (skips 'charlie' -> promotes 'frank') => DROPPED_AND_PROMOTED [promoted=frank]
  State: enrolled=[dave, frank], waitlist=[charlie], freeSeats=0
- Drop dave (all waitlisted ineligible -> seat stays free) => DROPPED
  State: enrolled=[frank], waitlist=[charlie], freeSeats=1
- Drop learner not enrolled ('unknown') => NOT_ENROLLED
- Duplicate drop ('dave' again) => NOT_ENROLLED
  State: enrolled=[frank], waitlist=[charlie], freeSeats=1
- Drop waitlisted learner ('charlie') => REMOVED_FROM_WAITLIST
- Drop with empty waitlist ('frank') => DROPPED
  State: enrolled=[], waitlist=[], freeSeats=2

=== 3. CONCURRENCY SCENARIOS ===
[3A] Two enrolls for last seat: u1=ENROLLED, u2=WAITLISTED
  State: enrolled=[u1], waitlist=[u2], freeSeats=0
[3B] Simultaneous duplicate enroll: t1=ENROLLED, t2=ALREADY_ENROLLED
  State: enrolled=[u1], waitlist=[], freeSeats=1
[3C] Simultaneous drop(u1) & enroll(u3): drop=DROPPED_AND_PROMOTED (promoted=u2), enroll=WAITLISTED
  State: enrolled=[u2], waitlist=[u3], freeSeats=0
[3D] Simultaneous duplicate drop(u1): t1=DROPPED_AND_PROMOTED, t2=NOT_ENROLLED
  State: enrolled=[u2], waitlist=[], freeSeats=0
[INFO] ------------------------------------------------------------------------
[INFO] BUILD SUCCESS
[INFO] ------------------------------------------------------------------------
[INFO] Total time:  1.956 s
[INFO] Finished at: 2026-12-17T10:20:21+05:30
[INFO] ------------------------------------------------------------------------