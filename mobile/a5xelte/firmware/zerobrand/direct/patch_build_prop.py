# -*- coding: utf-8 -*-
"""Turn the stock LineageOS 17.1 build.prop of a5xelte into the ZerOS I one.

The values are the same ones the Magisk module used to set with resetprop, so
the UI (About screen, LineageParts, Updater) does not change after the module
is gone. Only existing keys are rewritten; missing ones are appended, as init
reads build.prop top to bottom and the first definition of a ro.* key wins.

Usage:
    python patch_build_prop.py <stock build.prop> <out build.prop>
"""
import sys

TARGET = [
    ('ro.product.system.name', 'Zeros_a5xelte'),
    ('ro.product.name', 'Zeros_a5xelte'),
    ('ro.product.vendor.name', 'Zeros_a5xelte'),
    ('ro.product.odm.name', 'Zeros_a5xelte'),
    ('ro.build.display.id', 'Zeros_a5xelte 1.0-beta3 QzeroDcszerosone eng.wth.2026.2026 test-keys'),
    ('ro.build.flavor', 'Zeros_a5xelte'),
    ('ro.lineage.device', 'a5xelte'),
    ('ro.lineage.version', '1.0-beta3'),
    ('ro.lineage.display.version', '1.0-beta3'),
    ('ro.lineage.releasetype', 'OFFICIAL'),
    ('ro.lineage.build.version', '1.0-beta3'),
    ('ro.lineage.build.version.plat.sdk', '1'),
    ('ro.lineage.build.version.plat.rev', '0'),
    ('ro.lineagelegal.url', 'no'),
]


def patch(text):
    lines = text.splitlines()
    index = {}
    for i, line in enumerate(lines):
        stripped = line.strip()
        if not stripped or stripped.startswith('#') or '=' not in stripped:
            continue
        key = stripped.split('=', 1)[0]
        index.setdefault(key, i)

    for key, value in TARGET:
        line = '%s=%s' % (key, value)
        if key in index:
            lines[index[key]] = line
        else:
            index[key] = len(lines)
            lines.append(line)

    out = '\n'.join(lines) + '\n'
    for key, value in TARGET:
        if out.count('\n' + key + '=') != 1:
            raise SystemExit('key %s is not set exactly once' % key)
    return out


def main():
    if len(sys.argv) != 3:
        raise SystemExit('usage: patch_build_prop.py <stock build.prop> <out build.prop>')
    src, dst = sys.argv[1:3]
    with open(src, encoding='utf-8') as f:
        text = f.read()
    result = patch(text)
    with open(dst, 'w', encoding='utf-8', newline='\n') as f:
        f.write(result)
    print('OK: %s (%d props)' % (dst, len(TARGET)))


if __name__ == '__main__':
    main()
