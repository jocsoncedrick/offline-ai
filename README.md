# Offline AI

A private AI assistant for Android that runs entirely on the phone. After a
one-time model download it works with no internet, and chats, photos and files
never leave the device. No account, no ads, no analytics.

- **Engine:** Google [LiteRT-LM](https://github.com/google-ai-edge/LiteRT-LM) 0.21
  running Gemma 4 on the phone's GPU (with a CPU fallback). Gemma 4 E2B is about
  2.6 GB; on phones with 12 GB of memory or more, the bigger Gemma 4 E4B (about
  3.7 GB) is offered as well.
- **Needs:** Android 12 or newer and 8 GB of memory or more.
- **Built with:** Kotlin and Jetpack Compose.

## Install

Download **OfflineAI.apk** from the
[test build release](https://github.com/jocsoncedrick/offline-ai/releases/tag/test-build)
and open it on the phone. **[INSTALL.md](INSTALL.md)** has step-by-step instructions
written for people who are not developers.

## What it can do

**Chat**
- Answers appear word by word, with Stop, Copy, Share, Read aloud, Answer again,
  and Edit and retry.
- Clean answers: headings, lists, code in boxes with a copy button, and real tables.
- **Think harder:** the model reasons step by step before it answers. The reasoning
  can be opened under the answer.
- Knows today's date and the time on the phone.
- Attach a photo (camera or gallery) and ask about it, or attach a text or PDF file
  to summarise or rewrite it.
- Voice input with the phone's own on-device speech recognition, and read-aloud.
- A starting screen with Write an email, Summarise, Ask about a photo and Solve a
  maths problem.

**Quick actions and templates**
- Write email (tone and length), Reply, Fix grammar, Summarise, Translate, Rewrite
  and Solve math. Solve math uses a real calculator, so sums are done by code.
- "Rewrite with Offline AI" in other apps' text-selection menu.
- Save any message as a template and reuse it.

**Your information stays yours**
- A profile (name, job, usual tone, email signature, answer language) that emails use.
- Chat history saved only on the phone, grouped by day, with search and delete.
- Optional fingerprint, face or screen lock, which also hides the app from
  screenshots and the recent-apps list.
- Thumbs up or down on answers, and "Report this answer" as an email draft.

**Look and updates**
- Light, dark, or follow the phone, and large-text support.
- An optional weekly check, on Wi-Fi only, for new prompt templates and newer models.
  Nothing downloads until you tap. The list lives in
  [`updates/manifest.json`](updates/manifest.json).

## Privacy

- The internet is used only for the one-time model download from Hugging Face and,
  if you switch it on, the weekly update check. That check reads
  `updates/manifest.json` from this repository and sends nothing about you.
- Chats, photos and files are kept in the app's private storage. Android cloud backup
  is switched off for the app, so they exist only on the phone.
- Uninstalling the app deletes the model and every chat.

## Download and update rules the app follows

- The app never downloads program code, only the AI model data file. The finished
  app is meant to be updated through Google Play.
- Large downloads use Android's WorkManager. By default they run on Wi-Fi only, they
  resume after interruptions, and a new model replaces the old one only after it has
  been fully downloaded and checked.
- On mobile data nothing large downloads by itself. The app shows the size and asks
  first.

## Where things are

| What | Where |
| --- | --- |
| Settings you may want to change (support email, system prompt, limits) | `app/src/main/java/com/offlineai/assistant/AppConfig.kt` |
| The quick-action prompts and the date line | `app/src/main/java/com/offlineai/assistant/chat/QuickActions.kt` |
| The AI engine (LiteRT-LM), thinking and photos | `app/src/main/java/com/offlineai/assistant/llm/LlmEngine.kt` |
| The calculator | `app/src/main/java/com/offlineai/assistant/llm/Calculator.kt` |
| Attachments (photos, text and PDF files) | `app/src/main/java/com/offlineai/assistant/chat/Attachments.kt` |
| Chat history and search | `app/src/main/java/com/offlineai/assistant/chat/ChatRepository.kt`, `ChatSearch.kt` |
| Answer formatting (headings, code, tables) | `app/src/main/java/com/offlineai/assistant/ui/AnswerBlocks.kt`, `AnswerContent.kt` |
| Weekly update check | `app/src/main/java/com/offlineai/assistant/update/` and `updates/manifest.json` |
| Model download | `app/src/main/java/com/offlineai/assistant/download/` |
| Screens | `app/src/main/java/com/offlineai/assistant/ui/` |
| Automatic build | `.github/workflows/build.yml` |

## Notes

- Library versions follow the ones Google's
  [AI Edge Gallery](https://github.com/google-ai-edge/gallery) app builds with, so
  the engine is used in a combination known to work.
- `keystore/testing.jks` signs **test builds only**, so each new test build installs
  over the previous one. Its password is in the build file on purpose. The Google Play
  release must use a separate, private key.
- `SUPPORT_EMAIL` in `AppConfig.kt` is still a placeholder.
