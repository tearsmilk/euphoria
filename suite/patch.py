#!/usr/bin/env python3
"""Патч системы целостности Euphoria во все кастомные моды.

Читает suite/mods.json и для каждого мода генерирует
<dir>/src/main/java/<package>/EuphoriaSuite.java, в котором мод
требует ВСЕ остальные моды списка (каждый проверяет каждого).

Запуск:
  python3 suite/patch.py          - пропатчить все моды
  python3 suite/patch.py --check  - только проверить (для CI), код выхода 1 при расхождении
"""
import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
SUITE = ROOT / "suite"
SIDE_TO_REQUIRE = {"both": "*", "client": "client", "server": "server"}


def load():
    return json.loads((SUITE / "mods.json").read_text(encoding="utf-8"))


def suite_path(mod):
    return ROOT / mod["dir"] / "src" / "main" / "java" / pathlib.Path(*mod["package"].split(".")) / "EuphoriaSuite.java"


def render(config, mod):
    template = (SUITE / "EuphoriaSuite.java.template").read_text(encoding="utf-8")
    rows = []
    for other in config["mods"]:
        if other["id"] == mod["id"]:
            continue
        side = SIDE_TO_REQUIRE[other["side"]]
        rows.append('            {"%s.EuphoriaSuite", "%s", "%s"},' % (other["package"], other["id"], side))
    return (template
            .replace("@PACKAGE@", mod["package"])
            .replace("@KEY@", config["key"])
            .replace("@ID@", mod["id"])
            .replace("@NAME@", mod["name"])
            .replace("@REQUIRED@", "\n".join(rows)))


def verify_call_present(mod):
    src = ROOT / mod["dir"] / "src"
    for path in src.rglob("*.java"):
        if path.name == "EuphoriaSuite.java":
            continue
        if re.search(r"EuphoriaSuite\.verify\(\)", path.read_text(encoding="utf-8")):
            return True
    return False


def validate(config):
    ids, packages = set(), set()
    for mod in config["mods"]:
        for key in ("id", "name", "dir", "package", "side"):
            if not mod.get(key):
                sys.exit(f"mods.json: у мода не задано поле {key}: {mod}")
        if mod["side"] not in SIDE_TO_REQUIRE:
            sys.exit(f"mods.json: side должен быть both, client или server: {mod['id']}")
        if mod["id"] in ids or mod["package"] in packages:
            sys.exit(f"mods.json: повтор id или package: {mod['id']}")
        ids.add(mod["id"])
        packages.add(mod["package"])


def main():
    check = "--check" in sys.argv
    config = load()
    validate(config)
    problems = []
    for mod in config["mods"]:
        if not (ROOT / mod["dir"]).is_dir():
            problems.append(f"{mod['id']}: нет папки {mod['dir']}")
            continue
        path = suite_path(mod)
        content = render(config, mod)
        current = path.read_text(encoding="utf-8") if path.exists() else None
        if current != content:
            if check:
                problems.append(f"{mod['id']}: {path.relative_to(ROOT)} устарел, запустите python3 suite/patch.py")
            else:
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text(content, encoding="utf-8")
                print(f"пропатчен {path.relative_to(ROOT)}")
        if not verify_call_present(mod):
            problems.append(f"{mod['id']}: нигде не вызывается EuphoriaSuite.verify() (добавьте первой строкой точки входа)")
    for p in problems:
        print("ОШИБКА: " + p)
    if problems:
        sys.exit(1)
    print(f"Система целостности: {len(config['mods'])} мод(ов), каждый проверяет каждого.")


if __name__ == "__main__":
    main()
