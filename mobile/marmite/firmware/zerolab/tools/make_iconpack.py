# -*- coding: utf-8 -*-
"""Собрать исходники икон-пака Lawnchair из папки икон темы.

Использование:
    python make_iconpack.py <theme_dir> <out_project_dir>

Читает <theme_dir>/icons/*.png, раскладывает их как res/drawable-xxhdpi,
пишет res/xml/appfilter.xml (ComponentInfo -> drawable) и манифест с
активностью, которую Lawnchair ищет по action ch.deletescape.lawnchair.ICONPACK.
Сам APK собирает build_zerolab.ps1 через aapt2/javac/d8.
"""
import json
import os
import shutil
import sys

try:
    from PIL import Image
except ImportError:
    Image = None

PACKAGE = 'org.zeroc.iconpack.furry'
LABEL = 'Фурри иконки'
ICON = 192

# имя файла (без .png) -> (drawable, ComponentInfo)
ICONS = {
    'Звонки':      ('phone',      'com.android.dialer/com.android.dialer.main.impl.MainActivity'),
    'браузер':     ('browser',    'org.lineageos.jelly/org.lineageos.jelly.MainActivity'),
    'галерея':     ('gallery',    'com.android.gallery3d/com.android.gallery3d.app.GalleryActivity'),
    'записывать':  ('recorder',   'org.lineageos.recorder/org.lineageos.recorder.RecorderActivity'),
    'календарь':   ('calendar',   'org.lineageos.etar/com.android.calendar.AllInOneActivity'),
    'калькулятор': ('calculator', 'com.android.calculator2/com.android.calculator2.Calculator'),
    'камера':      ('camera',     'org.lineageos.snap/com.android.camera.CameraLauncher'),
    'контакты':    ('contacts',   'com.android.contacts/com.android.contacts.activities.PeopleActivity'),
    'музыка':      ('music',      'org.lineageos.eleven/org.lineageos.eleven.ui.activities.HomeActivity'),
    'настройки':   ('settings',   'com.android.settings/com.android.settings.Settings'),
    'радио':       ('radio',      'com.android.fmradio/com.android.fmradio.FmMainActivity'),
    'смс':         ('messages',   'com.android.messaging/com.android.messaging.ui.conversationlist.ConversationListActivity'),
    'файлы':       ('files',      'com.android.documentsui/com.android.documentsui.LauncherActivity'),
    'часы':        ('clock',      'com.android.deskclock/com.android.deskclock.DeskClock'),
    'audiofx':     ('audiofx',    'org.lineageos.audiofx/org.lineageos.audiofx.activity.ActivityMusic'),
}

MANIFEST = '''<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="{pkg}"
    android:versionCode="1"
    android:versionName="1.0">
    <application
        android:label="@string/app_name"
        android:icon="@drawable/ic_pack"
        android:allowBackup="false"
        android:theme="@android:style/Theme.Material.Light.NoActionBar">
        <activity android:name=".MainActivity"
            android:exported="true"
            android:excludeFromRecents="true">
            <intent-filter>
                <action android:name="ch.deletescape.lawnchair.ICONPACK" />
                <action android:name="org.adw.launcher.THEMES" />
                <category android:name="android.intent.category.DEFAULT" />
            </intent-filter>
        </activity>
    </application>
</manifest>
'''

STRINGS = '''<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">{label}</string>
</resources>
'''

ACTIVITY = '''package org.zeroc.iconpack.furry;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

/** Точка входа икон-пака: применяет пак в Lawnchair, если он установлен. */
public class MainActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Intent i = new Intent("ch.deletescape.lawnchair.APPLY_ICONS");
        i.setClassName("ch.deletescape.lawnchair.ci",
                "ch.deletescape.lawnchair.iconpack.ApplyIconPackActivity");
        i.putExtra("packageName", getPackageName());
        try {
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, "Открой Lawnchair и выбери икон-пак",
                    Toast.LENGTH_SHORT).show();
        }
        finish();
    }
}
'''


def main():
    theme_dir, out = sys.argv[1], sys.argv[2]
    icons_dir = os.path.join(theme_dir, 'icons')
    if not os.path.isdir(icons_dir):
        raise SystemExit('нет папки икон: %s' % icons_dir)

    if os.path.isdir(out):
        shutil.rmtree(out)
    os.makedirs(os.path.join(out, 'res', 'drawable-xxhdpi'))
    os.makedirs(os.path.join(out, 'res', 'xml'))
    os.makedirs(os.path.join(out, 'res', 'values'))
    os.makedirs(os.path.join(out, 'src', 'org', 'zeroc', 'iconpack', 'furry'))

    present = {os.path.splitext(n)[0]: n for n in os.listdir(icons_dir)
               if n.lower().endswith('.png')}

    items = []
    pack_icon = None
    for name, (drawable, component) in ICONS.items():
        src = present.get(name)
        if not src:
            print('  нет иконки: %s' % name)
            continue
        src_path = os.path.join(icons_dir, src)
        dst = os.path.join(out, 'res', 'drawable-xxhdpi', drawable + '.png')
        if Image is not None:
            im = Image.open(src_path).convert('RGBA')
            im = im.resize((ICON, ICON), Image.LANCZOS)
            im.save(dst)
        else:
            shutil.copyfile(src_path, dst)
        items.append('    <item component="ComponentInfo{%s}" drawable="%s" />'
                     % (component, drawable))
        if drawable == 'browser':
            pack_icon = dst

    if pack_icon:
        shutil.copyfile(pack_icon,
                        os.path.join(out, 'res', 'drawable-xxhdpi', 'ic_pack.png'))

    with open(os.path.join(out, 'res', 'xml', 'appfilter.xml'), 'w', encoding='utf-8') as f:
        f.write('<?xml version="1.0" encoding="utf-8"?>\n<resources>\n')
        f.write('\n'.join(items))
        f.write('\n</resources>\n')

    with open(os.path.join(out, 'AndroidManifest.xml'), 'w', encoding='utf-8') as f:
        f.write(MANIFEST.format(pkg=PACKAGE))
    with open(os.path.join(out, 'res', 'values', 'strings.xml'), 'w', encoding='utf-8') as f:
        f.write(STRINGS.format(label=LABEL))
    with open(os.path.join(out, 'src', 'org', 'zeroc', 'iconpack', 'furry',
                           'MainActivity.java'), 'w', encoding='utf-8') as f:
        f.write(ACTIVITY)

    print('икон-пак: %d иконок' % len(items))


if __name__ == '__main__':
    main()
