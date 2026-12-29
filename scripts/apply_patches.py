#!/usr/bin/env python3
"""Применяет patches/patches.json к скачанным модам. Повторный запуск безопасен.

Тип lowercase_copy нужен там, где важен регистр имён файлов: на сервере и у игроков с Linux.
Тип png_8bit нужен всем игрокам, для Windows он повторён в client/install.ps1.
Lua-файлы так править нельзя: при DoLuaChecksum сервер не пустит игрока с другими Lua-файлами.
"""
import json
import shutil
import sys
from pathlib import Path

from png_8bit import convert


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


def png_8bit(root, patch):
    count = 0
    for path in root.glob(patch["files"]):
        converted = convert(path.read_bytes())
        if converted:
            path.write_bytes(converted)
            count += 1
    return count


TYPES = {"lowercase_copy": lowercase_copy, "png_8bit": png_8bit}


def apply_patches(content, patches_file, ids):
    for patch in json.loads(Path(patches_file).read_text(encoding="utf-8")):
        if patch["mod"] in ids:
            count = TYPES[patch["type"]](content / patch["mod"], patch)
            print(f"  * патч {patch['name']}: файлов {count}")
