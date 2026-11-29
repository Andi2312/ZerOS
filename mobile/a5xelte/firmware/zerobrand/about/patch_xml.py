# -*- coding: utf-8 -*-
"""Point the "LineageOS version" row of Settings to a Settings string we overlay.

Settings builds that row in res/xml/firmware_version.xml with
    android:title="@*lineageos.platform:string/lineage_version"
(lineageos.platform is a shared library, and Android 10 does not apply RRO
overlays to shared library resources, so the title cannot be overlaid
directly). We take the original compiled layout, change that one title
reference to a Settings string (0x7f1207de, keywords_android_version, which is
never drawn), and put the result into our own static overlay. The overlay also
redefines that string as "Версия ZerOS", so the row reads ZerOS.

Called by build.ps1 with the unsigned APK and the original layout.
"""
import struct
import sys
import zipfile

TARGET_REF = 0x3F090012  # lineageos.platform:string/lineage_version
NEW_REF = 0x7F1207DE     # com.android.settings:string/keywords_android_version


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


def patch_layout(data):
    """Return a copy of the compiled XML with the lineage_version title fixed."""
    _typ, hsize, size = struct.unpack_from('<HHI', data, 0)
    strings = None
    off = hsize
    while off < size:
        t, _hs, sz = struct.unpack_from('<HHI', data, off)
        if t == 0x0001 and strings is None:
            strings = read_strings(data, off)
        elif t == 0x0102:
            _ns, name, a_start, a_size, a_count = struct.unpack_from('<IIHHH', data, off + 16)
            ename = strings[name] if strings and name < len(strings) else ''
            attrs = []
            for i in range(a_count):
                ao = off + 16 + a_start + i * a_size
                _ans, a_name, raw = struct.unpack_from('<III', data, ao)
                v_size, _res0, v_type, v_data = struct.unpack_from('<HBBI', data, ao + 12)
                aname = strings[a_name] if strings and a_name < len(strings) else ''
                raws = strings[raw] if strings and raw < len(strings) else None
                attrs.append((aname, raws, ao, v_type, v_data))
            is_lineage = any(a[0] == 'key' and a[1] == 'lineage_version' for a in attrs)
            if is_lineage:
                for aname, _raws, ao, v_type, v_data in attrs:
                    if aname != 'title':
                        continue
                    if v_type != 0x01 or v_data != TARGET_REF:
                        raise SystemExit('unexpected title value: type=0x%02x data=0x%08x'
                                         % (v_type, v_data))
                    out = bytearray(data)
                    struct.pack_into('<I', out, ao + 16, NEW_REF)
                    print('patched title at 0x%x: 0x%08x -> 0x%08x'
                          % (ao + 16, TARGET_REF, NEW_REF))
                    return bytes(out)
        if sz == 0:
            break
        off += sz
    raise SystemExit('lineage_version preference not found in the layout')


def main():
    if len(sys.argv) != 4:
        raise SystemExit('usage: patch_xml.py <base.apk> <firmware_version.bin> <out.apk>')
    apk, layout_path, out_path = sys.argv[1:]
    patched = patch_layout(open(layout_path, 'rb').read())

    with zipfile.ZipFile(apk) as src, zipfile.ZipFile(out_path, 'w') as dst:
        seen = False
        for info in src.infolist():
            data = src.read(info.filename)
            if info.filename == 'res/xml/firmware_version.xml':
                data = patched
                seen = True
            dst.writestr(info, data)
        if not seen:
            raise SystemExit('res/xml/firmware_version.xml missing from the built APK')
    print('OK', out_path)


if __name__ == '__main__':
    main()
