#!/usr/bin/env bash
# Emulator screenshots for the MAS Stories app (CI only).
mkdir -p shots
exec > >(tee shots/log.txt) 2>&1
set -x
PKG=com.mas.stories
adb wait-for-device
adb root > /dev/null 2>&1 || true
sleep 3
adb wait-for-device
adb shell "setprop persist.sys.locale ar-EG" || true
adb shell "setprop persist.sys.language ar" || true
adb shell "setprop persist.sys.country EG" || true
adb shell stop || true
sleep 2
adb shell start || true
sleep 45
adb wait-for-device
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard || true
adb install -r apk/*.apk || exit 1
adb shell settings put global hide_error_dialogs 1 || true
adb shell cmd uimode night yes || true
shot() { adb exec-out screencap -p > "shots/$1.png"; }
go() { adb shell am start -S -n $PKG/.MainActivity "$@" > /dev/null 2>&1; sleep 9; }
up() { adb shell input swipe 540 1700 540 500 320; sleep 1.6; }

go; shot 01-home-dark
up; shot 02-home-scrolled
go --es scr detail --es open hh; shot 03-detail
up; shot 04-detail-episodes
go --es scr detail --es open lantern; shot 03b-lantern-detail
go --es scr player --es open lantern --es ep 4; sleep 5; shot 05-player
adb shell input keyevent KEYCODE_BACK; sleep 1
go --es scr set; shot 06-settings-dark
adb shell cmd uimode night no || true
go; shot 07-home-light
go --es scr detail --es open hh; shot 08-detail-light
adb shell dumpsys gfxinfo $PKG reset > /dev/null 2>&1
for k in 1 2 3 4 5 6; do adb shell input swipe 540 1700 540 600 220; sleep 0.3; adb shell input swipe 540 600 540 1700 220; sleep 0.3; done
adb shell dumpsys gfxinfo $PKG | grep -E 'Total frames|Janky frames|90th|95th|99th' > shots/jank.txt 2>&1 || true
echo done
