#!/usr/bin/env python3
"""Приводит моды сервера к составу коллекции Steam.

Без ключей только показывает, что изменится. С --apply скачивает моды и пишет ini.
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

from apply_patches import apply_patches

BASE = Path("/usr/games/pzserver")
CONFIG = Path(__file__).resolve().parent.parent / "config"
SERVER_DIR = BASE / "data/Server"
CONTENT = BASE / "server/steamapps/workshop/content/108600"
API = "https://api.steampowered.com/ISteamRemoteStorage/"


def api(method, count_key, ids):
    data = {count_key: len(ids)}
    for index, item in enumerate(ids):
        data[f"publishedfileids[{index}]"] = item
    body = urllib.parse.urlencode(data).encode()
    with urllib.request.urlopen(API + method + "/v1/", body, timeout=30) as response:
        return json.loads(response.read())["response"]


def read_collection(collection_id):
    details = api("GetCollectionDetails", "collectioncount", [collection_id])["collectiondetails"][0]
    children = details.get("children", [])
    if details.get("result") != 1 or not children:
        sys.exit(f"Коллекция {collection_id} пуста или недоступна, ничего не меняю.")
    children.sort(key=lambda child: child.get("sortorder", 0))
    return [child["publishedfileid"] for child in children if child.get("filetype", 0) == 0]


def read_details(ids):
    details = {}
    for start in range(0, len(ids), 100):
        for item in api("GetPublishedFileDetails", "itemcount", ids[start:start + 100])["publishedfiledetails"]:
            if item.get("result") == 1:
                details[item["publishedfileid"]] = item
    return details


def find_outdated(details):
    manifest = BASE / "server/steamapps/workshop/appworkshop_108600.acf"
    text = manifest.read_text(errors="replace") if manifest.is_file() else ""
    installed = text.partition('"WorkshopItemsInstalled"')[2].partition('"WorkshopItemDetails"')[0]
    times = dict(re.findall(r'"(\d+)"\s*\{[^}]*?"timeupdated"\s*"(\d+)"', installed))
    return [item for item, info in details.items()
            if times.get(item) != str(info["time_updated"]) or not (CONTENT / item / "mods").is_dir()]


def download(ids):
    script = BASE / "download.txt"
    lines = ["@ShutdownOnFailedCommand 0", f"force_install_dir {BASE}/server", "login anonymous"]
    lines += [f"workshop_download_item 108600 {item}" for item in ids] + ["quit"]
    script.write_text("\n".join(lines) + "\n")
    log = BASE / "mods-download.log"
    for _ in range(3):
        with log.open("w") as output:
            subprocess.run(
                [str(BASE / "steamcmd/steamcmd.sh"), "+runscript", str(script)],
                stdout=output, stderr=subprocess.STDOUT, check=False)
        text = log.read_text(errors="replace")
        failed = [item for item in ids if f"Downloaded item {item} " not in text]
        if not failed:
            return
    sys.exit(f"Steam не отдал моды: {', '.join(failed)}. Настройки не изменены, лог: {log}")


def version_key(path):
    return [int(number) for number in re.findall(r"\d+", path.name)]


def find_info(mod_dir):
    versions = sorted((path for path in mod_dir.glob("42*") if (path / "mod.info").is_file()), key=version_key)
    for candidate in [*reversed(versions), mod_dir / "common", mod_dir]:
        if (candidate / "mod.info").is_file():
            return candidate / "mod.info"
    return None


def split_ids(value):
    return [part.strip().lstrip("\\") for part in re.split(r"[,;]", value) if part.strip()]


def read_mods(ids):
    mods = {}
    for item in ids:
        for mod_dir in sorted((CONTENT / item / "mods").glob("*/")):
            info = find_info(mod_dir)
            if not info:
                continue
            fields = {}
            for line in info.read_text(encoding="utf-8", errors="replace").splitlines():
                key, separator, value = line.partition("=")
                if separator:
                    fields.setdefault(key.strip().lower(), value.strip())
            mod_id = fields.get("id", "").lstrip("\\")
            if not mod_id:
                continue
            if mod_id in mods:
                print(f"  ! Mod ID {mod_id} есть и в {mods[mod_id]['item']}, и в {item}; беру первый")
                continue
            mods[mod_id] = {
                "item": item,
                "require": split_ids(fields.get("require", "")),
                "after": split_ids(fields.get("loadmodafter", "")),
                "before": split_ids(fields.get("loadmodbefore", "")),
                "max": fields.get("versionmax", ""),
            }
    return mods


def is_outdated(limit, game):
    limit = [int(number) for number in re.findall(r"\d+", limit)]
    game = [int(number) for number in game.split(".")]
    return bool(limit) and limit < game[:len(limit)]


def select(mods, exclude, game):
    selected = {}
    for mod_id, mod in mods.items():
        if mod_id in exclude:
            print(f"  - {mod_id}: выключен в rules.json")
        elif is_outdated(mod["max"], game):
            print(f"  ! {mod_id}: рассчитан максимум на {mod['max']}, игра {game}, не включаю")
        else:
            selected[mod_id] = mod
    while True:
        broken = {mod_id: [need for need in mod["require"] if need not in selected]
                  for mod_id, mod in selected.items()}
        broken = {mod_id: missing for mod_id, missing in broken.items() if missing}
        if not broken:
            return selected
        for mod_id, missing in broken.items():
            print(f"  ! {mod_id}: нет зависимости {', '.join(missing)}, не включаю")
            del selected[mod_id]


def order(selected, first):
    depends = {mod_id: {other for other in mod["require"] + mod["after"] if other in selected}
               for mod_id, mod in selected.items()}
    for mod_id, mod in selected.items():
        for other in mod["before"]:
            if other in selected:
                depends[other].add(mod_id)
    queue = [mod_id for mod_id in first if mod_id in selected]
    queue += [mod_id for mod_id in selected if mod_id not in queue]
    result = []
    while queue:
        ready = next((mod_id for mod_id in queue if depends[mod_id] <= set(result)), None)
        if ready is None:
            sys.exit(f"Циклический порядок загрузки: {', '.join(queue)}")
        queue.remove(ready)
        result.append(ready)
    return result


def install_zombiebuddy():
    """Обновление игры затирает ProjectZomboid64.json, поэтому агент прописывается каждый раз."""
    source = CONTENT / "3619862853/mods/ZombieBuddy/libs/ZombieBuddy.jar"
    if not source.is_file():
        sys.exit("В коллекции нет ZombieBuddy, а Java-моды без него не работают.")
    shutil.copy2(source, BASE / "server/ZombieBuddy.jar")
    launcher = BASE / "server/ProjectZomboid64.json"
    data = json.loads(launcher.read_text(encoding="utf-8"))
    arguments = [value for value in data["vmArgs"] if "ZombieBuddy" not in value]
    data["vmArgs"] = ["-javaagent:ZombieBuddy.jar=policy=allow-all", *arguments]
    launcher.write_text(json.dumps(data, indent="\t") + "\n", encoding="utf-8")


def get_ini(text, key):
    match = re.search(rf"^{key}=(.*)$", text, re.M)
    return match.group(1).strip() if match else ""


def set_ini(text, key, value):
    line = f"{key}={value}"
    if re.search(rf"^{key}=.*$", text, re.M):
        return re.sub(rf"^{key}=.*$", lambda _: line, text, count=1, flags=re.M)
    return text.rstrip("\n") + "\n" + line + "\n"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apply", action="store_true", help="скачать моды и записать настройки")
    parser.add_argument("--list", type=Path, help="взять ID из файла, а не из коллекции")
    parser.add_argument("--force", action="store_true", help="разрешить удаление больше 10 модов сразу")
    arguments = parser.parse_args()

    rules = json.loads((CONFIG / "rules.json").read_text(encoding="utf-8"))
    ini = SERVER_DIR / f"{rules['server_name']}.ini"
    text = ini.read_text(encoding="utf-8")

    ids = arguments.list.read_text().split() if arguments.list else read_collection(rules["server_collection"])
    details = read_details(ids)
    unavailable = [item for item in ids if item not in details]
    if unavailable:
        sys.exit(f"Удалены или скрыты в Steam: {', '.join(unavailable)}. Уберите их из коллекции.")

    old = [item for item in get_ini(text, "WorkshopItems").split(";") if item]
    print(f"В списке {len(ids)} модов, на сервере {len(old)}.")
    for item in ids:
        if item not in old:
            print(f"  + {item} {details[item]['title']}")
    for item in old:
        if item not in ids:
            print(f"  - {item}")

    removed = [item for item in old if item not in ids]
    if len(removed) > 10 and not arguments.force:
        sys.exit(f"Пропало сразу {len(removed)} модов, похоже на ошибку. Если так и задумано, добавьте --force.")

    if not arguments.apply:
        print("Это просмотр. Чтобы применить, запустите с --apply.")
        return
    if subprocess.run(["systemctl", "is-active", "--quiet", "pzserver"], check=False).returncode == 0:
        sys.exit("Сервер запущен. Сначала остановите его: systemctl stop pzserver")

    outdated = find_outdated(details)
    print(f"Скачать или обновить: {len(outdated)}")
    if outdated:
        download(outdated)
    apply_patches(CONTENT, CONFIG.parent / "patches/patches.json", ids)
    selected = select(read_mods(ids), set(rules["exclude_mods"]), rules["game_version"])
    mod_ids = order(selected, rules["load_first"])

    backup = ini.with_name(f"{ini.name}.{time.strftime('%Y%m%d-%H%M%S')}.bak")
    shutil.copy2(ini, backup)
    text = set_ini(text, "WorkshopItems", ";".join(ids))
    text = set_ini(text, "Mods", ";".join("\\" + mod_id for mod_id in mod_ids))
    text = set_ini(text, "Map", ";".join(rules["maps"]))
    ini.write_text(text, encoding="utf-8")
    install_zombiebuddy()
    print(f"Готово: {len(ids)} предметов Мастерской, включено Mod ID: {len(mod_ids)}. Копия настроек: {backup.name}")


if __name__ == "__main__":
    main()
