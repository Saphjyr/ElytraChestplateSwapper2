#!/usr/bin/env python3
"""Checks each loader jar is structurally loadable by its loader.

This is the automated stand-in for actually launching NeoForge and Forge: it
catches the realistic breakages for those modules (a malformed manifest, an
entrypoint that was renamed, a mixin config pointing at a class that is not
shipped) without needing a client. Genuine runtime behaviour on those loaders is
covered by MANUAL_TESTS.md.
"""

import json
import re
import sys
import tomllib
import zipfile
from pathlib import Path

# Fabric allows hyphens in a mod id and this one is already published, so it
# must not change. Forge and NeoForge enforce a stricter pattern that forbids
# them, so those two use an underscored id instead.
MOD_ID = "elytra-chestplate-swapper"
FML_MOD_ID = "elytra_chestplate_swapper"

# Enforced by Forge and NeoForge; a hyphenated id fails at mod discovery with
# "Invalid modId found", before the game window ever opens
FML_MOD_ID_PATTERN = re.compile(r"^[a-z][a-z0-9_]{1,63}$")

# Forge bundles upstream Mixin 0.8.7, whose CompatibilityLevel enum stops at
# JAVA_21. Fabric's fork goes to JAVA_25, so a shared config has to stay at 21.
MAX_MIXIN_JAVA = 21

# Class file major version 65 is Java 21
CLASS_FILE_OFFSET = 44

# Files every loader jar must carry, coming from common/
SHARED = [
    # FML does not synthesise one, and without it the mod's pack is dropped:
    # the client warns "Missing metadata in pack" and the integrated server
    # then crashes on the first block update with "Can not retrieve
    # LootModifierManager until resources have loaded once"
    "pack.mcmeta",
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
    return ok


def class_file_major(data):
    return int.from_bytes(data[6:8], "big")


def check_mixin_config(loader, names, config_name):
    if not check_present(loader, names, config_name, f"{config_name} is shipped"):
        return
    config = json.loads(read(names, config_name))
    package = config["package"].replace(".", "/")

    # Forge ships upstream Mixin, which stops at JAVA_21. Declaring anything
    # higher aborts the game at launch with "compatibility level ... which is
    # not recognised", even though the jar is otherwise perfectly good.
    level = config.get("compatibilityLevel")
    check(loader, bool(level), "mixin config declares a compatibilityLevel")

    java_version = None
    if level:
        match = re.fullmatch(r"JAVA_(\d+)", level)
        check(loader, bool(match), f"compatibilityLevel {level!r} is well formed")
        if match:
            java_version = int(match.group(1))
            check(loader, java_version <= MAX_MIXIN_JAVA,
                  f"compatibilityLevel {level} is at most JAVA_{MAX_MIXIN_JAVA}, "
                  "which every loader's Mixin knows")

    for mixin in config.get("mixins", []) + config.get("client", []) + config.get("server", []):
        path = f"{package}/{mixin.replace('.', '/')}.class"
        if not check(loader, path in names, f"mixin {mixin} is shipped"):
            continue

        # Mixin refuses a mixin class newer than the declared level
        if java_version is not None:
            major = class_file_major(read(names, path))
            check(loader, major <= java_version + CLASS_FILE_OFFSET,
                  f"mixin {mixin} is compiled for Java {major - CLASS_FILE_OFFSET}, "
                  f"within its JAVA_{java_version} compatibility level")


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


def check_pack_metadata(loader, names):
    if "pack.mcmeta" not in names:
        return
    try:
        meta = json.loads(read(names, "pack.mcmeta"))
    except json.JSONDecodeError as error:
        check(loader, False, f"pack.mcmeta parses as JSON ({error})")
        return
    check(loader, True, "pack.mcmeta parses as JSON")

    pack = meta.get("pack", {})
    check(loader, bool(pack.get("description")), "pack.mcmeta has a description")

    # 26.2 uses min_format/max_format; a lone legacy pack_format is not enough
    has_range = "min_format" in pack and "max_format" in pack
    check(loader, has_range or "pack_format" in pack,
          "pack.mcmeta declares its supported pack formats")


def jar_manifest_attribute(names, attribute):
    raw = names.get("META-INF/MANIFEST.MF", b"").decode("utf-8", "replace")
    # MANIFEST.MF wraps long lines with a leading space
    raw = raw.replace("\r\n", "\n").replace("\n ", "")
    for line in raw.splitlines():
        if line.lower().startswith(attribute.lower() + ":"):
            return line.split(":", 1)[1].strip()
    return None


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
    check(loader, FML_MOD_ID in ids, f"mod id is {FML_MOD_ID}")

    for mod_id in ids:
        check(loader, bool(mod_id and FML_MOD_ID_PATTERN.fullmatch(mod_id)),
              f"mod id {mod_id!r} matches {FML_MOD_ID_PATTERN.pattern}")

    # A dependency block is keyed by the mod id it belongs to; a stale key there
    # silently drops every dependency the mod declares
    for key in manifest.get("dependencies", {}):
        check(loader, key in ids, f"dependency block [[dependencies.{key}]] matches a declared mod id")

    # An unbounded Minecraft range makes the mod load on future versions, where
    # the inventory internals it reaches into will have moved
    for dependency in [d for block in manifest.get("dependencies", {}).values() for d in block]:
        if dependency.get("modId") == "minecraft":
            rng = dependency.get("versionRange", "")
            check(loader, rng.endswith(")") and "," in rng and not rng.endswith(",)"),
                  f"Minecraft version range {rng!r} has an upper bound")

    check(loader, entrypoint in names, f"@Mod class {entrypoint} is shipped")

    # The @Mod annotation has to name the same id as the manifest, or FML loads
    # the jar and then finds no mod in it
    entry_class = read(names, entrypoint)
    check(loader, FML_MOD_ID.encode() in entry_class,
          f"@Mod annotation references {FML_MOD_ID}")

    # Forge and NeoForge diverged here, and using one's syntax in the other's
    # manifest fails at mod discovery with an empty "broken toml" message
    for dependency in [d for block in manifest.get("dependencies", {}).values() for d in block]:
        if loader == "forge":
            check(loader, "mandatory" in dependency,
                  f"dependency on {dependency.get('modId')} uses Forge's 'mandatory' key")
            check(loader, "type" not in dependency,
                  f"dependency on {dependency.get('modId')} avoids NeoForge's 'type' key")
        else:
            check(loader, "type" in dependency,
                  f"dependency on {dependency.get('modId')} uses NeoForge's 'type' key")

    if loader == "forge":
        # Forge reads mixin configs from the jar manifest; a [[mixins]] block
        # here is NeoForge syntax and makes Forge reject the whole file
        check(loader, "mixins" not in manifest,
              "mods.toml has no [[mixins]] block, which Forge rejects")

        configs = jar_manifest_attribute(names, "MixinConfigs")
        check(loader, bool(configs), "jar manifest declares MixinConfigs")
        for config in (configs or "").split(","):
            config = config.strip()
            if config:
                check_mixin_config(loader, names, config)
    else:
        check(loader, bool(manifest.get("mixins")), "neoforge.mods.toml declares its mixin config")
        for mixin in manifest.get("mixins", []):
            check_mixin_config(loader, names, mixin["config"])


def main(argv):
    if len(argv) != 2:
        print("usage: validate_jars.py <directory of loader jars>", file=sys.stderr)
        return 2

    libs = Path(argv[1])
    # Forge is absent while it has no build for the current Minecraft version.
    # A forge jar is still validated when one has been built explicitly.
    loaders = ["fabric", "neoforge"]
    if list(libs.glob(f"{MOD_ID}-*-MC*-forge.jar")):
        loaders.append("forge")

    for loader in loaders:
        pattern = f"{MOD_ID}-*-MC*-{loader}.jar"
        matches = sorted(libs.glob(pattern))
        if not matches:
            check(loader, False, f"a jar matching {pattern} was built")
            continue

        jar = matches[-1]
        print(f"{loader}: {jar.name}")
        names = load(jar)

        for path in SHARED:
            check(loader, path in names, f"{path} is shipped")

        check_pack_metadata(loader, names)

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
