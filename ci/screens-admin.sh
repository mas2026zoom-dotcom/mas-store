#!/usr/bin/env bash
# Emulator screenshots for MAS Admin (CI only).
mkdir -p shots
exec > >(tee shots/log.txt) 2>&1
set -x
PKG=com.mas.store.admin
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
adb shell am start -S -n $PKG/.MainActivity > /dev/null 2>&1; sleep 8; shot a1-login
go --es tab 0; shot a2-overview
go --es tab 1; shot a3-payments
go --es tab 2; shot a4-developers
go --es tab 3; shot a5-apps
go --es tab 4; shot a6-publish
go --es tab 5; shot a7-plans
go --es tab 6; shot a8-settings
ls -la shots
exit 0
