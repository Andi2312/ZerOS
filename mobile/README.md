# ZerOS Mobile

Мобильная ветка ZerOS: сборки под конкретные аппараты поверх LineageOS.
Здесь только код, скрипты и документация; образы прошивок — в **Releases**
(один релиз на канал устройства, файлы всех версий внутри).

## Устройства

| Устройство | Кодовое имя | База | Версия ZerOS | Папка |
|---|---|---|---|---|
| Wileyfox Swift 2 | `marmite` | LineageOS 17.1 (Android 10) | **I 1.1** | [`marmite/`](marmite/) |
| Samsung Galaxy A5 2016 | `a5xelte` | LineageOS 17.1 (Android 10) | I 1.0 | [`a5xelte/`](a5xelte/) |
| Планшет TK-P86 | `tk-p86` | LineageOS 17.1 GSI (Treble) | I 1.0 (не выложен) | [`tk-p86/`](tk-p86/) |

## Что внутри

- `docs/` — [`versions.md`](docs/versions.md) (схема версий и поколений),
  [`architecture.md`](docs/architecture.md), [`palette.md`](docs/palette.md);
- `<устройство>/firmware/` — исходники оболочки и скрипты сборки APK/образа;
- `understock/` — ветка **ZerOS US** (Under Stock): сборки на стоковой
  прошивке устройства, поколение считается от максимального стока.

## Как собирается

APK: `aapt2` → `javac` → `d8` → `zipalign` → `apsigner` (см. `AGENTS.md` в
корне рабочей папки). Образ: инкрементальная правка `system.img`, затем
пакет для TWRP (`make_full_zip.ps1` у marmite), внутри пакета — только
образы, весь payload запечён в `system.img`.
