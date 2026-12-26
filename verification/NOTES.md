# Verification notes

## Signed APK

The non-debug release build completed with R8 and Android release lint. A repeat build succeeded with Gradle offline after dependencies were cached. The APK has a valid APK Signature Scheme v3 test signature. Android build tools confirmed 16 KB alignment and no Internet permission. Package checks, APK checksum and the embedded model hash are in package.txt. The extra version 4 signature file is unnecessary for a normal installation. The 13 JVM rule tests passed.

## Android 11 test environment

These are actual screenshots from the debug build, tested on a disposable x86_64 Android 11 emulator without hardware acceleration. They predate final contrast, spacing and persistence adjustments. The release APK was checked separately. These are functional tests, not measurements of midrange phone performance.

1. Opened Today, navigated to Limits and the app picker, and confirmed launchable apps were listed. See screens/day.png and screens/picker.png.
2. Seeded the test app's private settings on the emulator with a 2-minute Clock rule and 116 seconds of existing use. Enabled the accessibility service via the emulator test shell. This bypassed manual permission setup for the automated test. No setup or rules are preloaded in the distributed app.
3. Launched Clock. Stillday covered it at 120,301 ms of recorded time. The accessibility service reported window-state events only and zero content retrieval capabilities. See screens/blocked.png.
4. Tapped Check in, typed a reason and requested one minute. A ticket appeared while the model process started. The model file was extracted successfully. See screens/checkin.png and screens/ticket.png.
5. Dragged the ticket down. The system brought Clock to the foreground. The app recorded one pass, one extra minute and an expiry time. See screens/granted.png.
6. Left Clock open. When the pass expired, the foreground window was Stillday limit again and the stop count rose from one to two. See screens/expiry.png. The pass runs on elapsed time and includes the time taken to reopen the target.

## Native model checks

The desktop test used the same quantized model and C++ generation path. Its three inputs concerned finding school photos, stopping scrolling before bed, and procrastinating on math homework. See desktop-samples.txt for the unedited results. In a separate exploratory test, the small model classified several short intentions incorrectly. The shipped flow asks users to choose their intent and relies on explicit rules for eligibility. Generated coaching text never grants or removes access.

## Still to validate on real phones

- First-run activation on current Android versions, including vendor settings and battery optimizations
- ARM64 inference latency, peak memory and repeated prompt temperature
- Multi-window behavior, screen-off transitions, reboots, midnight and time zone changes
- App store policy review, device accessibility and long-run reliability

## Reproducibility

The source revision in rebuild-native.sh was checked against all 5,345 files in the llama.cpp source archive used for compilation. The two packaged native libraries, two licenses and GGUF model matched their build inputs byte for byte. The source ZIP includes prebuilt libraries and model retrieval scripts.

## Emulator coaching timeout

During a second check-in the app's private model process mapped the GGUF file. At one observation its process RSS was 395,992 KiB. This was a single sample in software emulation and is neither peak memory nor a phone benchmark. Generation did not complete before the 45-second timeout. The app showed its labelled fallback tip and retained a usable ticket. See screens/answer.png. No generated Android response was verified. The emulator used software CPU translation on an x86_64 Android 11 image. A real 8 GB ARM64 device is needed to evaluate the intended experience.
