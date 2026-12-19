from subh import sub
sub('HANDOFF.md','''## Milestones not built yet (from Richard's brief)
- **4:** weekly check for new models and prompt templates.
''','''## First phone test (Samsung S24 Ultra, 19 Dec 2026, over adb)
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
  40-character commit, fileName ending `.litertlm`, sizeBytes and minRamGb.

## Not built yet
- "Think harder", translated app labels, PDF/Word reading, audio input.
''')
