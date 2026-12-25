# Hand-over notes for the next Claude session

Read this first if you are continuing this project.

## The owner
Not a developer. Explain everything in plain English and give exact steps.

## Where things stand
- The test build is on the Releases page (tag `test-build`) and is rebuilt from every merge
  to `main`. It was first run on the Samsung S24 Ultra with the real model on 19 Dec 2026 (see
  "First phone test" below); everything built since then has been tested only on virtual phones
  and in desktop tests. TESTING.md lists what still needs the real phone.
- Open to-dos are GitHub issues #1 (real support email, placeholder in
  `AppConfig.SUPPORT_EMAIL`) and #3 (the on-device test checklist). #2 (mobile data) was
  settled on 22 Dec: on mobile data the app asks before each big download.
- A GitHub Project board could not be created (needs GraphQL). Milestones 1 to 4
  and the issues are used instead.

## How building works
The cloud sandbox cannot reach Google Maven, so the app cannot be compiled
there. Push to `main` and GitHub Actions (`.github/workflows/build.yml`) runs the
tests, builds the APK and publishes it as `OfflineAI.apk` on the `test-build`
release. The same build is also published as `OfflineAI-Test.apk`: build type `sideBySide`, id
`com.offlineai.assistant.beside`, name "Off-Grid AI Test", brown icon (`app/src/sideBySide`). It
installs beside the real app, so new builds can be tried on the owner's phone without touching their
chats. A new launcher shortcut needs adding to both `shortcuts.xml` files. `tools/check-test-copy.sh`
runs in every build, and the Android 14 phone test installs and opens both.
Read build errors from the failed run's job log
(`gh api repos/jocsoncedrick/offline-ai/actions/jobs/<id>/logs`).
Notes: AGP 9 has no `testReleaseUnitTest` (use `testDebugUnitTest`). The pure
Kotlin logic (calculator, prompts) can be unit-tested locally with a scratch
Gradle JVM project. The "Phone test" workflow (`device-test.yml`) runs the app on virtual
phones with Android 12 (the oldest supported) and Android 14 on every merge to `main`; start it
on a branch with `gh api -X POST repos/jocsoncedrick/offline-ai/actions/workflows/device-test.yml/dispatches -f ref=BRANCH`.
Java's `readNBytes`, `readAllBytes` and `transferTo` are missing on Android 12: use
`readUpTo` (Streams.kt); `StreamsTest` fails the build if they come back.
The published build is signed with a private key from the secrets `SIGNING_KEYSTORE_BASE64` and
`SIGNING_PASSWORD` (alias `release`); never commit a key. The old `keystore/testing.jks` was public
and was retired on 24 Dec 2026. Other builds use the debug key and can't be installed over it.

## Key technical choices
- Engine: `com.google.ai.edge.litertlm:litertlm-android:0.21.0` (was 0.18.1, the AI Edge
  Gallery's version, until PR #21). The streaming call is still `sendMessageAsync`.
- Build stack mirrors the Gallery: AGP 9.0.1, Kotlin 2.2.21 with
  `-Xskip-metadata-version-check`, Gradle 9.2.1, compileSdk 36, minSdk 31.
- Models (pinned to exact Hugging Face commits, see `model/Models.kt`):
  Gemma 4 E2B (2,588,147,712 bytes, needs 8 GB) and optional Gemma 4 E4B
  (3,659,530,240 bytes, needs 12 GB). Hugging Face reports both as not gated
  (Apache 2.0); this has not been test-downloaded yet.
- GPU first, CPU fallback. If the GPU crashed the app twice, it is skipped.
- Full precision on the GPU (`llm/FullPrecision.kt`). The engine's own choice there is half
  precision (FP16), and Gemma 4 then drops, repeats or swaps digits. Seen on the S24 Ultra with E4B on
  25 Dec 2026 (8.467 km for 8.047, 80000 for 8500). The same mistakes came back on a cloud Mac's
  graphics chip with the app's own prompts and engine version (see "Real AI test and precision check"):
  with E4B 85 of 258 figures were right at FP16 and 254 at FP32, with E2B 158 of 774 and 756. Every miss
  at FP32 was the Arabic miles question. It starts below 2,000 tokens: "Repeat this number exactly:
  1122334455" was wrong every time at about 1,855, most of which is the instructions and the
  calculator's description.
  The app asks for FP32 first and goes back to FP16 if the chip can't start or can't write its first
  answer; that is remembered per model until the app is updated. The engine's speed-up files don't say
  which precision they are for, so FP32 has its own folder, `models/full-precision`.
  The cost on that Mac: about 0.45 GB more memory with either model, and short answers took about 15 s
  instead of 9 with E4B, and about 2 s longer with E2B.
  **Not yet tried on a phone's own graphics chip**, since virtual phones have none. To check on the S24:
  logcat tag `OfflineAiEngine` says `full precision true`, then ask sums with Think harder on and off,
  and compare speed and memory with the older build. Background:
  https://flutteredge.ai/docs/troubleshooting ("Wrong numbers on GPU") and LiteRT-LM issues 3012 (same
  chip and model), 4001 and 4825 (a chip where FP32 fails on the first answer).
- The model loads when the app comes to the front and unloads 60 s after it goes
  to the background (sooner if Android asks for memory back). Only the last 4 question/answer pairs are sent as context.
- Calculator is exposed to the model as a function-calling tool
  (`llm/CalculatorTool.kt`, `llm/Calculator.kt`).
- Chats are stored as JSON files in app-private storage; Android backup is off.

## Unfinished or unknown
- Mobile data (issue #2) is settled: the app asks before each big download on mobile data
  and shows its size. It never starts one there by itself.
- Quick-action prompts (`chat/QuickActions.kt`) were checked on Gemma 4 E2B through llama.cpp
  (see "Prompt check"), not yet on the phone's LiteRT model.

## Milestone 2 status (built in PRs #4 to #8, CI green, never run on a phone)
Done: profile screen (name, job, usual tone, signature, answer language), thumbs
up/down on answers, "Save as template" plus a Templates list, optional app lock
(fingerprint/face/screen lock via `androidx.biometric`, blocks screenshots while on),
a Rewrite quick action and "Rewrite with Offline AI" in other apps' selection menu.
Not done:
- **"Think harder"**: built later, see "Think harder and today's date" below.
- **Translated app interface**: all ~150 labels are hard-coded English. Right-to-left
  text already lays out correctly (`supportsRtl` is on). Needs string resources and
  reviewed translations.

## Milestone 3 status (PR #10, CI green, never run on a phone)
Voice input uses only Android's on-device recognizer (hidden if the phone has none;
no online fallback), tap to start/stop, 30 s cap. Read-aloud uses the phone's
text-to-speech voice. Offline speech packs must be installed on the phone.

## First phone test (Samsung S24 Ultra, 19 Dec 2026, over adb)
Done and seen working: model downloads without login and passes the check, chat answers,
calculator, Airplane mode. Bugs found and fixed: Download button crashed (old
`androidx.fragment` pulled in by biometric, PR #12), answers showed raw LaTeX (PR #13).
Still untested on the phone: Stop, each quick action, history/delete, Report, large text,
GPU vs CPU, voice, app lock, and everything below.

## Milestone 4 and extras (built after the phone test, CI green, not yet run on the phone)
- **Themes (PR #14):** Light / Dark / Follow phone in Settings and profile. Fixed colour scheme
  (no more wallpaper colours).
- **Attachments (PR #15):** attach menu next to the message box: Take a photo (system camera via
  FileProvider, no camera permission), Choose a photo, Attach a text file. Photos are resized to
  1024 px and passed to Gemma 4 as `Content.ImageBytes` (one per message; `EngineConfig` now has
  `visionBackend` and `maxNumImages = 1`, untested on device and may need tuning if loading
  fails). Text files (max 12,000 characters) are put in front of the question. PDF/Word are
  refused with a clear message. Files live in `filesDir/attachments` and are deleted with the chat.
- **Weekly updates (PR #16):** opt-in switch in the Model screen. `UpdateWorker` reads
  `updates/manifest.json` from this repo's `main` branch (see `AppConfig.UPDATE_URL`) weekly on
  Wi-Fi. `UpdateManifest` strictly validates it. Templates are offered (Add / Not now); newer
  models appear with the normal Wi-Fi-first download. To publish a template or model, edit
  `updates/manifest.json` and merge to `main`. Model entries need id, displayName, repo, a
  40-character commit, fileName ending `.litertlm`, sizeBytes, minRamGb and the file's sha256
  (64 hex characters); an entry without it is ignored.

## Think harder and today's date
- A "Think harder" chip starts the quick-action row. When on (saved in prefs `chat_options`),
  `LlmEngine.generate` sends `enable_thinking = true` and allows 2,048 output tokens
  (`MAX_ANSWER_TOKENS_THINKING`). Gemma 4's reasoning arrives in `Message.channels["thought"]`,
  is shown live while it is written, and is saved in `ChatMessage.thought`, folded under
  "Show reasoning". It is never sent back to the model as history.
- The system prompt now ends with today's date and the phone's time (`Prompts.dateLine`).

## Built on 20 Dec 2026 (PRs #21 to #28, CI green, not yet run on the phone)
- **Engine 0.21.0 (PR #21):** LiteRT-LM upgraded from 0.18.1. The calls the app uses did not
  change (`sendMessageAsync` still works). Fixes a Stop deadlock and lowers GPU memory use.
- **Answer rendering and chat search (PR #23, merged through `test-all`):** answers are parsed
  into blocks by `AnswerFormat.parse` and drawn by `AnswerContent` (headings, code blocks with
  Copy, tables, italics). Copy, Share and Read aloud use `AnswerFormat.plain`. The history drawer
  has "Search chats" (`ChatSearch`) and Today / Yesterday / older groups.
- **Welcome screen and design (PRs #24, #26):** greeting by name, starting pills, model name in
  the top bar, "sage and stone" colours, answers without bubbles, a + sheet for attachments,
  Think harder, quick actions and templates. Less-used answer actions live in a ⋯ menu.
- **Web search (PR #27, `web/`):** searches by itself for questions that go out of date, or for
  every message when the globe button is on. Sources: Wikipedia, DuckDuckGo instant answers,
  Open-Meteo (weather), ExchangeRate-API (currencies), ESPN's public site data for team
  schedules and results (`Sports.kt`; team lists kept in memory for a week). A full web
  search plugs in through `SearchProvider` (`SearchProvider.kt`); Brave Search is the one
  provider so far and runs only when the person pastes their own key in Settings (kept
  encrypted with the Android keystore by `SecretStore`). Without a key, a question that none
  of the free sources cover gets encyclopedia results only. Wi-Fi first, mobile data by default with a
  switch to ask first. Only the search words leave the phone; sources are listed under answers.
- **Long files and spreadsheets (PR #28):** text files and PDFs up to about 120,000 characters,
  read in up to 10 parts with notes when they don't fit (`LongText`). Answer tables can be saved
  as Excel or CSV from the ⋯ menu (`SpreadsheetExport`, formula-like text kept as text).

## Built on 20 Dec 2026, afternoon (PRs #29 to #59, CI green, not yet run on the phone)
Screenshot tests (`ScreenshotTest`, Robolectric and Roborazzi) draw the main screens on every
CI run; the pictures are printed in the build log between SCREENSHOTS-BEGIN and SCREENSHOTS-END.
`TESTING.md` is the checklist for the next phone test.
- **Privacy:** "Hide from screenshots" switch (FLAG_SECURE, `AppLock.hideScreens`) (#29).
- **Chats and history:** share a whole chat as text (`ChatExport`, #30), rename (`ChatTitles`,
  #32), pin to top (#35), back up and restore all chats as a zip (`ChatBackup`, #34), save a chat
  as PDF (`ChatPdf`, #45), unsent text kept as a draft (`DraftStore`, #43), jump-to-newest button
  (#50), day headings in chats that run over several days (`ChatDays`, #51), search results open
  at the matching message (`ChatMatch.messageId`, #52), Continue under a stopped answer (#53),
  chats not opened for 7, 30 or 90 days deleted by choice, pinned chats kept (`ChatRetention`, #59).
- **Files and sharing:** Word .docx files (`WordText`, #33); "Ask Offline AI" in Android's share
  sheet for text, photos, PDFs and Word files (`SharedText`, #39); home-screen shortcuts for New
  chat and Ask by voice (`res/xml/shortcuts.xml`, #46). Long pasted text is read in parts like a
  long file (`LongText.PASTED_NAME`, #56).
- **Voice:** read answers to spoken questions aloud (#38), hands-free conversation that listens
  again after the answer is read (#44), reading speed (`SpeechSpeed`, #47). Answers are read in
  their own script's language when the phone has that voice (`SpeechLanguage`, #57), and the
  language for the microphone can be chosen (`ListenLanguages`, #58).
- **Settings:** text size in chats (`TextSize`, #36), answer length (#40), "Anything else the AI
  should know" notes (#41), how the AI talks: Everyday, Teacher, Coach or Expert
  (`Profile.style`, #49).
- **Quick actions:** "Explain simply" (#54).
- **Sample pictures:** `ScreenshotTest` also draws a chat over two days with a stopped answer (#55).

## Built on 20 Dec 2026, evening (PRs #60 to #129, CI green, not yet run on the phone)
The sample pictures are now printed in the build log in lines of 60,000 characters (#97): one
long line got cut by the log. To get them: save the job log
(`gh api repos/jocsoncedrick/offline-ai/actions/jobs/<id>/logs > log.txt`), keep the lines
between the two markers, drop the timestamp at the start of each line, join them, `base64 -d`
into a .tgz and unpack it. The cloud sandbox cannot download the `screenshots` artifact.
- **Quick actions:** Make a to-do list (#60), Meeting notes (#82). Rewrite has Clearer, Shorter,
  More formal and Friendlier (#70); Summarise has Key points, Two sentences and Detailed (#71);
  the last language, summary kind and rewrite style are remembered (`QuickActions`, #73).
  Fix grammar can list what it changed (#86). One-tap follow-ups under the newest answer:
  Shorter, Simpler, More detail (`FollowUps`, #85), and Translate to the last language picked,
  or to English when the answer is mostly Arabic (`TranslateFollowUp`, #107).
- **Templates and backup:** save the message box as a template (#64); templates go into the
  chat backup (#61).
- **Chats:** room used by saved chats shown in settings (`ChatStorage`, #65); automatic titles
  read better (`ChatTitles`, #72); the last chat is offered on the welcome screen (#69); full
  dates in shared and PDF chats that run over several days (#68); a chat can be saved as a Word
  .docx from its menu (`ChatWord`, #109).
- **Search:** every word in any order (#67), accents and Arabic vowel marks ignored (#75),
  common Arabic spelling variants and Arabic-Indic digits matched (#80), names of attached
  files found (#98).
- **Calculator (`Calculator`, `Units`, `Dates`):** Arabic-Indic and Persian digits (#77), units
  of length, weight, volume, temperature and speed (`Units`, #81), areas and file sizes (#94), date sums
  such as "2026-12-20 + 90 days" and days between two dates (#83); the AI's tool description and the hints mention them (#84);
  the time in a city or a time converted between cities (`Clocks`, #105); Hijri dates on the
  Umm al-Qura calendar both ways (`Hijri`, #106). VAT at the UAE rate of 5% unless another rate is
  given (`Vat`, #111), bill splits with or without a tip (`Bill`, #113), percentage shares and
  percent change (`Percents`, #115), fixed-rate monthly loan payments (`Loan`, #117; banks that
  quote a flat rate give higher figures) fuel use in L/100km, km/l and mpg (#119),
  working days Monday to Friday without public holidays (#121), ages and days until or since a
  date from the phone's own date (`Ages`, #122), spoons, fluid ounces, pints, quarts and
  stone (#124), days until Ramadan, Eid and other Hijri dates by name (#126), and the time
  difference between two places (#127), and savings goals with no interest (`Savings`, #129). The Solve
  math hint and instructions name them (#118).
- **Answers:** code blocks show their language (#76); Excel export keeps "1,200" as a number
  (#78); Read aloud names code instead of reading it and reads tables row by row
  (`AnswerFormat.spoken`, #87); saying "stop" or "that's all" ends hands-free (#88).
- **Download:** rough time left for the model download (`DownloadEta`, #74).
- **Web answers in Arabic:** weather, news, prices, rates and other lookups asked in Arabic are
  recognised (`WebIntent`, #91), Arabic place names in `ARABIC_PLACES` are sent in English, and
  Arabic follow-ups such as "وبكرة؟" carry on from a web answer (#93). Places outside that list
  depend on the weather service's own name search, which was not checked.
- **Files:** Excel .xlsx (`ExcelText`, #89), PowerPoint .pptx with speaker notes (`SlidesText`,
  #90), saved web pages as words (`PageText`, #92), e-books .epub without DRM (`EbookText`, #95),
  Windows "Unicode" text files (`TextDecoding`, #99), LibreOffice .odt/.ods/.odp (`OdfText`,
  #100), Rich Text .rtf (`RtfText`, #101), the text files in a .zip such as a WhatsApp chat
  export (`ZipText`, #104), and calendar invites (.ics) and contact cards (.vcf) as plain lines
  (`CalendarText`, #112), also inside a .zip (#116). Up to three files can be picked at once (`AttachNotice`, #102), and a
  note says when only the first part of a long file was read (#103). All of these can also be
  shared to the app (#96 and the PRs above).
- **Sample pictures:** Keep chats setting (#63), an answer with code (#79), an Excel question
  with an area sum and an Arabic weather answer in dark mode (#97); dark pictures now draw text
  in the right colour (#97); a WhatsApp .zip with a Hijri date and a world time (#108); an invite with VAT and a
  bill split in dark mode (#114); a car loan and a Ramadan countdown (#123). Pictures 01 to 20.

## Built on 20 Dec 2026, night (PRs #134 to #138, CI green, not yet run on the phone)
- **Sunrise, sunset and Qibla** in the calculator (`Sun`, #134): NOAA sun equations and the
  great-circle bearing to the Kaaba, for UAE cities and about 70 world cities in `Sun.PLACES`.
  With no city it uses the phone's time zone. Prayer times were left out on purpose: the UAE
  uses official adjustments that could not be checked from here, so ask the owner before adding them.
- **Old Office files** (Office 97 to 2003), read on the phone with no library: Word .doc
  (`DocText`, #135), Excel .xls (`XlsText`, #136) and PowerPoint .ppt (`PptText`, #137), all on
  one container reader (`OleFile`). Tables become "a | b" rows, formulas show their saved
  result, and speaker notes follow each slide. Password-locked files get a clear message. A .doc
  or .xls that is really Rich Text, a web page or CSV is read as text. Word 95 and Excel 95 files
  get only a rough read or none.
- **Sample pictures:** old .doc, .xls and .ppt files with a cheque split (21) and sunrise, sunset
  and Qibla in dark mode (22), #138.

## Built on 20 Dec 2026, late night (PRs #139 to #147, CI green, not yet run on the phone)
- **Calculators:** end-of-service gratuity for UAE private-sector staff (#139) and savings with
  compound interest (#140).
- **Keyboard (#141):** the keyboard closes after sending, and Enter sends (Shift+Enter makes a new
  line). The owner asked for this after seeing the keyboard cover answers.
- **Theme (#142):** Light / Dark / System is the first choice in Settings, with a quick moon or sun
  switch in the side menu. Pictures 23 and 24.
- **Saved emails (#143):** .eml and Outlook .msg files (`MailText`, on `OleFile`). Sender, date,
  subject and body are read; names of attached files are listed but not read.
- **Web answers (#144):** when search results do not cover the question, the model still answers
  from what it knows and says so.
- **Answers finish in the background (#145, `answer/`):** `BackgroundAnswers` counts answers being
  written and starts `AnswerService`, a foreground service (type specialUse) with a "Writing your
  answer" notification and a 20-minute partial wake lock. The model no longer unloads while an
  answer is being written. If the app is not on screen when it finishes, a "Your answer is ready"
  notification shows a short preview (hidden when app lock or "Hide from screenshots" is on).
  Needs the phone: Samsung battery limits and the notification permission.
- **Virtual phone test (#146):** `.github/workflows/device-test.yml` runs `PhoneTest` (3 tests:
  first launch, chat menu and theme, theme kept after closing) on an Android 14 emulator after
  every merge to main, and prints its pictures between PHONE-PICTURES-BEGIN and -END. Build with
  `-Pemulator` to add the x86_64 library.
- **Model problems in plain words (#147):** `engineProblem()` explains low memory, a missing file
  or a damaged file, with the raw error behind Details. A damaged or missing file offers
  "Download again" (after a confirm). Picture 25.
- **Model comparison (branch `model-compare`, never merge):** 12 prompts on a cloud CPU with
  llama.cpp. Gemma 4 E2B 10/12, E4B 11/12, Qwen 3.5 4B 11/12, Qwen 3.5 2B 6/12, Phi-4 Mini 6/12
  (Phi-4 Mini pretends to call the calculator). Gemma 4 stays the default; the owner has not asked to
  change it.
- **Icon and colour ideas (branch `icon-colour-options`, never merge):** Midnight, Desert and
  Graphite previews for the owner to pick from on 21 Dec. The real icon and colours are unchanged
  until he picks.

## Arabic interface (PRs #149 to #153, CI green, not yet run on the phone)

- **Language setting:** Settings > Language (English, العربية, or follow the phone) and the same
  choice on the first-run setup screen. `AppLanguage.kt` keeps the choice in the "appearance"
  prefs; `MainActivity.attachBaseContext` applies it with `Languages.wrap`, and the activity is
  recreated on change. `res/xml/locales_config.xml` lists en and ar for Android 13+.
- **Strings:** every on-screen word is in `res/values/strings.xml` with Arabic in
  `res/values-ar/strings.xml`. Use `%1$s` slots and pass numbers as text so digits stay Western
  (never `%d`). Plurals (minutes, hours, templates, models) use Arabic one/two/few/many/other.
  `TranslationsTest` fails if a key lacks Arabic or the slots differ.
- **Outside Compose:** `ChatViewModel`, notifications, the download worker and update results
  word their text with `Languages.wrap(context)`. Update results are saved as codes
  ("found:T:M", "failed") and worded by the card. Chat day headings take `ChatDays.Words`.
- **Kept in English on purpose:** prompts and instructions sent to the AI, quick-action ids,
  saved chat titles, and language names stored in options (they are shown translated).
- **Right-to-left:** Compose mirrors the layout; calculator lines force left-to-right so sums
  read "3 + 2 = 5". Pictures 26 to 30.

## Voice notes and recordings (PRs #156 to #158, CI and emulator tests green, not yet run on the phone)

- **Sound files:** .mp3 .m4a .aac .wav .ogg .opus .amr .3gp .flac from Files or the Share menu.
  `AudioDecoder` turns them into 16 kHz mono sound with Android's MediaCodec; `AudioClip` keeps
  up to 5 minutes and saves it as a small WAV file. Picture 31.
- **The model listens:** LiteRT-LM 0.21 takes `Content.AudioBytes`. The listening part of Gemma 4
  is loaded only when a message has a recording (`OfflineAiApp.loadListening`, audio backend on
  the CPU). If it fails for a reason other than low memory, the app remembers that this model
  can't listen and says so, instead of failing every time.
- **Recording in the app:** Tools > Record (`VoiceRecorder`, `RecordDialog`), up to 5 minutes,
  and a "Record a voice note" shortcut on the app icon. Picture 32.
- **Long recordings:** the model hears at most 30 seconds at once, so a longer one is cut at quiet
  moments (`AudioClip.parts`), each part is written out first (`AudioPrompt`), and the question is
  answered from the written text with start times.
- **Needs the phone:** how well and how fast the real model hears, how long the listening part
  takes to load, and the microphone itself.

## Calendar, timer, alarm and maps buttons (PRs #163 to #165, CI green, not yet run on the phone)

- **Add to calendar:** when a question is about a reminder, meeting or appointment (English or
  Arabic, `CalendarEvent.wanted`), the model gets an `add_to_calendar` tool. Each event it
  suggests is kept with the answer (`ChatMessage.events`) and shown as a button that opens the
  phone's calendar app with the event filled in (`ACTION_INSERT`). Nothing is saved until the
  person taps Save there. Picture 34.
- **Timer and alarm:** a question about a timer or an alarm (`ClockAction.wanted`) gets a
  `set_timer_or_alarm` tool; the button opens the clock app (`ACTION_SET_TIMER` or
  `ACTION_SET_ALARM`, with its own screen shown so the person checks it). Needs the normal
  `SET_ALARM` permission, which Android grants without asking. Picture 35.
- **Open in Maps:** a question about where a place is or how to get there (`MapPlace.wanted`) gets
  an `open_in_maps` tool; the button opens any maps app at a search for the place (`geo:0,0?q=`),
  where the person gets live directions. The prompt tells the model not to make up addresses or
  travel times. Picture 36.
- **Tests:** unit tests can't create anything that implements LiteRT-LM's `OpenApiTool` (it is
  built for a newer Java), so the tools' logic lives in plain code (`CalendarRequests`,
  `ClockAction.handle`) and is tested there.
- **Needs the phone:** whether the real model calls these tools reliably, and the buttons opening
  Samsung Calendar, Samsung Clock and Google Maps.

## Home screen widget and quick settings button (PR #167, CI green, not yet run on the phone)

- **Widget (`AskWidget`, `res/layout/widget_ask.xml`):** a 4 x 1 bar that opens a new chat, with
  buttons to ask by voice and to record a voice note. It uses the same actions as the app icon's
  shortcuts and the phone's own colours (Material You), light and dark. Picture 38.
- **Quick settings (`AskTileService`):** an "Ask Offline AI" button for the panel pulled down from
  the top of the screen; it opens a new chat.
- **Needs the phone:** adding the widget from Samsung's widget list, how it looks with One UI's
  colours, and adding the quick settings button with the panel's edit (pencil) button.

## 7-Zip and .tar.gz archives
- `ArchiveText` reads .7z, .tar, .tar.gz/.tgz and single gzip files (`notes.txt.gz`) with Apache
  Commons Compress and the xz library; `ZipText.Collector` does the same text-file picking for
  every kind of archive. A .7z is copied to the cache (100 MB at most) because it is read out of
  order, and may ask for at most 80 MB to unpack (enough for 7-Zip's Ultra setting). Locked archives say so; RAR files get a note
  asking for a .zip or .7z.

## Not built yet
- RAR files: the free readers only open the older RAR 4 kind, so the app asks for a .zip or .7z
  instead. Prayer times: the owner said to skip them.
- Ideas from similar open-source apps (surveyed 20 Dec 2026): Gemma 4's faster MTP model files
  (needs LiteRT-LM 0.21's `SpeculativeDecodingConfig` and a new model download). Hands-free voice
  chat and assistant styles are now built (#44, #49).

Standing rules for every milestone: the app updates only through Google Play and
never downloads executable code; large downloads use WorkManager, ask first on
mobile data, resumable, and the old model stays until the new one is verified; never
auto-download large files on mobile data.

## How fast each answer was

Each answer's ⋯ menu shows how long it took, how soon the first words came, and about how many words a second it wrote. It is saved with the chat. Use it to compare Gemma 4 E2B and E4B on the same phone: ask the same question with each model and compare the numbers.

## Open in email app

When someone asks the AI to write an email, the answer gets an "Open in email app" button. It opens the phone's email app with the subject and text filled in, ready to check and send. The app never sends anything itself. Only addresses the person typed in their question are filled in; any address the AI wrote is left out. Code: chat/EmailDraft.kt.

## What's new card

After the app is updated, the new-chat screen shows a short "New in this version" card once, until Got it is tapped. A fresh install never shows it. To announce new things later, raise WhatsNew.VERSION and change WhatsNew.ITEMS and their strings (English and Arabic).

## Send in WhatsApp

When someone asks the AI to write a WhatsApp or text message, the answer gets a button that hands the text to WhatsApp (or WhatsApp Business), where they pick the contact and send it. Without WhatsApp it opens the share sheet. The app never sends anything itself. Code: chat/MessageDraft.kt; the manifest lists the two WhatsApp packages so the app can tell whether one is installed.

## Share an answer as a picture

The ⋯ menu under an answer has **Share as picture**. `ui/AnswerPicture.kt` draws the question in a
bubble, the answer (plain text, Arabic right to left) and a small footer on a 1080-pixel-wide PNG,
saves it in `cache/exports/` and opens the share sheet through the FileProvider. Very long answers
are cut at 5,400 pixels with "…". Pictures 43 and 44 come from `AnswerPictureTest`.
## Phone assistant

`MainActivity` has an `ACTION_ASSIST` intent filter, so Offline AI shows in the phone's
"Digital assistant app" list. When opened that way it starts a new chat (it is mapped to the New
chat shortcut). Android doesn't let apps ask for the assistant role, so Settings has a "Phone
assistant" section whose button opens the default-apps screen (`ui/PhoneAssistant.kt`).

## Reading pasted links

A message with an http or https link (up to two) reads those pages instead of searching:
`web/PageLinks.kt` finds the links (never the phone itself or home-network addresses), and keeps
the page's article or main text without menus, scripts, headers and footers;
`WebSearch.readLinks` fetches them (3 MB cap, same time limit as searches). The model gets the
text with `WebPrompt.withPages`; a page that can't be read gets `WebPrompt.linkUnreadable` and
the note "The link couldn't be opened". This follows the same rules as web search: automatic
search on, the mobile-data question, and offline notes. Pages built only by scripts read as
unreadable.
## Exchange rates offline

`web/SavedRates.kt`: currencies fixed to the US dollar (AED, SAR, QAR, OMR, BHD, JOD, USD) convert
exactly with no internet. Every successful rate lookup also saves that currency's rate table in
`files/rates/`, and when the phone is offline (or the rate service fails) a currency question is
answered from it, saying the rate's date and that it may be out of date. The note under the answer
says so.

## Emergency numbers (CI green, not yet run on the phone)

- When a question sounds urgent (an accident, a fire, an ambulance, someone not breathing, in
  English or Arabic), a red card under it shows 999 Police, 998 Ambulance, 997 Fire (Civil
  Defence) and 996 Coastguard straight away, before the AI writes anything. Numbers are fixed in
  `chat/Emergency.kt`, taken from u.ae on 20 Dec 2026.
- Tapping a number opens the phone app with it filled in; it never calls by itself.
- Only shown when the phone's network, SIM or language setting says UAE. Other countries show no
  card, because the app doesn't hold their numbers.
- Everyday questions ("emergency fund", "fire my employee", "police clearance") don't show it.
  Pictures 46 and 47.
## Why the app closed last time (CI green, not yet run on the phone)

- `ProblemReport` reads Android's own record of why the app last closed (ApplicationExitInfo,
  Android 11 and up). A crash (including one inside the AI library's native code), freezing, or
  running out of memory while the app was on screen or writing an answer shows a card once on the
  next new-chat screen, with Share details and Dismiss. Picture 48.
- Being closed for memory in the background is normal and is not shown.
- The details hold no chat text: the kind of problem, time, app version, phone model, Android
  version, memory figures and, for a Kotlin crash, the class and code lines (no error messages,
  since those can quote what was typed).
- The first launch after updating skips older records, so nothing old shows up.
- Useful for the phone test: if the app closes while loading E4B, the report says whether it was
  memory.

## Sharing a web page into the app (CI green, not yet run on the phone)

- Sharing a page from Chrome or Samsung Internet puts "Summarise this page:" above its title and
  address in the message box, so one tap of send reads and summarises it. Text that only contains
  a link somewhere is left as it was. (`SharedText.compose`'s `askAboutPage`.)
- When web search is off (no globe, automatic search off), a link isn't opened: the AI is told it
  hasn't seen the page and must not guess, and a note under the answer says web search is off
  (`WebUse.LINK_OFF`). Before, it could make up what the page said.

## Pasted links can't reach home networks (CI green)

- Reading a pasted link now follows redirects by hand (up to 5) and checks every step: the
  address must look public and its name must look up to a public address. A link that redirects
  to a router or other device on home or office Wi-Fi (for example 192.168.1.1) isn't opened.

## Clearing away unused files (CI green)
- When the app starts, photos, recordings and files that no saved chat uses are deleted if they
  are more than a day old (`AttachmentStore.deleteUnused`, called from `ChatViewModel.init`).
  They are left behind when an earlier message is edited, or when something is attached and the
  app closes before it is sent. Backups include every file, so this keeps them smaller too.
- If any chat file can't be read, nothing is deleted (`ChatRepository.attachmentIdsInUse` returns null).

## Editing a message keeps its photos and files (CI green, not yet run on the phone)
- "Edit and ask again" puts the earlier message's photos, recordings and files back above the
  text box (`ChatViewModel.beginEdit`). They are "borrowed": taking one off doesn't delete it,
  because the earlier message still uses it. Cancelling the edit, or switching chats, takes them
  back off (`endEdit`, called from a `LaunchedEffect` in `ChatScreen` and from `detach`).
## Answers finish even if the app is swiped away (CI green, not yet run on the phone)
- Answers now run in `OfflineAiApp.answerScope`, not the chat screen's own scope, so closing the
  screen part-way (swiping the app away in recent apps, or Android closing the screen to save
  memory) no longer throws the answer away. The answer service keeps the app alive, and the
  answer is saved when done, with the "answer is ready" notification.
- `BackgroundAnswers.answeringChat` says which chat is being answered; a chat screen opened in
  the meantime opens that chat, says the answer is still being written, and shows it as soon as
  `finishedChats` says it was saved. A new question waits until then (`finishingElsewhere`), so
  the two can't be saved over each other.

## A deleted chat stays deleted (CI green)
- `ChatRepository` remembers chats deleted since the app started and won't save them again.
  Before, an answer still being written after its chat was deleted (possible now that answers
  outlive the chat screen) saved the chat back. Restoring a backup clears that list.
## Sharing several files, and captions (CI green, not yet run on the phone)
- Offline AI is in the Share menu for several files at once (`SEND_MULTIPLE`): the first photo and
  up to three files are attached (`SharedFile.fromIntent`, `ChatScreen`). If more than one photo
  was shared, a short note says only the first was attached, since the model looks at one photo
  at a time.
- A caption shared with a photo or file now goes into the message box too.

## App name: Off-Grid AI (21 Dec 2026)
The owner renamed the app from "Offline AI" to **Off-Grid AI** (launcher label, title bar, side menu,
share and text-selection menus, widget, quick settings tile, notifications, exports, the model's
own name in its instructions, English and Arabic). Kept on purpose: the package id
`com.offlineai.assistant`, the `OfflineAI.apk` file name on Releases (so the download link stays the
same), and the header inside chat backups ("Offline AI chat backup, version 1") so backups made
before the rename still restore. The owner knows other apps use the OffGrid name and chose to keep it.

## Built on 22 Dec 2026 (CI and emulator tests green, not yet run on the phone)
- Smaller app (#208): unused licence files and BouncyCastle's post-quantum classes are left out,
  and dex files are stored uncompressed. 92 MB down to 44 MB. CI fails if the APK passes 75 MB.
- "Remember that …" (#209, `chat/RememberThis.kt`): English and Arabic. The fact goes into the
  profile's notes, which every chat's instructions include. Notes can hold 1000 characters.
- Long chats (#210, `chat/EarlierChat.kt`): when older turns no longer fit, a short summary of them
  is kept beside the chat (`.earlier` file) and given to the model, so it still knows the start.
- Accessibility check (#211): a phone test walks the screens at the largest font size and fails on
  any clickable thing without a label.
- Faster answers (#212, `llm/FasterAnswers.kt`): a switch in the model screen, off by default, that
  starts LiteRT-LM with `SpeculativeDecodingConfig(ADAPTIVE)`. If the model can't start that way it
  falls back and turns the switch off. Whether it is faster with the current model file is unknown.
- Mobile data (#213, issue #2 settled by the owner: "Yes, ask first"): on mobile data every big download
  asks first and shows its size. Closing the question starts nothing.
- Find in this chat (`chat/ChatFind.kt`, `ui/FindBar.kt`): search button in the top bar, "x of y",
  earlier and later arrows. Ignores case, accents and Arabic marks.
- Hot phone notice (`model/Heat.kt`): when Android reports severe heat, a notice says answers may be
  slower; at critical it says the phone may close apps.
- Saved answers (#218, `chat/SavedAnswers.kt`): "Save answer" in an answer's ⋯ menu sets `saved` on
  the message; "Saved answers (n)" at the top of the side menu lists them and opens the chat there.
- What's new card raised to version 3 with these changes.
- Lesson: when resolving PhoneTest.kt merge conflicts by keeping both sides, check the braces; two
  tests can end up sharing one closing brace. The build doesn't compile androidTest, only the phone
  test workflow does.
- Low battery notice (#221, `model/Battery.kt`): at 15% or below, and not charging, a notice says
  long answers use more battery.
- "Remember that …" keeps only the fact's first sentence (#222), and a digit can end a sentence (#230).
- Amounts in words (#223, `llm/Words.kt`): "write 1250.50 AED in words" gives cheque wording in
  English or Arabic; amounts under one dirham name only the fils (#230).
- Large text (#225, #226): above font scale 1.3 the top bar title is one line, Choices become radio
  rows, and every chip row in Settings wraps instead of being cut off.
- Saved answers list has its own heading and a back arrow (#227).
- Very long files (#228, `chat/LongText.kt`): when a file has more parts than `MAX_CHUNKS` (10), the
  parts that share the most words with the question are read, plus the first part. With no useful
  words (or a pasted text) the parts are spread evenly. The notes tell the model which parts were read.
- Privacy note (#229) lists every time the app uses the internet. A shared answer picture says
  "with a web search" when the answer used one.
- Prompt fixes (checked on Gemma 4 E2B, see "Prompt check" below): to-do lists keep tasks with no
  date and things said to be due; meeting notes keep who said what; remembered facts are followed
  (a diet in food ideas) but not mentioned when they don't matter; metric units; Fix grammar with
  "List the changes" now writes the list first and then "Corrected text:", which a small model
  follows better. A **Copy corrected text** button under such an answer copies only the text
  (`chat/CorrectedText.kt`).
- Undo after deleting a chat: "Chat deleted · Undo" shows for a few seconds, over the side menu.
  The chat's photos and files are only removed once Undo has gone (`ChatViewModel.forgetDeleted`).
- Steadier answers (#232): jobs that must keep to the given text (summaries, to-do lists, grammar,
  translation, sums) and the app's helper jobs use temperature 0.3; ordinary chat keeps 1.0.
- Scanned PDFs (#236, #239): a PDF with no text layer has its first page sent to the model as a
  picture, with a note that it is a scan. A scanned PDF sent alone gets a default question.
- Undo after "Remember that …" (#243): "Remembered · Undo" takes the fact back out of the notes.
- Quick switch back (#244): the model stays loaded for 60 seconds after the app goes to the
  background (was 5), unless Android asks for memory back.
- Faster chat list (#247, `chat/ChatHead.kt`): the side menu reads only the start of each chat
  file, and saved answers re-read only chats that changed.
- WhatsApp exports (#248, `chat/WhatsAppText.kt`): the date is given once per day, times are left
  out, and "<Media omitted>" or deleted-message lines dropped, so more of a chat fits.
- Answer again on a long file (#249) reads it in parts again, like the first answer.
- Subtitle files (#250, `chat/SubtitleText.kt`): .srt and .vtt are read as plain lines with a time
  mark every 5 minutes; cue numbers, timings and repeats are dropped.
- Chat can't be saved (#251): if saving fails (for example a full phone), a notice says so once.
- Phone tests (#253): `typeAndSend` waits for the Send button to turn on before tapping, which
  fixed two flaky tests.
- Screen readers (#254, `ui/AnswerAnnouncer.kt`): TalkBack says "Writing your answer" and "Your
  answer is ready".
- Backup password (#255, `chat/BackupLock.kt`, `ui/BackupPasswordDialogs.kt`): backing up asks for an
  optional password (6 or more characters, typed twice). A locked file starts with `OGAILCK1`, then
  a salt and nonce; the key comes from PBKDF2-SHA256 (210,000 rounds) and the zip is sealed with
  AES-256-GCM in 64 KB pieces, the last one marked so a cut-off file is refused. Restore asks for
  the password only when the file is locked. A forgotten password can't be recovered.
- What's new card (still version 3, as no phone has shown it yet) now leads with the backup
  password and WhatsApp chats; "smaller app" and "Copy corrected text" were taken off to keep 9.
- Last-backup line in the side menu (#260), and screens that read strings in Compose follow a
  language change (#261).
- Diet facts from Remember this are always followed in food ideas, and emails are laid out in short
  paragraphs (#259). Fix grammar no longer lists unchanged words (#263) and puts "me" last in a list
  of people ("my friend and me", #268).
- Visa, fine, toll and tax questions (#264, #267) are looked up online when web search is allowed
  and answered without guessed figures; offline, the app says the figure must be checked.
- Calculator helpers (`llm/`): shop prices per kg, litre or piece (`Prices.kt`, #262), fuel for a
  drive (`Trip.kt`, #265), and the tool description in `CalculatorSchema.kt` lists them all.
- Screen readers (#266): every icon button has a label; the backup lock switch says what it does.
- Word counts (#270, `chat/TextCount.kt`): "how many words" questions are counted on the phone and
  given to the model as a sentence to use, in Arabic too.
- Worked-out sums (#271, `llm/WorkedOut.kt`, `llm/NaturalDates.kt`): before the model answers, the
  question is tried from each word onwards against the calculator; a named helper's result (VAT,
  loans, gratuity, fuel, prices, bills, discounts, dates, cheque words) or plain arithmetic with an
  operator is added to the system prompt as the exact figure to give. Arabic questions are turned
  into the helpers' English words first. Dates like "20 March 2030" become 2030-03-20. Phone
  numbers, years like 2024-2025 and stray numbers are left alone (see `WorkedOutTest`). It is off
  for pictures, recordings, long files and word-count questions. The real-model check found the
  model skipped the calculator for these and got them wrong before (#269).
- Day of the week (#273): "what day is 1 January 2031?" and "أي يوم يصادف 20 مارس 2030؟" are worked
  out on the phone (`Ages.kt` WEEKDAY).
- What's new card is now version 4 (#272): it leads with worked-out sums, word counts and the mobile
  data question; saved answers, scanned PDFs and Undo were taken off to keep 9.
- Date ranges with no year (#275, `NaturalDates.kt`): "21 December to 8 January" is one stretch
  across the new year, not 248 working days.
- Dates counted from today (#276, `Dates.kt` RELATIVE and AGO): "90 days from today", "2 weeks
  after 10 January", "30 days ago", in Arabic too.
- Age from a birth year alone (#277, `Ages.kt` BORN_IN_YEAR): gives both possible ages.
- No-digit questions (#278, `WorkedOut.NO_NUMBER_NEEDED`): the time in another city, the time
  difference, days until Ramadan or Eid and today's Hijri date are worked out too. Any other
  question with no digits is still left to the model.
- Times and lengths of time (#279, `llm/Durations.kt`): hours between clock times, adding lengths
  of time, and a clock time plus a length of time.
- Heights and list sums (#280, `Units.kt` FEET_INCHES, `llm/Stats.kt`): "5 feet 8 inches in cm" is
  one length (it used to give the wrong "8 inches" answer); averages, totals, roots, rounding and
  raises by a percent.
- The whole from a percent (#281, `Percents.kt` WHOLE and FRACTION, `Units.kt` HOW_MANY): "30 is 20%
  of what", "3/4 as a percent", "how many minutes in 3.5 hours".
- Sums asked in Arabic (#283, `WorkedOut.ARABIC`): صباحا/مساء times, "كم ساعة من … إلى …",
  متوسط/مجموع, الجذر التربيعي, "X هي P% من كم", زيادة and خصم are mapped to English first.
- Tidy conversions (#284, `Calculator.formatConversion`): 4 decimals, or 4 significant figures below 1.
- Test build notes (#285, `build.yml`): the release body gives the build time in Dubai, the commit
  and the last 10 merged pull request titles.
- Sums with one currency (#286, `Calculator.money`): "15% of 1250 AED", "1500 dhs / 3" give
  "187.50 AED" and "500.00 AED"; two different currencies are left to the model. Also "how many
  seconds in a day" needs no digits.
- Leap years and days in a month (#287, `Dates.kt` LEAP and MONTH_DAYS), in English and Arabic.
- Travel and pay (#289, `llm/Speed.kt`, `llm/Pay.kt`): travel time, speed and distance in km or
  miles; hourly rate × hours × days, and a monthly amount over a year. Pay uses every number in the
  question or gives up, and never runs when the text has a percent. Speed needs the distance to
  follow a travel word ("drive 140 km"), so a road sign's "80 km zone" is not a trip.
- Exact fractions and more statistics (#289, `llm/Fractions.kt`, `Stats.kt`): "1/3 + 1/4" gives
  "7/12 (0.5833)"; median, range, mode, "2 to the power of 10", factorials up to 170.
- The same in Arabic (#290, `WorkedOut.ARABIC`): كم/س, في الساعة, يوميا, أكسب, ما السرعة, كم المسافة,
  الوسيط. Prompt cases calc-speed, calc-pay and calc-pay-ar; the real model gave the right answers.
- Rooms and times (#291, `llm/Area.kt`, `Dates.kt` WEEK_NUMBER and AGE_IN, `Durations.kt` UNTIL):
  room area (m² and sq ft), volume in litres, tiles with 10% spare, ISO week numbers, age in a
  given year, and "how long until 5:30 pm" (needs a colon or am/pm). Arabic wording in #292.
- Everyday wordings (#295 to #298, `WorkedOut.everyday`): "1.2 million", "two hundred", "next
  Friday", sleep and work hours, averages of named things, and shopping lists like "3 shirts at 89
  each and 2 pants at 120 each" become sums the calculator already knows.
- Arabic answers to Arabic sums (#299): the worked-out note asks the model to answer in Arabic;
  the real model did so for all four Arabic cases.
- "7 percent of" (#300): no longer read as "7 as a percent of".
- Weeks, months and years between dates, "1 day and 7 hours in hours", a tip then a split, dollars
  and dirhams at the fixed 3.6725 (#301, `Dates.kt` SPAN_BETWEEN and WORKING_MONTH, `llm/Peg.kt`).
- Money and everyday sums (#302): price per item, how many you can afford, when to leave for a
  flight, primes, factors, GCD and LCM, circles and rectangles, reverse VAT, a discount then VAT,
  savings per year, fuel from km per litre and price, workers and days, bought and sold, was and
  now, and what's left after costs. What's new card version 6. "What's left" stays off hourly pay.
- Decimals, percents and fractions (#303): "0.15 as a percent", "15% as a decimal", "0.625 as a
  fraction" (5/8), "2 litres a day for 30 days", and working days in a month with no year.
- A length of time times a count (#304): "each task takes 15 minutes, how long for 3 tasks".
- Overweight luggage (#305): "my bag is 27 kg and the limit is 23 kg" and the excess fee. In
  Arabic, كيلو next to a bag is kilograms, not kilometres.
- Local check: every `assertEquals(…, result(…))` in the tests can be run through the cloud
  playground before pushing, which saved several 8-minute CI runs today.

## Built on 25 Dec 2026: endings, Stop, Arabic and the look
- **Endings (`chat/AnswerEnding.kt`):** `ChatMessage.ending` says an answer ran out of room
  (`NO_ROOM`, with Continue) or began to repeat itself (`REPEATED`: `RepeatGuard` ends it and takes the
  copies off, unless the question asked for repeats). An answer with no words in it is asked once more
  without thinking or without tools.
- **Room is measured:** the instructions, the calculator's description and the question are counted
  before the history is picked, instead of a fixed 500 tokens. Long files are read in bigger parts.
- **Calculator description (`llm/CalculatorSchema.kt`):** about 650 to 1,000 characters instead of
  4,000. It carries only the topics the question is about; `CalculatorSchemaTest` runs every example in
  it. `WorkedOut.calculate` is what the tool calls, so everyday wording works there too.
- **Stop (`LlmEngine.Asking`):** the engine can't be interrupted while it reads the question, so it
  finishes that in the background and the screen moves on at once. The next answer waits for it.
- **Sending while the model loads** works: the question waits (`ChatViewModel.awaitModel`).
- **Arabic:** unit questions and VAT (`llm/ArabicUnits.kt`), windows-1256 files (`TextDecoding`), and
  answers laid out from the right in the English app (`AnswerFormat.isRtl`).
- **The look:** shared parts are in `ui/Parts.kt` (`AppCard`, `AppMenu`, `PickerButton`). Settings save
  by themselves. Wrapped list lines use a hanging indent (`AnswerFormat.runs`).

## Automatic backups and the answer check (25 Dec 2026)
- **Automatic backups** (`chat/AutoBackup.kt`, `BackupStore`, `BackupWorker`, `ui/AutoBackupDialog.kt`):
  a folder picked with Android's own screen gets a copy every day or week, if a chat changed. A copy is
  written under a temporary name, read back, then named, and only then does the oldest go. Three are
  kept, and only copies this install made are ever removed: a folder can hold an earlier phone's. A
  password is kept in `SecretStore`; if it can't be read, no copy is made rather than an unlocked one.
- **Backups now hold the profile and the pins** too. The profile is only restored when nothing is
  filled in on the phone. Older versions skip both.
- **Answer check** (`llm/AnswerCheck.kt`): "The calculator got ..." now also shows for a wrong time,
  date, weekday, length of time, share, gratuity total or amount in words, not just a wrong first
  figure. It stays quiet when the answer writes the same thing another way.
- **The worked-out sum shows at once** (`ChatViewModel.streamingSum`), above the answer while the AI is
  still writing. Looking for sums in a long pasted text no longer runs on the screen's thread.
- **LaTeX in answers** (`chat/PlainMaths.kt`) is turned into plain signs, except in code, and when the
  question is about LaTeX.

## Screen tour (on GitHub)
`.github/workflows/screen-tour.yml` runs `ScreenTour` on a virtual phone the size of an S24 Ultra and
prints about 80 pictures of every screen, in light, dark and Arabic, into its log between
PHONE-PICTURES-BEGIN and PHONE-PICTURES-END. It runs when `ui/` changes, and from the Actions tab.

## Prompt check (manual, on GitHub)
`.github/workflows/prompt-check.yml` runs the app's real prompts on Gemma 4 E2B (Q4_0 GGUF through
llama.cpp, on the GitHub runner's CPU) and prints each answer in the log under `== id ==`. Run it
from the Actions tab (Run workflow). The cases are in
`app/src/test/java/com/offlineai/assistant/PromptCheckDump.kt`, which builds each prompt with the
app's own code (QuickActions, Profile, EarlierChat, LongText, web search). Add a case there when a
prompt changes. It checks wording, not speed, and the GGUF model is close to, not the same as, the
LiteRT model on the phone.
- Steadier answers (#232, `AppConfig.STEADY_TEMPERATURE` 0.3): Fix grammar, Summarise, Translate,
  To-do list, Meeting notes, maths, and the app's own helper jobs (titles, chat summaries) use a
  low temperature; ordinary chat keeps 1.0 (`QuickAction.temperature`).
- To-do lists from one line (#235, `chat/TodoText.kt`): a one-line list with 3 or more parts split
  by commas or semicolons (not inside numbers like 1,500) is given to the model as one item per
  line, with the count, so it no longer drops items.
- Scanned PDFs (#236): a PDF with no text is sent as a picture of its first page (PdfRenderer, 1024
  px), with a note when it has more pages. Sent with no question, it asks the model to read the page
  and sum it up (#239). Only one picture or recording per message, so a second is refused.
- What's new card (#238): 9 items; the hot-phone item was swapped for scanned PDFs, Undo and Copy
  corrected text. `WhatsNewTest` allows 3 to 9 items.

## Real AI test and precision check (on GitHub)
Both run by hand from the Actions tab, or when their own files change.
- `.github/workflows/real-ai-test.yml` (about 16 minutes) runs `RealAiTest` on a virtual phone with
  Android 15. The app downloads the real E2B, answers `tools/real-ai/questions.json` with Think harder
  off and on, is stopped twice and starts the model again. There is no usable graphics chip there, so
  the model runs on the processor, about 20 seconds an answer. It fails only when the app can't
  download, start, answer or stop: wrong figures are in the report at the end of its log, with pictures.
- `.github/workflows/precision-check.yml` (about an hour) asks the same questions with the app's own
  prompts (`PromptCheckDump`) on a cloud Mac's graphics chip, at half and at full precision, for E2B and
  E4B. Run it before changing the engine, a model or the precision. Its calculator is a stand-in that
  can't convert units, so it mostly misses the Arabic miles question. GitHub sometimes has no Mac free:
  a job that is cancelled after 15 minutes with "not acquired by Runner" never ran, so start it again.

## Lint check (manual, on GitHub)
`.github/workflows/lint.yml` runs Android lint and prints a summary and every finding in the log.
Run it from the Actions tab, or push to a branch named `lint-run`. On 22 Dec it found no real bugs:
the errors were `getString` read in Compose (the activity is recreated when the language changes,
so they stay right), a notification already wrapped in `runCatching`, and a file descriptor already
closed by `use`. Fixed then: the calendar buttons' locale now comes from `LocalConfiguration`, and an
unused string was removed.
