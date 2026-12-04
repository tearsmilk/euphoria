#!/usr/bin/env python3
"""Создание нового кастомного мода Euphoria, сразу подключённого к системе целостности.

  python3 suite/new_mod.py <id> <Name> <package> <side>

  id      - id мода (латиница, нижний регистр), например euphoriatech
  Name    - имя и класс точки входа, например EuphoriaTech
  package - java-пакет, например com.euphoria.tech
  side    - both (клиент и сервер), client (только клиент) или server (только сервер)

Что делает:
  1. создаёт папку <Name>/ с Gradle (Fabric 1.21.11), fabric.mod.json и точкой входа,
     где первой строкой вызывается EuphoriaSuite.verify();
  2. создаёт сборку в GitHub Actions (.github/workflows/<id>-build.yml);
  3. добавляет мод в suite/mods.json;
  4. запускает suite/patch.py: новый мод требует все наши моды,
     а все наши моды начинают требовать новый.
"""
import json
import pathlib
import re
import shutil
import subprocess
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
TEMPLATE_BOTH = ROOT / "EuphoriaRealm"
TEMPLATE_SINGLE = ROOT / "EuphoriaClient"


def die(msg):
    sys.exit("ОШИБКА: " + msg)


def write(path, text):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text, encoding="utf-8")


def main():
    if len(sys.argv) != 5:
        die(__doc__)
    mod_id, name, package, side = sys.argv[1:]
    if not re.fullmatch(r"[a-z][a-z0-9_]{1,63}", mod_id):
        die("id: латиница в нижнем регистре, цифры, _")
    if not re.fullmatch(r"[A-Z][A-Za-z0-9]*", name):
        die("Name: имя класса, например EuphoriaTech")
    if not re.fullmatch(r"[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+", package):
        die("package: например com.euphoria.tech")
    if side not in ("both", "client", "server"):
        die("side: both, client или server")

    config = json.loads((ROOT / "suite" / "mods.json").read_text(encoding="utf-8"))
    if any(m["id"] == mod_id or m["package"] == package or m["dir"] == name for m in config["mods"]):
        die("мод с таким id, пакетом или папкой уже есть в suite/mods.json")
    target = ROOT / name
    if target.exists():
        die(f"папка {name} уже существует")

    # Gradle-обвязка.
    target.mkdir()
    shutil.copytree(TEMPLATE_BOTH / "gradle", target / "gradle")
    for f in ("gradlew", "gradlew.bat", ".gitignore"):
        shutil.copy2(TEMPLATE_BOTH / f, target / f)
    write(target / "settings.gradle",
          (TEMPLATE_BOTH / "settings.gradle").read_text(encoding="utf-8").replace("euphoriarealm", mod_id))
    props = (TEMPLATE_BOTH / "gradle.properties").read_text(encoding="utf-8")
    props = re.sub(r"archives_base_name=.*", f"archives_base_name={mod_id}", props)
    props = re.sub(r"mod_version=.*", "mod_version=0.1.0", props)
    write(target / "gradle.properties", props)
    if side == "both":
        build = (TEMPLATE_BOTH / "build.gradle").read_text(encoding="utf-8").replace('"euphoriarealm"', f'"{mod_id}"')
    else:
        build = (TEMPLATE_SINGLE / "build.gradle").read_text(encoding="utf-8")
    write(target / "build.gradle", build)

    # Точки входа.
    pkg_path = pathlib.Path(*package.split("."))
    main_java = target / "src" / "main" / "java" / pkg_path
    entrypoints = {}
    if side == "client":
        entrypoints["client"] = [f"{package}.{name}"]
        iface, method, imp = "ClientModInitializer", "onInitializeClient", "net.fabricmc.api.ClientModInitializer"
    elif side == "server":
        entrypoints["server"] = [f"{package}.{name}"]
        iface, method, imp = "DedicatedServerModInitializer", "onInitializeServer", "net.fabricmc.api.DedicatedServerModInitializer"
    else:
        entrypoints["main"] = [f"{package}.{name}"]
        entrypoints["client"] = [f"{package}.client.{name}Client"]
        iface, method, imp = "ModInitializer", "onInitialize", "net.fabricmc.api.ModInitializer"
    write(main_java / f"{name}.java", f"""package {package};

import {imp};
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Точка входа мода {name} сборки Euphoria.
 */
public class {name} implements {iface} {{

    public static final String MOD_ID = "{mod_id}";
    public static final Logger LOGGER = LoggerFactory.getLogger("{name}");

    @Override
    public void {method}() {{
        // Первой строкой: без остальных модов Euphoria этот мод не запускается.
        EuphoriaSuite.verify();
        LOGGER.info("[{name}] Загружен");
    }}
}}
""")
    if side == "both":
        write(target / "src" / "client" / "java" / pkg_path / "client" / f"{name}Client.java", f"""package {package}.client;

import net.fabricmc.api.ClientModInitializer;

/**
 * Клиентская часть мода {name}. Проверка целостности уже выполнена
 * в основной точке входа, она запускается и в клиенте.
 */
public class {name}Client implements ClientModInitializer {{

    @Override
    public void onInitializeClient() {{
    }}
}}
""")

    resources = target / "src" / "main" / "resources"
    environment = {"both": "*", "client": "client", "server": "server"}[side]
    write(resources / "fabric.mod.json", json.dumps({
        "schemaVersion": 1,
        "id": mod_id,
        "version": "${version}",
        "name": name,
        "description": f"Мод {name} сборки Euphoria.",
        "authors": ["tearsmilk"],
        "contact": {},
        "license": "ARR",
        "environment": environment,
        "entrypoints": entrypoints,
        "depends": {
            "fabricloader": ">=0.20.1",
            "minecraft": "~1.21.11",
            "java": ">=21",
            "fabric-api": "*"
        }
    }, ensure_ascii=False, indent=2) + "\n")
    for lang in ("ru_ru", "en_us"):
        write(resources / "assets" / mod_id / "lang" / f"{lang}.json", "{\n}\n")

    # Сборка в GitHub Actions.
    workflow = (ROOT / ".github" / "workflows" / "euphoriarealm-build.yml").read_text(encoding="utf-8")
    workflow = (workflow.replace("EuphoriaRealm", name)
                .replace("euphoriarealm-build.yml", f"{mod_id}-build.yml")
                .replace("name: euphoriarealm", f"name: {mod_id}"))
    write(ROOT / ".github" / "workflows" / f"{mod_id}-build.yml", workflow)

    # Регистрация и патч всех модов.
    config["mods"].append({"id": mod_id, "name": name, "dir": name, "package": package, "side": side})
    (ROOT / "suite" / "mods.json").write_text(json.dumps(config, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    subprocess.run([sys.executable, str(ROOT / "suite" / "patch.py")], check=True)
    print(f"Мод {name} создан в {target.relative_to(ROOT)} и подключён ко всем модам Euphoria.")


if __name__ == "__main__":
    main()
