#!/usr/bin/env bash
# Temporary: pictures of the finished app the way the phone itself shows it.
set -u
app=com.salespipeline.app
picture() { adb exec-out screencap -p > "review-$1.png"; }
home() { adb shell input keyevent KEYCODE_HOME; sleep 3; }

home
adb shell input swipe 540 2000 540 500 250; sleep 4; picture app-list
home
adb shell am start -a android.settings.APPLICATION_DETAILS_SETTINGS -d "package:$app"; sleep 5; picture app-info
home
adb shell am force-stop $app
adb shell "(for i in 1 2 3 4 5 6 7 8; do screencap -p /data/local/tmp/start-\$i.png; done) & am start -n $app/.MainActivity; wait"
for i in 1 2 3 4 5 6 7 8; do adb pull "/data/local/tmp/start-$i.png" "review-start-$i.png"; done
adb shell input keyevent KEYCODE_APP_SWITCH; sleep 3; picture recent-apps
home
if adb shell cmd uimode night yes; then
  sleep 3; adb shell am force-stop $app; adb shell am start -W -n $app/.MainActivity; sleep 8; picture finished-apk-in-dark-mode
  adb shell cmd uimode night no
fi
exit 0
