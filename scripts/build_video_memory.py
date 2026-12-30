"""Собирает jar мода MonikasVideoMemory. Нужны установленная игра, ZombieBuddy, Viewpoint и JDK 25."""
import argparse
import glob
import os
import re
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SOURCES = ROOT / "java" / "MonikasVideoMemory" / "src"
JAR = ROOT / "workshop/MonikasVideoMemory/Contents/mods/MonikasVideoMemory/42/media/java/client/MonikasVideoMemory.jar"
WORKSHOP = "steamapps/workshop/content/108600"
VIEWPOINT = "3809306528/mods/Viewpoint/42/media/java/client/Viewpoint.jar"
JAVA = "25"
SIGNER = ROOT / "java" / "SignJar.java"
KEY = Path.home() / ".signing" / "zombiebuddy.key"


def steam_libraries(steam):
    if not steam and os.name == "nt":
        import winreg
        with winreg.OpenKey(winreg.HKEY_CURRENT_USER, r"Software\Valve\Steam") as key:
            steam = winreg.QueryValueEx(key, "SteamPath")[0]
    steam = Path(steam or "~/.local/share/Steam").expanduser()
    folders = steam / "steamapps" / "libraryfolders.vdf"
    text = folders.read_text(encoding="utf-8") if folders.exists() else ""
    return [steam] + [Path(path.replace("\\\\", "\\")) for path in re.findall(r'"path"\s+"([^"]+)"', text)]


def find(libraries, *names):
    for library in libraries:
        for name in names:
            if (library / name).exists():
                return library / name
    sys.exit(f"Не найдено: {names[0]}")


def javac():
    homes = [os.environ.get("JAVA_HOME", "")]
    for pattern in (r"C:\Program Files\*\*\jbr", r"C:\Program Files\*\jdk-25*", "/usr/lib/jvm/*25*"):
        homes += sorted(glob.glob(pattern), reverse=True)
    for home in filter(None, homes):
        for name in ("javac.exe", "javac"):
            tool = Path(home) / "bin" / name
            if tool.exists() and f"javac {JAVA}" in subprocess.run([tool, "-version"], capture_output=True, text=True).stdout:
                return tool
    sys.exit(f"Нужен JDK {JAVA}, укажите его в JAVA_HOME")


def steam_id(steam):
    users = steam / "config" / "loginusers.vdf"
    found = re.findall(r'^\s*"(\d{17})"', users.read_text(encoding="utf-8"), re.M) if users.exists() else []
    if len(found) != 1:
        sys.exit("Не удалось определить аккаунт Steam, укажите его в --steam-id")
    return found[0]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--steam", help="папка Steam")
    parser.add_argument("--sign", action="store_true",
                        help=f"подписать ключом {KEY}; без его открытой части в профиле Steam ZombieBuddy заблокирует мод")
    parser.add_argument("--steam-id", help="SteamID64 автора, если на компьютере несколько аккаунтов")
    options = parser.parse_args()
    libraries = steam_libraries(options.steam)
    game = find(libraries, "steamapps/common/ProjectZomboid/projectzomboid.jar",
                "steamapps/common/ProjectZomboid/projectzomboid/projectzomboid.jar")
    classpath = [game, find([game.parent, game.parent.parent], "ZombieBuddy.jar"), find(libraries, f"{WORKSHOP}/{VIEWPOINT}")]
    with tempfile.TemporaryDirectory() as classes:
        sources = sorted(map(str, SOURCES.rglob("*.java")))
        command = [javac(), "--release", JAVA, "-encoding", "UTF-8", "-Xlint:all,-classfile,-path,-restricted", "-proc:none",
                   "-cp", os.pathsep.join(map(str, classpath)), "-d", classes, *sources]
        if subprocess.run(command).returncode:
            sys.exit(1)
        JAR.parent.mkdir(parents=True, exist_ok=True)
        # Одинаковые исходники дают одинаковый jar: иначе ZombieBuddy просит подтвердить мод после каждой сборки.
        with zipfile.ZipFile(JAR, "w", zipfile.ZIP_DEFLATED) as jar:
            jar.writestr(zipfile.ZipInfo("META-INF/MANIFEST.MF"), "Manifest-Version: 1.0\r\n\r\n")
            for file in sorted(Path(classes).rglob("*.class")):
                info = zipfile.ZipInfo(file.relative_to(classes).as_posix())
                info.compress_type = zipfile.ZIP_DEFLATED
                jar.writestr(info, file.read_bytes())
    JAR.with_name(JAR.name + ".zbs").unlink(missing_ok=True)
    print(f"Готово: {JAR.relative_to(ROOT)}, {JAR.stat().st_size // 1024} КиБ")
    if options.sign:
        java = Path(javac()).with_name("java.exe" if os.name == "nt" else "java")
        subprocess.run([java, SIGNER, JAR, KEY, options.steam_id or steam_id(libraries[0])], check=True)


if __name__ == "__main__":
    main()
