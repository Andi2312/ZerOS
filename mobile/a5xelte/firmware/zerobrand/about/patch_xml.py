# -*- coding: utf-8 -*-
"""Rebuild Settings' "Android version" screen (res/xml/firmware_version.xml).

Two things are done to the original compiled layout:

1. The "LineageOS version" row is titled
       @*lineageos.platform:string/lineage_version
   lineageos.platform is a shared library, and Android 10 does not apply RRO
   overlays to shared library resources (the idmap is built, but Settings never
   loads the library through an overlaid AssetManager). So the title reference
   is pointed at a Settings string instead (0x7f1207de, keywords_android_version,
   which is never drawn); our overlay redefines that string as "Версия ZerOS".

2. The "LineageOS API level" row (key lineage_api_version) is removed: the
   element and its matching end tag are cut out and the XML chunk size fixed.

The result is put into our own static overlay, which replaces the layout for
Settings. Called by build.ps1 with the original layout (firmware_version.bin).
"""
import struct
import sys
import zipfile

TARGET_REF = 0x3F090012  # lineageos.platform:string/lineage_version
NEW_REF = 0x7F1207DE     # com.android.settings:string/keywords_android_version

START_ELEMENT = 0x0102
END_ELEMENT = 0x0103


def read_strings(data, off):
    _typ, hsize, _size = struct.unpack_from('<HHI', data, off)
    count, _styles, flags, sstart, _stystart = struct.unpack_from('<IIIII', data, off + 8)
    utf8 = bool(flags & 0x100)
    offs = struct.unpack_from('<%dI' % count, data, off + hsize)
    base = off + sstart
    out = []
    for o in offs:
        q = base + o
        if utf8:
            n = data[q]
            q += 1
            if n & 0x80:
                n = ((n & 0x7f) << 8) | data[q]
                q += 1
            n2 = data[q]
            q += 1
            if n2 & 0x80:
                q += 1
            out.append(data[q:q + n].decode('utf-8', 'replace'))
        else:
            n = struct.unpack_from('<H', data, q)[0]
            q += 2
            if n & 0x8000:
                n = ((n & 0x7fff) << 16) | struct.unpack_from('<H', data, q)[0]
                q += 2
            out.append(data[q:q + n * 2].decode('utf-16-le', 'replace'))
    return out


def iter_chunks(data):
    _typ, hsize, size = struct.unpack_from('<HHI', data, 0)
    off = hsize
    while off < size:
        t, hs, sz = struct.unpack_from('<HHI', data, off)
        if sz == 0:
            break
        yield off, t, hs, sz
        off += sz


def element_key(data, strings, off):
    """(element name, attribute list) for a start element chunk."""
    _ns, name, a_start, a_size, a_count = struct.unpack_from('<IIHHH', data, off + 16)
    ename = strings[name] if name < len(strings) else ''
    attrs = []
    for i in range(a_count):
        ao = off + 16 + a_start + i * a_size
        _ans, a_name, raw = struct.unpack_from('<III', data, ao)
        v_size, _res0, v_type, v_data = struct.unpack_from('<HBBI', data, ao + 12)
        aname = strings[a_name] if a_name < len(strings) else ''
        raws = strings[raw] if raw < len(strings) else None
        attrs.append((aname, raws, ao, v_type, v_data))
    return ename, attrs


def find_preference(data, strings, key):
    for off, t, _hs, _sz in iter_chunks(data):
        if t != START_ELEMENT:
            continue
        _ename, attrs = element_key(data, strings, off)
        if any(a[0] == 'key' and a[1] == key for a in attrs):
            return off, attrs
    return None, None


def patch_title(data):
    strings = None
    for off, t, _hs, _sz in iter_chunks(data):
        if t == 0x0001 and strings is None:
            strings = read_strings(data, off)
    off, attrs = find_preference(data, strings, 'lineage_version')
    if off is None:
        raise SystemExit('lineage_version preference not found in the layout')
    for aname, _raws, ao, v_type, v_data in attrs:
        if aname != 'title':
            continue
        if v_type != 0x01 or v_data != TARGET_REF:
            raise SystemExit('unexpected title value: type=0x%02x data=0x%08x'
                             % (v_type, v_data))
        out = bytearray(data)
        struct.pack_into('<I', out, ao + 16, NEW_REF)
        print('patched title at 0x%x: 0x%08x -> 0x%08x' % (ao + 16, TARGET_REF, NEW_REF))
        return bytes(out)
    raise SystemExit('lineage_version preference has no title')


def remove_preference(data, key):
    strings = None
    for off, t, _hs, _sz in iter_chunks(data):
        if t == 0x0001 and strings is None:
            strings = read_strings(data, off)
    start, _attrs = find_preference(data, strings, key)
    if start is None:
        raise SystemExit('%s preference not found in the layout' % key)

    end = None
    depth = 1
    for off, t, _hs, sz in iter_chunks(data):
        if off <= start:
            continue
        if t == START_ELEMENT:
            depth += 1
        elif t == END_ELEMENT:
            depth -= 1
            if depth == 0:
                end = (off, sz)
                break
    if end is None:
        raise SystemExit('end tag for %s not found' % key)

    start_size = struct.unpack_from('<I', data, start + 4)[0]
    end_off, end_size = end
    out = bytearray(data[:start] + data[start + start_size:end_off] + data[end_off + end_size:])
    struct.pack_into('<I', out, 4, len(out))
    print('removed %s: -%d bytes (0x%x..0x%x, 0x%x..0x%x)'
          % (key, start_size + end_size, start, start + start_size, end_off,
             end_off + end_size))
    return bytes(out)


def main():
    if len(sys.argv) != 4:
        raise SystemExit('usage: patch_xml.py <base.apk> <firmware_version.bin> <out.apk>')
    apk, layout_path, out_path = sys.argv[1:]
    data = open(layout_path, 'rb').read()
    data = patch_title(data)
    data = remove_preference(data, 'lineage_api_version')

    with zipfile.ZipFile(apk) as src, zipfile.ZipFile(out_path, 'w') as dst:
        seen = False
        for info in src.infolist():
            payload = src.read(info.filename)
            if info.filename == 'res/xml/firmware_version.xml':
                payload = data
                seen = True
            dst.writestr(info, payload)
        if not seen:
            raise SystemExit('res/xml/firmware_version.xml missing from the built APK')
    print('OK', out_path)


if __name__ == '__main__':
    main()
