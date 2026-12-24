# Off-Grid AI

A simple, private AI assistant for Android. It runs fully on the phone: after a
one-time model download it needs no internet, and chats never leave the device. When the phone is online it can look up news, weather, exchange rates and facts (Wikipedia, DuckDuckGo, Open-Meteo, ExchangeRate-API, ESPN for sports schedules, plus Brave Search for ordinary web pages if you paste your own key in Settings); only a few search words are sent, and you can switch this off in Settings.

- **Engine:** Google [LiteRT-LM](https://github.com/google-ai-edge/LiteRT-LM) running
  Gemma 4 E2B (about 2.6 GB). On phones with 12 GB of memory or more, the bigger
  Gemma 4 E4B (about 3.7 GB) is offered as an optional download.
- **Needs:** Android 12 or newer and 8 GB of memory or more.
- **Built with:** Kotlin and Jetpack Compose.

## How to install it

See **[INSTALL.md](INSTALL.md)** for step-by-step instructions written for people
who are not developers.

## What is in Milestone 1

1. First-run setup: explains the one-time download, shows its size, checks free
   storage, shows progress, can pause and resume, and checks the file afterwards.
2. Chat with answers that appear word by word, plus Stop, Copy, Share, Answer
   again, and Edit and retry.
3. Quick actions: Write email (tone and length), Reply, Fix grammar, Summarise,
   Translate, Solve math.
4. A calculator the AI must use for arithmetic, so sums are done by code.
5. Chat history saved only on the phone, with delete, and a "start new chat"
   suggestion after long chats.
6. "Report this answer" on every answer. It opens an email draft to the address
   in `AppConfig.SUPPORT_EMAIL`.
7. A notice that AI answers can be wrong, and clear messages for low storage,
   failed downloads and low memory.
8. Dark mode and large-text support.

Not built yet: Milestone 2 (profile, templates, text-selection menu, lock, languages),
Milestone 3 (voice) and Milestone 4 (weekly update checks).

## Download and update rules the app follows

- The app itself is only ever updated through Google Play. It never downloads
  program code, only the AI model data file.
- Large downloads use Android's WorkManager. By default they run on Wi-Fi
  (unmetered) only, they resume after interruptions, and a new model only replaces
  the old one after it has been fully downloaded and checked.
- On mobile data nothing large downloads by itself. The app shows the size and
  asks first.

## Where things are

| What | Where |
| --- | --- |
| Settings you may want to change (support email, system prompt, limits) | `app/src/main/java/com/offlineai/assistant/AppConfig.kt` |
| The quick-action prompts | `app/src/main/java/com/offlineai/assistant/chat/QuickActions.kt` |
| The AI engine (LiteRT-LM) | `app/src/main/java/com/offlineai/assistant/llm/LlmEngine.kt` |
| The calculator | `app/src/main/java/com/offlineai/assistant/llm/Calculator.kt` |
| Model download | `app/src/main/java/com/offlineai/assistant/download/` |
| Screens | `app/src/main/java/com/offlineai/assistant/ui/` |
| Automatic build | `.github/workflows/build.yml` |

## Notes

- Library versions mirror the ones used by Google's
  [AI Edge Gallery](https://github.com/google-ai-edge/gallery) app
  (LiteRT-LM 0.18.1), so the engine is used in a combination known to work.
- The published build is signed with a private key kept in the repository's secrets
  (`SIGNING_KEYSTORE_BASE64`, `SIGNING_PASSWORD`), so each new build installs over
  the previous one. Other builds use Android's debug key.
