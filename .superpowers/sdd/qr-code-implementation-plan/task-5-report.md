# Task 5 report — permission, scan result, and complete QR route

## Scope delivered

- Added `QrToolRoute` as the owner of the QR ViewModel, camera permission launcher, PNG document launcher, scanner, exporter, clipboard, share, safe link, settings, lifecycle reconciliation, and disposal cancellation.
- Camera permission is requested only after the user presses “开始扫描”. In-memory request history plus the platform rationale signal distinguishes retryable and blocked denial; returning from settings reconciles a newly granted permission on resume.
- Added the memo-style scan result card with copy, strict conditional HTTP(S) opening, continue scanning, and cancel actions.
- Document saving snapshots the current generated result, silently ignores picker cancellation, rejects stale snapshots, and reports typed export failure without logging QR contents.
- Added app-settings intent construction and retained content-only, read-only PNG sharing.

## TDD evidence

- RED: the two new instrumentation suites initially failed compilation because the permission classifier, settings intent, scan actions, and result controls did not exist.
- GREEN (Pixel_7 AVD, API 34): 31 device tests passed, 0 failed, 0 errors, 0 skipped:
  - `QrPermissionFlowTest`: 4
  - `QrSystemActionsTest`: 3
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

The focused device suites were run against five deliberate mutations. Every mutation was killed by a directly corresponding failure:

1. Eager permission/start action on scan-tab composition → `scan_tab_does_not_request_until_start` failed.
2. Permanent-denial classifier forced false → `denial_classifier_requires_a_prior_request_and_no_rationale` failed.
3. Open-link action forced visible for all text → `result_only_exposes_open_for_strict_http_links` failed.
4. Stale document snapshot forced writable → `clipboard_share_png_and_stale_document_are_auditable` failed.
5. Route disposal cancellation removed → `disposing_route_cancels_in_flight_work` timed out as expected.

Correct production behavior was restored before the final green run.

## Limitations / follow-up

- Device verification used the configured Pixel_7 API 34 emulator. Camera lifecycle and injected frame behavior are covered, but an emulator cannot provide final evidence for optical scanning with a physical rear camera; that remains a Task 7 physical-device acceptance item.
- Registry/sidebar integration is intentionally excluded and remains Task 6.
