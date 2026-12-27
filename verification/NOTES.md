# Stillday Alpha 0.2.0 verification

## Build and package

The release build, R8 optimization and release lint succeeded with Gradle 8.11.1, AGP 8.9.2, Kotlin 2.1.10, JDK 17 and Android SDK 35. The 13 existing tests and seven new tests passed. The XML files contain individual results. The package has a test signature, 16 KB native-library page alignment, a 32-byte aligned model and no Internet permission. See package.txt for hashes and package details.

The final release was aligned before signing with alignment preservation enabled. Its model asset matched the original SHA-256, and the packaged arm64-v8a and x86_64 libraries matched the two builds in app/src/main/jniLibs. The GGUF is uncompressed. A clean install no longer extracts the 219,312,832-byte model into private storage. Android itself may still use additional space for installation and optimization.

## Power and scheduling

The scheduler tests advance simulated time to the next deadline. A two-minute budget and one-minute pass each expire at the expected instant. A continuous three-minute test requires 18 scheduled checks instead of 180 one-second checks. This is a timer simulation. Real windows, clock boundaries, focus or hold countdowns and the Android scheduler may change this count. It does not establish a percentage of battery saved. No actual phone or power monitor was connected.

## Local AI

A desktop JNI harness compiled the same generation code for Linux x86_64, passed in the signed APK file descriptor and asset offset, and counted native callbacks. Both runs completed with five progressive callbacks. The recorded stats in jni.txt are input token count, output token count, model load milliseconds, first token milliseconds, total generation milliseconds and mapped flag. They exclude Android UI and IPC. Model data was memory mapped in both calls. The second call reused the weights.

The separate desktop.txt comparison uses four launches per version in alternating order with the same representative prompt. The number following the version is total wall time in milliseconds. The native program reads a standalone file in these runs. Median cold times were about 516 ms for the old code and 505 ms for this version. This small difference is within the observed variation. These runs do not establish faster cold inference on a phone.

On the software-only Android 11 x86_64 emulator the separate native command-line benchmark was stopped after 279 seconds without a completed reply. Android System UI was also reporting unresponsive processes. The Android benchmark cannot establish phone speed. Stillday retains a 45-second initial text timeout, a separate 30-second completion window after first text and optional check-in tips. Model quality varies. Verify native performance on the target ARM phone with Coach → Test this phone.

## Manual checks for a physical device

1. Pause the old Stillday monitoring service. Install this alpha, open Coach and select Test this phone. Keep the app in the foreground. Record first text, full reply time and sampled memory from both runs. Try Light and Auto under similar conditions.
2. In Practice, verify that the ticket can be activated while text is arriving. Disable automatic tips and ensure the ticket appears without a model request. Request a tip manually.
3. Apply a two-minute limit to a nonessential app and enable Stillday Alpha limits after reading the disclosure. Use that app continuously until the cover appears. Activate a one-minute ticket. Verify expiry and the emergency exit.
4. Try screen off and unlock, a quiet period and a Pomodoro break. Compare Android battery statistics over several similar days. Do not run both monitoring services together.
5. The earlier verification-0.1.0 folder is historical evidence from the original test build. Its screenshots and results should not be treated as test coverage for this release.

## Release install

Android 11 x86_64 accepted the exact signed release APK. The cold-start activity reported success. The dashboard rendered with the setup action and status icons visible. Navigation to Coach loaded the new performance controls. Screenshots are direct emulator captures.

The installed release opened Coach → Test this phone. I selected Light and started the benchmark. The service launched, the screen showed progress and the first run reached the 45-second limit without returning text. The model process closed and the app exposed Run again. The second run did not start. See running.png and tested.png. The initial timeout remains unresolved on this emulator. No end-to-end inference success, thermal data or battery measurement on ARM is claimed.
