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
