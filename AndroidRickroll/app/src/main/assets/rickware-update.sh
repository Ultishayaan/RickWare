#!/system/bin/sh
# RickWare auto-update installer. Runs as root, detached from the app, so it
# survives the package being replaced mid-install.
#
# The app writes:
#   /data/local/tmp/rickware-update.apk  (new APK, downloaded from the release)
#   /data/local/tmp/rickware-update.sh   (this file)
# and starts it with setsid.

PKG="com.rickroll.prank"
UPD="/data/local/tmp/rickware-update.apk"
PAYLOAD="/data/local/tmp/rickware.apk"
BAK="/data/local/tmp/rickware-prefs"
PIDFILE="/data/local/tmp/rickware-watchdog.pid"
DAEMON="/data/local/tmp/rickware-watchdog.sh"
A11Y="$PKG/com.rickroll.prank.RickrollAccessibilityService"
LOG="/data/local/tmp/rickware-update.log"

exec >> "$LOG" 2>&1
echo "--- update $(date '+%Y-%m-%d %H:%M:%S') ---"

[ -f "$UPD" ] || { echo "missing $UPD"; exit 1; }

# Pause the watchdog loop so it cannot race the install.
if [ -f "$PIDFILE" ]; then
    kill "$(cat "$PIDFILE")" 2>/dev/null
fi
rm -f "$PIDFILE"

d="/data/user/0/$PKG"
[ -d "$d" ] || d="/data/data/$PKG"
if [ -d "$d/shared_prefs" ]; then
    mkdir -p "$BAK"
    cp -f "$d/shared_prefs/"*.xml "$BAK"/ 2>/dev/null
fi

out="$(pm install -r -g "$UPD" 2>&1)"
echo "$out"
case "$out" in
    *Success*)
        echo "in-place update OK"
        ;;
    *)
        # Signing key changed (CI debug builds) or the APK was downgraded:
        # a full reinstall is the only way forward. Restore the settings.
        echo "in-place update failed, reinstalling"
        pm uninstall "$PKG" >/dev/null 2>&1
        pm install -g "$UPD"

        d="/data/user/0/$PKG"
        [ -d "$d" ] || d="/data/data/$PKG"
        if [ -d "$BAK" ] && [ -d "$d" ]; then
            mkdir -p "$d/shared_prefs"
            cp -f "$BAK/"*.xml "$d/shared_prefs"/ 2>/dev/null
            uid="$(stat -c %u "$d" 2>/dev/null)"
            [ -n "$uid" ] && chown -R "$uid:$uid" "$d" 2>/dev/null
            restorecon -R "$d" 2>/dev/null
        fi
        if [ -d "$d" ]; then
            mkdir -p "$d/files" 2>/dev/null
            printf '1' > "$d/files/reinstalled" 2>/dev/null
            uid="$(stat -c %u "$d" 2>/dev/null)"
            [ -n "$uid" ] && chown "$uid:$uid" "$d/files/reinstalled" 2>/dev/null
            restorecon "$d/files/reinstalled" 2>/dev/null
        fi
        ;;
esac

# Keep the daemon's reinstall payload in sync with the installed version.
cp -f "$UPD" "$PAYLOAD" 2>/dev/null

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

rm -f "$UPD"

# Bring the watchdog loop back if it was provisioned.
[ -f "$DAEMON" ] && sh "$DAEMON" --start >/dev/null 2>&1

echo "--- done ---"
