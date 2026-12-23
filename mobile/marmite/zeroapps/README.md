# ZeroUI — приложения ZerOS

Наши in-house приложения (Material 3 Expressive, Compose) одним Gradle-проектом.
**Единственное место, где лежат их исходники** — этот каталог.

| Модуль | Пакет | Что это |
|---|---|---|
| `:about`   | `org.zeroc.about`   | «О телефоне» (заменяет стоковый экран) |
| `:battery` | `org.zeroc.battery` | «Аккумулятор» |
| `:themes`  | `org.zeroc.themes`  | «Оформление» (RRO-оверлеи, польская тема) |
| `:setup`   | `org.zeroc.setup`   | Мастер первой настройки + дефолты первого запуска |
| `:updater` | `org.zeroc.updater` | OTA-обновление (full через recovery, delta прямо в ОС) |

Ни у одного приложения нет иконки в списке приложений (`category.LAUNCHER`):
они открываются системой или из Settings.

Проект лежит по ASCII-пути, поэтому сборка идёт прямо здесь — копировать в
`%TEMP%` (как в старых `firmware/*/build.ps1`) не нужно: кириллица ломает
`aapt2`/`apksigner`, а путь до этого каталога без неё.

## Сборка

```powershell
# всё сразу: собрать, выровнять и подписать платформенным ключом
.\build.ps1

# или вручную
$env:ANDROID_HOME = 'G:\Android-sdk'
.\gradlew.bat :about:assembleRelease
.\gradlew.bat :updater:assembleRelease
```

`build.ps1` раскладывает результат в `dist\`:

```
dist\ZerOSAbout.apk  ZerOSBattery.apk  ZerOSThemes.apk  ZerOSSetup.apk  ZerOSUpdater.apk
```

Отпечаток ключа должен совпадать с системой (platform key), иначе приложения не
получат signature-права (`WRITE_SECURE_SETTINGS`, `REBOOT`, …).

## Версии

Поколение — по базе Android (10 → I), внутри: правка +0.0.1, функция +0.1.0,
ломающее +1.0.0 (см. `../../docs/versions.md`). `versionCode` — целое, растёт на
каждую сборку в релиз.

## Что важно помнить

- **`/system/priv-app` + `ro.control_privapp_permissions=enforce`.** Если положить
  приложение в priv-app, каждое запрошенное `signature|privileged`-право должно
  быть в `privapp-permissions-*.xml`, иначе `PackageManagerService` роняет
  system_server и телефон грузится в recovery. Для `:setup` — это
  `mobile/marmite/firmware/zerohome/privapp-permissions-zerosetup.xml`.
- **`package_cache`.** При замене APK в `/system` «на месте» каталог не меняет
  mtime, и Android берёт старый разобранный пакет. Делать `touch` каталога и
  чистить `/data/system/package_cache/<AppDir>-*`.
- **Тема.** Польская палитра включается оверлеями (`org.zeroc.theme.polish*`) и
  свойством `persist.zeroc.polish`; выключено — берём акцент из системы
  (Material You).
