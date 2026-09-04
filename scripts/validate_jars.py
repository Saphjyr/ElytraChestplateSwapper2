#!/usr/bin/env python3
"""Checks each loader jar is structurally loadable by its loader.

This is the automated stand-in for actually launching NeoForge and Forge: it
catches the realistic breakages for those modules (a malformed manifest, an
entrypoint that was renamed, a mixin config pointing at a class that is not
shipped) without needing a client. Genuine runtime behaviour on those loaders is
covered by MANUAL_TESTS.md.
"""

import json
import sys
import tomllib
import zipfile
from pathlib import Path

MOD_ID = "elytra-chestplate-swapper"

# Files every loader jar must carry, coming from common/
SHARED = [
    "saphjyr/ecs/SwapPlanner.class",
    "saphjyr/ecs/ItemClassifier.class",
    "saphjyr/ecs/InventoryUtils.class",
    "saphjyr/ecs/SwapKeyBinding.class",
    "saphjyr/ecs/ECSKeybind.class",
    "saphjyr/ecs/mixin/client/KeyboardMixin.class",
    "assets/ecs/lang/en_us.json",
    "assets/elytra-chestplate-swapper/icon.png",
]

failures = []
checks = 0


def check(loader, ok, message):
    global checks
    checks += 1
    if ok:
        print(f"  PASS {loader}: {message}")
    else:
        print(f"  FAIL {loader}: {message}")
        failures.append(f"{loader}: {message}")


def check_mixin_config(loader, names, config_name):
    if not check_present(loader, names, config_name, f"{config_name} is shipped"):
        return
    config = json.loads(read(names, config_name))
    package = config["package"].replace(".", "/")
    for mixin in config.get("mixins", []) + config.get("client", []) + config.get("server", []):
        path = f"{package}/{mixin.replace('.', '/')}.class"
        check(loader, path in names, f"mixin {mixin} is shipped")


def check_present(loader, names, path, message):
    ok = path in names
    check(loader, ok, message)
    return ok


def read(names, path):
    return names[path]


def load(jar):
    with zipfile.ZipFile(jar) as zf:
        return {name: zf.read(name) for name in zf.namelist()}


def validate_fabric(loader, names):
    if not check_present(loader, names, "fabric.mod.json", "fabric.mod.json is shipped"):
        return
    manifest = json.loads(read(names, "fabric.mod.json"))

    check(loader, manifest.get("id") == MOD_ID, f"mod id is {MOD_ID}")
    check(loader, "${version}" not in json.dumps(manifest), "version placeholder was expanded")

    entrypoints = [e for group in manifest.get("entrypoints", {}).values() for e in group]
    check(loader, bool(entrypoints), "declares at least one entrypoint")
    for entry in entrypoints:
        path = entry.replace(".", "/") + ".class"
        check(loader, path in names, f"entrypoint {entry} is shipped")

    for mixin in manifest.get("mixins", []):
        config = mixin["config"] if isinstance(mixin, dict) else mixin
        check_mixin_config(loader, names, config)


def validate_toml(loader, names, manifest_path, entrypoint):
    if not check_present(loader, names, manifest_path, f"{manifest_path} is shipped"):
        return
    raw = read(names, manifest_path).decode("utf-8")
    check(loader, "${version}" not in raw, "version placeholder was expanded")

    try:
        manifest = tomllib.loads(raw)
    except tomllib.TOMLDecodeError as error:
        check(loader, False, f"{manifest_path} parses as TOML ({error})")
        return
    check(loader, True, f"{manifest_path} parses as TOML")

    ids = [mod.get("modId") for mod in manifest.get("mods", [])]
    check(loader, MOD_ID in ids, f"mod id is {MOD_ID}")

    check(loader, entrypoint in names, f"@Mod class {entrypoint} is shipped")

    for mixin in manifest.get("mixins", []):
        check_mixin_config(loader, names, mixin["config"])


def main(argv):
    if len(argv) != 2:
        print("usage: validate_jars.py <directory of loader jars>", file=sys.stderr)
        return 2

    libs = Path(argv[1])
    expected = {
        "fabric": libs / f"{MOD_ID}-fabric-*.jar",
        "neoforge": libs / f"{MOD_ID}-neoforge-*.jar",
        "forge": libs / f"{MOD_ID}-forge-*.jar",
    }

    for loader, pattern in expected.items():
        matches = sorted(libs.glob(pattern.name))
        if not matches:
            check(loader, False, f"a jar matching {pattern.name} was built")
            continue

        jar = matches[-1]
        print(f"{loader}: {jar.name}")
        names = load(jar)

        for path in SHARED:
            check(loader, path in names, f"{path} is shipped")

        if loader == "fabric":
            validate_fabric(loader, names)
        elif loader == "neoforge":
            validate_toml(loader, names, "META-INF/neoforge.mods.toml",
                          "saphjyr/ecs/neoforge/ElytraChestplateSwapperNeoForge.class")
        else:
            validate_toml(loader, names, "META-INF/mods.toml",
                          "saphjyr/ecs/forge/ElytraChestplateSwapperForge.class")

    print()
    if failures:
        print(f"{len(failures)} of {checks} jar checks failed:")
        for failure in failures:
            print(f"  {failure}")
        return 1

    print(f"All {checks} jar checks passed.")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
