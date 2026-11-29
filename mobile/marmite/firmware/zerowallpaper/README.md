# MitaWallpaper — скрытые зимние обои

Живые обои для ZerOS: «миты» падают сверху каждые две секунды на размытом фоне.

В системе приложение невидимо:

- нет иконки в меню и в списке приложений (у активности нет `LAUNCHER`-фильтра);
- сервис обоев выключен в манифесте (`android:enabled="false"`), поэтому его
  нет и в выборе живых обоев;
- **1 декабря каждого года** при загрузке (и при ежедневной проверке по
  будильнику) `DecFirstReceiver` включает сервис и ставит обои сам.

Год последней установки хранится в `SharedPreferences` (`mita` / `applied_year`),
поэтому в один год обои ставятся один раз. Если пользователь сменил обои вручную,
1 декабря следующего года они встанут снова.

## Структура

| Путь | Что это |
| --- | --- |
| `src/com/zeroc/mitawallpaper/` | Исходники Java |
| `android/` | Ресурсы и манифест (проект apktool) |
| `gen/com/zeroc/mitawallpaper/R.java` | `R` из `android/res` |
| `dist/MitaWallpaper.apk` | Готовая сборка, подписана платформенным ключом |

`android/` — это декодированный APK (apktool, `-s`), поэтому ресурсы лежат
в исходном виде, а `classes.dex` при сборке подменяется свежим из `src/`.

## Сборка

```powershell
powershell -File build.ps1
```

Собирать можно только в ASCII-пути (apksigner не открывает кириллические пути),
поэтому проект копируется во временную папку `%TEMP%\zerowallpaper_build`.

Порядок: `javac` → `jar` → `d8` → `apktool b` (ресурсы + манифест) → подмена
`classes.dex` → `zipalign` → `apksigner` платформенным ключом.

Нужны: JDK 21, `android-all-10.jar` (AOSP 10, для `javac`/`d8`), build-tools
(`d8`, `aapt2`), `apktool.jar`, `zipalign.exe`, `apksigner.jar` и ключи
`platform.pk8` / `platform.x509.pem`.

## Как ставится в систему

Как системное приложение в `/system/priv-app/MitaWallpaper/MitaWallpaper.apk`
плюс whitelist `SET_WALLPAPER_COMPONENT` в
`/system/etc/permissions/privapp-permissions-com.zeroc.mitawallpaper.xml`.

`SET_WALLPAPER_COMPONENT` — привилегированное разрешение; без whitelist система
его не выдаёт, а без него `WallpaperManager.setWallpaperComponent()` не работает.

Сервис обязан резолвиться через `queryIntentServices("android.service.wallpaper.WallpaperService")`
— по этому фильтру `WallpaperManagerService` проверяет, что выбранный компонент
действительно является сервисом обоев. Поэтому фильтр в манифесте остаётся,
а прячется всё через `android:enabled="false"`.
