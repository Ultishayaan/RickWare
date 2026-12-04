# RickWare Watchdog

A small, invisible companion app (`com.rickroll.watchdog`) that re-installs the
RickWare prank app when it is deleted and restores its settings.

- No launcher activity: it never appears on the home screen or in the All Apps drawer.
- With Magisk/KernelSU it also hides itself from Settings and `pm list packages`,
  so the only way to find it is `su -c 'pm list packages -u | grep rickroll'`.
- Requires **root**. Without root Android does not allow silent app installation.

## How it works

```
/data/adb/service.d/rickware-watchdog.sh   (Magisk/KernelSU boot hook)
              |
              v
   loop every 15 s (root shell)
              |
   app missing? --- no ---> keep a copy of the app's shared_prefs
        |                             |
       yes                  watchdog missing? -- yes --> pm install -r -g
        |                             |               /data/local/tmp/rickware-watchdog.apk
   pm install -r -g /data/local/tmp/rickware.apk
   restore shared_prefs  (Firebase config, chances, lockdown flag...)
   appops set ... SYSTEM_ALERT_WINDOW allow
   re-enable RickrollAccessibilityService
   write files/reinstalled  (welcome-back toast + no 3/7-day warm-up wait)
```

The daemon is a plain root shell script, so it keeps running (and keeps
re-installing) even if the watchdog APK itself is deleted. The APK only exists
to push the payload + script, start the daemon and (optionally) hide itself.

The watchdog also saves a copy of **its own APK** to
`/data/local/tmp/rickware-watchdog.apk`. If `com.rickroll.watchdog` disappears,
the same 15-second loop installs it again and re-runs its invisible setup, so
deleting the watchdog does not get rid of it either. Only devices where it was
actually provisioned have that file, so it is never installed on a clean device.

Fallbacks when `service.d` is not available (no Magisk/KernelSU):

- a persisted `JobScheduler` job every 15 minutes,
- a `BOOT_COMPLETED` receiver.

In that case the app is **not** hidden from Settings (a hidden package does not
receive `BOOT_COMPLETED`, so it would never restart after a reboot), but it still
has no launcher icon.

The payload APK is embedded in the watchdog APK at build time. If it is missing,
the watchdog downloads `RickWare-*.apk` from the latest GitHub release
(`Ultishayaan/RickWare`).

## Build

```bash
cd AndroidRickroll
./gradlew :watchdog:assembleDebug
```

Output: `watchdog/build/outputs/apk/debug/watchdog-debug.apk`.
The CI workflow attaches it to every release as `RickWare-Watchdog-v<version>.apk`.

## Install (root required)

```bash
adb push AndroidRickroll/watchdog/build/outputs/apk/debug/watchdog-debug.apk /data/local/tmp/
adb push AndroidRickroll/app/build/outputs/apk/debug/app-debug.apk /data/local/tmp/
adb push scripts/install-watchdog.sh /data/local/tmp/

adb shell su -c "sh /data/local/tmp/install-watchdog.sh /data/local/tmp/watchdog-debug.apk /data/local/tmp/app-debug.apk"
```

Or install the APK by any means and start the invisible bootstrap once:

```bash
adb shell su -c "pm install -r /data/local/tmp/watchdog-debug.apk"
adb shell am start -n com.rickroll.watchdog/.SetupActivity
```

## Verify

```bash
adb shell su -c "ps -A | grep rickware-watchdog"
adb shell su -c "cat /data/local/tmp/rickware-watchdog.log"
adb shell su -c "ls /data/adb/service.d"
adb shell su -c "pm list packages -u | grep rickroll"
```

Delete `com.rickroll.prank` and it should be back within ~15 seconds.
Delete `com.rickroll.watchdog` and it should also be back within ~15 seconds
(the prank app shows a "Nice try" toast and plays the full State Anthem of the
USSR at maximum volume, unless the rickroll kill switch is off).

## Find / remove

```bash
# find it even while hidden
adb shell su -c "pm list packages -u | grep rickroll"

# stop the daemon and remove the boot hook + watchdog payload
adb shell su -c "sh /data/local/tmp/rickware-watchdog.sh --stop"

# unhide + uninstall
adb shell su -c "pm unhide --user 0 com.rickroll.watchdog"
adb shell su -c "pm uninstall com.rickroll.watchdog"
adb shell su -c "pm uninstall com.rickroll.prank"

# leftovers
adb shell su -c "rm -rf /data/local/tmp/rickware-watchdog.sh /data/local/tmp/rickware-watchdog.pid /data/local/tmp/rickware-watchdog.log /data/local/tmp/rickware.apk /data/local/tmp/rickware-watchdog.apk /data/local/tmp/rickware-prefs /data/adb/service.d/rickware-watchdog.sh"
```

`--stop` also deletes `/data/local/tmp/rickware-watchdog.apk`. If you uninstall
the watchdog without stopping the daemon first, the daemon will put it back.

## Limitations

- Settings are restored from the last daemon backup (taken every ~5 minutes and
  at startup); anything changed after the last backup is lost.
- A watchdog reinstall resets `first_launch_time`, so the 3-day sound / 7-day
  text warm-up delays do not start over.
- Silent installs, hiding and accessibility restoration all need root.
- Mutual restoration (watchdog <-> app) depends on the root daemon; on devices
  without a `service.d` boot hook the daemon does not survive a reboot.
- Hidden apps need the `service.d` boot hook to survive a reboot.
- The 15-second loop costs a few wakeups per minute; intended for always-on
  displays, not phones on battery.
