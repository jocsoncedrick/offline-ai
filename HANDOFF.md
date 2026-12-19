# Hand-over notes for the next Claude session

Read this first if you are continuing this project.

## The person
Richard is not a developer. Explain everything in plain English and give exact
steps. Phone: Samsung S24 Ultra (Android 12+, 8 GB+ RAM). Time zone: Asia/Dubai.

## The rule for working
Build one milestone at a time, then stop so Richard can test. Milestone 1 and most of
Milestone 2 are built. See below for what remains.

## Where things stand
- Milestone 1 builds green on GitHub and the APK is on the Releases page
  (tag `test-build`). It has **never been run on a real phone or with the real
  model**, so expect first-run bugs. Richard has not reported test results yet.
- Open to-dos are GitHub issues #1 (real support email, placeholder in
  `AppConfig.SUPPORT_EMAIL`), #2 (the "Allow mobile data" rule, see below) and
  #3 (the on-device test checklist).
- A GitHub Project board could not be created (needs GraphQL). Milestones 1 to 4
  and the issues are used instead.

## How building works
The cloud sandbox cannot reach Google Maven, so the app cannot be compiled
there. Push to `main` and GitHub Actions (`.github/workflows/build.yml`) runs the
tests, builds the APK and publishes it as `OfflineAI.apk` on the `test-build`
release. Read build errors from the failed run's job log
(`gh api repos/jocsoncedrick/offline-ai/actions/jobs/<id>/logs`).
Notes: AGP 9 has no `testReleaseUnitTest` (use `testDebugUnitTest`). The pure
Kotlin logic (calculator, prompts) can be unit-tested locally with a scratch
Gradle JVM project. Test builds are signed with `keystore/testing.jks`; the
Google Play release needs its own private key.

## Key technical choices
- Engine: `com.google.ai.edge.litertlm:litertlm-android:0.18.1`, the same version
  as Google's AI Edge Gallery. In this version the streaming call is
  `sendMessageAsync` (later versions rename it `sendMessageStream`).
- Build stack mirrors the Gallery: AGP 9.0.1, Kotlin 2.2.21 with
  `-Xskip-metadata-version-check`, Gradle 9.2.1, compileSdk 36, minSdk 31.
- Models (pinned to exact Hugging Face commits, see `model/Models.kt`):
  Gemma 4 E2B (2,588,147,712 bytes, needs 8 GB) and optional Gemma 4 E4B
  (3,659,530,240 bytes, needs 12 GB). Hugging Face reports both as not gated
  (Apache 2.0); this has not been test-downloaded yet.
- GPU first, CPU fallback. If the GPU crashed the app twice, it is skipped.
- The model loads when the app comes to the front and unloads 5 s after it goes
  to the background. Only the last 4 question/answer pairs are sent as context.
- Calculator is exposed to the model as a function-calling tool
  (`llm/CalculatorTool.kt`, `llm/Calculator.kt`).
- Chats are stored as JSON files in app-private storage; Android backup is off.

## Unfinished or unknown
- Richard's original brief was cut off at the end of "DOWNLOAD AND UPDATE
  RULES": `"Allow mobile data" is ...`. Ask him for the rest. Until then:
  Wi-Fi only by default, and the app asks before each mobile-data download.
- Quick-action prompts (`chat/QuickActions.kt`) are untested on the real model.

## Milestone 2 status (built in PRs #4 to #8, CI green, never run on a phone)
Done: profile screen (name, job, usual tone, signature, answer language), thumbs
up/down on answers, "Save as template" plus a Templates list, optional app lock
(fingerprint/face/screen lock via `androidx.biometric`, blocks screenshots while on),
a Rewrite quick action and "Rewrite with Offline AI" in other apps' selection menu.
Not done:
- **"Think harder"**: needs LiteRT-LM's thinking output, which could not be checked
  without a device. `LlmEngine` currently sends `enable_thinking = false`.
- **Translated app interface**: all ~150 labels are hard-coded English. Right-to-left
  text already lays out correctly (`supportsRtl` is on). Needs string resources and
  reviewed translations.

## Milestone 3 status (PR #10, CI green, never run on a phone)
Voice input uses only Android's on-device recognizer (hidden if the phone has none;
no online fallback), tap to start/stop, 30 s cap. Read-aloud uses the phone's
text-to-speech voice. Offline speech packs must be installed on the phone.

## Milestones not built yet (from Richard's brief)
- **4:** weekly check for new models and prompt templates.

Standing rules for every milestone: the app updates only through Google Play and
never downloads executable code; large downloads use WorkManager, Wi-Fi only by
default, resumable, and the old model stays until the new one is verified; never
auto-download large files on mobile data.
