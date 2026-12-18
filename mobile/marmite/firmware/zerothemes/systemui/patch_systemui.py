# -*- coding: utf-8 -*-
"""Патч smali SystemUI: «польская» раскраска плиток быстрых настроек.

Выключенная плитка становится белой, значок и подпись на ней — тёмно-красными
(в обычной теме всё остаётся как в стоке). Работает только когда выставлено
свойство persist.zeroc.polish=1 — его ставит переключатель тем ZerOS.

Правки (класс com.android.systemui.qs.tileimpl):
  QSTileBaseView.getCircleColor  — фон плитки: state=1 -> белый
  QSTileImpl.getColorForState    — цвет значка:  state=1 -> тёмно-красный

Подпись плитки не трогаем: она рисуется под квадратом, на фоне панели, и
должна оставаться светлой в тёмной теме.

Использование: python patch_systemui.py C:\\work\\zos11\\sysui_patch\\smali
"""
import io
import os
import sys

TILE = 'com/android/systemui/qs/tileimpl'

PROP = 'persist.zeroc.polish'
# 0xff2b0f14 — тёмно-красный (цвет фона тёмной польской темы)
DARK = '-0xd4f0ec'

PROP_CHECK = (
    '    const-string {s}, "%s"\n'
    '\n'
    '    const/4 {d}, 0x0\n'
    '\n'
    '    invoke-static {{{s}, {d}}}, Landroid/os/SystemProperties;->getBoolean(Ljava/lang/String;Z)Z\n'
    '\n'
    '    move-result {s}\n'
) % PROP


def read(path):
    with io.open(path, encoding='utf-8') as f:
        return f.read()


def write(path, text):
    with io.open(path, 'w', encoding='utf-8', newline='\n') as f:
        f.write(text)


def sub(text, old, new, what, count=1):
    if text.count(old) != count:
        raise SystemExit('%s: якорь не найден (%d совпадений)\n---\n%s' %
                         (what, text.count(old), old))
    return text.replace(old, new)


def locals_up(text, method, was, now, what):
    """.locals N -> .locals N+1 у указанного метода."""
    old = '.method %s\n    .locals %d\n' % (method, was)
    new = '.method %s\n    .locals %d\n' % (method, now)
    return sub(text, old, new, what)


def patch_tile_background(root):
    path = os.path.join(root, TILE, 'QSTileBaseView.smali')
    text = read(path)

    if ':zer_inactive' in text:
        print('skip QSTileBaseView.getCircleColor (already patched)')
        return

    text = locals_up(text, 'private getCircleColor(I)I', 1, 2, 'getCircleColor .locals')

    # state == 1 (STATE_INACTIVE) идёт не на «disabled», а на наш блок.
    text = sub(text,
               '    if-eq p1, v0, :cond_1\n\n    const/4 v0, 0x2\n',
               '    if-eq p1, v0, :zer_inactive\n\n    const/4 v0, 0x2\n',
               'getCircleColor branch')

    old_tail = ('    .line 248\n'
                '    :cond_1\n'
                '    iget p0, p0, Lcom/android/systemui/qs/tileimpl/QSTileBaseView;->mColorDisabled:I\n'
                '\n'
                '    return p0\n'
                '.end method\n')
    new_tail = ('    .line 248\n'
                '    :cond_1\n'
                '    iget p0, p0, Lcom/android/systemui/qs/tileimpl/QSTileBaseView;->mColorDisabled:I\n'
                '\n'
                '    return p0\n'
                '\n'
                '    # ZerOS: выключенная плитка в польской теме — белая.\n'
                '    :zer_inactive\n'
                + PROP_CHECK.format(s='v0', d='v1') +
                '\n'
                '    if-eqz v0, :cond_1\n'
                '\n'
                '    const/4 p0, -0x1\n'
                '\n'
                '    return p0\n'
                '.end method\n')
    text = sub(text, old_tail, new_tail, 'getCircleColor tail')

    write(path, text)
    print('patched QSTileBaseView.getCircleColor')


def patch_tile_icon(root):
    path = os.path.join(root, TILE, 'QSTileImpl.smali')
    text = read(path)

    if ':zer_stock_icon' in text:
        print('skip QSTileImpl.getColorForState (already patched)')
        return

    text = locals_up(text, 'public static getColorForState(Landroid/content/Context;I)I',
                     2, 3, 'getColorForState .locals')

    old = ('    .line 417\n'
           '    :cond_1\n'
           '    invoke-static {p0, v0}, Lcom/android/settingslib/Utils;->getColorAttrDefaultColor(Landroid/content/Context;I)I\n'
           '\n'
           '    move-result p0\n'
           '\n'
           '    return p0\n')
    new = ('    .line 417\n'
           '    :cond_1\n'
           '    # ZerOS: значок выключенной плитки в польской теме — тёмно-красный.\n'
           + PROP_CHECK.format(s='v2', d='v1') +
           '\n'
           '    if-nez v1, :zer_stock_icon\n'
           '\n'
           '    const p0, %s\n' % DARK +
           '\n'
           '    return p0\n'
           '\n'
           '    :zer_stock_icon\n'
           '    invoke-static {p0, v0}, Lcom/android/settingslib/Utils;->getColorAttrDefaultColor(Landroid/content/Context;I)I\n'
           '\n'
           '    move-result p0\n'
           '\n'
           '    return p0\n')
    text = sub(text, old, new, 'getColorForState cond_1')

    write(path, text)
    print('patched QSTileImpl.getColorForState')


def patch_tile_label(root):
    """Не используется: подпись плитки стоит под квадратом, на фоне панели."""
    return


def main():
    root = sys.argv[1] if len(sys.argv) > 1 else '.'
    patch_tile_background(root)
    patch_tile_icon(root)


if __name__ == '__main__':
    main()
