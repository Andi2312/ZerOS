# -*- coding: utf-8 -*-
"""Правка ресурсов декодированного Settings.apk: экран «Версия прошивки».

Убирает пункт «Версия API» (LineageApiVersionPreferenceController) и
переименовывает «Версия LineageOS» в «Версия ZerOS I» (ключ и контроллер
остаются штатными, поэтому значение по-прежнему берётся из
ro.lineage.version).

Использование: python patch_res.py C:\\work\\settings_apk\\dec
"""
import io
import os
import re
import sys

XML = 'res/xml/firmware_version.xml'
TOP_LEVEL = 'res/xml/top_level_settings.xml'
STRINGS = [
    ('res/values/strings.xml', 'zer_version', 'ZerOS I version'),
    ('res/values-ru/strings.xml', 'zer_version', 'Версия ZerOS I'),
]

# Пункт «ZerOS Themes» в корне настроек: открывает приложение org.zeroc.themes
# (переключатель тем). У Preference есть <intent>, поэтому клик уходит в него.
THEME_ITEM = (
    '    <Preference android:icon="@drawable/ic_settings_accent"'
    ' android:title="ZerOS Themes" android:key="zeros_themes"'
    ' android:summary="Оформление системы: тема, акцент, плитки"'
    ' android:order="15">\n'
    '        <intent android:action="android.intent.action.MAIN"'
    ' android:targetPackage="org.zeroc.themes"'
    ' android:targetClass="org.zeroc.themes.MainActivity" />\n'
    '    </Preference>\n'
)


def patch_top_level(root):
    """Добавить пункт «ZerOS Themes» перед «О телефоне»."""
    path = os.path.join(root, TOP_LEVEL)
    with io.open(path, encoding='utf-8') as f:
        text = f.read()

    if 'zeros_themes' in text:
        print('skip', TOP_LEVEL, '(already patched)')
        return

    anchor = '    <Preference android:icon="@drawable/ic_homepage_about"'
    if text.count(anchor) != 1:
        raise SystemExit('%s: не найден пункт «О телефоне»' % TOP_LEVEL)

    text = text.replace(anchor, THEME_ITEM + anchor, 1)

    with io.open(path, 'w', encoding='utf-8', newline='\n') as f:
        f.write(text)
    print('patched', TOP_LEVEL)


ABOUT_PKG = 'org.zeroc.about'
BATTERY_PKG = 'org.zeroc.battery'


def _attr(block, name):
    m = re.search(r'android:%s="([^"]*)"' % name, block)
    return m.group(1) if m else None


def patch_intent(root, key, pkg, target_class):
    """Подменить стоковый пункт (fragment/controller) на запуск нашего экрана.

    «О телефоне» и «Батарея» живут в отдельных приложениях ZerOS
    (org.zeroc.about и org.zeroc.battery): пункт получает <intent>, а fragment
    и settings:controller убираются.
    """
    path = os.path.join(root, TOP_LEVEL)
    with io.open(path, encoding='utf-8') as f:
        text = f.read()

    if 'android:targetClass="%s"' % target_class in text:
        print('skip', key, '(already intent)')
        return

    pat = re.compile(r'<Preference\b[^>]*android:key="%s"[^>]*/>' % re.escape(key))
    m = pat.search(text)
    if not m:
        raise SystemExit('%s: не найден пункт %s' % (TOP_LEVEL, key))

    block = m.group(0)
    parts = []
    icon = _attr(block, 'icon')
    title = _attr(block, 'title')
    summary = _attr(block, 'summary')
    order = _attr(block, 'order')
    if icon:
        parts.append('android:icon="%s"' % icon)
    if title:
        parts.append('android:title="%s"' % title)
    parts.append('android:key="%s"' % key)
    if summary:
        parts.append('android:summary="%s"' % summary)
    if order:
        parts.append('android:order="%s"' % order)

    intent = ('        <intent android:action="android.intent.action.MAIN"'
              ' android:targetPackage="%s" android:targetClass="%s" />'
              % (pkg, target_class))
    new = '    <Preference ' + ' '.join(parts) + '>\n' + intent + '\n    </Preference>'
    text = text[:m.start()] + new + text[m.end():]

    with io.open(path, 'w', encoding='utf-8', newline='\n') as f:
        f.write(text)
    print('patched', key, '->', target_class)


def patch_xml(root):
    path = os.path.join(root, XML)
    with io.open(path, encoding='utf-8') as f:
        text = f.read()

    if 'android:key="lineage_api_version"' not in text and '@string/zer_version' in text:
        print('skip', XML, '(already patched)')
        return

    # Выкидываем весь <Preference ... /> с ключом lineage_api_version.
    text, n = re.subn(
        r'\n[ \t]*<Preference[^>]*android:key="lineage_api_version"[^>]*/>', '', text)
    if n != 1:
        raise SystemExit('%s: ожидалась одна строка lineage_api_version, найдено %d' % (XML, n))

    text, n = re.subn(
        r'<Preference android:title="@lineageos\.platform:string/lineage_version"',
        '<Preference android:title="@string/zer_version"', text)
    if n != 1:
        raise SystemExit('%s: не найден заголовок lineage_version' % XML)

    with io.open(path, 'w', encoding='utf-8', newline='\n') as f:
        f.write(text)
    print('patched', XML)


def patch_strings(root, rel, name, value):
    path = os.path.join(root, rel)
    with io.open(path, encoding='utf-8') as f:
        text = f.read()
    if 'name="%s"' % name in text:
        print('skip', rel, '(already has', name + ')')
        return
    line = '    <string name="%s">%s</string>\n' % (name, value)
    text = text.replace('</resources>', line + '</resources>')
    with io.open(path, 'w', encoding='utf-8', newline='\n') as f:
        f.write(text)
    print('patched', rel)


def main():
    root = sys.argv[1] if len(sys.argv) > 1 else '.'
    patch_xml(root)
    patch_top_level(root)
    patch_intent(root, 'top_level_about_device', ABOUT_PKG, 'org.zeroc.about.MainActivity')
    patch_intent(root, 'top_level_battery', BATTERY_PKG, 'org.zeroc.battery.MainActivity')
    for rel, name, value in STRINGS:
        patch_strings(root, rel, name, value)


if __name__ == '__main__':
    main()
