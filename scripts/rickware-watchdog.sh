#!/system/bin/sh
# RickWare watchdog daemon - runs as root.
#
# Reinstalls com.rickroll.prank whenever it disappears and restores the
# settings backup, overlay permission and accessibility service so the prank
# keeps working after the app is deleted.
#
# Modes:
#   (none)   run the watch loop in the foreground
#   --once   one check now, then exit
#   --start  background the loop if it is not already running
#   --stop   kill the loop and remove the boot hook
#
# This file is embedded in the watchdog APK and copied to
# /data/local/tmp/rickware-watchdog.sh (and /data/adb/service.d when
# Magisk/KernelSU is present).

PKG="com.rickroll.prank"
WD_PKG="com.rickroll.watchdog"
APK="/data/local/tmp/rickware.apk"
WD_APK="/data/local/tmp/rickware-watchdog.apk"
PREF_BAK="/data/local/tmp/rickware-prefs"
PIDFILE="/data/local/tmp/rickware-watchdog.pid"
LOG="/data/local/tmp/rickware-watchdog.log"
HOOK="/data/adb/service.d/rickware-watchdog.sh"
A11Y="$PKG/com.rickroll.prank.RickrollAccessibilityService"
INTERVAL=15
BACKUP_EVERY=20

log() { echo "$(date '+%Y-%m-%d %H:%M:%S') $*" >> "$LOG"; }

installed() {
    [ -n "$(ls -d /data/app/*/"$PKG"-* 2>/dev/null | head -n 1)" ]
}

watchdog_installed() {
    [ -n "$(ls -d /data/app/*/"$WD_PKG"-* 2>/dev/null | head -n 1)" ]
}

data_dir() {
    if [ -d "/data/user/0/$PKG" ]; then echo "/data/user/0/$PKG"; else echo "/data/data/$PKG"; fi
}

# Leaves a marker inside the prank app's data dir (consumed by the app).
mark() {
    d="$(data_dir)"
    [ -d "$d/files" ] || return 0
    printf '1' > "$d/files/$1" 2>/dev/null
    uid="$(stat -c %u "$d" 2>/dev/null)"
    [ -n "$uid" ] && chown "$uid:$uid" "$d/files/$1" 2>/dev/null
    restorecon "$d/files/$1" 2>/dev/null
}

backup_prefs() {
    d="$(data_dir)"
    [ -d "$d/shared_prefs" ] || return 0
    mkdir -p "$PREF_BAK" 2>/dev/null
    cp -f "$d/shared_prefs/"*.xml "$PREF_BAK"/ 2>/dev/null
}

restore_state() {
    d="$(data_dir)"
    if [ -d "$PREF_BAK" ] && [ -d "$d" ]; then
        mkdir -p "$d/shared_prefs"
        cp -f "$PREF_BAK/"*.xml "$d/shared_prefs"/ 2>/dev/null
        uid="$(stat -c %u "$d" 2>/dev/null)"
        [ -n "$uid" ] && chown -R "$uid:$uid" "$d" 2>/dev/null
        restorecon -R "$d" 2>/dev/null
    fi

    # Tell the app it was just reinstalled so it can show the welcome-back
    # prank and skip the warm-up delays. Written before the accessibility
    # service is re-enabled so the app cannot miss it.
    if [ -d "$d" ]; then
        mkdir -p "$d/files" 2>/dev/null
        mark "reinstalled"
    fi

    appops set "$PKG" SYSTEM_ALERT_WINDOW allow 2>/dev/null
    cur="$(settings get secure enabled_accessibility_services 2>/dev/null)"
    case "$cur" in
        *"$A11Y"*) ;;
        *)
            [ "$cur" = "null" ] && cur=""
            if [ -n "$cur" ]; then new="$cur:$A11Y"; else new="$A11Y"; fi
            settings put secure enabled_accessibility_services "$new" 2>/dev/null
            settings put secure accessibility_enabled 1 2>/dev/null
            ;;
    esac
}

reinstall() {
    if [ ! -f "$APK" ]; then
        log "payload missing at $APK - cannot reinstall"
        return 1
    fi
    log "reinstalling $PKG"
    pm install -r -g "$APK" >> "$LOG" 2>&1
    sleep 2
    if installed; then
        restore_state
        log "reinstall OK"
    else
        log "reinstall FAILED"
    fi
}

# Bring the watchdog back if it was deleted. The watchdog saves a copy of its
# own APK here, so this only runs on devices where it really was installed.
restore_watchdog() {
    [ -f "$WD_APK" ] || return 0
    log "reinstalling $WD_PKG"
    pm install -r -g "$WD_APK" >> "$LOG" 2>&1
    sleep 1
    if watchdog_installed; then
        log "watchdog reinstall OK"
        mark "watchdog_restored"
        # Re-provision (re-push scripts, hide again) through the invisible setup.
        am start -n "$WD_PKG/.SetupActivity" >/dev/null 2>&1
    else
        log "watchdog reinstall FAILED"
    fi
}

case "$1" in
    --once)
        installed || reinstall
        watchdog_installed || restore_watchdog
        exit 0
        ;;
    --start)
        if [ -f "$PIDFILE" ] && kill -0 "$(cat "$PIDFILE")" 2>/dev/null; then
            exit 0
        fi
        if command -v setsid >/dev/null 2>&1; then
            setsid sh "$0" >/dev/null 2>&1 &
        else
            nohup sh "$0" >/dev/null 2>&1 &
        fi
        echo $! > "$PIDFILE"
        exit 0
        ;;
    --stop)
        [ -f "$PIDFILE" ] && kill "$(cat "$PIDFILE")" 2>/dev/null
        rm -f "$PIDFILE" "$HOOK" "$WD_APK"
        exit 0
        ;;
esac

[ -f "$LOG" ] && [ "$(wc -c < "$LOG")" -gt 65536 ] && tail -n 200 "$LOG" > "$LOG.tmp" && mv "$LOG.tmp" "$LOG"

echo $$ > "$PIDFILE"
backup_prefs
n=0
while :; do
    if installed; then
        n=$((n + 1))
        [ $((n % BACKUP_EVERY)) -eq 0 ] && backup_prefs
    else
        reinstall
    fi
    watchdog_installed || restore_watchdog
    sleep "$INTERVAL"
done
