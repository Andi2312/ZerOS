# -*- coding: utf-8 -*-
"""Re-title the Settings "firmware version" screen for the TK-P86 GSI overlay.

The stock layout takes a few titles from the lineageos.platform shared library
(0x3f09xxxx references). A static RRO cannot overlay a shared library on
Android 10, and the library resource ids are build specific, so on a GSI those
rows show unrelated strings.

This script takes the layout compiled into the device's own Settings.apk,
appends plain-text titles to its string pool and points the affected rows at
them. Everything else (keys, controllers, summaries) stays exactly as in the
build the overlay targets, so no id guessing is involved.

    python patch_titles.py <firmware_version.bin> <out.bin>
"""
import struct
import sys

START_ELEMENT = 0x0102
END_ELEMENT = 0x0103
TYPE_STRING = 0x03

# preference key -> new title
TITLES = {
    'lineage_version': 'Версия ZerOS',
    'vendor_security_key': 'Исправления безопасности производителя',
    'os_build_date': 'Дата сборки',
}

# rows dropped from the screen: on a GSI the API level row only repeats the
# platform API level through a library string that cannot be overlaid
DROP = ('lineage_api_version',)


def read_pool(data, off):
    _typ, hsize, _size = struct.unpack_from('<HHI', data, off)
    count, style_count, flags, sstart, stystart = struct.unpack_from(
        '<IIIII', data, off + 8)
    utf8 = bool(flags & 0x100)
    offs = struct.unpack_from('<%dI' % count, data, off + hsize)
    base = off + sstart
    out = []
    for o in offs:
        q = base + o
        if utf8:
            # UTF-8 pools store the character count first, then the byte count.
            n = data[q]
            q += 1
            if n & 0x80:
                q += 1
            n = data[q]
            q += 1
            if n & 0x80:
                n = ((n & 0x7f) << 8) | data[q]
                q += 1
            out.append(data[q:q + n].decode('utf-8', 'replace'))
        else:
            n = struct.unpack_from('<H', data, q)[0]
            q += 2
            if n & 0x8000:
                n = ((n & 0x7fff) << 16) | struct.unpack_from('<H', data, q)[0]
                q += 2
            out.append(data[q:q + n * 2].decode('utf-16-le', 'replace'))
    return out, utf8, hsize, style_count


def encode_strings(strings, utf8):
    blob = bytearray()
    offsets = []
    for s in strings:
        offsets.append(len(blob))
        if utf8:
            raw = s.encode('utf-8')
            chars = len(s)
            if chars > 0x7f:
                blob += bytes([0x80 | (chars >> 8), chars & 0xff])
            else:
                blob.append(chars)
            n = len(raw)
            if n > 0x7f:
                blob += bytes([0x80 | (n >> 8), n & 0xff])
            else:
                blob.append(n)
            blob += raw + b'\x00'
        else:
            blob += struct.pack('<H', len(s)) + s.encode('utf-16-le') + b'\x00\x00'
    while len(blob) % 4:
        blob += b'\x00'
    return offsets, bytes(blob)


def build_pool(old_strings, utf8, style_count, chunk_start):
    """Return the rebuilt pool chunk and the old chunk length."""
    _t, hsize, old_size = struct.unpack_from('<HHI', chunk_start, 0)
    count = len(old_strings)
    offsets, blob = encode_strings(old_strings, utf8)
    strings_start = hsize + 4 * (count + style_count)
    size = strings_start + len(blob)
    head = struct.pack('<HHI', 0x0001, hsize, size)
    head += struct.pack('<IIIII', count, 0, 0x100 if utf8 else 0,
                        strings_start, 0)
    if style_count:
        head += b'\x00' * (4 * style_count)
    return head + b''.join(struct.pack('<I', o) for o in offsets) + blob, old_size


def iter_chunks(data, start, end):
    off = start
    while off < end:
        t, hs, sz = struct.unpack_from('<HHI', data, off)
        if sz == 0:
            break
        yield off, t, hs, sz
        off += sz


def element(data, strings, off):
    _ns, name, a_start, a_size, a_count = struct.unpack_from(
        '<IIHHH', data, off + 16)
    attrs = []
    for i in range(a_count):
        ao = off + 16 + a_start + i * a_size
        _ans, a_name, raw = struct.unpack_from('<III', data, ao)
        attrs.append({
            'name': strings[a_name] if a_name < len(strings) else '',
            'raw': strings[raw] if raw and raw < len(strings) else None,
            'off': ao,
        })
    return strings[name] if name < len(strings) else '', attrs


def remove_element(data, key):
    """Cut the element with this key (and its end tag) out of the layout."""
    data = bytearray(data)
    _typ, hsize, _size = struct.unpack_from('<HHI', data, 0)
    strings, _utf8, _hs, _style = read_pool(data, hsize)
    start = None
    for off, t, _hs, _sz in iter_chunks(data, hsize + struct.unpack_from('<I', data, hsize + 4)[0], len(data)):
        if t != START_ELEMENT:
            continue
        _name, attrs = element(data, strings, off)
        if any(a['name'] == 'key' and a['raw'] == key for a in attrs):
            start = off
            break
    if start is None:
        raise SystemExit('%s preference not found in the layout' % key)

    depth = 1
    end = None
    first_size = struct.unpack_from('<I', data, start + 4)[0]
    for off, t, _hs, sz in iter_chunks(data, start + first_size, len(data)):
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
    print('dropped %s (-%d bytes)' % (key, start_size + end_size))
    return out


def main():
    if len(sys.argv) != 3:
        raise SystemExit('usage: patch_titles.py <firmware_version.bin> <out.bin>')
    src, dst = sys.argv[1:]

    data = bytearray(open(src, 'rb').read())
    for key in DROP:
        data = remove_element(data, key)

    _typ, hsize, _size = struct.unpack_from('<HHI', data, 0)
    pool_off = hsize

    strings, utf8, _hsize, style_count = read_pool(data, pool_off)
    if style_count:
        raise SystemExit('unexpected %d string styles in the pool' % style_count)
    new_strings = list(strings)
    title_index = {}
    for key, text in TITLES.items():
        title_index[key] = len(new_strings)
        new_strings.append(text)

    patched = 0
    body_start = pool_off + struct.unpack_from('<I', data, pool_off + 4)[0]
    for off, t, _hs, _sz in iter_chunks(data, body_start, len(data)):
        if t != START_ELEMENT:
            continue
        _name, attrs = element(data, strings, off)
        key = next((a['raw'] for a in attrs if a['name'] == 'key'), None)
        if key not in title_index:
            continue
        for a in attrs:
            if a['name'] != 'title':
                continue
            struct.pack_into('<I', data, a['off'] + 8, title_index[key])
            struct.pack_into('<HBB', data, a['off'] + 12, 8, 0, TYPE_STRING)
            struct.pack_into('<I', data, a['off'] + 16, title_index[key])
            patched += 1
            print('%s -> "%s"' % (key, TITLES[key]))
        del title_index[key]

    if title_index:
        raise SystemExit('preferences not found: %s' % ', '.join(title_index))

    pool, old_pool_size = build_pool(new_strings, utf8, style_count,
                                     bytes(data[pool_off:]))
    out = bytes(data[:pool_off]) + pool + bytes(data[pool_off + old_pool_size:])
    out = bytearray(out)
    struct.pack_into('<I', out, 4, len(out))

    open(dst, 'wb').write(bytes(out))
    print('patched %d titles, %d bytes' % (patched, len(out)))


if __name__ == '__main__':
    main()
