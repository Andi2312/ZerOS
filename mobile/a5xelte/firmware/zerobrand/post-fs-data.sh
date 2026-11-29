#!/system/bin/sh
# Magisk раскладывает файлы модуля с контекстом system_file, а OverlayManager
# ждёт для /product/overlay тип vendor_overlay_file: иначе idmap не собирается
# и статические RRO-темы молча не применяются.
D=/data/adb/modules/zerobrand-a5xelte/system/product/overlay
chcon u:object_r:vendor_overlay_file:s0 "$D"/ZerOSAccent.apk "$D"/ZerOSFont.apk \
    "$D"/ZerOSShape.apk "$D"/ZerOSLogo.apk
