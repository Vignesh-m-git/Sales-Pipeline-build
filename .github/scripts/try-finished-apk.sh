#!/usr/bin/env bash
# Installs the APK that people download, opens it and waits for a captcha from the live server.
set -euo pipefail

adb uninstall com.salespipeline.app > /dev/null 2>&1 || true
adb install "$1"
adb shell am start -W -n com.salespipeline.app/.MainActivity

for _ in {1..20}; do
  adb shell uiautomator dump /sdcard/screen.xml > /dev/null 2>&1 || true
  screen=$(adb shell cat /sdcard/screen.xml || true)
  if [[ $screen == *"Picture of five letters and numbers"* ]]; then
    adb exec-out screencap -p > finished-apk.png
    echo "The app opened and showed a captcha from the live server."
    exit 0
  fi
  sleep 2
done

adb exec-out screencap -p > finished-apk.png
adb logcat -d -t 200
echo "::error::The app never showed a captcha from the live server."
exit 1
