# AI Use Record (DRAFT TEMPLATE)


| Prompt Used | AI Response Summary | Accepted / Edited / Rejected | Files or Decisions Informed | Verification Evidence |
| :--- | :--- | :--- | :--- | :--- |
| Design and implement the single-offering Course Waitlist slice (AC 1–7, policies, edge cases, Java 17/Maven/JUnit 5 code, docs, traceability matrix). | Produced requirements checklist, policy decisions, edge-case table, `WaitlistService` + Repository + `ReentrantLock` design, complete Java classes, JUnit 5 tests, and draft docs. | `[ Accepted ]` | `[ WaitlistService.java, CourseOffering.java, WaitlistServiceTest.java]` | `[mvn test output, manual code review notes]` |
| Change course offering to real-world courses like FDE. | Updated `Main.java` and `WaitlistServiceTest.java` to use `FDE-2026-Q4` with prerequisites `JAVA-101` and `DS-201`. | `[ Accepted ]` | `[ Main.java, WaitlistServiceTest.java]` | `[ mvn test output]` |
| Expand demo to present validation, negative, enrollment, drop/promotion (on existing `FDE-2026-Q4`), and concurrency scenarios. | Expanded `Main.java` to run all validation, negative, enrollment/capacity, drop/promotion, and concurrency scenarios sequentially. | `[PLACEHOLDER: Accepted / Edited / Rejected]` | `[PLACEHOLDER: Main.java]` | `[mvn compile exec:java output]` |
| Add detailed and simple Javadoc comments on `WaitlistService` methods. | Added clear Javadoc and brief inline comments to `WaitlistService.java`. | `[Accepted ]` | `[WaitlistService.java]` | `[manual review]` |
