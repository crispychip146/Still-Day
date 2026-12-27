# Stillday Alpha 0.2.0

Stillday is an English-only, offline Android screen-time coach. It targets 64-bit phones running Android 11 or newer. The design target is a midrange device with at least 8 GB RAM. Physical performance is still unmeasured.

## What changed

- This alpha uses app.stillday.alpha so it installs beside 0.1.0. The old test key is unavailable. Android keeps their local histories separate. Pause the original service before enabling this one. Keep the old app if you want its history.
- The local engine reads the embedded GGUF from a file descriptor. It streams the first text and small updates, keeps a loaded model available briefly and sizes its context to each request.
- The monitor stops scheduling when there is no selected foreground app or the screen is off. During active use it normally checks every ten seconds, sooner for deadlines and once a second for visible countdowns. It does not schedule wake-up alarms.
- Check-in tips can be automatic or requested manually. Normal tickets still work if the model cannot reply. AI never decides whether access is allowed.

## Test the phone

Open **Coach → Test this phone**. Leave the phone out of Battery Saver for a baseline run, then tap **Run speed test**. It asks the same English question twice with no personal context. The test does not send results anywhere. New connection and model reused labels identify when the engine was already loaded. Leave Stillday for a moment or wait more than 25 seconds to get a new connection.

First text includes connecting to the service and loading the model. Full reply measures from request to final text. The memory sample is proportional set size for the inference process, measured after generation. It excludes the UI and is not a peak reading. Thread count refers to the native CPU worker setting. Compare runs with the same workload. Each test uses battery, so stop if the phone becomes uncomfortable.

Auto targets three threads. Light targets two and Fast targets four. CPU availability can reduce these numbers. Android Battery Saver and moderate thermal pressure cap new requests at two threads. Severe thermal pressure prevents a new request until the phone cools. The speed test is intended to help choose between settings. It does not directly measure battery drain.

## Try it

1. Open **Coach → Practice a check-in** for a trial ticket. Pick **Specific task**, give a reason and tap **Review my pass**. Drag the ticket down or use its activation button. Practice never grants app access.
2. Choose **Limits → Add app limit**. Pick a low-stakes app, select **2 min**, scroll down and save. For multiple apps, choose one shared budget or the same allowance per app. A package can be in one rule.
3. Open **Limits → Manage** and read the disclosure. If you agree, enable **Stillday Alpha limits** in Android Accessibility. Android may restrict this permission for sideloaded applications. Keep it off if you are unsure. The timer and practice mode work independently.
4. Use the selected app in full screen. When you reach the budget, check in, request one minute and activate the ticket. Keep using the app to check that the cover returns. During quiet hours and focus intervals, regular tickets are unavailable. Emergency access grants five minutes.
5. Use the timer at the bottom right for single or Pomodoro sessions. Completed sessions count on the day completion is recorded. Tap a bar on Insights to read that day’s totals.
6. Pause monitoring from **Limits → Manage**. Revoke access in Android Accessibility to stop the service entirely. To reset, open **Today → About Stillday** and confirm local erasure.

## Build on Linux

Install JDK 17 and the Android SDK with platform 35 and build tools 35.0.0. Set ANDROID_HOME and put its platform-tools on PATH. The Gradle wrapper uses 8.11.1. Android Studio can open this folder.

```bash
./prepare-model.sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The source archive omits the 219,312,832-byte model. The script fetches the exact file from LiquidAI and checks its SHA-256 before moving it into assets. The installable APK already includes it. Gradle also downloads dependencies during the first build. No app networking is required. The supplied release aligns uncompressed assets to 32 bytes before signing. For an unaligned development APK the engine can use buffered reading. Neither path creates a private 219 MB model copy. Leave extra space for the installer and compiled code.

The APK uses a private test key. For continued development use your own key and keep it for future versions. To test a separately signed source build without overwriting the alpha, choose a different applicationId in app/build.gradle. Leave the namespace unchanged for JNI. Removing an installation clears its local history.

For a release build, set ANDROID_HOME and put its build-tools/35.0.0 directory on PATH. Supply your own keystore for the last step. The app also runs from ordinary debug builds.

```bash
./gradlew :app:assembleRelease
zipalign -f -P 16 32 app/build/outputs/apk/release/app-release-unsigned.apk aligned.apk
apksigner sign --alignment-preserved true --ks /path/to/your.keystore --out Stillday.apk aligned.apk
apksigner verify --verbose Stillday.apk
zipalign -c -P 16 32 Stillday.apk
```

## Project map

| File under app/src/main/java/app/stillday | Purpose |
| --- | --- |
| Rules.kt | Pure time, schedule, pooling, focus and pass rules |
| Store.kt | Local settings, 31 days of aggregates, timers and app filtering |
| Watch.kt | Accessibility window changes, foreground timing and limit screen |
| MindService.kt | Private inference process, prompt, model verification and IPC |
| MainActivity.kt | Navigation, Today, Insights and focus |
| Limits.kt | Disclosure, app picker, schedules and editing |
| Engine.kt | Local speed test and power controls |
| Coach.kt | Coaching, practice, timed tickets, data reset and licenses |
| Design.kt | Compose theme, controls, icons and original drawn landscape |

## Model and native runtime

- [LiquidAI LFM2.5-350M-GGUF](https://huggingface.co/LiquidAI/LFM2.5-350M-GGUF) using the QAD Q4_0 file. Check the bundled LFM Open License, particularly section 5, before commercial distribution.
- [llama.cpp](https://github.com/ggml-org/llama.cpp/tree/0376b39f91ade6d482b3a863771cb18114c6fa9e) runs on CPU with a context rounded to 256-token increments, up to 2,048 tokens. Short tips have a 32-token cap. Chat has a 64-token cap. Both licenses are in app/src/main/assets. The client releases the separate model process after 25 seconds idle, on cancellation or when the activity stops. Only the loaded weights are reused. A new inference context is made for every prompt.
- Prebuilt native libraries cover arm64-v8a and x86_64. To rebuild, install CMake, Ninja and Android NDK r28c on Linux x86_64, set NDK to its absolute path and run ./rebuild-native.sh. The JNI adapter is in native/bridge.cpp. The previous experimental classifier was removed.
- The AI receives only a typed prompt, the chosen style and saved goal, plus the last exchange in chat or the current app name and reason at check-in. It cannot invoke actions. Advice is optional. Chat history does not survive leaving the chat or activity recreation.

## Alpha limitations

- App detection follows window-change events. Overlays, split screen, notification shade, unusual launchers, OEM background restrictions or service restarts can interrupt timing. This is a voluntary aid. Keep essential apps out of your rules. No kiosk enforcement or uninstall protection is included.
- The active day's totals begin when tracking starts. They do not import historical screen time. Usage checkpoints are batched up to 10 seconds. A process kill can lose pending seconds. Day changes follow local time. Passes count down even when the target is closed. Emergency and extra minutes are per app, including in shared groups.
- Focus timers are silent and restore from timestamps. Pausing releases the focus restriction. A finished session is recorded when the activity or monitoring service next updates. The streak only counts completed sessions within retained history.
- Temporary check-ins depend on Android being able to launch the chosen app. You may need to reopen it manually. Model output can be inaccurate or cut short. No model speed or temperature benchmark has been established on real ARM hardware.
- Before public release, test the permission flow across phone manufacturers, performance, memory pressure, battery drain, accessibility, account-free data removal and distribution requirements. Social features, cross-device sync and timetable import are outside this first build.

## Verify an APK against this source

From the project root, run `python3 verification/check-release.py /path/to/Stillday-0.2.0.apk`. This checks the model checksum, its alignment and both native libraries. Verify the APK signature separately with apksigner. See verification/NOTES.md for measured results, phone checks and limitations. The verification-0.1.0 folder contains earlier test records.
