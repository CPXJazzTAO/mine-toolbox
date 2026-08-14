# Task 5 report — permission, scan result, and complete QR route

## Scope delivered

- Added `QrToolRoute` as the owner of the QR ViewModel, camera permission launcher, PNG document launcher, scanner, exporter, clipboard, share, safe link, settings, lifecycle reconciliation, and disposal cancellation.
- Camera permission is requested only after the user presses “开始扫描”. In-memory request history plus the platform rationale signal distinguishes retryable and blocked denial; returning from settings reconciles a newly granted permission on resume.
- Added the memo-style scan result card with copy, strict conditional HTTP(S) opening, continue scanning, and cancel actions.
- Document saving snapshots the current generated result, silently ignores picker cancellation, rejects stale snapshots, and reports typed export failure without logging QR contents.
- Added app-settings intent construction and retained content-only, read-only PNG sharing.
- Fix round 1 replaced helper/screen-only evidence with injectable production `QrToolRoute` dependencies for permission, document picker, stream opening, system launch, clipboard and scanner-stop boundaries.
- All share/open/settings launches now pass through one safe launcher. Expected resolver/security/runtime failures become a user-visible typed action error while generated/scanned results remain intact.
- Save ownership is centralized: stale-before-open does not open, stale-during-open closes exactly once without bytes, and normal/error exports transfer stream ownership to the exporter. The exporter no longer attempts a second close after Kotlin `use` has already closed a failing stream.

## TDD evidence

- RED: the two new instrumentation suites initially failed compilation because the permission classifier, settings intent, scan actions, and result controls did not exist.
- GREEN (Pixel_7 AVD, API 34): 32 device tests passed, 0 failed, 0 errors, 0 skipped:
  - `QrPermissionFlowTest`: 3 production-Route tests
  - `QrSystemActionsTest`: 5 production-Route/system-contract tests
  - `QrGenerateScreenTest`: 11
  - `QrScannerLifecycleTest`: 13
- Focused QR JVM regression: 29 passed, 0 failed, 0 errors, 0 skipped:
  - `QrProcessorTest`: 4
  - `QrFrameConverterTest`: 4
  - `QrImageExporterTest`: 2
  - `QrToolViewModelTest`: 19
- `git diff --check`: passed.
- Production QR sources contain no logging calls or QR payload printing.

## Mutation evidence

The focused device suites were run against six deliberate production-Route mutations. Every mutation was killed by a directly corresponding failure:

1. Eager permission request in Route composition → `production_route_requests_only_after_start_and_classifies_denials` failed.
2. Route permanent-denial classification forced false → the same production permission-flow test failed.
3. Route rendered two active scanner instances → `grant_starts_one_scanner_session_and_settings_resume_reconciles` failed.
4. Route stale-after-open guard removed → `document_cancel_current_and_open_time_stale_paths_use_production_route` found PNG bytes instead of zero.
5. Route scanner-stop callback removed → `disposing_route_cancels_work_and_stops_scanner_probe` failed.
6. Route safe-launch guard bypassed → injected `ActivityNotFoundException`/`SecurityException` escaped the production action tests.

Correct production behavior was restored before the final green run.

## Limitations / follow-up

- Device verification used the configured Pixel_7 API 34 emulator. Camera lifecycle and injected frame behavior are covered, but an emulator cannot provide final evidence for optical scanning with a physical rear camera; that remains a Task 7 physical-device acceptance item.
- Registry/sidebar integration is intentionally excluded and remains Task 6.
