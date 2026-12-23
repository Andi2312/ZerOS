# HANDOFF.md — текущее состояние ZerOS

Дата: 2026-12-23. Этот файл живёт **в репозитории** (`mobile/docs/handoff.md`) —
это состояние проекта.

Инструкции и план — **вне репозитория**, в рабочей папке `G:\кирпич`:
`AGENTS.md` (краткая памятка агенту), `plan\ZerOS.canvas` (план и задачи,
главный источник), `plan\Журнал.md` (хронология работ), `docs\AGENTS-full.md`
(полные заметки), `docs\handoff-archive.md` (старая история).

Репозиторий: `G:\sillytech\opencodes\ZerOS`, GitHub `Andi2312/ZerOS`, ветка `main`.

---

## Сейчас: ZerOS I 1.2 (marmite) — собрана и опубликована (23.12.2026)

1.1 вышла 19.12 (собрана, прошита, опубликована — детали ниже). Сейчас идёт
**1.2**: переписаны все наши экраны (ZeroUI), появилось OTA-обновление
(полное и «прямо в ОС»), «Аккумулятор» вынесен в отдельное приложение.
Система (образ 1.2) **собрана и выложена** в релизе `marmite` (тег `marmite`,
asset `ZerOS-I-1.2-marmite-full.zip`), сайт обновлён (`docs/releases.js`).

### ZeroUI — наши приложения (исходники только в репозитории)

`mobile/marmite/zeroapps/` — **один Gradle-проект** с пятью модулями
(Material 3 Expressive, Jetpack Compose, платформенная подпись, иконки в списке
приложений нет). Коммит `c205ecc`.

| Модуль | Пакет | Что это |
|---|---|---|
| `:about`   | `org.zeroc.about`   | «О телефоне» — заменяет стоковый экран |
| `:battery` | `org.zeroc.battery` | «Аккумулятор» — раньше жил внутри About |
| `:themes`  | `org.zeroc.themes`  | «Оформление» — RRO-оверлеи, польская тема |
| `:setup`   | `org.zeroc.setup`   | Мастер первой настройки + дефолты первого запуска |
| `:updater` | `org.zeroc.updater` | OTA-обновление |

- Сборка: `cd mobile/marmite/zeroapps; .\build.ps1` — собирает все модули,
  выравнивает и подписывает платформенным ключом в `dist\` (ZerOSAbout.apk и
  т.д.). Путь ASCII, поэтому, в отличие от старых `firmware/*/build.ps1`,
  копировать в `%TEMP%` и делать junction'ы не нужно.
- **Исходников приложений больше нигде нет** (копии из `G:\кирпич` и junction'ы
  `C:\work\zero*` удалены 23.12). Раньше это были отдельные проекты вне
  репозитория.
- Акцент: польская тема включена (`persist.zeroc.polish=1`) — польская палитра,
  выключена — Material You из живого акцента системы.

### Патч Settings

`mobile/marmite/firmware/zerosettings/patch_res.py` (коммит `57a7eec`):
`top_level_about_device` → `org.zeroc.about.MainActivity`,
`top_level_battery` → `org.zeroc.battery.MainActivity`. Пункты получают
`<intent>`, а старые `fragment`/`settings:controller` убираются.

### OTA (ZerOS Updater)

Приложение `org.zeroc.updater` **заменяет стоковый Lineage Updater**: в манифесте
есть intent-filter `android.settings.SYSTEM_UPDATE_SETTINGS` (priority 10),
стоковый `org.lineageos.updater` отключён (`pm disable-user`). Проверено:
`cmd package resolve-activity -a android.settings.SYSTEM_UPDATE_SETTINGS` →
`org.zeroc.updater/.MainActivity`.

- Данные — `docs/releases.js` (генерируется `tools/site_releases.ps1` из
  GitHub Releases; в 1.2 в него добавлено поле `date`).
- Экран сделан **как в LineageOS Updater**: крупный заголовок `ZerOS\n<версия>`,
  «Android <версия>», дата сборки, «Обновления проверены», сверху круглые
  кнопки «Назад»/«Обновить», ниже — строка обновления (версия/дата/размер +
  «Скачать» и overflow) либо «Новых обновлений нет…».
- **Полный zip** (`*-full.zip`) — через recovery (`RecoverySystem.installPackage`,
  fallback: root пишет `/cache/recovery/command` и `reboot recovery`).
- **Delta** (`*-delta.zip`) — обновление **прямо в ОС**: обновлятор
  распаковывает пакет, копирует файлы в `/system` (первыми), ставит оверлеи и
  приложения, затем **перезагружает телефон**. Скрипт запускается отвязанно
  (`setsid`), потому что переустановка самого обновлятора убивает процесс;
  обновлятор ставится последним, `reboot` делает сам скрипт.
  - Формат delta-пакета: `manifest.json` + `apk/` + `overlay/` + `system/`.
    Генератор — `mobile/marmite/firmware/make_delta_zip.ps1`
    (`-Version -ApkDir -OverlayDir -SystemDir`; имена оверлеев берёт через `aapt2`).
  - Проверено на marmite 23.12 полным циклом: 5 APK установлены (`Success` ×5),
    файл в `/system/etc/...` сохранился после ребута (запись идёт в реальный
    раздел; `/system` = rootfs, remount по `/`).
  - Тихий тестовый запуск без тапов:
    `am start -n org.zeroc.updater/.MainActivity -e apply_zip <путь> [-e no_reboot true]`.

### Мастер первой настройки (org.zeroc.setup) — НЕ запускается сам

Шесть шагов в стиле Lineage (приветствие, язык, оформление, Wi-Fi, помощь,
готово), русский/английский переключаются на лету, смена локали — без ребута.
В 1.2 в него добавлено:

- intent-filter `MAIN` + `DEVICE_INITIALIZATION_WIZARD` + `SETUP_WIZARD` +
  категория `HOME` (чтобы быть временным «домом» до конца настройки);
- перенесена старая логика первого запуска из прежнего `ZerOSSetup`: дефолты
  (секунды часов, инверсия навбара, тёмная тема) и установка Magisk manager
  в `/data/app` (`BootReceiver` + `MagiskInstaller`, Java);
- после завершения мастер **выключает себя**, и «домом» снова становится
  лаунчер; на уже настроенной системе не перехватывает Home;
- шаг темы больше не блокирует мастер, если нет root (тему можно включить позже
  в «Оформлении»).

**Блокер:** `android:priority` на intent-filter система **не учитывает** —
в APK приоритет есть (`10`), а резолвер видит `0` (у стокового Lineage Setup
Wizard — `9`). Причина не найдена. Поэтому на чистой `/data` наш мастер «домом»
пока не становится и **первую настройку не показывает**. Нужен другой механизм
запуска (идеи: `set-home-activity` из system-приложения на BOOT_COMPLETED,
`START_ACTIVITIES_FROM_BACKGROUND`, или разбираться с парсингом приоритета).

---

## Грабли, на которые уже наступали (важное)

- **priv-app + `ro.control_privapp_permissions=enforce` → кирпич.** Если положить
  приложение в `/system/priv-app`, каждое запрошенное `signature|privileged`
  право должно быть в `privapp-permissions-*.xml`, иначе
  `PackageManagerService` роняет system_server и **телефон грузится в recovery**.
  23.12: `ZerOSSetup` в priv-app запросил `CHANGE_CONFIGURATION` и
  `OVERRIDE_WIFI_CONFIG`, которых не было в whitelist — marmite ушёл в recovery.
  Починено (файл `mobile/marmite/firmware/zerohome/privapp-permissions-zerosetup.xml`
  дополнен, на телефоне поправлено из TWRP). Держать whitelist синхронно с
  манифестом.
- **`package_cache`.** При замене APK в `/system` «на месте» каталог не меняет
  mtime, и Android берёт старый разобранный пакет (симптом: «Component class …
  does not exist»). Лечится `touch` каталога и
  `rm -f /data/system/package_cache/<AppDir>-*`.
- **`/system` remount.** Из `su -c` капризничает; надёжно через TWRP либо
  `su -M -c 'mount -o rw,remount /'` (на marmite `/system` = rootfs).
- Кириллица в путях ломает `aapt2`/`apksigner`; кириллица в `.ps1` без BOM ломает
  PowerShell 5.1. Скрипты репозитория — ASCII или UTF-8 с BOM.

---

## ZerOS I 1.1 (marmite) — собрана, прошита, опубликована (19.12.2026)

1.1 собиралась из **правильного ZerOS-образа**, потому что у 1.0 и Beta 5
`system.img` = AOSP (выложены по ошибке, помечены на сайте `disabled`).

- Образ **запечён**, а не снят: пропы `1.1`, патченые `Settings.apk` и
  `SystemUI.apk`, в `/system/product/priv-app` — ZerOSThemes, ZerOSAbout, ZerOSLab,
  в `/system/product/overlay` — три оверлея польской темы, whitelist'ы,
  SELinux-метки; `resize2fs -M` (1 373 630 464).
- Пакет `ZerOS-I-1.1-marmite-full.zip` (737 805 986, md5
  `e752908314816bbc120c08fa55916556`): установщик пишет только `boot`, `vendor`,
  `system`, весь payload — внутри `system.img`; чистит кэши пакетов, кладёт
  `profiles.xml` только после вайпа.
- Прошит **без вайпа** (md5 `boot`/`vendor` совпали до записи) — версия стала
  `1.1`, root/Magisk 31.0 живы, данные целы, польская тема активна.
- Опубликован: asset в релизе GitHub (тег `marmite`), `docs/releases.js` пересобран.
- Коммиты: `a648c29`, `6f88cff`, `a17d6f6`, `31b6e64`, `f021ead`, `75caa5d`,
  `212a9d4`.
- Бэкап прежней системы — на ПК:
  `zeroc/swift2/backup/zeroc-backup-20261219-190753` (boot/system/vendor, md5
  сверены); копии с телефона удалены.
- Скрипты: `zeroc/swift2/flash_zeros11.ps1` (без вайпа),
  `flash_zeros11_clean.ps1` (проверено), `finish_`, `verify_`, `pull_backup.ps1`,
  `publish_zeros11.ps1`; заметки — `zeroc/swift2/README.md`.
- **Проверка «с нуля»** (20.12, `flash_zeros11_clean.ps1`): вайп, md5 совпал,
  после загрузки версия `1.1`, 16 zeroc-пакетов, свежая `/data`, `profiles.xml`
  на месте, root живой. Нюанс: польская тема после чистой установки **выключена**
  — включает приложение Themes, так решено.

### Коммиты 1.2 (23.12.2026)

- `57a7eec` — delta-OTA, «Аккумулятор» отдельным пакетом, whitelist настройки,
  поле `date` в `site_releases.ps1`.
- `c205ecc` — исходники приложений ZerOS в репозитории, одним проектом.

---

## Открытые хвосты

1. **Мастер первой настройки** — добить запуск на чистой `/data` (см. блокер выше).
2. **a5xelte — на паузе** (решение 23.12): поддержку приостановили, оставлен 1.0.
3. Образ 1.2 собирается **без телефона**: `firmware/build_all.ps1`
   (APK → `bake_system.sh` в WSL печёт `system.img` → full.zip → md5).
4. **tk-p86: выложить** — пакет собран, в `releases.js` устройства нет.
5. **ZerOS US (Under Stock)** — категория открыта, не начата.
6. Битые 1.0/Beta 5 на сайте только помечены `disabled`; правильный образ не
   перезалит.
7. Старые per-app каталоги в репозитории (`firmware/zerocabout` — исходник
   прежнего MD2-приложения, `firmware/zeroupdater` и др.) — решить, чистить ли.

## Состояние marmite

- ZerOS I 1.1 (образ 1.1), ru, польская тема включена, патченые
  Settings/SystemUI. Root: Magisk 31.0 (`su` работает), TWRP 3.7.0_9-0.
- 23.12 телефон временно уходил в recovery из-за whitelist (см. грабли) —
  починено; сейчас грузится нормально, `device_provisioned=1`,
  `user_setup_complete=1`.
- В `/system/priv-app/ZerOSSetup/ZerOSSetup.apk` лежит наш APK 1.2 (вручную),
  whitelist на телефоне поправлен; в образ это ещё не запечено.
- Бэкап разделов до 1.1 — на ПК, откат возможен через TWRP.

## Что поменялось в окружении

- Репозиторий: `G:\sillytech\opencodes\ZerOS` (был `G:\кирпич\ZerOS`).
- План — Obsidian-vault `G:\кирпич\plan`, единственный файл плана
  `ZerOS.canvas`; дубли (`План.md`, `ZerOS.md`) удалены 19.12.
- Вернули UAC (`EnableLUA=1`), бэкап — `docs/uac-backup-20261219-212954.reg`.
- GUI для WSL — через VcXsrv (родной WSLg на Win10 не рисует); детали —
  `docs/wsl-gui.md`.
- SDK `G:\Android-sdk` (platforms android-36, build-tools 37.0.0),
  `GRADLE_USER_HOME=G:\Sillytech\gradle-home`, JDK 21.
- Платформенный ключ — `C:\work\settings_apk\keys` (`platform.pk8`,
  `platform.x509.pem`).

---

## Прочее (кратко; детали — `G:\кирпич\docs\AGENTS-full.md`, вне репозитория)

- **Mi Box S (MDZ-22-AB, gen 1)** — восстановлен из софт-брика (Amlogic USB
  Burning Tool, кабель USB-A↔A, `Erase bootloader` выкл), деблоатнут на 24
  пакета; скрипты — `zeroc/mibox-s/`.
- **a5xelte** — ZerOS I 1.0, не трогали.
- **tk-p86** — брендинг и пакет собраны локально, не выложены.
- **SM-T210** — наработки ZerOS Classic I в `zeroc/sm-t210`.
- **ZeroPC / Zero Lab** — утилита на Python (adb, fastboot, Burning Tool),
  `G:\кирпич\ZeroPC`.
- **RE:Jailbreak** (`G:\кирпич\rejailbreak\`: Euphoria, rejaild, Tore, GlassKit) —
  отдельный проект, детали в `G:\кирпич\docs\AGENTS-full.md` и
  `G:\кирпич\docs\handoff-archive.md`.
