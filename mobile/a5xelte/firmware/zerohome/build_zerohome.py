#!/usr/bin/env python3
"""Build the ZerOS I 1.0 beta3 home screen artifacts (marmite and a5xelte).

The patch installs Lawnchair as a system launcher, makes its QuickStep
activity the system recents provider and seeds the system defaults. This
script produces the six files that go into the update zip:

  Lawnchair.apk                             system/priv-app/Lawnchair/
  privapp-permissions-lawnchair.xml         system/etc/permissions/
  lawnchair-hiddenapi-package-whitelist.xml system/etc/sysconfig/
  default-permissions-lawnchair.xml         system/etc/default-permissions/
  ZerOSRecents.apk                          system/product/overlay/
  ZerOSQs.apk                               system/product/overlay/

The settings seed is a separate, tiny system app built by app/build_app.ps1
(ZerOSSetup.apk) and profiles.xml is a data file copied to /data by the
installer; neither is produced here.

Recents switching is the same trick QuickSwitch uses, but done statically:
a resource overlay on the "android" package that replaces
config_recentsComponentName, signed with the platform key so that the
framework trusts it, and preinstalled in /product/overlay with
android:isStatic="true" so OverlayManager keeps it enabled on every boot.

Lawnchair itself needs the full privapp whitelist (both devices boot with
ro.control_privapp_permissions=enforce) and hidden API access for the
QuickStep launcher APIs; both lists are generated from the APK.

Build in an ASCII-only directory: apksigner cannot open Cyrillic paths.

  python build_zerohome.py
  python build_zerohome.py --apk D:\\lawnchair.apk --keep
"""

import argparse
import os
import re
import shutil
import subprocess
import sys
import tempfile

PKG = 'ch.deletescape.lawnchair.ci'
RECENTS = PKG + '/com.android.quickstep.RecentsActivity'

# The quick settings tile list the user ended up with on the device. SystemUI
# reads it from its own string resource when the setting does not exist yet,
# so an overlay on com.android.systemui makes it the default of a fresh
# install. "profiles" is the LineageOS tile.
QS_TILES = ('wifi,bt,dnd,flashlight,rotation,battery,cell,airplane,cast,'
            'hotspot,nfc,location,profiles')

# Runtime (dangerous) permissions a priv-app does not get on its own. They are
# granted by default-permissions below on a new user and stay revocable.
LAWNCHAIR_DEFAULT_PERMISSIONS = (
    'android.permission.READ_CALENDAR',
    'android.permission.READ_EXTERNAL_STORAGE',
    'android.permission.WRITE_EXTERNAL_STORAGE',
    'android.permission.READ_PHONE_STATE',
    'android.permission.CALL_PHONE',
    'android.permission.ACCESS_COARSE_LOCATION',
    'android.permission.ACCESS_BACKGROUND_LOCATION',
    'android.permission.ACCESS_MEDIA_LOCATION',
)

HERE = os.path.dirname(os.path.abspath(__file__))
DEFAULT_APK = os.path.join(os.path.expanduser('~'), 'Downloads',
                           'Lawnchair_2.1-2627-ci-q-merge.apk')
DEFAULT_FRAMEWORK = r'C:\work\zos\framework-res.apk'
DEFAULT_KEYS = r'C:\work\settings_apk\keys'
DEFAULT_BUILD_TOOLS = r'G:\Android-sdk\build-tools\37.0.0'


def run(cmd, **kw):
    print('>', ' '.join(cmd))
    p = subprocess.run(cmd, capture_output=True, text=True, **kw)
    if p.stdout.strip():
        print(p.stdout.strip()[:3000])
    if p.returncode != 0:
        print('STDERR:', p.stderr.strip()[:3000])
        raise SystemExit('failed: %s (%d)' % (cmd[0], p.returncode))
    return p.stdout


def write(path, text):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8', newline='\n') as f:
        f.write(text)


def build_overlay(tools, work, name, package, target, label, values):
    """Build and sign one static RRO overlay APK.

    tools is the (aapt2, zipalign, apksigner, pk8, pem, framework) tuple.
    values is a list of (tag, resource name, text) tuples, e.g.
    ('string', 'config_recentsComponentName', 'pkg/activity'). The overlay is
    static (android:isStatic="true"), so OverlayManager keeps it enabled on
    every boot, and it is signed with the platform key so that the framework
    trusts it.
    """
    aapt2, zipalign, apksigner, pk8, pem, framework = tools
    stem = os.path.join(work, name)
    res = stem + '-res'
    write(stem + '-AndroidManifest.xml',
          '<?xml version="1.0" encoding="utf-8"?>\n'
          '<manifest xmlns:android="http://schemas.android.com/apk/res/android"\n'
          '    package="%s"\n'
          '    android:versionCode="1" android:versionName="1.0">\n'
          '    <uses-sdk android:minSdkVersion="29" android:targetSdkVersion="29"/>\n'
          '    <overlay android:targetPackage="%s"\n'
          '             android:priority="9999"\n'
          '             android:isStatic="true"/>\n'
          '    <application android:label="%s" android:hasCode="false"/>\n'
          '</manifest>\n' % (package, target, label))

    body = ['<?xml version="1.0" encoding="utf-8"?>', '<resources>']
    for tag, res_name, text in values:
        body.append('    <%s name="%s">%s</%s>' % (tag, res_name, text, tag))
    body += ['</resources>', '']
    write(os.path.join(res, 'values', 'values.xml'), '\n'.join(body))

    compiled = stem + '-compiled.zip'
    unsigned = stem + '-unsigned.apk'
    aligned = stem + '-aligned.apk'
    apk = os.path.join(work, name + '.apk')

    run([aapt2, 'compile', '--dir', res, '-o', compiled])
    run([aapt2, 'link', '-o', unsigned, '-I', framework,
         '--manifest', stem + '-AndroidManifest.xml',
         '--min-sdk-version', '29', '--target-sdk-version', '29',
         '--auto-add-overlay', compiled])
    run([zipalign, '-f', '-p', '4', unsigned, aligned])
    run([apksigner, 'sign', '--key', pk8, '--cert', pem,
         '--min-sdk-version', '29', '--v1-signing-enabled', 'true',
         '--v2-signing-enabled', 'true', '--out', apk, aligned])
    run([apksigner, 'verify', '--print-certs', apk])
    print('%s.apk %d bytes' % (name, os.path.getsize(apk)))
    return apk


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--apk', default=DEFAULT_APK)
    ap.add_argument('--framework', default=DEFAULT_FRAMEWORK)
    ap.add_argument('--keys', default=DEFAULT_KEYS)
    ap.add_argument('--build-tools', default=DEFAULT_BUILD_TOOLS)
    ap.add_argument('--keep', action='store_true',
                    help='keep the temporary build directory')
    args = ap.parse_args()

    aapt2 = os.path.join(args.build_tools, 'aapt2.exe')
    zipalign = os.path.join(args.build_tools, 'zipalign.exe')
    apksigner = os.path.join(args.build_tools, 'apksigner.bat')
    pk8 = os.path.join(args.keys, 'platform.pk8')
    pem = os.path.join(args.keys, 'platform.x509.pem')

    for p in (args.apk, args.framework, aapt2, zipalign, apksigner, pk8, pem):
        if not os.path.exists(p):
            raise SystemExit('missing: ' + p)

    work = tempfile.mkdtemp(prefix='zerohome-')
    try:
        # ---- 1. Lawnchair as the system launcher ----
        lawn = os.path.join(work, 'Lawnchair.apk')
        shutil.copyfile(args.apk, lawn)
        print('Lawnchair.apk %d bytes' % os.path.getsize(lawn))

        # ---- 2. permissions: privapp whitelist + hidden API ----
        perms = run([aapt2, 'dump', 'permissions', lawn])
        wanted = []
        for line in perms.splitlines():
            m = re.search(r"uses-permission: name='([^']+)'", line)
            if not m:
                continue
            name = m.group(1)
            # The APK asks for "android.permission.GET DETAILED TASKS" (spaces,
            # an upstream typo); the real permission is GET_DETAILED_TASKS and
            # the app never receives the broken one, so skip it.
            if ' ' in name or '\t' in name:
                print('skip malformed permission: %r' % name)
                continue
            wanted.append(name)
        print('%d permissions' % len(wanted))

        priv = ['<?xml version="1.0" encoding="utf-8"?>', '<permissions>',
                '    <privapp-permissions package="%s">' % PKG]
        for n in wanted:
            priv.append('        <permission name="%s"/>' % n)
        priv += ['    </privapp-permissions>', '</permissions>', '']
        write(os.path.join(work, 'privapp-permissions-lawnchair.xml'),
              '\n'.join(priv))

        write(os.path.join(work, 'lawnchair-hiddenapi-package-whitelist.xml'),
              '<?xml version="1.0" encoding="utf-8"?>\n<config>\n'
              '    <hidden-api-whitelisted-app package="%s"/>\n'
              '</config>\n' % PKG)

        # A priv-app does not get runtime (dangerous) permissions on its own:
        # without this file Lawnchair asks for storage through a dialog on
        # every cold start. Grant everything the launcher can ask for up
        # front, but keep it revocable (fixed="false").
        defaults = ['<?xml version="1.0" encoding="utf-8"?>', '<exceptions>',
                    '    <exception package="%s">' % PKG]
        for n in LAWNCHAIR_DEFAULT_PERMISSIONS:
            defaults.append('        <permission name="%s" fixed="false"/>' % n)
        defaults += ['    </exception>', '</exceptions>', '']
        write(os.path.join(work, 'default-permissions-lawnchair.xml'),
              '\n'.join(defaults))

        # ---- 3. static RROs: recents provider and default QS tiles ----
        tools = (aapt2, zipalign, apksigner, pk8, pem, args.framework)

        recents = build_overlay(
            tools, work, 'ZerOSRecents', 'org.zeroc.overlay.recents', 'android',
            'ZerOS Recents',
            [('string', 'config_recentsComponentName', RECENTS),
             ('bool', 'config_swipe_up_gesture_setting_available', 'true'),
             ('bool', 'config_custom_swipe_up_gesture_setting_available', 'true')])

        # SystemUI builds the tile list of a fresh install from
        # quick_settings_tiles_default; overriding it here keeps the user's
        # tiles (including the LineageOS "profiles" tile) without a settings
        # write.
        qs = build_overlay(
            tools, work, 'ZerOSQs', 'org.zeroc.overlay.qs',
            'com.android.systemui', 'ZerOS Quick Settings',
            [('string', 'quick_settings_tiles_default', QS_TILES)])

        # ---- 4. publish next to this script ----
        for name in ('Lawnchair.apk',
                     'privapp-permissions-lawnchair.xml',
                     'lawnchair-hiddenapi-package-whitelist.xml',
                     'default-permissions-lawnchair.xml',
                     'ZerOSRecents.apk',
                     'ZerOSQs.apk'):
            shutil.copyfile(os.path.join(work, name), os.path.join(HERE, name))
            print('  ->', name, os.path.getsize(os.path.join(HERE, name)))
    finally:
        if args.keep:
            print('work dir kept:', work)
        else:
            shutil.rmtree(work, ignore_errors=True)

    return 0


if __name__ == '__main__':
    sys.exit(main())
