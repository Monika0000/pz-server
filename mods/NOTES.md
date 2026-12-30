# Заметки о модах

Здесь то, чего не видно из списков: почему мод убран, что у него сломано и что проверить перед добавлением.
Игра 42.23.0, Viewpoint 0.1.7.2. Дата в скобках — когда это проверено.

## Не ставить

| Мод | ID | Причина |
|---|---|---|
| Yeah, It's Water (PoolPit 2.2.6) | 3816856700 | У большого водоёма `Lakes.scanChunk` занимает 95% главного потока, в игре 5 кадров в секунду. Перестраивает плитки озёр в сохранении, см. «Удаление модов» (30.12.2026) |
| Real Water | 3832474484 | Сделан не для Viewpoint, автор не проверял мультиплеер |
| True Ballistics 1.4.6 | | Сам отключается: в 42.23 нет нужных ему методов игры. Вернуть, когда автор обновит |
| 3D Doors, Gates & Garages | 3818859807 | `versionMax=42.21`. Вернуть, когда автор обновит |
| Raven Creek | | Только Build 41 |
| Neat Crafting, Neat Building, NeatUI, Better Terrain, Arsenal, ZDVTBCompat, Animal Hitbox, Ultimate Context Menu, Immersive Suicide, старый Improvised Silencers, Mod Load Order Sorter, ZombieBuddy Extensions | | Ограничение версии, конфликт с другими модами или не подходят серверу |

## Выключенные варианты

В одном предмете Мастерской бывает несколько Mod ID, и `sync_mods.py` включает все. Лишние перечислены в `exclude_mods` файла `config/rules.json`.

- **Tomb's Body (3429790870):** текстуры `TombBodyTex`, `TombBodyTexDOLL` и `TombBodyTexNUDE` исключают друг друга, включена `NUDE`.
- **SPNCC (3414634809):** `SPNCCFaces` несовместим с текстурами Tomb's Body.
- **Tomb's Body Compatibility (3431734923):** варианты `BootsExp` требуют мода Boots Expanded, его нет.
- **Ladders (3629835761):** для 42.22+ нужен `Ladders4222`.
- **Simply Real Water (3829002754):** `ViewpointDeepWaterAnyPack` нужен только со скачанными пакетами шейдеров.
- **Viewpoint QOL (3811256204):** `ProjectViewpointQOLControllerSupport` нужен только для геймпада и просит у игрока ещё одно подтверждение Java.

## Известные проблемы

| Мод | Что происходит | Что сделано |
|---|---|---|
| Lethal Stealth, that DAMN Library | На Linux не находятся анимации из-за регистра имён | Патч `lowercase_copy` |
| Spongie's Clothing | Маска куртки в сером PNG с глубиной 1 бит, Viewpoint отключается с ошибкой `Unsupported bit depth` | Патч `png_8bit` |
| Bicycle | Иконка колеса в PNG с глубиной 16 бит, игра её не читает | Патч `png_8bit` |
| Visible Construction | Lua-ошибка при входе: событие `OnDoTileBuilding2` в 42.23 называется `OnDoTileBuilding_Keyboard` | Monika's Server Fixes |
| Lethal Stealth | Lua-ошибка при входе: пустой список игроков приходит как `nil` | Monika's Server Fixes |
| Project Viewpoint ADS | В логе `NoSuchMethodError: GameClient.getPlayers()`: оружие в руках других игроков может быть не видно | Не проверено вдвоём |
| True Weathers | Не узнаёт шейдеры Viewpoint: нет дождя на стёклах машин и части снега | Ждём обновления |
| More Damaged Objects | Сотни строк `duplicate texture` на сервере | Безвредно, мод намеренно переопределяет плитки |

Строки `AdvancedAnimator$1.visitFileFailed` и `NoSuchFileException` про `AnimSets` и `actiongroups` тоже безвредны: игра ищет эти папки у каждого мода.

## Особенности настроек

- **Living Hordes (3691686404)** сам управляет числом зомби и при первом старте обнуляет `PopulationMultiplier` и соседние параметры. Не возвращать их и не добавлять `Zombies` в `config/server.json`, иначе зомби появятся дважды. Количество задаёт раздел `ZombieMigration`. Первую настройку мод может попросить у администратора в игре. При удалении мода вернуть параметры популяции и начать мир заново, иначе карта останется пустой.
- **Airdrop (3738819163):** включён общий режим (`AirdropMode = 2`), боссом в моде служит Майкл Джексон, он выключен (`MJEventEnabled`).
- **Knox Underground (3811471690)** создаёт пещеры и канализацию вместе с миром. Добавлять и убирать только с новым миром. Дополнение для Viewpoint (3839374873) его автор в игре не проверял.
- **Aftermath (3861471562)** меняет города при загрузке участков, в том числе уже посещённых.

## Monika's Video Memory (3866544167)

Клиентский Java-мод, исходники в `java/MonikasVideoMemory`. Проверен с игрой 42.23.0 и Viewpoint 0.1.7.2 на Radeon RX 9070 XT (30.12.2026). Замеры и решения: [`docs/vram-mod-plan.md`](../docs/vram-mod-plan.md).

- **Что делает:** создаёт текстуры глубины плиток сразу в однобайтном формате. С драйвером AMD это около 750 МБ видеопамяти. На NVIDIA, Intel и Linux не проверялся.
- **Перепись:** клавиша Pause сохраняет в `Zomboid/Lua/MonikasVideoMemory` отчёт о том, что занимает видеопамять.
- **Выключить:** `enabled=false` в `Zomboid/Lua/MonikasVideoMemory/settings.properties`.
- **После обновления игры или Viewpoint** мод сам выключается и пишет в лог `is off: checked with …`. Чтобы вернуть его: проверить, что `TileDepthTexture` и загрузка глубины в FastLoading не изменились, поправить версии в `Main.java`, собрать `python scripts/build_video_memory.py`, сравнить перепись с `depthTiles=true` и `false` и посмотреть на полы, стены и деревья.
- **Подпись:** `python scripts/build_video_memory.py --sign`, после каждой сборки заново. Ключ лежит вне репозитория, в `~/.signing/zombiebuddy.key`. Строка `JavaModZBS:…`, которую печатает скрипт, должна быть в открытом профиле Steam: если `.zbs` есть, а ключа в профиле нет, ZombieBuddy блокирует мод у всех.
- **Где включён:** в клиентской коллекции (`mods/client.txt`) и в наборе для игроков (`mods/mod-ids.txt`). В `mods/server.txt` не добавлять: серверный список обязателен для каждого игрока.
- **Настройки Viewpoint:** пресет шейдерпака при запуске переписывает его параметры. Чтобы `pack.default.shadowResolution` в файле подействовал, нужен `packPreset.default=Custom`.

## Перед добавлением мода

1. Проверить `versionMin`, `versionMax`, `require` и `incompatible` в `mod.info`. Моды с устаревшим `versionMax` скрипт не включает сам.
2. Если Mod ID несколько, выбрать нужные, остальные добавить в `exclude_mods`.
3. Для модов с текстурами проверить PNG: игра читает серые, RGB и RGBA только с глубиной 8 бит, палитровые — с любой.
4. Узнать, меняет ли мод карту в сохранении. Если да, сделать `pz backup` до первого запуска.
5. Сравнить журнал сервера до и после.
6. Зайти в игру и проверить кадры там, где мод работает: старт сервера без ошибок ещё не значит, что в игре всё хорошо.

## Удаление модов

Мод, который добавляет свои плитки, оставляет в сохранении дыры. Yeah, It's Water за час заменил около тысячи плиток воды. После его удаления затронутые файлы `map/X/Y.bin` пришлось убрать при остановленном сервере, и игра создала эти участки заново. Постройки и вещи на таких участках пропадают.

## Свои Lua-исправления

Чужие Lua-файлы не править: при `DoLuaChecksum=true` сервер не пустит игрока, у которого файл отличается. Исправления добавлять в `workshop/MonikasServerFixes` (3866012444) и обновлять его через меню Мастерской в игре.
