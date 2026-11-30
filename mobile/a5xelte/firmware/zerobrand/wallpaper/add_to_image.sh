#!/sbin/sh
# Put MitaWallpaper (the hidden winter wallpaper) into a ZerOS system image.
#
#   sh add_to_image.sh <system.img> [MitaWallpaper.apk]
#
# Run it in TWRP: the image is grown by 64 MB, the app goes to
# /system/product/priv-app/MitaWallpaper/ and the privileged permission
# whitelist to /system/product/etc/permissions/. a5xelte runs
# ro.control_privapp_permissions=enforce, so the app cannot get
# SET_WALLPAPER_COMPONENT without that file.
#
# The APK is built by marmite/firmware/zerowallpaper/build.ps1
# (zerowallpaper/dist/MitaWallpaper.apk); it is not in git (*.apk).
set -e

IMG=${1:?usage: add_to_image.sh <system.img> [MitaWallpaper.apk]}
APK=${2:-/sdcard/mitawallpaper/MitaWallpaper.apk}
XML=/sdcard/mitawallpaper/privapp-permissions-mitawallpaper.xml
LOOP=${LOOP:-/dev/block/loop0}
MNT=/mnt/zerosys

[ -f "$APK" ] || { echo "no apk: $APK"; exit 1; }
[ -f "$XML" ] || { echo "no whitelist: $XML"; exit 1; }

# 1. Grow the file by 64 MB, then let ext4 take the new space.
dd if=/dev/zero bs=1048576 count=64 >> "$IMG" 2>/dev/null
sync
losetup "$LOOP" "$IMG"
e2fsck -f -y "$LOOP" >/dev/null 2>&1 || true
resize2fs "$LOOP" 2>&1 | tail -1
losetup -d "$LOOP"

# 2. Copy the app and the whitelist in.
mkdir -p "$MNT"
mount -t ext4 -o rw,loop "$IMG" "$MNT"
trap 'sync; umount "$MNT" 2>/dev/null || true' EXIT

DEST="$MNT/system/product/priv-app/MitaWallpaper"
mkdir -p "$DEST" "$MNT/system/product/etc/permissions"
cp -f "$APK" "$DEST/MitaWallpaper.apk"
cp -f "$XML" "$MNT/system/product/etc/permissions/privapp-permissions-mitawallpaper.xml"

chown 0:0 "$DEST" "$DEST/MitaWallpaper.apk" \
      "$MNT/system/product/etc/permissions/privapp-permissions-mitawallpaper.xml"
chmod 0755 "$DEST"
chmod 0644 "$DEST/MitaWallpaper.apk" \
      "$MNT/system/product/etc/permissions/privapp-permissions-mitawallpaper.xml"
chcon u:object_r:system_file:s0 "$DEST" "$DEST/MitaWallpaper.apk" \
      "$MNT/system/product/etc/permissions/privapp-permissions-mitawallpaper.xml"

sync
umount "$MNT"
trap - EXIT

echo "done: $IMG"
