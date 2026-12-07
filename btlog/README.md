# Pillion BT Log: guide

A separate, tiny app (`app.pillion.btlog`, about 60 KB, no INTERNET) that records Bluetooth to a text
file on the phone. We use it to fix Pillion bugs and to add new vehicles: someone with an unsupported
bike records one ride with their maker's app and sends us the file, and we read the protocol from it.

## Why it's a separate app
To see what *another* app (the Hero app) does, it needs **READ_LOGS**. Android only gives that
through a computer: `adb shell pm grant`. A normal user can't grant it from the phone, and Pillion
itself never needs it. So:
- Pillion stays clean: no log permission, nothing a rider has to set up with a computer.
- BT Log is a dev / support tool. It's handed out on request with this guide and never put in the
  Pillion release.
- Its recorder (`Recorder.kt`, `BikeTap.kt`) has no UI. If Pillion's dev flavour ever needs the
  bike-only mode (B below, which needs no adb), it can move over as is. The system-log mode stays here.

Build: `tools/btlog.sh`. It writes `build/dist/btlog-v<version>/` and
`~/Downloads/pillion-btlog-<v>.apk`. If a phone is on adb, it also installs the app and runs the
grants below.

## One-time setup (phone on USB, USB debugging on)
```
adb install -r -g pillion-btlog-0.1.0.apk
adb shell pm grant app.pillion.btlog android.permission.READ_LOGS
adb shell dumpsys deviceidle whitelist +app.pillion.btlog
```
1. Line 2 lets it read the whole system log, not just its own lines.
2. Line 3 stops battery saving from killing the recording mid-ride.
3. OPPO / OnePlus / realme (ColorOS): line 2 may fail with "Neither user 2000 nor current process has
   GRANT_RUNTIME_PERMISSIONS". Check first: `adb shell dumpsys package app.pillion.btlog | grep READ_LOGS`.
   On ColorOS 17 (CPH2723) `install -g` had already granted it, so the error didn't matter. If it really
   isn't granted, older ColorOS has Developer options → **Disable permission monitoring**.
4. OPPO / ColorOS also: Settings → Apps → Pillion BT Log → Battery → **Allow background activity**.

The app shows both commands (tap to copy) until both are done. After a phone reset or reinstall, run
them again.

## A. Record another app's ride (Hero app, or any maker's app)
1. Open BT Log. **Folder**: pick Documents, or make a new folder inside Download (Android won't let
   apps use Download itself).
2. **Bike: None**, so BT Log doesn't take the bike away from the other app.
3. **Record system log** on, **Only Bluetooth and these apps** on, **Pick apps** → the maker's app
   (Hero app is picked by default when installed).
4. Tap **Start**, then **Allow one-time access** when Android asks about device logs. A notification
   shows it's recording.
5. Open the maker's app, connect the bike, and do everything once: start navigation and ride a few
   turns, take a call and reject one, get an SMS, press every handlebar switch, turn the bike off and on.
6. Come back to BT Log and tap **Stop and save** (or **Stop** in the notification). **Share** sends
   the file.

Tip: while recording you can type a note ("pressed answer", "turned left at signal") and tap **Add**.
It goes into the file with the time, which makes the log much easier to read.

## B. Record the bike directly (bench, no other app)
1. Close the maker's app completely (the bike talks to one app at a time).
2. **Find bikes** → pick the bike. Start.
3. You get the adverts, every service / characteristic / handle, readable values (model, firmware),
   MTU, RSSI every 10 s, every connect and drop with its reason, and every notification in hex + text.
   Press each switch and add a note for each one.

On known Hero-style consoles it grants credits like Pillion does, so button events actually arrive.
This mode needs no adb.

## Comparing with Pillion
Record mode A twice on the same route: once with the Hero app, once with Pillion (pick Pillion under
**Pick apps**). Then diff the two files: write sizes and timing, MTU, connects and drops, what the
console sends back. This is how BUGS.md B1, B5, B7 and B8 get fixed.

## What it can't do
An Android app can't sniff another app's Bluetooth packets. In mode A the exact bytes show only if the
other app or the phone's Bluetooth stack logs them. OPPO's stack logs sizes, handles and timing, not
bytes. For exact bytes, also turn on Developer options → **Bluetooth HCI snoop log → Enabled**, toggle
Bluetooth off and on, ride, then `adb bugreport`, in the same session as BT Log.

## Privacy
Files can contain names and phone numbers (caller names show up in logs). They stay on the phone until
you share them. Check before sending. Logs never go into git (`.gitignore`).
