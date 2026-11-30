#!/system/bin/sh
# Write ZerOS I into the real system partition of a5xelte.
#
# Two ways to reach the partition, picked automatically:
#   * Android running (the usual case): the root mount is the system partition
#     itself, but Magisk's tmpfs hides /system/product/overlay and its bind
#     mounts hide the stock bootanimation. A plain `mount --bind /` gives a view
#     of the same filesystem without those submounts, so the real files are
#     written. Nothing changes for the running system until the next boot.
#   * TWRP (no Android): the block device is mounted directly, nothing shadows
#     it. Useful when the phone does not boot.
#
# Payload layout (see make_payload.py), mirrors the device tree:
#   system/build.prop                     ZerOS properties
#   system/media/bootanimation.zip        1080x1920 animation
#   system/product/overlay/ZerOS*.apk     static RRO overlays
#
# Usage:
#   sh install.sh [/data/local/tmp/zeros_payload] [block device]
#   KEEP_MODULE=1 ...   - only mark the Magisk module as disabled
set -e

PAYLOAD=${1:-/data/local/tmp/zeros_payload}
BLOCK=${2:-/dev/block/mmcblk0p20}
MNT=/mnt/zerosys
LOG=/data/local/tmp/zeros_install.log
GETPROP=/system/bin/getprop
[ -x "$GETPROP" ] || GETPROP=getprop

if [ "$($GETPROP sys.boot_completed 2>/dev/null)" != "1" ]; then
    LOG=/tmp/zeros_install.log
fi
exec >>"$LOG" 2>&1
echo "=== $(date) payload=$PAYLOAD block=$BLOCK keep_module=${KEEP_MODULE:-0}"

[ -f "$PAYLOAD/system/build.prop" ] || { echo "no payload at $PAYLOAD"; exit 1; }

mkdir -p "$MNT"

if [ "$($GETPROP sys.boot_completed 2>/dev/null)" = "1" ]; then
    MODE=android
    mount -o remount,rw / || { echo "cannot remount / rw"; exit 1; }
    mount --bind / "$MNT" || { echo "bind failed"; exit 1; }
    cleanup() { sync; umount "$MNT" 2>/dev/null || true; mount -o remount,ro / 2>/dev/null || true; }
else
    MODE=recovery
    [ -b "$BLOCK" ] || { echo "no block device $BLOCK"; exit 1; }
    umount /system_root 2>/dev/null || true
    umount /system 2>/dev/null || true
    umount "$MNT" 2>/dev/null || true
    mount -t ext4 -o rw "$BLOCK" "$MNT" || { echo "cannot mount $BLOCK"; exit 1; }
    cleanup() { sync; umount "$MNT" 2>/dev/null || true; }
fi
trap cleanup EXIT
echo "mode=$MODE"

SYS="$MNT/system"
[ -f "$SYS/build.prop" ] || { echo "$MNT does not look like a system image"; exit 1; }

# 1. Overlays. OverlayManager only accepts vendor_overlay_file here, otherwise
#    idmap is never built and static overlays are silently skipped.
cp -f "$PAYLOAD"/system/product/overlay/*.apk "$SYS/product/overlay/"
for apk in "$SYS"/product/overlay/ZerOS*.apk; do
    chown 0:0 "$apk"
    chmod 0644 "$apk"
    chcon u:object_r:vendor_overlay_file:s0 "$apk"
done

# 2. MitaWallpaper: hidden winter wallpaper app. It needs the privileged
#    SET_WALLPAPER_COMPONENT, so it lives in priv-app and the permission is
#    whitelisted (ro.control_privapp_permissions=enforce on this device).
mkdir -p "$SYS/product/priv-app/MitaWallpaper" "$SYS/product/etc/permissions"
cp -f "$PAYLOAD/system/product/priv-app/MitaWallpaper/MitaWallpaper.apk" \
      "$SYS/product/priv-app/MitaWallpaper/MitaWallpaper.apk"
cp -f "$PAYLOAD/system/product/etc/permissions/privapp-permissions-mitawallpaper.xml" \
      "$SYS/product/etc/permissions/privapp-permissions-mitawallpaper.xml"
chown 0:0 "$SYS/product/priv-app/MitaWallpaper" \
          "$SYS/product/priv-app/MitaWallpaper/MitaWallpaper.apk" \
          "$SYS/product/etc/permissions/privapp-permissions-mitawallpaper.xml"
chmod 0755 "$SYS/product/priv-app/MitaWallpaper"
chmod 0644 "$SYS/product/priv-app/MitaWallpaper/MitaWallpaper.apk" \
          "$SYS/product/etc/permissions/privapp-permissions-mitawallpaper.xml"
chcon u:object_r:system_file:s0 "$SYS/product/priv-app/MitaWallpaper" \
      "$SYS/product/priv-app/MitaWallpaper/MitaWallpaper.apk" \
      "$SYS/product/etc/permissions/privapp-permissions-mitawallpaper.xml"

# 3. Boot animation. bootanimation reads only stored entries (the payload keeps
#    them stored) and draws them by desc.txt size, hence 1080x1920.
cp -f "$PAYLOAD/system/media/bootanimation.zip" "$SYS/media/bootanimation.zip"
chown 0:0 "$SYS/media/bootanimation.zip"
chmod 0644 "$SYS/media/bootanimation.zip"
chcon u:object_r:system_file:s0 "$SYS/media/bootanimation.zip"

# 4. Properties. Keep the stock file next to it: init reads build.prop once at
#    boot, so the copy is only for reference and for restoring by hand.
[ -f "$SYS/build.prop.lineage" ] || cp -f "$SYS/build.prop" "$SYS/build.prop.lineage"
cp -f "$PAYLOAD/system/build.prop" "$SYS/build.prop"
chown 0:0 "$SYS/build.prop" "$SYS/build.prop.lineage"
chmod 0600 "$SYS/build.prop" "$SYS/build.prop.lineage"
chcon u:object_r:system_file:s0 "$SYS/build.prop" "$SYS/build.prop.lineage"

# 5. The Magisk module would shadow everything just written.
if [ "${KEEP_MODULE:-0}" = "1" ]; then
    touch /data/adb/modules/zerobrand-a5xelte/disable
    echo "module disabled"
else
    rm -rf /data/adb/modules/zerobrand-a5xelte /data/adb/modules_update/zerobrand-a5xelte
    echo "module removed"
fi

sync
echo "=== done"
ls -lZ "$SYS/product/overlay"/ZerOS*.apk "$SYS/media/bootanimation.zip" "$SYS/build.prop"
