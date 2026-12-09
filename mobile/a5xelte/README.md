# ZerOS Mobile — Samsung Galaxy A5 2016 (a5xelte)

Второй целевой аппарат ZerOS Mobile. ZerOS I лежит в системном разделе:
LineageOS 17.1 — база, а свойства, интерфейс, загрузка и экраны Settings —
файлы ZerOS в `/system`. Magisk-модуля для этого больше не нужно.

## Паспорт устройства

| Параметр | Значение |
|---|---|
| Кодовое имя | `a5xelte` (SM-A510F, `a5xeltexx`) |
| Серийник (adb) | `330023a83d32b3a3` |
| Платформа | Exynos 7580 (`universal7580`), 8×Cortex-A53 1.6 ГГц |
| Память | 2 ГБ ОЗУ, 16 ГБ ПЗУ |
| Экран | 1080×1920, 480 dpi |
| База | LineageOS 17.1 (`lineage-17.1-20220213-NIGHTLY-a5xelte`), Android 10, API 29 |
| Сборка | ZerOS I 1.0, файлы в `/system` |
| Root | Magisk 31.0 (нужен только для root, не для ZerOS) |

## Состояние

- Свойства ZerOS — в `/system/build.prop` (штатный файл сохранён рядом как
  `build.prop.lineage`): `ro.product.name=Zeros_a5xelte`,
  `ro.build.display.id=Zeros_a5xelte 1.0 …`,
  `ro.lineage.version=1.0`, `ro.lineage.releasetype=OFFICIAL`.
- Загрузочная анимация — `/system/media/bootanimation.zip` на весь экран.
- Статические RRO-темы, логотип и заголовок обновлятора (вместо «LineageOS» —
  «ZerOS») — `/system/product/overlay/ZerOS*.apk` с контекстом
  `vendor_overlay_file`.
- «О телефоне»: строка «Версия ZerOS», строки «Версия API LineageOS» нет.
- Скрытые зимние обои: `MitaWallpaper` в `/system/product/priv-app/` +
  `privapp-permissions-mitawallpaper.xml` в `/system/product/etc/permissions/`
  (без него `SET_WALLPAPER_COMPONENT` не выдаётся при
  `ro.control_privapp_permissions=enforce`). 1 декабря приложение само
  включает живой фон, в остальное время его не видно.
- Magisk-модуль `zerobrand-a5xelte` удалён; папка `firmware/zerobrand`
  осталась сборщиком, а её zip — запасной вариант установки.

### 1.0

- Первый стабильный релиз: версия 1.0 без приставки «beta» — в системе,
  установщике и на сайте.
- Остальное — как в Beta 5.

- Фурри-режим (ZerOS Lab): обычный статический акцент `ZerOSAccent.apk` на
  время режима убирается в `/data/adb/zeros_furry_backup/overlay/` и
  возвращается при откате; у фурри-оверлея `priority=100`, поэтому он больше
  не проигрывает соседнему акценту.
- Выход из фурри-режима: живые обои ZerOS возвращаются и на экран блокировки —
  компонент ставится до `clear(FLAG_LOCK)`, при ошибке снятие повторяется.
- Остальное — как в Beta 4 (ZerOS Lab вместо Email, острые углы, музыка ZerOS).

### Beta 3

- ZerOS Home: Lawnchair (`ch.deletescape.lawnchair.ci`) — системный
  приложение-лаунчер в `/system/priv-app/Lawnchair`, HOME по умолчанию.
- Recents — QuickStep этого же Lawnchair, оверлеи `ZerOSRecents`/`ZerOSQs`
  включаются статически (`STATE_ENABLED_STATIC`).
- Дефолты Beta 3: `clock_seconds=1`, `sysui_nav_bar_inverse=1` (их один раз
  выставляет `ZerOSSetup` в `/system/priv-app/ZerOSSetup` и отключается),
  профили системы в `/data/system/profiles.xml`, разрешения Lawnchair из
  `default-permissions-lawnchair.xml`.
- Trebuchet удалён из образа: его recents падают на этой сборке, и он
  конкурирует с ZerOS Home за HOME.
- Артефакты Beta 3 (Lawnchair, ZerOSRecents/Qs/Setup, XML, `profiles.xml`,
  исходники ZerOSSetup) лежат в `firmware/zerohome/` — те же файлы, что у
  marmite; оба сборщика (`zerobrand/make_patch_zip.py`,
  `make_full_zip.py`) берут их оттуда.

Проверено 03.12.2026 на SM-A510F (LineageOS 17.1, Beta 3): свойства,
ZerOS Home как HOME, recents QuickStep, все оверлеи `STATE_ENABLED_STATIC`,
`clock_seconds=1` и `sysui_nav_bar_inverse=1`, профили системы, Trebuchet
удалён, FATAL EXCEPTION 0. Ранее (02.12.2026): анимация, тема
(pink + Rubik + roundedrect), белое «Zeros» в пасхалке, «Версия ZerOS» вместо
«Версия LineageOS» и зимние обои — всё читается из `/system`, без модуля.

## Установка

Основной путь — как у marmite: полный zip с образом системы.

```
python firmware\zerobrand\make_full_zip.py
```

`firmware\zerobrand\dist\ZerOS-I-1.0-a5xelte-full.zip` — Install в
TWRP, затем Reboot to system. Внутри `boot.img` (стоковый LineageOS 17.1),
`system.img` — образ раздела с ZerOS и `profiles.xml`. Установщик стримит
образы на разделы, расширяет файловую систему system до всего раздела,
подкладывает профили на чистые данные, убирает Magisk-модуль и чистит кеши
пакетов.

После полной установки root от Magisk пропадает: boot перезаписывается
стоковым. TWRP остаётся, Magisk ставится заново как обычно. Отдельного
vendor у A5 нет (`/vendor` → `/system/vendor`), поэтому образ system — это
весь ZerOS.

Образ снимается с телефона и ужимается до занятого места: раздел
3 145 728 000 Б, образ 1 119 879 168 Б (1,04 ГиБ, 273 408 блоков по 4 КБ).
Установщик после записи делает `resize2fs` и возвращает ФС на весь раздел.
В git образы не лежат (`*.img` в `.gitignore`), команды — в шапке
`make_full_zip.py` и в `wallpaper/add_to_image.sh`.

Лёгкий вариант — патч-zip (26,7 МБ): те же файлы, но копируются поверх
работающей системы, без перезаписи раздела. Это внутренний вариант для
проверок — в релизы он не выкладывается никогда, публикуется только full.

```
python firmware\zerobrand\make_patch_zip.py
```

`firmware\zerobrand\dist\ZerOS-I-1.0-a5xelte-patch.zip` (26,7 МБ) —
Install в TWRP, затем Reboot to system. Установщик распаковывает payload,
сверяет его md5, монтирует раздел, копирует файлы с нужными правами и
контекстами (Lawnchair, ZerOSSetup, оверлеи, whitelist, дефолтные права),
подкладывает профили на чистые данные, удаляет Trebuchet и складывает
заменяемые файлы в `/sdcard/zerobak-patch-<дата>/`. Если стоит старый
Magisk-модуль, он удаляется.

Третий путь — без TWRP, с работающего Android: `direct/install.sh`. Пока
Android работает, настоящие `/system/product/overlay` и
`/system/media/bootanimation.zip` скрыты tmpfs и bind-монтированиями Magisk,
поэтому скрипт делает `mount --bind /` (вид того же раздела без
подмонтирований) и пишет файлы туда; до перезагрузки для системы ничего не
меняется.

```
python firmware\zerobrand\direct\make_payload.py
adb push firmware\zerobrand\direct\payload /data/local/tmp/
adb shell su -c 'sh /data/local/tmp/payload/install.sh /data/local/tmp/payload'
```

`make_payload.py` берёт штатный `build.prop` из `direct/build.prop.stock`
(снят с `lineage-17.1-20220213-NIGHTLY-a5xelte`) и правит его
`direct/patch_build_prop.py` — один источник свойств и для zip, и для
модуля. Лог установки — `/data/local/tmp/zeros_install.log`.

### Откат

Перед первой установкой снят сырой образ раздела:

```
/data/media/0/zeroback/system-20261129.img
3 145 728 000 Б, md5 0567c21502dc9754638ad26b9e6c9b72
```

В TWRP (adb работает) вернуть раздел:

```
adb shell "dd of=/dev/block/mmcblk0p20 bs=4M" < system-20261129.img
```

Каждая установка патч-zip дополнительно оставляет заменённые файлы в
`/sdcard/zerobak-patch-<дата>/`. Полностью вернуть стоковую систему — снова
прошить LineageOS 17.1.

Boot-образы (32 МБ каждый) лежат в `/sdcard/zeroback/`:

```
boot-stock.img.gz   стоковый boot LineageOS 17.1 (из бэкапа Magisk)
boot-magisk.img     boot с Magisk 31.0, снят перед прошивкой полного zip
```

Вернуть root: `adb shell "dd of=/dev/block/mmcblk0p10 bs=4M" < boot-magisk.img`
в TWRP. Стоковый boot — так же, из `boot-stock.img` (после `gunzip`).

## Технические заметки

Кадры анимации общие с marmite (720×1280), но сборщик переписывает
`desc.txt` на 1080×1920: bootanimation рисует кадр по размеру из `desc.txt` по
центру экрана, поэтому с 720×1280 были чёрные поля по краям. Записи в zip —
только stored, иначе bootanimation их игнорирует.

Подпись «Версия LineageOS» берётся из `lineageos.platform` — это shared
library, и на Android 10 оверлеи на её ресурсы не применяются (idmap
собирается, но приложение библиотеку с оверлеем не загружает). Поэтому
`about/ZerOSAbout.apk` подменяет саму разметку Settings
`res/xml/firmware_version.xml`: ссылка на заголовок переведена на строку
`keywords_android_version`, которую оверлей и переопределяет на «Версия
ZerOS». Оригинал разметки — `about/firmware_version.bin`, патч —
`about/patch_xml.py`.

## Сборка

```
powershell -File firmware\zerobrand\about\build.ps1
python firmware\zerobrand\make_full_zip.py
python firmware\zerobrand\make_patch_zip.py
python firmware\zerobrand\direct\make_payload.py
```

Полному zip нужны `full\boot.img` (стоковый boot LineageOS 17.1) и
`full\system.img` (образ с ZerOS). Зимние обои добавляются в образ скриптом
`wallpaper\add_to_image.sh` (в TWRP): он доращивает файл, кладёт
`MitaWallpaper.apk` в priv-app и whitelist рядом; сам APK собирается в
marmite — `firmware\zerowallpaper\build.ps1`. Ни образы, ни APK в git не
лежат.

Запасной путь — Magisk-модуль (для случая, когда system трогать нельзя):

```
python firmware\zerobrand\make_zip.py
```

Готовый zip — `firmware\zerobrand\dist\zerobrand-a5xelte.zip`.
