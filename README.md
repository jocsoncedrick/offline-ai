# Off-Grid AI

A private AI assistant for Android that runs on the phone itself. After a one-time model download
it answers with no internet, and chats, photos and files stay on the phone. No account, no ads, no
analytics.

- **Engine:** Google [LiteRT-LM](https://github.com/google-ai-edge/LiteRT-LM) 0.21 running
  Gemma 4 on the phone's graphics chip, or on its processor when that can't start. Gemma 4 E2B is
  about 2.6 GB. On phones with 12 GB of memory or more, the bigger Gemma 4 E4B (about 3.7 GB) is
  offered too.
- **Needs:** Android 12 or newer and 8 GB of memory or more.
- **Built with:** Kotlin and Jetpack Compose. The app is in English and Arabic.

## Install

Download **OfflineAI.apk** from the
[test build release](https://github.com/jocsoncedrick/offline-ai/releases/tag/test-build) and open
it on the phone. **[INSTALL.md](INSTALL.md)** has the steps for people who are not developers.
**OfflineAI-Test.apk** is the same build as a separate app that installs beside it, for trying a new
build first.

## What it can do

- **Chat:** answers appear word by word, with Stop, Continue, Copy, Share, Read aloud and Answer
  again. "Think harder" reasons step by step first.
- **Exact sums:** percentages, VAT, loans, bills, units, dates, times and much more are worked out by
  code on the phone, not by the AI, in English and Arabic.
- **Files and photos:** ask about a photo, a voice note, PDF, Word, Excel, PowerPoint, e-book, email
  or an exported WhatsApp chat. Long files are read in parts.
- **Quick actions and templates:** write an email, reply, fix grammar, rewrite, summarise, translate,
  meeting notes, to-do lists, and your own templates.
- **Your phone:** add an event to the calendar, set a timer or an alarm, or open a place in maps.
  Nothing is saved or sent until you do it.
- **Private:** chat history only on the phone, with search, an app lock, password-protected backups,
  automatic ones to a folder you pick, and chats that delete themselves if you want.

## Privacy and the internet

- The internet is used for the model download, for web search and for the weekly update check. The
  update check is off until you turn it on.
- **Web search** looks up things that change, such as news, weather, prices and match dates
  (Wikipedia, DuckDuckGo, Open-Meteo, ExchangeRate-API, ESPN, and Brave Search with your own key).
  Only a few search words are sent, and it can be switched off in Settings.
- Android's cloud backup is off for this app. Uninstalling it deletes the model and every chat, so
  back up your chats first.

## Download and update rules

- The app never downloads program code, only the AI model's data file.
- Large downloads wait for Wi-Fi. On mobile data the app shows the size and asks first.
- A download carries on after an interruption, and is checked against a fixed SHA-256 before it is
  used. Models in [`updates/manifest.json`](updates/manifest.json) need one too.

## Where things are

| What | Where |
| --- | --- |
| Settings to change (support email, instructions, limits) | `app/src/main/java/com/offlineai/assistant/AppConfig.kt` |
| Quick-action prompts | `app/src/main/java/com/offlineai/assistant/chat/QuickActions.kt` |
| The AI engine | `app/src/main/java/com/offlineai/assistant/llm/LlmEngine.kt` |
| The calculator | `app/src/main/java/com/offlineai/assistant/llm/Calculator.kt`, `WorkedOut.kt` |
| Web search | `app/src/main/java/com/offlineai/assistant/web/` |
| Screens and colours | `app/src/main/java/com/offlineai/assistant/ui/` |
| Builds and tests | `.github/workflows/` |

[HANDOFF.md](HANDOFF.md) has the technical notes and [TESTING.md](TESTING.md) the checks that need a
real phone. The published build is signed with a private key from the repository's secrets, so each
new build installs over the last one. Other builds use Android's debug key.
