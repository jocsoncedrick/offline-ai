#!/usr/bin/env bash
# Runs RealAiTest on the virtual phone that is already on (see .github/workflows/real-ai-test.yml).
# When the app closes suddenly it is opened again, as a person would, up to five times.
set -u
out=real-ai-results
mkdir -p "$out"
adb root; sleep 5; adb wait-for-device
adb shell svc power stayon true
adb shell settings put system screen_off_timeout 7200000
adb shell 'grep -m1 flags /proc/cpuinfo; grep MemTotal /proc/meminfo; df -h /data | tail -1; getprop ro.hardware.vulkan; getprop ro.hardware.egl' | cut -c1-1200
adb push tools/real-ai/questions.json /data/local/tmp/questions.json
adb shell chmod 644 /data/local/tmp/questions.json
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb logcat -G 16M; adb logcat -c
adb logcat -v time > "$out/logcat.txt" &
passed=1
for run in 1 2 3 4 5; do
  echo "== run $run"
  adb shell am instrument -w -e realAi true -e class com.offlineai.assistant.RealAiTest \
    com.offlineai.assistant.test/androidx.test.runner.AndroidJUnitRunner | tee "$out/run-$run.txt"
  if grep -q "^OK (1 test)" "$out/run-$run.txt"; then passed=0; break; fi
  grep -q -i "process crashed" "$out/run-$run.txt" || break
done
adb pull /sdcard/Android/data/com.offlineai.assistant/files/real-ai "$out/phone" || true
adb shell 'ls -la /data/data/com.offlineai.assistant/files/models /sdcard/Android/data/com.offlineai.assistant/files/models 2>/dev/null; ls -laR /data/data/com.offlineai.assistant/files/models/full-precision 2>/dev/null' || true
exit $passed
