# ZerOS Mobile — Samsung Galaxy A5 2016 (a5xelte)

Второй целевой аппарат ZerOS Mobile. Здесь только брендинг: отдельной
прошивки и релиза у устройства нет, ZerOS ставится Magisk-модулем поверх
родной LineageOS 17.1.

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

Брендинг ставится **Magisk-модулем** `zerobrand-a5xelte` (папка
`firmware/zerobrand`): свойства через `resetprop`, загрузочная анимация,
статические RRO-темы ZerOS и логотип в пасхалке LineageParts. Образы
`boot`/`vendor`/`system` не трогаются, отдельного zip для TWRP нет.

Проверено 29.11.2026 на SM-A510F (LineageOS 17.1, Magisk 31.0): свойства,
анимация, тема (pink + Rubik + roundedrect) и белое «Zeros» в пасхалке.
`post-fs-data.sh` перевешивает контекст оверлеев (`vendor_overlay_file`),
иначе idmap их не собирает и тема молча не применяется.

## Сборка модуля

```
python firmware\zerobrand\make_zip.py
```

Готовый zip — `firmware\zerobrand\dist\zerobrand-a5xelte.zip`, ставится в
Magisk («Установить из хранилища»).
