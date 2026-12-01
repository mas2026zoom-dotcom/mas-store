#!/usr/bin/env bash
# Emulator screenshots for MAS Developer (CI only).
mkdir -p shots
exec > >(tee shots/log.txt) 2>&1
set -x
PKG=com.mas.store.developer
adb wait-for-device
adb root > /dev/null 2>&1 || true
sleep 3
adb wait-for-device
adb shell "setprop persist.sys.locale ar-EG" || true
adb shell "setprop persist.sys.language ar" || true
adb shell stop || true
sleep 2
adb shell start || true
sleep 45
adb wait-for-device
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard || true
adb install -r apk/*.apk || exit 1
adb shell cmd uimode night yes || true
shot() { adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null 2>&1; sleep 1; adb exec-out screencap -p > "shots/$1.png"; }
go() { adb shell am start -S -n $PKG/.MainActivity --ez demo true "$@" > /dev/null 2>&1; sleep 8; }
go; shot d1-auth
go --es scr wait; shot d2-wait-confirm
go --es scr register; shot d3-register
go --es scr plans; shot d4-plans
go --es scr pending; shot d5-pending
go --es scr pin; shot d6-pin
go --es scr home --es tab 0; shot d7-myapps
go --es scr home --es tab 1; shot d8-publish
go --es scr home --es tab 2; shot d9-stats
ls -la shots
exit 0
