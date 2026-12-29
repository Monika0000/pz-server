#!/usr/bin/env python3
"""Установка сборки Monika's Server! на Linux / Linux client installer.

--check показывает состояние и ничего не меняет / shows the state, changes nothing.
"""
import argparse
import json
import re
import shutil
import subprocess
import sys
import time
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "scripts"))
from apply_patches import apply_patches

COLLECTIONS = ["3865899251", "3865900491"]
ZOMBIEBUDDY = "3619862853"
PRESET = "Monika's Server"
STEAM_DIRS = [
    "~/.steam/steam",
    "~/.local/share/Steam",
    "~/.var/app/com.valvesoftware.Steam/.local/share/Steam",
    "~/snap/steam/common/.local/share/Steam",
]


def read_collections():
    data = {"collectioncount": len(COLLECTIONS)}
    for index, collection in enumerate(COLLECTIONS):
        data[f"publishedfileids[{index}]"] = collection
    url = "https://api.steampowered.com/ISteamRemoteStorage/GetCollectionDetails/v1/"
    with urllib.request.urlopen(url, urllib.parse.urlencode(data).encode(), timeout=30) as response:
        details = json.loads(response.read())["response"]["collectiondetails"]
    collections = {item["publishedfileid"]: [child["publishedfileid"] for child in item.get("children", [])]
                   for item in details}
    if not all(collections.values()):
        sys.exit("Steam не вернул состав коллекций / Steam returned no collection items")
    return collections


def find_library(steam):
    roots = [Path(steam)] if steam else [Path(path).expanduser() for path in STEAM_DIRS]
    for root in roots:
        folders = root / "steamapps/libraryfolders.vdf"
        if folders.is_file():
            text = folders.read_text(encoding="utf-8", errors="replace")
            for path in re.findall(r'"path"\s+"([^"]+)"', text):
                if (Path(path) / "steamapps/appmanifest_108600.acf").is_file():
                    return Path(path)
    sys.exit("Project Zomboid не найден / not found. Укажите папку Steam / pass the Steam folder: --steam PATH")


def wait_for_mods(content, collections):
    for collection, ids in collections.items():
        missing = [item for item in ids if not (content / item / "mods").is_dir()]
        if not missing:
            continue
        print("В Steam откроется коллекция. Нажмите «Подписаться на всё», дальше установщик продолжит сам.")
        print("A Steam collection will open. Click 'Subscribe to all', the installer will continue by itself.")
        print(f"https://steamcommunity.com/sharedfiles/filedetails/?id={collection}")
        if shutil.which("xdg-open"):
            subprocess.run(["xdg-open", f"steam://url/CommunityFilePage/{collection}"], check=False)
        while missing:
            print(f"\rОсталось скачать / left to download: {len(missing)}   ", end="", flush=True)
            time.sleep(3)
            missing = [item for item in missing if not (content / item / "mods").is_dir()]
        print()


def install_zombiebuddy(game, content):
    launchers = sorted(game.rglob("ProjectZomboid64.json"), key=lambda path: len(path.parts))
    if not launchers:
        sys.exit(f"ProjectZomboid64.json не найден / not found: {game}")
    launcher = launchers[0]
    libs = content / ZOMBIEBUDDY / "mods/ZombieBuddy/libs"
    # Под Proton работает Windows-версия игры, ей нужен загрузчик в виде dll.
    proton = (launcher.parent / "ProjectZomboid64.exe").is_file()
    files = ["ZombieBuddy.jar", "zbNative.dll"] if proton else ["ZombieBuddy.jar"]
    for name in files:
        shutil.copy2(libs / name, launcher.parent / name)

    text = launcher.read_text(encoding="utf-8")
    if "zbNative" not in text and "ZombieBuddy.jar" not in text:
        agent = "-agentlib:zbNative" if proton else "-javaagent:ZombieBuddy.jar"
        changed, count = re.subn(r'("vmArgs"\s*:\s*\[)', rf'\1 "{agent}",', text, count=1)
        if not count:
            sys.exit(f"Неизвестный формат / unknown format: {launcher}")
        json.loads(changed)
        shutil.copy2(launcher, launcher.with_name(launcher.name + ".bak"))
        launcher.write_text(changed, encoding="utf-8")
    print(f"ZombieBuddy установлен / installed: {launcher.parent}")


def find_user_dir(library):
    proton = library / "steamapps/compatdata/108600/pfx/drive_c/users/steamuser/Zomboid"
    return proton if proton.is_dir() else Path.home() / "Zomboid"


def activate_preset(user_dir):
    mods = (ROOT / "mods/mod-ids.txt").read_text(encoding="utf-8").split("\n")
    mods = [mod.strip() for mod in mods if mod.strip()]

    active = user_dir / "mods/default.txt"
    old_text = active.read_text(encoding="utf-8", errors="replace") if active.is_file() else ""
    old = re.findall(r"^\s*mod\s*=\s*(.+?),?\s*$", old_text, re.M)

    presets = user_dir / "Lua/pz_modlist_settings.cfg"
    lines = presets.read_text(encoding="utf-8").splitlines() if presets.is_file() else ["!fav!:"]
    lines = [line for line in lines if line and not line.startswith(PRESET + ":")]
    if old and old != mods:
        lines.append(f"Backup {time.strftime('%Y-%m-%d %H-%M-%S')}:" + "".join(f"{mod};" for mod in old))
    lines.append(f"{PRESET}:" + "".join(f"{mod};" for mod in mods))
    presets.parent.mkdir(parents=True, exist_ok=True)
    presets.write_text("\n".join(lines) + "\n", encoding="utf-8")

    if old != mods:
        rows = ["VERSION = 1,", "", "mods", "{", *(f"    mod = {mod}," for mod in mods), "}", "", "maps", "{", "}", ""]
        active.parent.mkdir(parents=True, exist_ok=True)
        active.write_text("\n".join(rows), encoding="utf-8")
    print(f"Набор модов выбран / mod preset selected: {PRESET} ({len(mods)})")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    parser.add_argument("--steam", help="папка Steam / Steam folder")
    parser.add_argument("--user-dir", type=Path, help="папка Zomboid / Zomboid folder")
    arguments = parser.parse_args()

    library = find_library(arguments.steam)
    game = library / "steamapps/common/ProjectZomboid"
    content = library / "steamapps/workshop/content/108600"
    collections = read_collections()
    ids = sorted({item for items in collections.values() for item in items})
    ready = sum((content / item / "mods").is_dir() for item in ids)
    print(f"Игра / game: {game}\nМоды / mods: {ready} / {len(ids)}")
    if arguments.check:
        return
    if subprocess.run(["pgrep", "-f", "ProjectZomboid64"], stdout=subprocess.DEVNULL, check=False).returncode == 0:
        sys.exit("Закройте игру и запустите скрипт снова / Close the game and run this again")

    wait_for_mods(content, collections)
    install_zombiebuddy(game, content)
    apply_patches(content, ROOT / "patches/patches.json", ids)
    activate_preset(arguments.user_dir or find_user_dir(library))
    print("Готово. После обновления игры или модов запустите скрипт ещё раз.")
    print("Done. Run this again after a game or mod update.")


if __name__ == "__main__":
    main()
