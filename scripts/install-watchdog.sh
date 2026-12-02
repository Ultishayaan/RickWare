#!/system/bin/sh
# RickWare watchdog installer - run ON THE DEVICE as root.
#
#   1. adb push AndroidRickroll/watchdog/build/outputs/apk/debug/watchdog-debug.apk /data/local/tmp/
#   2. adb push AndroidRickroll/app/build/outputs/apk/debug/app-debug.apk /data/local/tmp/rickware.apk
#   3. adb push scripts/install-watchdog.sh /data/local/tmp/
#   4. adb shell su -c "sh /data/local/tmp/install-watchdog.sh /data/local/tmp/watchdog-debug.apk"
#
# The second argument is optional; if omitted the watchdog downloads the
# latest RickWare APK from the GitHub release the first time it needs it.

set -e

WATCHDOG_APK="$1"
MAIN_APK="$2"

if [ -z "$WATCHDOG_APK" ] || [ ! -f "$WATCHDOG_APK" ]; then
    echo "usage: install-watchdog.sh <watchdog.apk> [main.apk]"
    exit 1
fi

pm install -r -g "$WATCHDOG_APK" >/dev/null
echo "watchdog installed"

if [ -n "$MAIN_APK" ] && [ -f "$MAIN_APK" ]; then
    cp -f "$MAIN_APK" /data/local/tmp/rickware.apk
    chmod 644 /data/local/tmp/rickware.apk
    echo "payload stored at /data/local/tmp/rickware.apk"
fi

am start -n com.rickroll.watchdog/.SetupActivity >/dev/null 2>&1 || true
echo "provisioning started (root daemon, boot hook, hiding)"
