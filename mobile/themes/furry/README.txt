ZerOS Lab: тема "Фурри"
========================

Сюда кладутся ресурсы темы. Приложение ZerOS Lab собирается скриптом
mobile/marmite/firmware/zerolab/build_zerolab.ps1, который забирает файлы
из этой папки и вшивает их в APK (assets/furry).

Файлы:

  theme.json        обязательно, описывает тему (см. ниже)
  wallpaper.png     обои (png или jpg, любой размер; приводятся к экрану)
  bootanimation.zip загрузочная анимация (720x1280, кадры в ZIP_STORED)
  iconpack.apk      икон-пак для Lawnchair (необязательно)

Если файла нет:
  - без wallpaper.png приложение не соберётся;
  - без bootanimation.zip анимация не меняется;
  - без iconpack.apk шаг с иконками пропускается.

theme.json:

  {
    "id": "furry",
    "name": "Фурри",
    "accent_light": "#B388FF",
    "accent_dark":  "#7C4DFF",
    "wallpaper": "wallpaper.png",
    "bootanimation": "bootanimation.zip",
    "iconpack": "iconpack.apk"
  }

  accent_light - акцент для светлой темы, accent_dark - для тёмной.
  Пути к файлам относительны этой папки.

Как применить: открыть приложение ZerOS Lab (или набрать *#*#93767#*#*),
подтвердить перезагрузку. Приложение попросит root (Magisk) для
bootanimation и акцента.

Стандартный формат bootanimation.zip:
  desc.txt:  720 1280 30
             p 1 0 part0
             p 0 0 part1
  part0/     кадры появления (проигрываются один раз)
  part1/     кадры цикла (крутятся до конца загрузки)
  ZIP обязательно без сжатия (ZIP_STORED), иначе чёрный экран.
