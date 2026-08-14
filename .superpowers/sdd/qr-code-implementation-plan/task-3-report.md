# Task 3 report — QR generation UI, PNG export, and system actions

## Scope delivered

- Added the state-driven QR generation screen with generate/scan tabs, Unicode code-point counter, inline errors, local-only copy, save, and share actions.
- Added a fixed 1024×1024 opaque black-on-white PNG encoder whose output is independently decoded in the JVM test.
- Added clipboard and intent boundaries for CreateDocument, image sharing, and validated HTTP/HTTPS viewing.
- Added a non-exported FileProvider exposing only `cache/qr-share/`.
- Kept CameraX, route wiring, and registry/sidebar integration out of this task.

## TDD evidence

1. Exporter RED: `QrImageExporterTest` failed to compile because `QrImageExporter`, `QrExportResult`, and `QrExportError` did not exist.
2. Exporter GREEN: both exporter tests passed after the minimal PNG/export implementation.
3. UI/system RED: `QrGenerateScreenTest` failed to compile because `QrToolScreen`, `QrToolAction`, and `QrSystemActions` did not exist.
4. UI/system GREEN: the first device execution exposed two test-harness issues (an assertion before Compose became idle and repeated `setContent`); after correcting the tests, all device cases passed.

## Verification

- Focused QR JVM regression: **25 tests, 0 failures, 0 errors** (`*Qr*`).
- Exporter verification included in the focused regression: **2 tests**, covering decodable PNG properties and typed write failure with stream closure.
- Exact connected `QrGenerateScreenTest` on `Pixel_7(AVD) - API 34` after fix round 4: **11 tests, 0 failures, 0 errors**.
- Device coverage includes 390×844, 844×390, controlled IME inset, 200% font scale, selectable tabs, 48dp targets, visible counter/error, stale-export disabling, and intent inspection without launching external apps.
- `git diff --check`: passed (only Git's existing line-ending conversion notices were printed).

## Remaining concerns

- This task validates the generated PNG by an independent image decoder plus the production QR decoder on the JVM. End-to-end writing to a user-selected document URI is intentionally deferred to Task 5 route wiring.
- Camera scanning is intentionally absent until Task 4.

## Fix round 1

- Added an explicit stale-result message, “内容已修改，请重新生成”, while keeping copy/save/share disabled.
- Added the focusable “二维码预览” result heading, post-generation explanation, and a `LaunchedEffect` focus handoff when a new generated source appears.
- Made result actions responsive: three equal-width actions share one row at 520dp or wider; narrow layouts stack without clipping. Device tests now verify every action is visible/reachable and at least 48dp in both orientations.
- Restricted sharing to `content://` URIs; device tests prove `file://` and `https://` are rejected and the accepted intent retains PNG MIME and read grant.
- Added controlled safe-area coverage and a real software-keyboard test in addition to the deterministic injected-IME test.
- PNG encoding remains a platform-independent, opaque RGB PNG stream so the required JVM test can inspect and decode it without Android runtime stubs. Android `BitmapFactory` device evidence explicitly verifies the resulting 1024×1024 bitmap is decoded as `Bitmap.Config.ARGB_8888`.

## Fix round 2

- Split width geometry verification into independent 390×844 and 844×390 device cases to avoid recomposition timing ambiguity.
- The narrow test scrolls the action region into composition, reads copy/save/share semantic bounds, proves their center Y values increase in order, then proves every action remains displayed/reachable and at least 48dp.
- The wide test reads the same three semantic bounds and proves their center Y values match within 1px before checking reachability and size.
- Mutation evidence: temporarily forcing the narrow layout into a row made `narrow_portrait_stacks_actions_in_order_and_keeps_them_reachable` fail with equal Y bounds. Temporarily forcing the wide layout into a column made `wide_landscape_places_all_actions_on_the_same_row_and_keeps_them_reachable` fail. The production 520dp breakpoint was restored before final verification.
- The real-IME test now focuses the editable node and polls device `dumpsys input_method` until `mIsInputViewShown=true`; only then does it assert the result action is scrollable and displayed. `performTextInput` is no longer used as IME evidence. The deterministic injected-inset test remains.

## Fix round 3

- The IME test now saves the exact `show_ime_with_hard_keyboard` value, including the `null`/missing case, and restores it in a nested `finally` even if setup, focus, or assertions fail.
- Setup and cleanup actively clear Compose focus, request a platform IME hide, use BACK only as a fallback, and wait for the authoritative InputMethodManagerService `mInputShown=false` state.
- `mIsInputViewShown` was deliberately replaced because API 34 can leave that IME-process view flag true while InputMethodManagerService reports `mInputShown=false`; it did not reliably describe whether the keyboard was serving the current app window. The same `mInputShown` field must transition false→true after focusing `qr-input`.
- While shown, the test proves `dumpsys window` current focus belongs to `com.mine.toolbox` and current `input_method` focused/target evidence also names `com.mine.toolbox`, preventing stale Launcher or prior-window evidence from passing.
- Negative isolation mutation: replacing the expected package with `com.example.not.the.target` made the test fail specifically at “Focused window must belong to the app under test”; the real target package was restored before final verification.
- Final external checks around the full suite showed `show_ime_with_hard_keyboard` was `1` before and `1` after, with `mInputShown=false` after cleanup. Final counts remained **25 JVM tests** and **9 device tests**, all passing.

## Fix round 4

- Replaced the historical-line `any()` target check with a current-window correlation parser: it reads the authoritative `mCurFocusedWindow` binder, then resolves only `targetWin` entries with that exact binder and uses the latest matching package. Window focus remains independently bound to `dumpsys window` `mCurrentFocus`.
- Dedicated mutation changed only the IME-target expected package while preserving the real window-focus expectation. The test failed specifically with `Current IME target must belong to the app under test`, expected fake package versus actual `com.mine.toolbox`, proving the target assertion itself is effective.
- Replaced swallowed cleanup with `runBodyWithGuaranteedCleanup`: the body exception remains primary, cleanup exceptions are attached as suppressed, and a cleanup-only exception fails the test.
- Added a deliberate body-failure device test that changes the keyboard setting, throws, then externally proves the exact setting was restored and `mInputShown=false`. A separate helper test proves simultaneous body/cleanup failures retain the body error and one suppressed cleanup error.
- Final external isolation check: setting `1` before and `1` after the full suite; `mInputShown=false` both before and after. Final result: **25 JVM tests** and **11 device tests**, 0 failures/errors.
