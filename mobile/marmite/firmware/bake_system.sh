#!/bin/bash
# Bake a ZerOS system.img for marmite (Wileyfox Swift 2) without a phone.
#
# Takes the previous system image and swaps in the ZerOS 1.2 payload:
#   - the ZeroUI apps (About, Battery, Themes, Setup, Updater)
#   - the 1.2-patched Settings.apk (Battery opens org.zeroc.battery)
#   - the priv-app whitelists (Setup + Updater)
#   - the build.prop version bump (ro.lineage.version, ro.build.display.id)
# then runs e2fsck + resize2fs -M and trims the file to the used blocks, so the
# result is a compact image the TWRP installer grows back with resize2fs.
#
# It runs in WSL and needs root (losetup/mount/e2fsck/resize2fs) plus python3
# for the security.selinux xattr. The base image is copied into the WSL file
# system first, so the working loop device never points at a drvfs path.
#
# Usage:
#   bake_system.sh --base <img> --out <img> --apkdir <dir> --version 1.2 \
#                  --settings <apk> --setup-whitelist <xml> --updater-whitelist <xml>
#
# Paths are WSL paths (/mnt/g/...). See build_all.ps1 for the Windows wrapper.

set -euo pipefail

BASE=; OUT=; APKDIR=; VERSION=1.2; SETTINGS=; SETUP_WL=; UPD_WL=
while [ $# -gt 0 ]; do
    case "$1" in
        --base)             BASE="$2"; shift 2;;
        --out)              OUT="$2"; shift 2;;
        --apkdir)           APKDIR="$2"; shift 2;;
        --version)          VERSION="$2"; shift 2;;
        --settings)         SETTINGS="$2"; shift 2;;
        --setup-whitelist)  SETUP_WL="$2"; shift 2;;
        --updater-whitelist) UPD_WL="$2"; shift 2;;
        *) echo "unknown argument: $1" >&2; exit 2;;
    esac
done
for v in BASE OUT APKDIR SETTINGS SETUP_WL UPD_WL; do
    [ -n "${!v}" ] || { echo "missing --${v,,}" >&2; exit 2; }
done
for f in "$BASE" "$SETTINGS" "$SETUP_WL" "$UPD_WL" \
         "$APKDIR/ZerOSAbout.apk" "$APKDIR/ZerOSBattery.apk" "$APKDIR/ZerOSThemes.apk" \
         "$APKDIR/ZerOSSetup.apk" "$APKDIR/ZerOSUpdater.apk"; do
    [ -f "$f" ] || { echo "not found: $f" >&2; exit 2; }
done

SUDO=; [ "$(id -u)" -ne 0 ] && SUDO=sudo

# /root is ext4 with plenty of space; /tmp is a small tmpfs.
WORK=$(mktemp -d /root/zerobake.XXXXXX)
LOOP=
cleanup() {
    if mountpoint -q "$WORK/m" 2>/dev/null; then $SUDO umount "$WORK/m" || true; fi
    if [ -n "$LOOP" ]; then $SUDO losetup -d "$LOOP" 2>/dev/null || true; fi
    rm -rf "$WORK"
}
trap cleanup EXIT

setctx() {
    $SUDO python3 -c \
      'import os,sys; os.setxattr(sys.argv[1], b"security.selinux", b"u:object_r:system_file:s0")' \
      "$1"
}
put() {  # put <src> <dst>
    $SUDO mkdir -p "$(dirname "$2")"
    $SUDO cp -f "$1" "$2"
    $SUDO chmod 644 "$2"
    $SUDO chown 0:0 "$2"
    setctx "$2"
    echo "  put $(echo "$2" | sed "s#$WORK/m##")"
}

echo "== copy base image into the WSL fs =="
cp "$BASE" "$WORK/system.img"

# The base image was shrunk with `resize2fs -M`, so it has no free blocks to
# add files into. Grow the file and the filesystem first; the bake shrinks it
# again at the end.
echo "== grow the image to make room =="
$SUDO truncate -s $(( $(stat -c %s "$WORK/system.img") + 268435456 )) "$WORK/system.img"
$SUDO resize2fs "$WORK/system.img" >/dev/null

LOOP=$($SUDO losetup -f --show "$WORK/system.img")
$SUDO mkdir -p "$WORK/m"
$SUDO mount "$LOOP" "$WORK/m"
M="$WORK/m"
if [ ! -d "$M/system/priv-app" ]; then
    echo "not a ZerOS system image (no /system/priv-app): $BASE" >&2
    exit 1
fi

echo "== ZeroUI apps =="
put "$APKDIR/ZerOSAbout.apk"   "$M/system/product/priv-app/ZerOSAbout/ZerOSAbout.apk"
put "$APKDIR/ZerOSThemes.apk"  "$M/system/product/priv-app/ZerOSThemes/ZerOSThemes.apk"
$SUDO mkdir -p "$M/system/priv-app/ZerOSBattery"
$SUDO chmod 755 "$M/system/priv-app/ZerOSBattery"
$SUDO chown 0:0 "$M/system/priv-app/ZerOSBattery"
setctx "$M/system/priv-app/ZerOSBattery"
echo "  mkdir /system/priv-app/ZerOSBattery"
put "$APKDIR/ZerOSBattery.apk" "$M/system/priv-app/ZerOSBattery/ZerOSBattery.apk"
put "$APKDIR/ZerOSSetup.apk"   "$M/system/priv-app/ZerOSSetup/ZerOSSetup.apk"
put "$APKDIR/ZerOSUpdater.apk" "$M/system/priv-app/Updater/Updater.apk"

echo "== patched Settings ($VERSION) =="
put "$SETTINGS" "$M/system/product/priv-app/Settings/Settings.apk"

echo "== priv-app whitelists =="
put "$SETUP_WL" "$M/system/etc/permissions/privapp-permissions-zerosetup.xml"
put "$UPD_WL"   "$M/system/etc/permissions/privapp-permissions-zeroupdater.xml"

echo "== build.prop version bump (ZerOS branding block only) =="
$SUDO python3 - "$M/system/build.prop" "$VERSION" <<'PY'
import io, sys
path, ver = sys.argv[1], sys.argv[2]
with io.open(path, encoding='utf-8') as f:
    lines = f.read().splitlines()

start = next((i for i, l in enumerate(lines) if l.startswith('# ZerOS I ')), None)
if start is None:
    sys.exit('build.prop: ZerOS branding block not found')

# Every version the ZerOS apps read:
#   About   -> ro.zeroc.version          (default was "1.1")
#   Updater -> ro.lineage.build.version  (fell back to "1.1")
want = {
    'ro.build.display.id': 'Zeros_marmite %s QzeroDcszerosone eng.wth.2026.2026 test-keys' % ver,
    'ro.lineage.version': ver,
    'ro.lineage.display.version': ver,
    'ro.lineage.build.version': ver,
    'ro.zeroc.version': ver,
}
seen = set()
for i in range(start, len(lines)):
    l = lines[i]
    if l.startswith('#'):
        if i == start:
            lines[i] = '# ZerOS I %s - branding. Added by hand; original values above are kept' % ver
        continue
    if '=' not in l:
        continue
    k = l.split('=', 1)[0]
    if k in want:
        lines[i] = '%s=%s' % (k, want[k])
        seen.add(k)
for k in want:                       # add props the block does not have yet
    if k not in seen:
        lines.insert(start + 1, '%s=%s' % (k, want[k]))
        seen.add(k)
with io.open(path, 'w', encoding='utf-8', newline='\n') as f:
    f.write('\n'.join(lines) + '\n')
print('build.prop branding ->', ver)
PY
grep -nE 'ZerOS I|ro\.build\.display\.id=Zeros|ro\.lineage\.(version|display|build)|ro\.zeroc\.version' "$M/system/build.prop"

echo "== touch app dirs (fresh package_cache) =="
for d in "$M/system/product/priv-app/ZerOSAbout" "$M/system/product/priv-app/ZerOSThemes" \
         "$M/system/priv-app/ZerOSBattery" "$M/system/priv-app/ZerOSSetup" \
         "$M/system/priv-app/Updater" "$M/system/product/priv-app/Settings"; do
    $SUDO touch "$d"
done

echo "== unmount =="
$SUDO sync
$SUDO umount "$M"
$SUDO losetup -d "$LOOP"; LOOP=

echo "== e2fsck =="
$SUDO e2fsck -f -y "$WORK/system.img" >/dev/null 2>&1 || true

echo "== resize2fs -M =="
$SUDO resize2fs -M "$WORK/system.img" 2>&1 | tail -2

BS=$($SUDO tune2fs -l "$WORK/system.img" | awk -F: '/Block size/ {gsub(/ /,"",$2); print $2}')
BC=$($SUDO tune2fs -l "$WORK/system.img" | awk -F: '/Block count/ {gsub(/ /,"",$2); print $2}')
echo "block size=$BS block count=$BC -> $((BS*BC)) bytes"

mkdir -p "$(dirname "$OUT")"
$SUDO rm -f "$OUT"
$SUDO dd if="$WORK/system.img" of="$OUT" bs="$BS" count="$BC" status=none
$SUDO chmod 666 "$OUT"
echo "== done =="
ls -l "$OUT"
md5sum "$OUT"
