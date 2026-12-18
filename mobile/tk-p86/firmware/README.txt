#ZerOS I 1.0 — TK-P86 (планшет)
ZerOS — мобильная операционная система. Быстрая, лёгкая и сделанная с вниманием к деталям.
Первый релиз для планшета.

#Что внутри:
- LineageOS 17.1 GSI (Android 10) с брендингом ZerOS I 1.0
- ZerOS Home (Lawnchair), ZerOS Lab, ZerOS Music, Setup, обои Mita
- тема ZerOS: розовый акцент, шрифт Rubik, форма иконок, логотип
- страница «О планшете» с версией ZerOS
- загрузочная анимация 800x1280
- Magisk в boot (ставится приложением, нужен ZerOS Lab)

#Установка (Windows):
1. Распаковать архив целиком.
2. Включить на планшете «Отладка по USB», подключить кабелем.
3. Запустить flash.bat (или flash.ps1) и дождаться конца.
   Скрипт прошьёт system и boot, очистит данные, дождётся первой загрузки
   и поставит менеджер Magisk.

Вручную:
  adb reboot bootloader
  fastboot -S 16M flash system system.img
  fastboot flash boot boot.img
  fastboot erase userdata
  fastboot erase metadata
  fastboot reboot
  :: после первой загрузки:
  adb install -r Magisk.apk

#Важно:
- Установка стирает все данные планшета.
- TWRP для TK-P86 не существует, поэтому это не zip для recovery,
  а fastboot-пакет.
- Первая загрузка может идти 2-6 минут.
- Magisk ставится обычным приложением (не системным) и версии 31.1 —
  ровно той, которой пропатчен boot. Открой его один раз: он предложит
  «расширенную установку» — согласись и дождись перезагрузки, иначе root
  не заработает. Права приложениям Magisk выдаёт сам (ZerOS Lab попросит).
- Откат на сток: образы в G:\кирпич\zeroc\tk-p86\stock
  (system, vendor, boot_current) через fastboot flash.

Приятного пользования!
