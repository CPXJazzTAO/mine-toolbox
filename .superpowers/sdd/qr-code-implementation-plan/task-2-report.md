# Task 2 report — QR ViewModel state machine

## Scope

- Added the QR tool UI state model and enums.
- Added the `QrToolViewModel` state machine backed by `MutableStateFlow`.
- Added generation cancellation/token invalidation, code-point validation, typed errors, permission/camera transitions, and first-result scan locking.
- No Compose UI, CameraX, exporter, system action, registry, SavedState, or Task 3 work was added.

## TDD evidence

### RED

Command:

```text
.\gradlew.bat :app:testDebugUnitTest --tests "*QrToolViewModelTest" --no-daemon --max-workers=1
```

Result: failed during test compilation because `QrToolViewModel`, `QrToolUiState`, `GenerationState`, `ScanState`, `QrTab`, and `QrUiError` did not exist. This was the expected feature-missing failure before production implementation.

### GREEN — ViewModel tests

Same focused command after implementation: passed.

- Tests: 14
- Failures: 0
- Errors: 0
- Skipped: 0

### GREEN — QR core and ViewModel regression

Command:

```text
.\gradlew.bat :app:testDebugUnitTest --tests "*QrProcessorTest" --tests "*QrToolViewModelTest" --rerun-tasks --no-daemon --max-workers=1
```

Result: passed.

- `QrProcessorTest`: 4 tests
- `QrToolViewModelTest`: 14 tests
- Total: 18 tests
- Failures: 0
- Errors: 0
- Skipped: 0

## Quality checks

- `git diff --check`: passed.
- Permission state is held only in the live ViewModel state and is not persisted.
- A cancelled or superseded generation cannot publish because every request receives a monotonically increasing token in addition to job cancellation.
- Known non-blocking environment warning: Android SDK metadata XML version is newer than the command-line parser understood by this Gradle toolchain.

## Review fix round 1

Independent review identified three completion/session races. The state machine now serializes all public transitions and final generation publication on the ViewModel instance; success/error publication atomically rechecks both the monotonically increasing token and current input. Late permission callbacks are accepted only on the scan tab while `REQUESTING_PERMISSION`, and `cancelWork()` invalidates the active scan session before late analyzer results can arrive.

Regression tests were added for input change and cancellation exactly at the processor-completion boundary, a late grant after returning to generation, a permission callback without an active request, and a late scan result after cancellation.

RED result: 19 tests ran, with the three previously unguarded permission/session behaviors failing. The two completion-boundary tests already passed against the token guard but now bind the required serialized publication behavior while the implementation removes the check-then-publish race.

Final focused results:

- `QrToolViewModelTest`: 19 tests, 0 failures, 0 errors, 0 skipped.
- `QrProcessorTest`: 4 tests, 0 failures, 0 errors, 0 skipped.
- Combined: 23 tests, 0 failures, 0 errors, 0 skipped.

## Review fix round 2 — concurrency mutation proof

The two completion-boundary tests were rebuilt because their first form paused the worker before its token check and therefore could not kill the old check-then-publish race. The production ViewModel now exposes an `internal`, non-suspending test seam invoked after token/input validation and immediately before the state write while holding the same monitor.

Each regression test blocks the worker at that seam, starts `updateInput()` or `cancelWork()` on a second real thread, observes that invalidation is serialized behind publication, then releases the worker and waits for both threads/executor to finish before asserting that no stale result remains.

Mutation verification temporarily removed `@Synchronized` from `publishSuccessIfCurrent`, recreating the check-then-publish implementation. The two targeted boundary tests then ran deterministically with **2 tests, 2 failures**. Restoring serialization made both tests pass. This proves the tests specifically kill the reviewed race rather than merely cancelling before validation.

Final combined regression after restoring production code remains:

- `QrToolViewModelTest`: 19 tests, 0 failures, 0 errors, 0 skipped.
- `QrProcessorTest`: 4 tests, 0 failures, 0 errors, 0 skipped.
- Combined: 23 tests, 0 failures, 0 errors, 0 skipped.
