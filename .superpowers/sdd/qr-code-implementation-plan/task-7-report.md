# Task 7 report

## Result

Automated release gates and the current highest-available device gate pass. Overall status is conditional, pending API 36 and physical-camera verification. No push, merge, or publication was performed.

## Corrections

1. Lint red: `LocalContextGetResourceValueCall` in `QrToolRoute`; changed snackbar text to configuration-aware `stringResource`. Targeted lint then passed.
2. API 34 device red: reverse-landscape test assumed every emulator reports a nonzero left cutout. It now verifies the navigation control against the actual safe-drawing inset (including valid zero-inset devices). Targeted device regression then passed.
3. Activity-result recreation: an activity-scoped, memory-only session now preserves permission-request history and queues permission/document results across configuration recreation without retaining QR input or writing SavedState/disk. Real Route ActivityScenario tests verify permanent-denial classification and safe pending-result delivery.
4. Main-thread export: PNG save and share work now run on an injected background dispatcher in a composition-bound coroutine scope. Slow-stream tests prove the UI thread remains responsive; leaving the route cancels queued share work; stale results do not publish; mutation testing proves cancellation is rethrown.
5. Visual evidence: added a second real 390x844 scrolled-result screenshot showing the complete square QR and all three actions, then rebuilt the comparison as reference/top/result columns.

## Final evidence

- JVM: 137/137 passed; 0 failures, 0 errors, 0 skipped.
- Android: 106/106 passed; 0 failures, 0 errors, 0 skipped.
- Lint: 0 errors, 8 warnings.
- Gate: BUILD SUCCESSFUL in 4m 30s; measured 270.719 seconds.
- APK: 24,491,990 bytes.
- SHA-256: C17551ECD802B3DC961142539F20EBC47840C4C1B725BD7FA5C927EA71BB4496.
- Device: Pixel_7(AVD), Android 14 / API 34, x86_64.
- Screenshot: `G:\mine_project\.worktrees\qr-code-tool\markdown\assets\qr-code-implementation.png`.
- Full result screenshot: `G:\mine_project\.worktrees\qr-code-tool\markdown\assets\qr-code-implementation-result.png`.
- Comparison: `G:\mine_project\.worktrees\qr-code-tool\markdown\assets\qr-code-comparison.png`.

## Limitations

- API 36 image installation is incomplete (`devices.xml` missing), so the highest runnable connected device was API 34.
- No physical camera feed was available; audited injected CameraX frames and lifecycle bindings were used.
