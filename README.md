# Monika's Server! — Project Zomboid

Хардкорный PvE-сервер с Project Viewpoint (Build 42). / Hardcore PvE server with Project Viewpoint (Build 42).

## Установка для игроков

1. Скачайте архив: **Code → Download ZIP**, и распакуйте его целиком.
2. Закройте Project Zomboid, Steam оставьте запущенным.
3. Запустите установщик:
   - Windows: `install-windows.cmd`
   - Linux: `sh install-linux.sh` (нужен Python 3)
4. В Steam откроется коллекция. Нажмите **«Подписаться на всё»**: установщик дождётся загрузки и продолжит сам.
5. Запустите игру. ZombieBuddy спросит про Java-моды: разрешите моды из этих коллекций.

Установщик ставит ZombieBuddy в папку игры, добавляет набор модов `Monika's Server` и выбирает его. Ваш прежний список модов сохраняется набором `Backup <дата>`. На Linux он также исправляет имена файлов у модов.

После обновления игры запустите установщик ещё раз. На Linux делайте это и после обновления модов.

**Java-моды имеют полный доступ к компьютеру.** Разрешайте только те, которым доверяете.

## Installation for players

1. Download the archive with **Code → Download ZIP** and unpack all of it.
2. Close Project Zomboid and keep Steam running.
3. Run the installer:
   - Windows: `install-windows.cmd`
   - Linux: `sh install-linux.sh` (Python 3 required)
4. A Steam collection will open. Click **Subscribe to all**: the installer waits for the download and continues by itself.
5. Start the game. When ZombieBuddy asks about Java mods, allow the ones from these collections.

The installer puts ZombieBuddy into the game folder, adds the `Monika's Server` mod preset and selects it. Your previous mod list is kept as a `Backup <date>` preset. On Linux it also fixes mod file names.

Run the installer again after a game update. On Linux, run it after mod updates too.

**Java mods have full access to your computer.** Allow only the ones you trust.

## Коллекции / Collections

- [Server Mods](https://steamcommunity.com/sharedfiles/filedetails/?id=3865899251)
- [Client Mods (Viewpoint)](https://steamcommunity.com/sharedfiles/filedetails/?id=3865900491)

## Файлы для администратора

- `config/` — настройки сервера, песочницы и порядка загрузки
- `mods/` — списки модов: ID Мастерской и Mod ID для набора в игре; [`NOTES.md`](mods/NOTES.md) — заметки: что убрано и почему, известные проблемы
- `patches/` — исправления модов: регистр имён для Linux, нечитаемые игрой текстуры для всех
- `workshop/` — свои моды сервера; `link-workshop.cmd` показывает их игре для загрузки в Мастерскую
- `java/` — исходники Java-модов; `python scripts/build_video_memory.py` собирает мод для видеопамяти, `--sign` подписывает его
- `scripts/pz` — управление сервером
- `update-collections.cmd` — отправляет в коллекции Steam отличия от `mods/`
