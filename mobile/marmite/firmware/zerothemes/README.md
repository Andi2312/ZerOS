# zerothemes — темы ZerOS (marmite)

«Польская тема»: красно-белое оформление (акцент, фон, шторка, плитки) плюс
приложение-переключатель `ZerOS Themes`.

```
build_zerothemes.ps1     сборка всего: 3 оверлея + приложение
ovl/polish-android/      RRO на android: акцент и фоны (values = светлая
                         тема, values-night = тёмная)
ovl/polish-systemui/     RRO на com.android.systemui: шторка, уведомления,
                         меню питания (цвета по режимам)
ovl/polish-settings/     RRO на com.android.settings: их собственные цвета
                         фона (у Settings свои ресурсы, фреймворковых мало)
app/                     приложение org.zeroc.themes (выбор темы)
systemui/                патч SystemUI: белые плитки быстрых настроек
```

Сборка (нужны Android SDK, JDK, платформенный ключ, подключённый телефон):

```
powershell -File build_zerothemes.ps1            # dist\*.apk
powershell -File build_zerothemes.ps1 -Install   # + поставить на телефон
```

Оверлеи подписаны платформенным ключом (`C:\work\settings_apk\keys`) — иначе
RRO на системные приложения не применяются. Сборка идёт в ASCII-временном
каталоге: aapt2 не открывает кириллические пути (в репозитории путь русский).

## Как это работает

Тема — это три runtime-RRO (`android:isStatic="false"`, поэтому по умолчанию
они **выключены** и система выглядит как сток) плюс persist-свойство
`persist.zeroc.polish` для того, что оверлеем не сделать.

Приложение `ZerOS Themes` (`org.zeroc.themes`) показывает список тем, отмечает
включённую (по свойству) и по нажатию:

1. включает/выключает оверлеи через `su -c cmd overlay enable|disable --user 0`;
2. ставит `persist.zeroc.polish=1|0`;
3. проверяет результат по `cmd overlay list` и перезагружает телефон
   (оформление фреймворка подхватывается только при загрузке).

Состояние читается без root (`getprop persist.zeroc.polish`), root нужен только
для применения — Magisk спросит разрешение один раз.

Иконки в списке приложений у неё нет: вход — пункт **«ZerOS Themes»** в
настройках. Его добавляет `../zerosettings/patch_res.py` (`patch_top_level`):
в `res/xml/top_level_settings.xml` перед «О телефоне» вставляется `Preference`
с `<intent>` на `org.zeroc.themes/.MainActivity`. Пересобрать настройки:
`powershell -File ../zerosettings/build.ps1`.

## Плитки быстрых настроек (патч SystemUI)

Выключенная плитка — белая с тёмно-красным значком, включённая — акцентная.
Ресурсами это не сделать (цвет плитки считается в коде по состоянию), поэтому
правится `classes.dex` SystemUI:

* `QSTileBaseView.getCircleColor` — фон плитки: `STATE_INACTIVE` → белый;
* `QSTileImpl.getColorForState` — цвет значка: `STATE_INACTIVE` → тёмно-красный.

Обе правки работают только при `persist.zeroc.polish=1` (иначе сток), поэтому
вне польской темы вид плиток не меняется. Подпись плитки не трогаем — она
рисуется под квадратом, на фоне панели, и должна оставаться светлой в тёмной
теме.

```
powershell -File systemui\build_systemui.ps1             # dist\SystemUI.apk
powershell -File systemui\build_systemui.ps1 -Install    # + поставить (сток
                                                         #   копируется в /data/zerobak)
```

Правки — `systemui/patch_systemui.py` (идемпотентный, якоря проверяются),
сборка: apktool `-r` (ресурсы остаются байт-в-байт стока) → smali → подмена
`classes.dex` в копии исходного APK → zipalign → подпись платформенным ключом.
Откат: `cp /data/zerobak/SystemUI-stock.apk … && killall com.android.systemui`.

## Светлая тема: почему перекрашен «белый»

Домашний экран «Настроек» в светлой теме берёт фон из их стиля
`Theme.Settings.Home`, где стоит `windowBackground = @android:color/white`,
поэтому одного набора фоновых цветов мало — в светлой теме (`values/`)
переопределён сам `@android:color/white` (#ffcccc). В `values-night/` он снова
белый, тёмная тема не меняется. Стиль целиком переопределять нельзя: RRO
заменяет бэг, и «Настройки» падают.

Светлая палитра: фон #ffcccc, всплывающие поверхности/карточки #ffd9d9,
акцент #d01f3c. Тёмная: фон #2b0f14, поверхности #3a161d, акцент #dc143c.

## Что осталось

* **ZeroBattery** вместо пункта «Батарея» в настройках;
* **свой экран «О телефоне»** — отложен: готовое приложение `zerocabout`
  (Material, 3 вкладки) пользователю не понравилось, делать заново;
* упаковка оверлеев и патченого SystemUI в релизный zip (сейчас оверлеи
  ставятся как обычные приложения; для прошивки им место в
  `/system/product/overlay`, а SystemUI — в `/system/product/priv-app/SystemUI`).
