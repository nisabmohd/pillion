#!/usr/bin/env bash
# Smoke test on a device or emulator, no bike needed: a fake connected bike (dev build only).
#   tools/smoke.sh                 # emulator (adb -e), builds and installs the dev APK
#   SERIAL=ee90e440 tools/smoke.sh # a specific device
#   SKIP_BUILD=1 tools/smoke.sh    # reuse build/dist
# Checks: Home connected + console mirror, Where to? opens Maps directions, a two-wheeler route makes
# Pillion go Live (Maps notification read, ride notification, bubble window, mirror shows the turn),
# Maps gone → idle after the 20 s grace, Settings / alerts / bike sheet / rename / Test my bike /
# Advanced, every screen again at the largest font (scrolls to its last item), Welcome, no crash.
# Screenshots and the UI dumps go to build/smoke/. Exit code = number of failed checks.
set -uo pipefail
cd "$(dirname "$0")/.."

PKG=app.pillion.ride
MAPS=com.google.android.apps.maps
OUT=build/smoke
ADB=(adb ${SERIAL:+-s "$SERIAL"})
[ -z "${SERIAL:-}" ] && ADB=(adb -e)
fail=0
step=0
rm -rf "$OUT" && mkdir -p "$OUT"

ok() { echo "  ✓ $*"; }
bad() { echo "  ✗ $*"; fail=$((fail + 1)); }
shot() { step=$((step + 1)); "${ADB[@]}" exec-out screencap -p > "$OUT/$(printf %02d $step)-$1.png"; }
# uiautomator can hang waiting for an idle screen: give it 15 s (perl alarm: macOS has no `timeout`).
dump() {
  "${ADB[@]}" shell rm -f /sdcard/smoke.xml
  perl -e 'alarm shift; exec @ARGV' 15 "${ADB[@]}" shell uiautomator dump /sdcard/smoke.xml >/dev/null 2>&1
  "${ADB[@]}" shell cat /sdcard/smoke.xml > "$OUT/ui.xml" 2>/dev/null
}
has() { dump; grep -q "$1" "$OUT/ui.xml"; }
# Tap the centre of the first node whose text or content-desc contains $1.
tap() {
  dump
  local b
  b=$(grep -oE "(text|content-desc)=\"[^\"]*$1[^\"]*\"[^>]*bounds=\"\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]\"" "$OUT/ui.xml" | head -1 | grep -oE '\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]')
  [ -z "$b" ] && return 1
  # "[946,118][1004,176]" → "946 118 1004 176" (brackets and commas become spaces, never glued)
  read -r x1 y1 x2 y2 < <(echo "$b" | tr '[],' '   ')
  "${ADB[@]}" shell input tap $(((x1 + x2) / 2)) $(((y1 + y2) / 2))
}
# Google Maps' first-run dialogs on a fresh device (navigation welcome, data notice): close them.
maps_dialogs() {
  for _ in 1 2 3; do
    dump
    grep -q 'Welcome to Google Maps navigation\|How navigation data\|Got it\|"Dismiss"' "$OUT/ui.xml" || return 0
    tap "Dismiss" || tap "Got it" || tap "OK" || return 0
    sleep 2
  done
}
wait_for() { for _ in $(seq 1 "${2:-10}"); do has "$1" && return 0; sleep 1; done; return 1; }
back() { "${ADB[@]}" shell input keyevent KEYCODE_BACK; sleep 1; }
# Scroll down until $1 is on screen (max 8 swipes): proves the screen scrolls to its end.
reach() {
  for _ in $(seq 1 8); do has "$1" && return 0; "${ADB[@]}" shell input swipe 540 1700 540 700 300; sleep 1; done
  has "$1"
}
lacks() { ! has "$1"; }
top() { "${ADB[@]}" shell dumpsys activity activities | grep -m1 topResumedActivity; }
notif_title() { "${ADB[@]}" shell dumpsys notification --noredact | awk -v p="pkg=$PKG " 'index($0,p){f=1} f&&/android.title=/{print; exit}'; }

echo "Device: $("${ADB[@]}" shell getprop ro.product.model | tr -d '\r')"

if [ -z "${SKIP_BUILD:-}" ]; then
  echo "Build"
  ./gradlew :app:assembleDevRelease -q || { echo "build failed"; exit 1; }
  APK=app/build/outputs/apk/dev/release/app-dev-release.apk
else
  APK=$(ls build/dist/v*/pillion-*-dev.apk | tail -1)
fi

echo "Install + permissions"
"${ADB[@]}" install -r "$APK" >/dev/null && ok "installed $(basename "$APK")" || { bad "install"; exit 1; }
for p in BLUETOOTH_SCAN BLUETOOTH_CONNECT POST_NOTIFICATIONS READ_PHONE_STATE READ_CONTACTS READ_CALL_LOG ANSWER_PHONE_CALLS; do
  "${ADB[@]}" shell pm grant $PKG android.permission.$p 2>/dev/null
done
"${ADB[@]}" shell cmd notification allow_listener $PKG/$PKG.nav.PillionListener
"${ADB[@]}" shell appops set $PKG SYSTEM_ALERT_WINDOW allow
# Google Maps needs location to route (first run on an emulator asks).
"${ADB[@]}" shell pm grant $MAPS android.permission.ACCESS_FINE_LOCATION 2>/dev/null
"${ADB[@]}" shell pm grant $MAPS android.permission.ACCESS_COARSE_LOCATION 2>/dev/null
"${ADB[@]}" shell pm grant $MAPS android.permission.POST_NOTIFICATIONS 2>/dev/null
"${ADB[@]}" shell dumpsys deviceidle whitelist +$PKG >/dev/null
"${ADB[@]}" shell svc power stayon true
"${ADB[@]}" shell input keyevent KEYCODE_WAKEUP
"${ADB[@]}" shell wm dismiss-keyguard 2>/dev/null
# Emulator: put the phone in Mumbai so Maps can route.
"${ADB[@]}" emu geo fix 72.8295 19.0544 >/dev/null 2>&1
"${ADB[@]}" logcat -c

echo "1. Fake connected bike → Home"
"${ADB[@]}" shell am force-stop $PKG
"${ADB[@]}" shell am force-stop $MAPS
r=$("${ADB[@]}" shell am broadcast -f 32 -a $PKG.SMOKE -p $PKG --es do fake_bike | tr -d '\r')
echo "$r" | grep -q 'data="ok"' && ok "fake bike saved" || bad "fake bike broadcast: $r"
"${ADB[@]}" shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
wait_for "Connected" 10 && ok "Home: Connected" || bad "Home not Connected"
has "Where to?" && ok "Where to? enabled" || bad "Where to? missing"
has "On your console" && has "READY" && ok "console mirror: READY" || bad "console mirror missing on Home"
lacks "Or start a route in Google Maps" && ok "no footer line" || bad "old footer line still on Home"
shot home

echo "2. Where to? → Google Maps directions"
sleep 2 # notification access binds a moment after the first launch
tap "Where to?" || bad "couldn't tap Where to?"
sleep 5
maps_dialogs
top | grep -q $MAPS && ok "Maps in front" || bad "Maps not opened: $(top)"
has "Choose destination\|destination" && ok "directions screen" || bad "not on directions"
has "waiting for your route" && ok "waiting pill shown" || echo "  · waiting pill not in the UI tree (overlay toast may not be dumped)"
shot where-to

echo "3. Two-wheeler route → Live"
"${ADB[@]}" shell am start -a android.intent.action.VIEW -d "'google.navigation:q=Bandra+Fort+Mumbai&mode=l'" -p $MAPS >/dev/null
sleep 4; maps_dialogs
for _ in $(seq 1 20); do t=$(notif_title); [ -n "$t" ] && echo "$t" | grep -qv "Connected to\|Looking for" && break; sleep 1; done
t=$(notif_title)
[ -n "$t" ] && ok "ride notification: ${t#*String (}" || bad "no Pillion notification"
"${ADB[@]}" shell dumpsys window windows | grep -q "$PKG" && ok "bubble window over Maps" || bad "no bubble window"
"${ADB[@]}" shell tail -3 /sdcard/Android/data/$PKG/files/maps-log.txt > "$OUT/maps-log.txt" 2>/dev/null
grep -q "NavState(" "$OUT/maps-log.txt" && ok "Maps turn parsed: $(grep -o 'maneuver=[A-Z_]*' "$OUT/maps-log.txt" | tail -1)" || bad "no Maps turn in maps-log"
shot live

echo "4. Back in Pillion while riding"
"${ADB[@]}" shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
wait_for "Live" 8 && ok "Home: Live" || bad "Home not Live"
has "Sending turns" && ok "bike card: Sending turns" || bad "bike card line not 'Sending turns'"
has "On your console now" && ok "mirror shows the live turn" || bad "mirror not live"
"${ADB[@]}" shell dumpsys window windows | grep -q "TYPE_APPLICATION_OVERLAY.*$PKG\|$PKG.*overlay" && bad "bubble shown over Pillion" || ok "no bubble over Pillion"
shot home-live

echo "5. Stop the route (Maps gone: last turn kept 20 s, then idle)"
"${ADB[@]}" shell am force-stop $MAPS
sleep 5
has "Sending turns" && ok "still live during the grace period" || echo "  · not live 5 s after Maps stopped (Maps may have ended the route itself)"
sleep 20
has "Sending turns" && bad "still Live 25 s after Maps stopped" || ok "back to idle"
shot idle

echo "6. Settings, alerts, bike sheet, rename, Test my bike"
# Maps may still sit in picture-in-picture: bring Pillion to the front so the dump is Pillion's.
"${ADB[@]}" shell am force-stop $MAPS
"${ADB[@]}" shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
wait_for "Where to" 8
tap "Settings" && sleep 1
has "Pair another bike" && has "Console alerts" && has "About" && ok "Settings: three groups" || bad "Settings rows"
lacks "Send feedback" && ok "feedback only in About" || bad "Send feedback still in Settings"
shot settings
tap "Console alerts" && sleep 1
has "Caller name and missed calls" && ok "alerts: Calls merged" || bad "alerts: no merged Calls row"
lacks "Missed calls" && ok "alerts: 5 switches" || bad "alerts: Missed calls still separate"
shot alerts
back
tap "Xpulse 210" && sleep 1
has "Rename" && ok "bike sheet: Rename" || bad "bike sheet: no Rename"
lacks "Switch bike" && lacks "Reconnect" && ok "bike sheet: no Switch / Reconnect" || bad "bike sheet: old rows"
shot bike-sheet
tap "Rename" && sleep 1
has "Rename bike" && has "Only changes the name" && ok "rename sheet" || bad "rename sheet"
shot rename
back # the rename sheet replaced the bike sheet: one Back is Settings again
if tap "Test my bike"; then
  sleep 2
  has "Advanced" && has "What you should see" && ok "Test my bike (43)" || bad "Test my bike screen"
  shot test-my-bike
  tap "Advanced" && sleep 2
  has "DEBUG" && has "Navigation" && ok "Advanced (44)" || bad "Advanced screen"
  reach "Saved logs\|Open logs folder" && ok "Advanced scrolls to the end" || bad "Advanced: can't reach the bottom"
  shot advanced
  back; back
else
  bad "no Test my bike row in Settings (dev build)"
fi
back

echo "7. Largest font: every screen still scrolls to its end"
"${ADB[@]}" shell settings put system font_scale 2.0
sleep 2
"${ADB[@]}" shell am force-stop $PKG
"${ADB[@]}" shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
wait_for "Where to" 10 && ok "Home at 200 %" || bad "Home at 200 %"
shot home-font2
reach "READY" && ok "Home: mirror reachable" || bad "Home: mirror not reachable at 200 %"
shot home-font2-end
tap "Settings" && sleep 1
reach "About" && ok "Settings: About reachable" || bad "Settings at 200 %"
shot settings-font2
tap "Console alerts" && sleep 1
reach "Now playing" && ok "alerts: last row reachable" || bad "alerts at 200 %"
shot alerts-font2
back; back
tap "Xpulse 210" && sleep 1
reach "Forget this bike" && ok "bike sheet: Forget reachable" || bad "bike sheet at 200 %"
shot bike-sheet-font2
back
"${ADB[@]}" shell settings put system font_scale 1.0

echo "8. Welcome (fresh install state)"
"${ADB[@]}" shell am broadcast -f 32 -a $PKG.SMOKE -p $PKG --es do fresh >/dev/null
"${ADB[@]}" shell am force-stop $PKG
"${ADB[@]}" shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
wait_for "Get started" 10 && ok "Welcome" || bad "Welcome not shown"
has "LINKING RD" && has "Your console" && ok "Welcome: mirror + flow line" || bad "Welcome: mirror missing"
has "Not affiliated with Hero MotoCorp" && ok "Welcome: unofficial line" || bad "Welcome: unofficial line missing"
shot welcome

echo "9. Clean up"
"${ADB[@]}" shell am broadcast -f 32 -a $PKG.SMOKE -p $PKG --es do forget >/dev/null
"${ADB[@]}" shell svc power stayon false
crash=$("${ADB[@]}" logcat -d -b crash | grep -A5 "Process: $PKG" | head -20)
[ -z "$crash" ] && ok "no crash" || { bad "crash"; echo "$crash"; }

echo
[ $fail -eq 0 ] && echo "Smoke test passed. Screens in $OUT/" || echo "Smoke test: $fail check(s) failed. Screens in $OUT/"
exit $fail
