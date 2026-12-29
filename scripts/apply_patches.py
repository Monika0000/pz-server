#!/usr/bin/env python3
"""Применяет patches/patches.json к скачанным модам. Повторный запуск безопасен.

Нужен там, где регистр имён файлов важен: на сервере и у игроков с Linux.
Lua-файлы так править нельзя: при DoLuaChecksum сервер не пустит игрока с другими Lua-файлами.
"""
import json
import shutil
import sys
from pathlib import Path


def lowercase_copy(root, patch):
    source = root / patch["source"]
    count = 0
    for path in list(source.glob(patch["files"])):
        copy = root / "mods" / path.relative_to(root / "mods").as_posix().lower()
        if copy != path and path.is_file():
            copy.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(path, copy)
            count += 1
    if not count:
        sys.exit(f"{patch['name']}: файлы для патча не найдены, мод изменился. Проверьте patches.json")
    return count


TYPES = {"lowercase_copy": lowercase_copy}


def apply_patches(content, patches_file, ids):
    for patch in json.loads(Path(patches_file).read_text(encoding="utf-8")):
        if patch["mod"] in ids:
            count = TYPES[patch["type"]](content / patch["mod"], patch)
            print(f"  * патч {patch['name']}: файлов {count}")
