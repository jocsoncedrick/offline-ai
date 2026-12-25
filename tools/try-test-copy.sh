#!/bin/bash
# On the virtual phone: installs the app and the copy for trying new builds, opens both, and takes a
# picture of the two icons. Run by device-test.yml after the phone test.
set -euo pipefail
pictures=app/build/outputs/additional; mkdir -p "$pictures"
real=com.offlineai.assistant copy=com.offlineai.assistant.beside
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/sideBySide/app-sideBySide.apk
adb logcat -c
for app in $real $copy; do
  adb shell am start -W -n "$app/com.offlineai.assistant.MainActivity"
  sleep 6
  adb shell pidof "$app" || { echo "::error title=Test copy::$app did not stay open"; adb logcat -d -s AndroidRuntime | tail -40; exit 1; }
  adb exec-out screencap -p > "$pictures/s-$app.png"
done
[ "$(adb shell pm list packages com.offlineai.assistant | wc -l)" -ge 2 ] || { echo "::error title=Test copy::Only one of the two is installed"; exit 1; }
adb shell input keyevent HOME; sleep 2
adb shell input swipe 500 1500 500 300 200; sleep 3
adb exec-out screencap -p > "$pictures/s-both-icons.png"
echo "Both apps are installed and open"
