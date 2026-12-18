# TK-P86 — планшет

Первый планшет в ZerOS. Китайский 10.1" планшет на MediaTek, базы под него
нет — поэтому ZerOS I собран поверх **LineageOS 17.1 GSI**.

## Паспорт устройства

| Параметр | Значение |
|---|---|
| Модель / устройство | `TK-P86` (brand = manufacturer = model = device) |
| Продукт / плата | `full_k55v1_64` / `k55v1_64` |
| Платформа | MediaTek **MT6755** (Helio P10), 8×Cortex-A53, 64-bit |
| Класс | планшет (`ro.build.characteristics=tablet`) |
| Память | 2 ГБ ОЗУ, 32 ГБ ПЗУ (нужно уточнить у конкретного экземпляра) |
| Экран | 800×1280, 210 dpi |
| База | **LineageOS 17.1 GSI** (AndyYan, `arm64_avS`), Android 10 / API 29 |
| Ядро | 3.18.79 (стоковое) |
| Boot / system | `mmcblk0p21` (16 МБ) / `mmcblk0p29` (3,81 ГБ) |
| Recovery | стоковое; **TWRP под k55v1_64 не существует** |
| Root | Magisk 31.1 в boot (`/data/adb/magisk`) |
| adb-серийник | `SK38IL93AL4KR7NC` |

## Состояние

- **ZerOS I 1.0** — брендинг записан прямо в `/system` (без модулей):
  свойства, анимация 800×1280, оверлеи `ZerOS*.apk`, Lawnchair, ZerOS Lab,
  ZerOS Music, Setup, MitaWallpaper.
- **Magisk — обычное приложение** (`adb install Magisk.apk`), системной копии
  в образе нет: менеджер в `/system/app` сам отказывается работать
  («запуск в качестве системного невозможен») и су запросы отклоняются.
  Версия менеджера должна совпадать с пропатченным boot (31.1), иначе демон
  отвечает `cert: APK version too low` и удаляет менеджер. `flash.bat` ставит
  его после первой загрузки.
- Trebuchet (`/system/product/priv-app/TrebuchetQuickStep`) удалён: на этой
  сборке он падает в recents (`setShelfHeight` без `STATUS_BAR`), как и на
  телефонах. Recents — QuickStep из Lawnchair.
- **`/data` расширяется сам**: вместо `fastboot -w` (форматирует по размеру,
  который отдаёт LK, — 771 МБ) пакет делает `fastboot erase userdata`, и
  Android создаёт ФС сразу на реальные 24 ГБ.
- `ZerOSAbout.apk` пересобран под этот GSI: строка «Версия ZerOS» и подписи,
  которые на телефонах берутся из `lineageos.platform`, вшиты в разметку
  (см. `zerobrand/build_tkp86_about.ps1`).
- LK **блокирует `fastboot boot`**, разрешены только `fastboot flash`.
  Поэтому релиз — fastboot-пакет, а не TWRP zip.

## Сборка релиза

```
# 1. заполнить full/ образами (в git не лежат, *.img в .gitignore):
#    system.img — дамп раздела после брендинга, ужатый resize2fs -M
#    boot.img   — дамп boot (Magisk 31.1)
# 2. при правках страницы «О планшете»:
powershell -File firmware\zerobrand\build_tkp86_about.ps1
# 3. пакет (Magisk.apk кладётся внутрь из
#    G:\кирпич\zeroc\tk-p86\magisk\Magisk-v31.1.apk — должен совпадать
#    с версией, которой пропатчен boot):
python firmware\make_full_zip.py
```

Пакет `firmware\dist\ZerOS-I-1.0-tk-p86-full.zip` содержит `system.img`,
`boot.img`, `Magisk.apk`, `flash.bat`, `flash.ps1`, `README.txt`,
`md5sums.txt`. Пользователь распаковывает и запускает `flash.bat`.

## Что изменено в GSI

- `build.prop`: `ro.product.system.name=Zeros_TK-P86`,
  `ro.build.display.id=Zeros_TK-P86 1.0 …`, `ro.build.flavor=Zeros_TK-P86`,
  `ro.lineage.device=tk-p86`, `ro.lineage.version/display/build=1.0`,
  `ro.lineage.releasetype=OFFICIAL`, `ro.product.model=TK-P86`,
  `ro.build.characteristics=tablet`.
- `/system/media/bootanimation.zip` — 800×1280, 30 fps, 268 кадров (STORE).
- `/system/product/overlay/ZerOS{Accent,Font,Shape,Logo,About,Updater,Qs}.apk`.
- `/system/priv-app/Lawnchair` (`ch.deletescape.lawnchair.ci`) + permissions.
- `/system/priv-app/ZerOSSetup`, `/system/product/priv-app/ZerOSLab`,
  `ElevenZerOS`, `MitaWallpaper` + privapp-whitelists.
- Магиск в образе нет: `Magisk.apk` лежит в пакете и ставится как обычное
  приложение после первой загрузки.
- `/system/xbin/su` (su от LineageOS для adb root) переименован в `su.los`:
  пока он есть, Magisk пишет «обнаружен неподдерживаемый бинарный файл su»
  и отказывается выдавать права.
- `build.prop`: `ro.sf.lcd_density=320` (400×640 dp — телефонный вид на
  800×1280; стоковый vendor ставит 210) и `ro.build.characteristics=default`
  вместо `tablet`.
- Удалён `TrebuchetQuickStep`.

## Откат на сток

Дампы и скрипт — `G:\кирпич\zeroc\tk-p86\stock\`,
`rollback_stock.ps1` (system + vendor + boot). Через fastboot:

```
fastboot flash system stock\system.img
fastboot flash vendor stock\vendor.img
fastboot flash boot   stock\boot_current.img
fastboot reboot
```

## Заметки

- Подробная инвентаризация, BROM/preloader, порт TWRP и эксперименты —
  `G:\кирпич\zeroc\tk-p86\tkp86-findings.md`.
- GSI-образы: `G:\кирпич\zeroc\tk-p86\gsi\` (phh AOSP 10 и LineageOS 17.1).
