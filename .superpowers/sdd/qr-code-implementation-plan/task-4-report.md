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
- Review-fix RED: a decode exception and executor rejection captured by an old session published an error after `stop()` followed by `start()`; cancellation was also explicitly covered as a non-error path.
- Real Compose mounting now drives `QrScannerView` itself with injected internal seams. It proves active `true -> false`, lifecycle `STOP`, and composition disposal unbind; disposal also removes the observer behaviorally and shuts down the owned executor.
- Mounted-view analysis wraps fake CameraX `ImageProxy` instances and proves the underlying proxy closes exactly once for success, no-result, exception, and inactive paths.
- Minimal production changes made each case GREEN.
- Mutation checks deliberately removed captured-generation guards, removed View disposal unbind, and duplicated underlying `ImageProxy.close()`. The corresponding old-session error, mounted disposal, and exact-once-close tests all failed; every mutation was then fully reverted.

## Verification

- Focused/full QR JVM regression: **29 tests, 0 failures, 0 errors** across 4 QR test classes; `QrFrameConverterTest` contributes 4 tests.
- Pixel 7 AVD, Android API 34 exact class run: **13 tests, 0 failures, 0 errors, 0 skipped** for `QrScannerLifecycleTest`.
- `git diff --check`: clean apart from Git's informational LF-to-CRLF working-copy notices.

## Constraints and concerns

- No permission UI, result card, route, registry, gallery, history, or Task 5 work was added.
- The automated device suite mounts the real Compose scanner and validates CameraX boundaries through deterministic internal seams. A physical QR scan remains end-to-end acceptance work for the final device verification task.
