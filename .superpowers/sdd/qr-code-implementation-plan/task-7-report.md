# Task 7 report

## Result

Automated release gates and the current highest-available device gate pass. Overall status is conditional, pending API 36 and physical-camera verification. No push, merge, or publication was performed.

## Corrections

1. Lint red: `LocalContextGetResourceValueCall` in `QrToolRoute`; changed snackbar text to configuration-aware `stringResource`. Targeted lint then passed.
2. API 34 device red: reverse-landscape test assumed every emulator reports a nonzero left cutout. It now verifies the navigation control against the actual safe-drawing inset (including valid zero-inset devices). Targeted device regression then passed.
3. Activity-result recreation: an activity-scoped, memory-only session now preserves permission-request history and queues permission/document results across configuration recreation without retaining QR input or writing SavedState/disk. Real Route ActivityScenario tests verify permanent-denial classification and safe pending-result delivery.
4. Main-thread export: PNG save and share work now run on an injected background dispatcher in a composition-bound coroutine scope. Slow-stream tests prove the UI thread remains responsive; leaving the route cancels queued share work; stale results do not publish; mutation testing proves cancellation is rethrown.
5. Visual evidence: added a second real 390x844 scrolled-result screenshot showing the complete square QR and all three actions, then rebuilt the comparison as reference/top/result columns.
6. Review round 2: permission requests now carry an in-memory in-flight marker. A recreated Route rehydrates only `SCAN + REQUESTING_PERMISSION` before accepting a cached or later result, clears the marker on completion, and starts the camera exactly once. Grant and ordinary/permanent denial recreation paths are covered; QR input remains empty. Removing rehydration was mutation-verified red.
7. `QrSaveCoordinator` now explicitly rethrows `CancellationException` from `openOutput()`. The regression proves no snackbar, write, or external launch; removing the rethrow was mutation-verified red.

## Final evidence

- JVM: 138/138 passed; 0 failures, 0 errors, 0 skipped.
- Android: 109/109 passed; 0 failures, 0 errors, 0 skipped.
- Lint: 0 errors, 8 warnings.
- Gate: BUILD SUCCESSFUL in 4m 40s; measured 280.618 seconds.
- APK: 24,491,990 bytes.
- SHA-256: D6F4BBB4C25A80DE7276C70A939C6055DA730DDD011C906301947FB1FFE9A2B0.
- Device: Pixel_7(AVD), Android 14 / API 34, x86_64.
- Screenshot: `G:\mine_project\.worktrees\qr-code-tool\markdown\assets\qr-code-implementation.png`.
- Full result screenshot: `G:\mine_project\.worktrees\qr-code-tool\markdown\assets\qr-code-implementation-result.png`.
- Comparison: `G:\mine_project\.worktrees\qr-code-tool\markdown\assets\qr-code-comparison.png`.

## Limitations

- API 36 image installation is incomplete (`devices.xml` missing), so the highest runnable connected device was API 34.
- No physical camera feed was available; audited injected CameraX frames and lifecycle bindings were used.
