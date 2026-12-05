ZerOS I 1.0 beta3 для Wileyfox Swift 2 (marmite)
=================================================

Что делает патч
---------------
Ставит ZerOS Home (Lawnchair 2.1) системным лаунчером, делает его QuickStep
системным списком последних приложений и задаёт дефолты ZerOS для чистого
/data: секунды на часах, тёмная тема, все значки в статусбаре, инвертированные
кнопки навигации, набор плиток в шторке, системные профили и разрешения
Lawnchair.
Заодно убирает Trebuchet: в этой сборке LineageOS он не запрашивает
MANAGE_ACTIVITY_STACKS/STATUS_BAR, его собственный обзор падает, и он
конкурирует с Lawnchair за роль HOME. Всё пишется прямо в /system, Magisk
и модули не нужны.

Состав
------
  system/priv-app/Lawnchair/Lawnchair.apk
  system/priv-app/ZerOSSetup/ZerOSSetup.apk
  system/etc/permissions/privapp-permissions-lawnchair.xml
  system/etc/permissions/privapp-permissions-zerosetup.xml
  system/etc/sysconfig/lawnchair-hiddenapi-package-whitelist.xml
  system/etc/default-permissions/default-permissions-lawnchair.xml
  system/product/overlay/ZerOSRecents.apk
  system/product/overlay/ZerOSQs.apk
  profiles.xml            копируется в /data/system при установке

Почему это работает
-------------------
Список последних приложений в Android 10 выбирается по строковому ресурсу
framework-res config_recentsComponentName. На marmite там прописано
com.android.launcher3/com.android.quickstep.RecentsActivity.

ZerOSRecents.apk — статический RRO-оверлей на пакет android (isStatic=true),
который заменяет эту строку на
ch.deletescape.lawnchair.ci/com.android.quickstep.RecentsActivity.
Оверлей лежит в /system/product/overlay и подписан платформенным ключом,
поэтому OverlayManager держит его включённым при каждой загрузке.
Ровно тот же приём использует QuickSwitch, но здесь он вшит в образ
и не требует Magisk.

ZerOSQs.apk — такой же статический оверлей на com.android.systemui, который
подменяет quick_settings_tiles_default. SystemUI берёт этот список, когда
настройки sysui_qs_tiles ещё нет, то есть на чистой установке шторка сразу
открывается с нужными плитками (включая профили LineageOS).

Lawnchair лежит в priv-app, потому что QuickStep использует закрытые API
лаунчера. Поэтому к нему прилагаются полный privapp-whitelist (на marmite
включён ro.control_privapp_permissions=enforce, без whitelist был бы бутлуп)
и hidden-api whitelist.

default-permissions выдаёт Lawnchair все опасные (runtime) права заранее:
привилегированное приложение не получает их само, и без этого файла оно при
каждом холодном старте показывает диалог. Права остаются отзываемыми
(fixed="false").

Дефолты, которые нельзя задать ресурсом
---------------------------------------
У clock_seconds и sysui_nav_bar_inverse нет def_*-ресурсов в SettingsProvider,
поэтому оверлеем их не выставить. Тёмную тему дополнительно блокирует
config_lockDayNightMode: переключить её может только приложение с
MODIFY_DAY_NIGHT_MODE. Всё это пишет ZerOSSetup.apk — платформенно
подписанный priv-app с WRITE_SECURE_SETTINGS и MODIFY_DAY_NIGHT_MODE. Он
ловит BOOT_COMPLETED и сразу пишет недостающие clock_seconds и
sysui_nav_bar_inverse. Тёмную тему на первой загрузке включить нельзя:
UiModeManagerService отказывает, пока не завершён мастер настройки, а
BOOT_COMPLETED приходит раньше. Поэтому приложение повторяет попытку через
AlarmManager (раз в 15 секунд, до 30 минут), ждёт user_setup_complete=1,
затем пишет ui_night_mode/ui_night_mode_override, вызывает
setNightMode(MODE_NIGHT_YES) и проверяет результат. Одноразовый флаг в
данных приложения закрывает цикл: ручной выбор, в том числе светлой темы,
после этого не перетирается. Если сбросить данные приложения, сид
повторится к месту.

icon_blacklist писать не нужно: пустое значение и есть дефолт, все значки
показываются. Плитки шторки задаёт ZerOSQs.apk.

Профили лежат в /data/system/profiles.xml, который стирается вместе с
данными, а из Android туда не записать. Поэтому установщик копирует
profiles.xml в /data/system при прошивке, если файла ещё нет. Порядок
«wipe data -> install» работает; wipe уже после установки профили сотрёт.

Сборка
------
  python build_zerohome.py
  powershell -File app\build_app.ps1
  powershell -File make_zerohome_zip.ps1

Исходник Lawnchair в репозиторий не входит (APK собираются скриптом, *.apk
в .gitignore). Нужен файл Lawnchair_2.1-2627-ci-q-merge.apk, 8 798 234 байт,
md5 d341f2af14b8afd35d13688bf9e95d55; путь по умолчанию —
%USERPROFILE%\Downloads. Другой APK можно указать через --apk, но тогда
проверьте, что пакет внутри всё ещё ch.deletescape.lawnchair.ci.

ZerOSSetup собирается отдельно из app/: aapt2 -> javac (Java 8) -> d8 ->
classes.dex в apk -> zipalign -> apksigner платформенным ключом. Сборка идёт
во временном ASCII-каталоге, потому что apksigner не открывает кириллические
пути.

Контрольные суммы собранного:
  Lawnchair.apk     md5 d341f2af14b8afd35d13688bf9e95d55 (копия исходника)
  ZerOSRecents.apk  md5 d92799cfa6fce4da93644e9e2540d534
  ZerOSQs.apk       md5 307aa7858496886d968f38830e045a75
  ZerOSSetup.apk    md5 53ac779f035171787dc8c0a75d008439
  profiles.xml      md5 6f58dc48816c9d1e273e031e44c921e8

Установка
---------
  1. Загрузиться в TWRP.
  2. Install -> выбрать этот zip.
  3. Reboot to system.

После первой загрузки домашний экран — ZerOS Home. Если Android спросит
выбор лаунчера, выбрать ZerOS Home и «Всегда». Настройки применяются на
первой загрузке (ZerOSSetup), профили уже лежат в /data.

Откат
-----
Перед записью старые версии файлов копируются в
/sdcard/zerobak-home-<дата>/, туда же целиком складывается удалённый
Trebuchet (product/priv-app/Trebuchet). Чтобы вернуть сток, удалить из
/system:
  priv-app/Lawnchair/
  priv-app/ZerOSSetup/
  etc/permissions/privapp-permissions-lawnchair.xml
  etc/permissions/privapp-permissions-zerosetup.xml
  etc/sysconfig/lawnchair-hiddenapi-package-whitelist.xml
  etc/default-permissions/default-permissions-lawnchair.xml
  product/overlay/ZerOSRecents.apk
  product/overlay/ZerOSQs.apk
и перезагрузиться: recents снова станет com.android.launcher3.

Ограничение
-----------
Патч рассчитан на LineageOS 17.1 (Android 10) на marmite и TWRP.
