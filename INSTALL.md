# How to install Off-Grid AI on your phone

These steps are written for a Samsung Galaxy S24 Ultra. Other Android 12+ phones
are almost the same. You do not need a computer or any developer tools.

GitHub builds the app automatically each time the code changes. You only download
one file (called an APK) and open it.

## Before you start

- Be on **Wi-Fi**. The app's AI model is a 2.6 GB download.
- Have at least **4 GB of free storage** on the phone.
- Charge the phone, or keep it plugged in for the first download.

## Step 1: Download the app file

1. On the phone, open **Chrome**.
2. Open this page (no GitHub account is needed):
   **https://github.com/jocsoncedrick/offline-ai/releases/tag/test-build**
3. Under **Assets**, tap **OfflineAI.apk**.
4. If Chrome says "File might be harmful", tap **Download anyway**. This warning
   appears for every app that does not come from the Play Store.

## Step 2: Install it

1. When the download finishes, tap **Open** (or pull down the notification bar
   and tap the downloaded file).
2. The first time, Samsung will say Chrome is not allowed to install apps.
   Tap **Settings**, switch on **Allow from this source**, then tap the back arrow.
3. Tap **Install**.
4. If a "Play Protect" box appears saying it has not seen this app before, tap
   **More details**, then **Install anyway**. (Or "Install without scanning".)
5. Tap **Open**.

If nothing appears to happen in step 1, open the **My Files** app, tap
**Downloads**, and tap **OfflineAI.apk**.

### If the install is blocked by "Auto Blocker"

Samsung's Auto Blocker stops apps from outside the Play Store.

1. Open **Settings**, then **Security and privacy**, then **Auto Blocker**.
2. Switch it **off**.
3. Install the app as described above.
4. You can switch Auto Blocker back on afterwards.

## Step 3: First-run setup

1. The app opens on a welcome screen. Tap **Download (2.6 GB)**.
2. If it asks to send notifications, tap **Allow**. This shows the download
   progress in the notification bar.
3. Wait for the download. You can leave the app; it carries on in the background.
   You can also tap **Pause** and come back later.
4. When the download finishes the app checks the file, then opens the chat screen.
5. The first start takes a little longer (up to a minute) while the AI gets ready.

After this, the app works with no internet. You can test that by switching on
Airplane mode.

## Updating to a newer test build

Repeat Step 1 and Step 2. The new version installs over the old one. Your chats
and the downloaded AI model stay in place.

### One-time reinstall (December 2026)

The app now has a new, private signing key. A copy installed before this change
can't be updated in place: Android says "App not installed". Do this once:

1. In the old app, back up your chats and save the file in **Downloads** or Google
   Drive. Check that the file is there.
2. Uninstall the old app. This deletes its chats, settings and AI model.
3. Install the new one as above and let it download the AI model again (on Wi-Fi).
4. Restore your chats from the backup file.

## Trying a new build without touching your app

**OfflineAI-Test.apk**, on the same page, is the same build as a separate app called
**Off-Grid AI Test**, with a brown icon. It installs beside your app and can't see or
change its chats, so you can try a new build in it first.

- Install it the same way as in Step 1 and Step 2.
- It has its own chats, settings and AI model, so it downloads the model again (2.6 GB)
  and needs another **4 GB of free storage**.
- Use one of the two at a time. Each loads the AI model into memory, and the phone may
  close one to make room for the other.
- To remove it, press and hold its icon and tap **Uninstall**. Your real app stays as it is.

## Removing the app

Press and hold the **Off-Grid AI** icon, then tap **Uninstall**. This also deletes
the AI model and all chats.
