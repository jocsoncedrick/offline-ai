#!/usr/bin/env bash
# Runs ScreenTour on the virtual phone that is already on (see .github/workflows/screen-tour.yml),
# set to the size and sharpness of a Galaxy S24 Ultra, and collects the pictures it takes.
set -u
out=screen-tour
mkdir -p "$out"
adb shell wm size 1080x2340
adb shell wm density 450
adb shell svc power stayon true
adb shell settings put system screen_off_timeout 7200000
# The same clock and battery in every picture, so two tours can be compared.
adb shell settings put global sysui_demo_allowed 1
demo="adb shell am broadcast -a com.android.systemui.demo -e command"
$demo enter > /dev/null
$demo clock -e hhmm 0941 > /dev/null
$demo battery -e level 80 -e plugged false > /dev/null
$demo network -e wifi show -e level 4 -e fully true > /dev/null
$demo notifications -e visible false > /dev/null
adb install -r -g app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb logcat -c
adb shell am instrument -w -e tour true -e class com.offlineai.assistant.ScreenTour \
  com.offlineai.assistant.test/androidx.test.runner.AndroidJUnitRunner | tee "$out/run.txt"
adb logcat -d -v time > "$out/logcat.txt" || true
adb pull /sdcard/Android/data/com.offlineai.assistant/files/tour "$out/pictures" || true
grep -q "^OK (" "$out/run.txt"
