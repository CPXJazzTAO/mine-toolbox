# Task 1 Report: Text Processing Domain

## Changed files

- `app/src/main/java/com/mine/toolbox/feature/text/domain/TextOperation.kt`
- `app/src/main/java/com/mine/toolbox/feature/text/domain/TextProcessor.kt`
- `app/src/main/java/com/mine/toolbox/feature/text/domain/EncodingProcessors.kt`
- `app/src/main/java/com/mine/toolbox/feature/text/domain/HashProcessors.kt`
- `app/src/test/java/com/mine/toolbox/feature/text/domain/EncodingProcessorsTest.kt`
- `app/src/test/java/com/mine/toolbox/feature/text/domain/HashProcessorsTest.kt`

## RED evidence

1. Command:

   ```powershell
   .\gradlew.bat :app:testDebugUnitTest --tests "com.mine.toolbox.feature.text.domain.EncodingProcessorsTest"
   ```

   The first attempt was blocked before compilation because the host did not expose `JAVA_HOME` or `java` on `PATH`. A task-local Temurin 17 runtime and the existing Android SDK were supplied only as environment variables for subsequent commands.

2. Re-run command:

   ```powershell
   $env:JAVA_HOME = 'C:\Users\Administrator\temp\codex-temurin17\jdk'
   $env:ANDROID_HOME = 'C:\Users\Administrator\AppData\Local\Android\Sdk'
   .\gradlew.bat :app:testDebugUnitTest --tests "com.mine.toolbox.feature.text.domain.EncodingProcessorsTest"
   ```

   Result: `BUILD FAILED` during `:app:compileDebugUnitTestKotlin` with the expected unresolved references to `DefaultTextProcessor`, `TextRequest`, `TextOperation`, `TextResult`, and `TextError`.

3. Hash RED command:

   ```powershell
   .\gradlew.bat :app:testDebugUnitTest --tests "com.mine.toolbox.feature.text.domain.HashProcessorsTest"
   ```

   Result: the fixed-vector test compiled and failed as expected because the processor returned the unsupported-operation result before hash dispatch was implemented.

## GREEN evidence

Task-specific command:

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests "com.mine.toolbox.feature.text.domain.*ProcessorsTest"
```

Result: `BUILD SUCCESSFUL` (10 tests: 9 encoding and 1 hash test).

Final unit-test command:

```powershell
.\gradlew.bat :app:testDebugUnitTest
```

Result: `BUILD SUCCESSFUL`; 41 tests, 0 failures, 0 errors, and 0 skipped.

## Implementation commit

`1312a0c4bd51a7a61fc1b974fbe4cf8587d60776` — `feat: add local text encoding and hash processors`

## Self-review

- The shared contract exactly supplies all requested category, operation, request, result, error, and processor types, including stable operation IDs.
- `DefaultTextProcessor` is the only operation dispatcher and maps unexpected exceptions to `TextError.UNKNOWN`.
- Encoding uses UTF-8 for Base64, URL, hexadecimal, and hashing; hexadecimal output is lowercase and decoding validates explicit character pairs.
- HTML replacement ordering is deliberate: escaping encodes ampersands first and unescaping decodes them last.
- Unicode escaping iterates Unicode code points and supports supplementary code points using `\\u{...}`; malformed, surrogate, and out-of-range escapes return `INVALID_UNICODE`.
- `git diff --cached --check` completed without whitespace errors before the implementation commit.

## Concerns

No functional concerns. The workstation lacks a configured Java runtime and Android SDK environment variables; verification used a task-local JDK and the installed SDK without changing project configuration.

## Review-fix follow-up

### Fix changes

- Replaced the Android API 33-only `URLEncoder.encode(String, Charset)` and `URLDecoder.decode(String, Charset)` calls with the API-1-compatible `String` charset-name overloads using `Charsets.UTF_8.name()`. Any impossible `UnsupportedEncodingException` remains contained by the existing `Exception` boundary and is returned as a typed `TextResult.Failure`; malformed URL input still maps through `IllegalArgumentException` to `INVALID_URL`.
- Added fixed UTF-8 vectors for `"你好"` to all four hash algorithms (MD5, SHA-1, SHA-256, and SHA-512).

### RED evidence

The implementation already encoded hashes as UTF-8, so the new behavior test required a controlled mutation to prove it detects a non-UTF-8 regression. After adding the fixed-vector test, `HashProcessors.kt` was temporarily changed to encode with `StandardCharsets.US_ASCII`.

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests "com.mine.toolbox.feature.text.domain.HashProcessorsTest"
```

Result: `BUILD FAILED`; 2 tests completed and 1 failed: `hashes unicode with utf8 bytes` at `HashProcessorsTest.kt:26`. The UTF-8 implementation was then restored before the compatibility fix was committed.

The first vector computation was discarded because a PowerShell-to-Python pipe replaced Chinese characters with `??`. The committed vectors were recomputed in-process with `[System.Text.Encoding]::UTF8.GetBytes('你好')` before the RED run.

### GREEN evidence

All commands below supplied the task-local Temurin 17 `JAVA_HOME` and installed Android SDK `ANDROID_HOME` as environment variables only.

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests "com.mine.toolbox.feature.text.domain.EncodingProcessorsTest"
.\gradlew.bat :app:testDebugUnitTest --tests "com.mine.toolbox.feature.text.domain.HashProcessorsTest"
.\gradlew.bat :app:testDebugUnitTest
```

Results: each command returned `BUILD SUCCESSFUL`. `EncodingProcessorsTest` has 9 tests, `HashProcessorsTest` has 2 tests, and the complete unit-test suite has 42 tests with 0 failures, 0 errors, and 0 skipped.

### Fix commit

`ba4ea59616a7a002c5aa91ef9830c977969483c9` — `fix: support text processors on min sdk`

### Follow-up self-review and concerns

- The changed URL overloads are available from Android API 1, satisfying the app's `minSdk = 26` constraint.
- The fixed Unicode vectors now distinguish UTF-8 from an ASCII fallback and protect all four required hash algorithms.
- No functional concerns remain. The host-JVM test environment cannot itself emulate Android API availability, so compatibility is verified by selecting the documented API-1 overloads in source.
