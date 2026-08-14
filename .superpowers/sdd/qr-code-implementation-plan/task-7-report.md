# Task 7 report

## Result

Final release gate and current highest-available device gate passed after two P2 corrections. No push, merge, or publication was performed.

## Corrections

1. Lint red: `LocalContextGetResourceValueCall` in `QrToolRoute`; changed snackbar text to configuration-aware `stringResource`. Targeted lint then passed.
2. API 34 device red: reverse-landscape test assumed every emulator reports a nonzero left cutout. It now verifies the navigation control against the actual safe-drawing inset (including valid zero-inset devices). Targeted device regression then passed.

## Final evidence

- JVM: 136/136 passed; 0 failures, 0 errors, 0 skipped.
- Android: 102/102 passed; 0 failures, 0 errors, 0 skipped.
- Lint: 0 errors, 8 warnings.
- Gate: BUILD SUCCESSFUL in 4m 29s; measured 269.463 seconds.
- APK: 24,491,946 bytes.
- SHA-256: E0DC83519452D36B032C72F95A2B2E1B2D97902AD19EC008CE64F841089252B4.
- Device: Pixel_7(AVD), Android 14 / API 34, x86_64.
- Screenshot: `G:\mine_project\.worktrees\qr-code-tool\markdown\assets\qr-code-implementation.png`.
- Comparison: `G:\mine_project\.worktrees\qr-code-tool\markdown\assets\qr-code-comparison.png`.

## Limitations

- API 36 image installation is incomplete (`devices.xml` missing), so the highest runnable connected device was API 34.
- No physical camera feed was available; audited injected CameraX frames and lifecycle bindings were used.
