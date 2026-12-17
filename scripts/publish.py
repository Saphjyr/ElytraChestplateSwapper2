#!/usr/bin/env python3
"""Publishes the built loader jars to Modrinth and CurseForge.

Driven by scripts/deploy_mod.sh, which handles building and testing first.

Every upload is checked against what each platform already hosts, so re-running
this after a partial or completed deploy uploads only what is genuinely missing.
Uses the standard library only, so CI needs no extra packages.
"""

import argparse
import json
import mimetypes
import os
import re
import sys
import urllib.error
import urllib.request
import uuid
from pathlib import Path

MODRINTH_API = "https://api.modrinth.com/v2"
MODRINTH_PROJECT = "elytra-chestplate-swapper"
FABRIC_API_MODRINTH_ID = "P7dR8mSH"

CURSEFORGE_UPLOAD_API = "https://minecraft.curseforge.com/api"
CURSEFORGE_CORE_API = "https://api.curseforge.com/v1"
CURSEFORGE_PROJECT_ID = "473125"

USER_AGENT = "Saphjyr/elytra-chestplate-swapper deploy script"

# Titles follow what is already published. Modrinth spells the mod with a slash
# and CurseForge without, so each platform keeps its own spelling; the loader
# goes in brackets after it, which is where Modrinth already put "(Fabric)".
MODRINTH_MOD_NAME = "Elytra/Chestplate Swapper"
CURSEFORGE_MOD_NAME = "Elytra Chestplate Swapper"

LOADER_LABELS = {"fabric": "Fabric", "neoforge": "NeoForge", "forge": "Forge"}

# CurseForge groups its game versions, and an upload must name one from the
# Environment group as well as the Minecraft version and the modloader. Leaving
# it out is rejected with errorCode 1021. This mod is client only.
CURSEFORGE_ENVIRONMENTS = ["Client"]


def display_name(mod_name, mc, loader, version):
    """Matches the existing "[26.2] Elytra Chestplate Swapper 2.0.1" titles."""
    return f"[{mc}] {mod_name} ({LOADER_LABELS[loader]}) {version}"


# The Fabric jar is also the Quilt jar: Quilt Loader reads fabric.mod.json
LOADERS = {
    "fabric": {"modrinth": ["fabric", "quilt"], "curseforge": ["Fabric", "Quilt"]},
    "neoforge": {"modrinth": ["neoforge"], "curseforge": ["NeoForge"]},
    "forge": {"modrinth": ["forge"], "curseforge": ["Forge"]},
}

# Only Fabric and Quilt need the Fabric API
FABRIC_API_DEPENDENTS = {"fabric"}


class DeployError(Exception):
    pass


def request(url, *, method="GET", headers=None, data=None, content_type=None):
    headers = dict(headers or {})
    headers.setdefault("User-Agent", USER_AGENT)
    if content_type:
        headers["Content-Type"] = content_type

    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=120) as response:
            body = response.read()
            return json.loads(body) if body else {}
    except urllib.error.HTTPError as error:
        detail = error.read().decode("utf-8", "replace")[:600]
        raise DeployError(f"{method} {url} failed: HTTP {error.code} {detail}") from error
    except urllib.error.URLError as error:
        raise DeployError(f"{method} {url} failed: {error.reason}") from error


def multipart(fields, files):
    """Builds a multipart/form-data body. fields are str, files are (name, path)."""
    boundary = uuid.uuid4().hex
    body = bytearray()

    for name, value in fields.items():
        body += f"--{boundary}\r\n".encode()
        body += f'Content-Disposition: form-data; name="{name}"\r\n\r\n'.encode()
        body += value.encode("utf-8") + b"\r\n"

    for name, path in files:
        path = Path(path)
        mime = mimetypes.guess_type(path.name)[0] or "application/java-archive"
        body += f"--{boundary}\r\n".encode()
        body += (
            f'Content-Disposition: form-data; name="{name}"; filename="{path.name}"\r\n'
        ).encode()
        body += f"Content-Type: {mime}\r\n\r\n".encode()
        body += path.read_bytes() + b"\r\n"

    body += f"--{boundary}--\r\n".encode()
    return bytes(body), f"multipart/form-data; boundary={boundary}"


def changelog_for(version, changelog_file):
    """Pulls the section for this version out of CHANGELOG.md."""
    text = Path(changelog_file).read_text(encoding="utf-8")
    pattern = re.compile(
        rf"^###\s+{re.escape(version)}\s*$(.*?)(?=^###\s|\Z)", re.M | re.S
    )
    match = pattern.search(text)
    if not match:
        raise DeployError(
            f"No '### {version}' section in {changelog_file}. "
            "Add one before deploying, it becomes the release notes."
        )
    body = match.group(1).strip()
    if not body:
        raise DeployError(f"The '### {version}' section in {changelog_file} is empty.")
    return body


def find_jar(libs, loader, version, mc):
    pattern = f"*-{version}-MC{mc}-{loader}.jar"
    matches = sorted(Path(libs).glob(pattern))
    if not matches:
        raise DeployError(f"No jar matching {pattern} in {libs}. Run scripts/build_mod.sh first.")
    if len(matches) > 1:
        raise DeployError(f"Several jars match {pattern} in {libs}: {[m.name for m in matches]}")
    return matches[0]


# ------------------------------------------------------------------ Modrinth

def modrinth_project(cache={}):
    if not cache:
        cache.update(request(f"{MODRINTH_API}/project/{MODRINTH_PROJECT}"))
    return cache


def modrinth_project_id():
    """The base62 id. The slug is fine for reads but is rejected in a payload."""
    return modrinth_project()["id"]


def modrinth_existing(version_numbers_cache=[]):
    if not version_numbers_cache:
        versions = request(f"{MODRINTH_API}/project/{MODRINTH_PROJECT}/version")
        version_numbers_cache.append({v["version_number"] for v in versions})
    return version_numbers_cache[0]


def modrinth_version_number(version, mc, loader):
    return f"{version}+{mc}-{loader}"


def modrinth_metadata(jar, loader, version, mc, changelog, release_type):
    dependencies = []
    if loader in FABRIC_API_DEPENDENTS:
        dependencies.append(
            {"project_id": FABRIC_API_MODRINTH_ID, "dependency_type": "required"}
        )

    return {
        "name": display_name(MODRINTH_MOD_NAME, mc, loader, version),
        "version_number": modrinth_version_number(version, mc, loader),
        "changelog": changelog,
        "dependencies": dependencies,
        "game_versions": [mc],
        "version_type": release_type,
        "loaders": LOADERS[loader]["modrinth"],
        "featured": False,
        # The base62 project id, not the slug: a slug with hyphens is rejected
        # with "Invalid character '-' in base62 encoding"
        "project_id": modrinth_project_id(),
        "file_parts": ["file"],
        "primary_file": "file",
    }


def modrinth_publish(jar, loader, version, mc, changelog, release_type, token, dry_run):
    number = modrinth_version_number(version, mc, loader)

    if number in modrinth_existing():
        return "skipped", f"{number} is already published"

    # Built even for a dry run, so a payload the API would reject shows up
    # before release day rather than during it
    metadata = modrinth_metadata(jar, loader, version, mc, changelog, release_type)

    if dry_run:
        return "would upload", f"{number} ({jar.name})"

    body, content_type = multipart({"data": json.dumps(metadata)}, [("file", jar)])
    result = request(
        f"{MODRINTH_API}/version",
        method="POST",
        headers={"Authorization": token},
        data=body,
        content_type=content_type,
    )
    modrinth_existing().add(number)
    return "uploaded", f"{number} -> {result.get('id', '?')}"


# ---------------------------------------------------------------- CurseForge

def curseforge_game_versions(token, cache={}):
    if not cache:
        versions = request(
            f"{CURSEFORGE_UPLOAD_API}/game/versions", headers={"X-Api-Token": token}
        )
        types = request(
            f"{CURSEFORGE_UPLOAD_API}/game/version-types", headers={"X-Api-Token": token}
        )
        # Addons and Bukkit reuse Minecraft version names, but uploads reject their ids
        usable = {
            entry["id"] for entry in types
            if entry["slug"] in ("modloader", "environment")
            or entry["slug"].startswith("minecraft-")
        }
        for entry in versions:
            if entry["gameVersionTypeID"] in usable:
                cache.setdefault(entry["name"], entry["id"])
    return cache


def curseforge_existing_files(api_key, cache=[]):
    """Filenames CurseForge already hosts for this project."""
    if not cache:
        names = set()
        index = 0
        while True:
            page = request(
                f"{CURSEFORGE_CORE_API}/mods/{CURSEFORGE_PROJECT_ID}/files"
                f"?index={index}&pageSize=50",
                headers={"x-api-key": api_key, "Accept": "application/json"},
            )
            data = page.get("data", [])
            names.update(entry["fileName"] for entry in data)
            pagination = page.get("pagination", {})
            index += len(data)
            if not data or index >= pagination.get("totalCount", 0):
                break
        cache.append(names)
    return cache[0]


def curseforge_publish(jar, loader, version, mc, changelog, release_type,
                       token, api_key, dry_run):
    if api_key:
        if jar.name in curseforge_existing_files(api_key):
            return "skipped", f"{jar.name} is already published"
    elif dry_run:
        return "unknown", f"{jar.name}, set CURSEFORGE_API_KEY to check"

    if dry_run and not token:
        return "would upload", f"{jar.name} (tags unchecked, no CURSEFORGE_TOKEN)"

    known = curseforge_game_versions(token)

    if mc not in known:
        raise DeployError(
            f"CurseForge does not know Minecraft {mc} yet. "
            "A brand new Minecraft version can take a while to appear."
        )

    # A modloader tag CurseForge does not have, such as Quilt on some projects,
    # should not block the release; the file is still perfectly usable
    tags = []
    for name in LOADERS[loader]["curseforge"]:
        if name in known:
            tags.append(name)
        else:
            print(f"    note: CurseForge has no '{name}' tag, uploading without it")

    if not tags:
        raise DeployError(f"CurseForge knows none of the loader tags for {loader}")

    environments = [name for name in CURSEFORGE_ENVIRONMENTS if name in known]
    if not environments:
        raise DeployError(
            "CurseForge did not offer any of the environment tags "
            f"{CURSEFORGE_ENVIRONMENTS}; an upload is rejected without one."
        )

    wanted = [mc] + tags + environments

    metadata = {
        "changelog": changelog,
        "changelogType": "markdown",
        "displayName": display_name(CURSEFORGE_MOD_NAME, mc, loader, version),
        "gameVersions": [known[name] for name in wanted],
        "releaseType": release_type,
    }
    if loader in FABRIC_API_DEPENDENTS:
        metadata["relations"] = {
            "projects": [{"slug": "fabric-api", "type": "requiredDependency"}]
        }

    if dry_run:
        return "would upload", f"{jar.name} as {wanted}"

    body, content_type = multipart({"metadata": json.dumps(metadata)}, [("file", jar)])
    result = request(
        f"{CURSEFORGE_UPLOAD_API}/projects/{CURSEFORGE_PROJECT_ID}/upload-file",
        method="POST",
        headers={"X-Api-Token": token},
        data=body,
        content_type=content_type,
    )
    curseforge_existing_files(api_key).add(jar.name)
    return "uploaded", f"{jar.name} -> file {result.get('id', '?')}"


# ---------------------------------------------------------------------- main

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("libs", help="directory holding the built loader jars")
    parser.add_argument("--version", required=True, help="mod version, e.g. 2.1.0")
    parser.add_argument("--minecraft", required=True, help="Minecraft version, e.g. 26.2")
    parser.add_argument("--changelog", default="CHANGELOG.md")
    parser.add_argument("--release-type", default="release",
                        choices=["release", "beta", "alpha"])
    parser.add_argument("--platform", default="both",
                        choices=["both", "modrinth", "curseforge"])
    parser.add_argument("--loaders", default="fabric,neoforge,forge")
    parser.add_argument("--dry-run", action="store_true",
                        help="report what would happen, upload nothing")
    args = parser.parse_args()

    loaders = [loader.strip() for loader in args.loaders.split(",") if loader.strip()]
    for loader in loaders:
        if loader not in LOADERS:
            raise DeployError(f"Unknown loader {loader!r}")

    do_modrinth = args.platform in ("both", "modrinth")
    do_curseforge = args.platform in ("both", "curseforge")

    modrinth_token = os.environ.get("MODRINTH_TOKEN", "")
    curseforge_token = os.environ.get("CURSEFORGE_TOKEN", "")
    curseforge_key = os.environ.get("CURSEFORGE_API_KEY", "")

    if do_modrinth and not modrinth_token and not args.dry_run:
        raise DeployError("MODRINTH_TOKEN is not set.")
    if do_curseforge and not args.dry_run and not curseforge_token:
        raise DeployError("CURSEFORGE_TOKEN is not set.")
    if do_curseforge and not curseforge_key and not args.dry_run:
        raise DeployError(
            "CURSEFORGE_API_KEY is not set. It is needed to see which files "
            "CurseForge already hosts, which is what makes a re-run safe."
        )

    changelog = changelog_for(args.version, args.changelog)

    jars = {loader: find_jar(args.libs, loader, args.version, args.minecraft)
            for loader in loaders}

    print(f"Version {args.version} for Minecraft {args.minecraft}"
          f"{' (dry run)' if args.dry_run else ''}")
    print(f"Release notes: {changelog.splitlines()[0][:70]}...")
    print()

    uploaded = 0
    skipped = 0

    for loader in loaders:
        jar = jars[loader]
        print(f"{loader}: {jar.name}")

        if do_modrinth:
            action, detail = modrinth_publish(
                jar, loader, args.version, args.minecraft, changelog,
                args.release_type, modrinth_token, args.dry_run)
            print(f"  modrinth    {action:12} {detail}")
            uploaded += action == "uploaded"
            skipped += action == "skipped"

        if do_curseforge:
            action, detail = curseforge_publish(
                jar, loader, args.version, args.minecraft, changelog,
                args.release_type, curseforge_token, curseforge_key, args.dry_run)
            print(f"  curseforge  {action:12} {detail}")
            uploaded += action == "uploaded"
            skipped += action == "skipped"

    print()
    print(f"{uploaded} uploaded, {skipped} already published.")
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except DeployError as error:
        print(f"error: {error}", file=sys.stderr)
        sys.exit(1)
