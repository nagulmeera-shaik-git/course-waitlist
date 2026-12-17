# Limitations & Follow-Up Risks

- **In-memory only**: All data is lost on JVM restart; no database persistence or transaction log exists.
- **Single-JVM locking**: `ReentrantLock` protects a single JVM instance only; multi-node deployments would require distributed locking or database row-level locking.
- **No external identity or catalog integration**: Learners and offerings must be pre-loaded into repositories.
- **No event notifications**: Promoted learners are returned in `OperationResult`, not notified asynchronously via email/SMS.
- **Prerequisite revocation**: No event listener re-evaluates enrolled learners if their completed courses change externally.
