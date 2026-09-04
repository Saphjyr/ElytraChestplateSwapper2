#!/usr/bin/env bash
# Builds, verifies and publishes the Elytra Chestplate Swapper.
#
# Publishing is idempotent: every jar is checked against what Modrinth and
# CurseForge already host, so a re-run after a partial or completed deploy
# uploads only what is missing.
set -euo pipefail

usage() {
    cat <<'USAGE'
Builds, verifies and publishes the Elytra Chestplate Swapper.

Usage:
  ./scripts/deploy_mod.sh --dry-run          # show what would be published
  ./scripts/deploy_mod.sh                    # publish to both platforms
  ./scripts/deploy_mod.sh --platform modrinth
  ./scripts/deploy_mod.sh --release-type beta
  ./scripts/deploy_mod.sh --skip-tests       # only if you have just run them

Credentials are read from a .env file in the repository root if one exists,
otherwise from the environment. Anything already set in the environment wins,
so a one-off override still works. .env is gitignored; never commit it.

Required credentials:
  MODRINTH_TOKEN       Modrinth PAT with "Create versions" scope.
                       https://modrinth.com/settings/pats
  CURSEFORGE_TOKEN     CurseForge upload token, for publishing files.
                       https://legacy.curseforge.com/account/api-tokens
  CURSEFORGE_API_KEY   CurseForge Core API key, for reading which files are
                       already published. https://console.curseforge.com/

The version and Minecraft version come from gradle.properties, and the release
notes come from the matching "### <version>" section of CHANGELOG.md.

Note: the manual tests in MANUAL_TESTS.md are not automated. Run them on
NeoForge and Forge before publishing a release.
USAGE
}

cd "$(dirname "$0")/.."

DRY_RUN=""
SKIP_TESTS=""
PASSTHROUGH=()

while [ $# -gt 0 ]; do
    case "$1" in
        -h|--help)
            usage
            exit 0
            ;;
        --dry-run)
            DRY_RUN=1
            PASSTHROUGH+=("--dry-run")
            ;;
        --skip-tests)
            SKIP_TESTS=1
            ;;
        --platform|--release-type|--loaders)
            PASSTHROUGH+=("$1" "${2:?$1 needs a value}")
            shift
            ;;
        *)
            echo "Unknown argument: $1" >&2
            echo "Use --help for usage." >&2
            exit 2
            ;;
    esac
    shift
done

# Loads KEY=VALUE lines from .env without executing the file, so a stray
# command in there cannot run. Values already in the environment are kept.
load_env_file() {
    local file="$1"
    [ -f "$file" ] || return 0

    local line key value
    while IFS= read -r line || [ -n "$line" ]; do
        # Strip leading space and an optional "export ", skip blanks and comments
        line="${line#"${line%%[![:space:]]*}"}"
        line="${line#export }"
        case "$line" in
            ''|'#'*) continue ;;
            *=*) ;;
            *) continue ;;
        esac

        key="${line%%=*}"
        value="${line#*=}"

        # Only accept plausible variable names
        case "$key" in
            *[!A-Za-z0-9_]*|'') continue ;;
        esac

        # Strip one layer of matching quotes
        case "$value" in
            '"'*'"') value="${value#\"}"; value="${value%\"}" ;;
            "'"*"'") value="${value#\'}"; value="${value%\'}" ;;
        esac

        # An explicit environment variable takes precedence over the file
        if [ -z "$(eval "printf '%s' \"\${$key:-}\"")" ]; then
            export "$key=$value"
        fi
    done < "$file"
}

load_env_file .env

prop() {
    sed -n "s/^$1=//p" gradle.properties | tail -1
}

VERSION="$(prop mod_version)"
MC_VERSION="$(prop minecraft_version)"

if [ -z "$VERSION" ] || [ -z "$MC_VERSION" ]; then
    echo "Could not read mod_version / minecraft_version from gradle.properties." >&2
    exit 1
fi

echo "=============== Elytra Chestplate Swapper $VERSION (MC $MC_VERSION) ==============="
echo

# A dirty tree means the jars would not match any commit, so a published
# release could not be reproduced later
if [ -z "$DRY_RUN" ] && [ -n "$(git status --porcelain)" ]; then
    echo "The working tree has uncommitted changes." >&2
    echo "Commit them first so this release can be reproduced from git." >&2
    exit 1
fi

# ---------------------------------------------------------------- verify
if [ -n "$SKIP_TESTS" ]; then
    echo "Skipping tests, as requested."
    ./scripts/build_mod.sh
else
    echo "Running the full test suite..."
    ./scripts/test_ecs.sh
fi

echo
echo "=============== Publishing ==============="
echo

# ---------------------------------------------------------------- publish
python3 scripts/publish.py build/libs \
    --version "$VERSION" \
    --minecraft "$MC_VERSION" \
    --changelog CHANGELOG.md \
    ${PASSTHROUGH[@]+"${PASSTHROUGH[@]}"}

STATUS=$?

echo
if [ -n "$DRY_RUN" ]; then
    echo "Dry run only, nothing was uploaded."
else
    echo "Done. Check the project pages:"
    echo "  https://modrinth.com/mod/elytra-chestplate-swapper"
    echo "  https://www.curseforge.com/minecraft/mc-mods/elytra-chestplate-swapper"
fi

exit "$STATUS"
