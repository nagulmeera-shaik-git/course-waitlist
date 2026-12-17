# Design Specification: Course Waitlist Service

## 1. Service Boundary
`WaitlistService` is the single application-layer boundary exposing:
- `enroll(String offeringId, String learnerId)`
- `joinWaitlist(String offeringId, String learnerId)`
- `drop(String offeringId, String learnerId)`
- `getSnapshot(String offeringId)`

Persistence is abstracted via `OfferingRepository` and `LearnerRepository` (Repository pattern).

## 2. Data Model
- `Learner(learnerId, completedCourseIds)` — immutable record.
- `CourseOffering(offeringId, capacity, prerequisiteCourseIds)` — aggregate holding `enrolledLearnerIds` (`HashSet`), `waitlist` (`LinkedHashSet`), and a dedicated `ReentrantLock`.
- `OperationStatus` & `OperationResult` — explicit typed outcomes.
- `OfferingSnapshot` — immutable read-only view of enrollment, waitlist order, and free seats.

## 3. Core Invariants
1. `0 <= enrolledLearnerIds.size() <= capacity`
2. `enrolledLearnerIds` and `waitlist` are strictly disjoint.
3. No duplicate learner IDs exist in either collection.
4. Fairness: a new `enroll` never takes a seat ahead of an eligible waitlisted learner.

## 4. Waitlist Promotion Rule
On dropping an enrolled learner, the service iterates `waitlist` in FIFO order:
- Ineligible learners are **skipped and retained** in their original FIFO position.
- The first eligible learner is removed via `Iterator.remove()` and added to `enrolledLearnerIds`.
- If no waitlisted learner is eligible, the seat remains free.

## 5. Concurrency Approach
Every state change and snapshot read on a `CourseOffering` acquires its dedicated `ReentrantLock` in a `try/finally` block, ensuring capacity checks, prerequisite checks, enrollment/waitlist updates, and promotion execute atomically.

## 6. Assumptions & Tradeoffs
- In-memory repositories only; single-JVM lock scope.
- Prerequisites are fixed per offering (no configurable policy engine).
- Dropping a waitlisted learner removes them cleanly (`REMOVED_FROM_WAITLIST`).
