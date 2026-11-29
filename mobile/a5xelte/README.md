# ZerOS Mobile — Samsung Galaxy A5 2016 (a5xelte)

Второй целевой аппарат ZerOS Mobile. На A5 ZerOS I ставится Magisk-модулем
поверх LineageOS 17.1: ядро, vendor и system остаются родными, а система
ZerOS — свойства, интерфейс, загрузка, экраны Settings — приходит модулем.
Отдельного релиза у устройства нет.

## Паспорт устройства

| Параметр | Значение |
|---|---|
| Кодовое имя | `a5xelte` (SM-A510F, `a5xeltexx`) |
| Серийник (adb) | `330023a83d32b3a3` |
| Платформа | Exynos 7580 (`universal7580`), 8×Cortex-A53 1.6 ГГц |
| Память | 2 ГБ ОЗУ, 16 ГБ ПЗУ |
| Экран | 1080×1920, 480 dpi |
| Прошивка | LineageOS 17.1 (`lineage-17.1-20220213-NIGHTLY-a5xelte`), Android 10, API 29 |
| Root | Magisk 30.7 |

## Состояние

ZerOS I ставится **Magisk-модулем** `zerobrand-a5xelte` (папка
`firmware/zerobrand`): свойства через `resetprop`, загрузочная анимация на
весь экран, статические RRO-темы ZerOS, логотип в пасхалке LineageParts,
строка «Версия ZerOS» в «О телефоне» (строка «Версия API LineageOS» убрана).
Образы `boot`/`vendor`/`system` не трогаются, отдельного zip для TWRP нет:
система ZerOS приходит модулем поверх родной LineageOS 17.1.

Проверено 29.11.2026 на SM-A510F (LineageOS 17.1, Magisk 31.0): свойства,
анимация, тема (pink + Rubik + roundedrect), белое «Zeros» в пасхалке и
«Версия ZerOS» вместо «Версия LineageOS».
`post-fs-data.sh` перевешивает контекст оверлеев (`vendor_overlay_file`),
иначе idmap их не собирает и тема молча не применяется.

Кадры загрузочной анимации общие с marmite (720×1280), но `make_zip.py`
переписывает `desc.txt` на 1080×1920: bootanimation рисует кадр по размеру из
`desc.txt` по центру экрана, поэтому с 720×1280 были чёрные поля по краям.

Подпись «Версия LineageOS» берётся из `lineageos.platform` — это shared
library, и на Android 10 оверлеи на её ресурсы не применяются (idmap
собирается, но приложение библиотеку с оверлеем не загружает). Поэтому
`about/ZerOSAbout.apk` подменяет саму разметку Settings
`res/xml/firmware_version.xml`: ссылка на заголовок переведена на строку
`keywords_android_version`, которую оверлей и переопределяет на «Версия
ZerOS». Оригинал разметки — `about/firmware_version.bin`, патч —
`about/patch_xml.py`.

## Сборка модуля

```
powershell -File firmware\zerobrand\about\build.ps1
python firmware\zerobrand\make_zip.py
```

Готовый zip — `firmware\zerobrand\dist\zerobrand-a5xelte.zip`, ставится в
Magisk («Установить из хранилища»).
