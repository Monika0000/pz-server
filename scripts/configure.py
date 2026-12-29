#!/usr/bin/env python3
"""Записывает config/server.json в настройки сервера. Остальные параметры не трогает."""
import json
import re
import sys

from sync_mods import CONFIG, SERVER_DIR, set_ini


def set_sandbox(lines, path, value):
    *sections, key = path.split(".")
    stack = []
    for index, line in enumerate(lines):
        opening = re.match(r"\s*(\w+)\s*=\s*\{\s*$", line)
        if opening:
            stack.append(opening.group(1))
        elif re.match(r"\s*\},?\s*$", line) and stack:
            stack.pop()
        elif stack[1:] == sections:
            match = re.match(rf"(\s*{re.escape(key)}\s*=\s*)[^,]*(,.*)$", line)
            if match:
                lines[index] = f"{match.group(1)}{value}{match.group(2)}"
                return
    sys.exit(f"В песочнице нет параметра {path}")


def main():
    name = json.loads((CONFIG / "rules.json").read_text(encoding="utf-8"))["server_name"]
    settings = json.loads((CONFIG / "server.json").read_text(encoding="utf-8"))

    ini = SERVER_DIR / f"{name}.ini"
    text = ini.read_text(encoding="utf-8")
    for key, value in settings["ini"].items():
        if not re.search(rf"^{key}=", text, re.M):
            sys.exit(f"В {ini.name} нет параметра {key}")
        text = set_ini(text, key, value)

    sandbox = SERVER_DIR / f"{name}_SandboxVars.lua"
    lines = sandbox.read_text(encoding="utf-8").splitlines()
    for path, value in settings["sandbox"].items():
        set_sandbox(lines, path, value)

    ini.write_text(text, encoding="utf-8")
    sandbox.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"Настройки записаны: ini {len(settings['ini'])}, песочница {len(settings['sandbox'])}.")


if __name__ == "__main__":
    main()
