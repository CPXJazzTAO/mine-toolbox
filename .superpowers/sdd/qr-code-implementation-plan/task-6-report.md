# Task 6 report — registry and shell integration

## Scope delivered

- Replaced the single QR placeholder destination with `QrToolRoute()` while preserving the QR id, title, icon, category, default visibility, order, and the data-driven registry contract.
- Verified the real QR screen from compact and expanded navigation, current-entry rail toggling, 220 ms width animation, collapse-on-switch, back precedence, settings visibility, ordering, and Home fallback when the selected QR tool is hidden.
- Verified disposal by navigating away from QR and observing its screen removal; returning creates a fresh route state while the existing scanner/work disposal contract remains active.
- Activity recreation restores the QR destination and rail expansion but clears QR input and other route-local state.
- Scope was minimally expanded to `QrToolRoute.kt` after the RED recreation test proved that an Activity-scoped lifecycle ViewModel retained QR input across configuration recreation. The default route now owns a destination-scoped `QrToolViewModel` with `remember`; ordinary recomposition and rail animation retain state, while Activity recreation and navigation disposal create a fresh instance. Existing injected ViewModels used by Task 5 tests remain unchanged.
- No feature-specific shell parameters, duplicate entries, sidebar implementations, or animation duration changes were added.

## TDD and verification evidence

- RED against the placeholder: navigation and shell tests failed because `qr-tool-screen` and `qr-input` were absent.
- RED for state ownership: `ActivityScenario.recreate()` retained `temporary secret` with the lifecycle ViewModel.
- GREEN, complete JVM suite: 136 passed, 0 failed, 0 errors, 0 skipped across 18 suites.
- Focused registry and QR JVM regression: 32 passed, 0 failed, 0 errors, 0 skipped (`ToolRegistryTest` 3, `QrProcessorTest` 4, `QrFrameConverterTest` 4, `QrImageExporterTest` 2, `QrToolViewModelTest` 19).
- Pixel_7 API 34 navigation/shell device suite: 21 passed, 0 failed, 0 errors, 0 skipped.
- Pixel_7 API 34 QR device regression: 32 passed, 0 failed, 0 errors, 0 skipped.
- `git diff --check`: passed.

## Mutation evidence

Five deliberate mutations were applied one at a time and restored. All were killed:

1. Restored the QR placeholder — the real-route navigation assertion failed.
2. Added a duplicate QR registry entry — the registry invariant test failed.
3. Preserved expansion when switching destinations — the ViewModel collapse regression failed.
4. Restored an Activity-scoped lifecycle ViewModel — the recreation test exposed retained QR input.
5. Removed the settings-to-Home fallback after hiding the current QR tool — the interleaved visibility regression failed.

## Notes

- Device verification used the configured Pixel_7 API 34 emulator.
- Physical-camera acceptance and final release documentation remain Task 7.
