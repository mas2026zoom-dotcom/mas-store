#!/usr/bin/env bash
# Emulator screenshots for MAS STORE (CI only).
mkdir -p shots
exec > >(tee shots/log.txt) 2>&1
set -x
PKG=com.mas.store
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
shot() { adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null 2>&1; sleep 1; adb exec-out screencap -p > "shots/$1.png"; }
go() { adb shell am start -S -n $PKG/.MainActivity --es ob skip "$@" > /dev/null 2>&1; sleep 9; }
go; shot 01-today-dark
sleep 12
shot 01b-today-dark-later
go --es tab games; shot 03-games
go --es tab apps; shot 04-apps
go --es tab search; shot 05-search
go --es tab settings; shot 05b-settings-dark
go --es open alsalah; shot 06-detail
adb shell cmd uimode night no || true
sleep 3
go; shot 09-today-light
go --es tab apps; shot 10-apps-light
go --es open alsalah; shot 12-detail-light
adb shell cmd uimode night yes || true
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
adb shell appops set $PKG REQUEST_INSTALL_PACKAGES allow || true
adb shell am start -S -n $PKG/.MainActivity --es ob skip --es open study-full --es get 1 > /dev/null 2>&1
sleep 3; shot 14-download-in-app
adb shell input keyevent KEYCODE_HOME
sleep 2
adb shell cmd statusbar expand-notifications
sleep 2; shot 15-download-notification-after-leaving-app
adb shell input swipe 540 1700 540 600 300; sleep 1; shot 15b-notification-shade-scrolled
adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml shots/shade.xml >/dev/null 2>&1 || true
adb shell dumpsys notification --noredact | grep -A6 "pkg=$PKG" | head -40 > shots/notif.txt 2>&1 || true
# wait for the background download to finish (completed file appears, no .part left)
ok=""
for i in $(seq 1 60); do
  sleep 3
  if adb shell run-as $PKG ls cache/apks 2>/dev/null | grep -q "^study-full.apk$"; then ok="yes"; break; fi
done
echo "background download finished: $ok"
adb shell run-as $PKG ls -l cache/apks > shots/dl-files.txt 2>&1 || true
# reopen the store (warm start) -> should offer install, not restart the download
adb shell input keyevent KEYCODE_HOME
adb shell am start -n $PKG/.MainActivity > /dev/null 2>&1
sleep 6
shot 21-dl-finished-install
adb shell input keyevent KEYCODE_BACK > /dev/null 2>&1
sleep 2
adb shell am start -n $PKG/.MainActivity --es open study-full > /dev/null 2>&1
sleep 6
shot 22-dl-install-button
adb shell run-as $PKG ls -l cache/apks >> shots/dl-files.txt 2>&1 || true
if adb shell run-as $PKG ls cache/apks 2>/dev/null | grep -q ".part"; then echo "RE-DOWNLOAD DETECTED" | tee shots/dl-bug.txt; else echo "no re-download" | tee shots/dl-ok.txt; fi
ls -la shots
adb logcat -d -s AndroidRuntime:E > shots/crash.log 2>&1 || true; [ -s shots/crash.log ] || rm -f shots/crash.log
exit 0
