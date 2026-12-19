# ZerOS Mobile — Wileyfox Swift 2 (marmite)

Первый целевой аппарат ZerOS Mobile. Здесь только наш код и скрипты; образы
прошивок и бэкапы в репозиторий не входят — готовая прошивка лежит в
**Releases**. Текущая версия — **ZerOS I 1.1** (Android 10, API 29,
прошита 19.12.2026).

## Паспорт устройства

| Параметр | Значение |
|---|---|
| Кодовое имя | `marmite` |
| Серийник (adb) | `a886e8b4` |
| Платформа | MSM8937, Snapdragon 430 |
| Память | 2 ГБ ОЗУ / 16 ГБ ПЗУ |
| Экран | 720×1280, 320 dpi |
| Прошивка | LineageOS 17.1 (`17.1-20210703-UNOFFICIAL-marmite`), Android 10, API 29 |
| Recovery | TWRP 3.7.0_9-0 с datafix |
| Root | Magisk 31.0 |

Заводская прошивка была 7.1.2, сборка `TOS317G` (партия СНГ). Загрузчик
разблокирован.

## Состояние

- Домашний экран — **ZerOS Home** (Lawnchair 2.1, пакет
  `ch.deletescape.lawnchair.ci`) с QuickStep-обзором последних приложений.
  Ставится патчем `firmware/zerohome/`: APK в `/system/priv-app/Lawnchair`,
  recents переключается статическим RRO на `android` в
  `/system/product/overlay`. Штатный Trebuchet (`com.android.launcher3`,
  activity `.lineage.LineageLauncher`) из системы удалён: его сборка не
  запрашивает `MANAGE_ACTIVITY_STACKS` и `STATUS_BAR`, поэтому в recents он
  падает — это дефект LineageOS, не ZerOS. Копия APK сохранена на ПК.
- Дефолты ZerOS в образе: секунды на часах и инвертированные кнопки навигации
  один раз ставит `org.zeroc.setup` (`/system/priv-app/ZerOSSetup`, ловит
  `BOOT_COMPLETED` и выключает себя), плитки шторки — статический RRO
  `ZerOSQs` на `com.android.systemui`, права Lawnchair —
  `default-permissions`, системные профили — `profiles.xml`, который
  установщик кладёт в `/data/system` (это пользовательские данные, не образ).
- Оформление ZerOS **записано прямо в `/system`** (без Magisk): в конец `build.prop`
  добавлен блок свойств ZerOS, заменены загрузочная анимация, `Settings.apk`
  и `Updater.apk`, добавлены статические RRO темы и логотипа. Magisk-модулей
  на телефоне больше нет; оригиналы файлов — в `/data/zerobak/`.
- Свойства: в «О телефоне» строка «Версия ZerOS I» показывает `1.1` (значение
  из `ro.lineage.version`, `ro.build.display.id` = `Zeros_marmite 1.1 …`).
  Подробности — в `firmware/zerobrand/README.md`.
- Оформление: своя загрузочная анимация (клип «ZeroS» с плывущими линиями,
  чёрный фон), тема по умолчанию (акцент pink, шрифт Rubik, форма иконок
  roundedrect) и wordmark «ZerOS I» в пасхалке LineageParts. Обои и звуки —
  родные Lineage, splash-экран загрузчика (логотип Wileyfox) не тронут.
- Свои иконки и тема для лаунчера есть: фурри-режим **ZerOS Lab**
  (`org.zeroc.lab`) с 1.1 — обои, акцент, икон-пак, шрифт и анимация,
  с полным откатом.
- **1.0** — первый стабильный релиз (версия без «beta»): в фурри-режиме
  обычный акцент ZerOS убирается в бэкап (раньше два статических RRO
  конфликтовали и фиолетовый не применялся); установщик в TWRP показывает
  только установку boot, vendor и system.

