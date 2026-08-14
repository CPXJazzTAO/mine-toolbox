# Task 4 report — lifecycle-safe CameraX QR scanner

## Scope delivered

- Added CameraX 1.6.1 core, camera2, lifecycle, and view dependencies.
- Added optional camera permission and optional camera hardware declaration while preserving the existing activity and FileProvider.
- Added `QrScannerView`, injectable preview/executor/binder seams, a serialized scanner session, CameraX preview/back-camera binding, and keep-only-latest analysis.
- Added stride/crop/rotation-safe immutable Y-plane conversion for `QrLuminanceFrame`.
- Added atomic first-result/session-generation gates, late-ready suppression, lifecycle stop/dispose unbinding, sanitized typed errors, and exact-once `ImageProxy` closure.

## TDD evidence

- Initial JVM RED: `QrFrameConverter` unresolved, as expected before production code existed.
- Lifecycle RED: stale queued frames were published after restart and rejected executor work leaked its frame.
- Late-binding RED: readiness callback from a stopped binding was accepted.
- Minimal production changes made each case GREEN.
- Mutation check deliberately doubled frame closure and removed unbind. Device tests failed with close counts `2` instead of `1` and unbind count `0` instead of `2`; the mutation was then fully reverted.

## Verification

- Focused/full QR JVM regression: **29 tests, 0 failures, 0 errors** across 4 QR test classes; `QrFrameConverterTest` contributes 4 tests.
- Pixel 7 AVD, Android API 34 exact class run: **7 tests, 0 failures, 0 errors, 0 skipped** for `QrScannerLifecycleTest`.
- `git diff --check`: clean apart from Git's informational LF-to-CRLF working-copy notices.

## Constraints and concerns

- No permission UI, result card, route, registry, gallery, history, or Task 5 work was added.
- The automated device suite validates deterministic injected lifecycle/session behavior. A real camera preview and physical QR scan remain end-to-end acceptance work for the final device verification task.
