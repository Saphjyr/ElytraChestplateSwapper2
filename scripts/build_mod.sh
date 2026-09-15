#!/usr/bin/env bash
# Builds the Elytra Chestplate Swapper for every loader and reports the jars.
set -euo pipefail

usage() {
    cat <<'USAGE'
Builds the Elytra Chestplate Swapper for every supported loader.

Forge is excluded: it has published no build for the current Minecraft
version. See forge_version in gradle.properties.

Usage:
  ./scripts/build_mod.sh                 # build fabric and neoforge
  ./scripts/build_mod.sh fabric          # build only the named loaders
  ./scripts/build_mod.sh --clean         # clean first, then build everything

Any other arguments are passed through to Gradle.

The Fabric jar is also the Quilt jar: Quilt Loader reads fabric.mod.json and
runs Fabric entrypoints, so no separate Quilt build is needed.
USAGE
}

cd "$(dirname "$0")/.."

# Forge has no build for the current Minecraft version, so it is not built by
# default. Naming it explicitly still works, but the jar it produces is
# compiled against the older Minecraft the pinned forge_version targets.
ALL_LOADERS=(fabric neoforge)
LOADERS=()
GRADLE_ARGS=()
CLEAN=""

for arg in "$@"; do
    case "$arg" in
        -h|--help)
            usage
            exit 0
            ;;
        --clean)
            CLEAN=1
            ;;
        fabric|neoforge|forge)
            LOADERS+=("$arg")
            ;;
        *)
            GRADLE_ARGS+=("$arg")
            ;;
    esac
done

if [ ${#LOADERS[@]} -eq 0 ]; then
    LOADERS=("${ALL_LOADERS[@]}")
fi

OUT="build/libs"

# Stale jars from an earlier build would otherwise be reported as if they had
# just been produced. Only the loaders being rebuilt are cleared, so building
# one loader no longer throws away the jars for the others.
mkdir -p "$OUT"
for loader in "${LOADERS[@]}"; do
    # Matches the loader anywhere in the name, so jars left over from an
    # earlier naming scheme are cleared too rather than lingering
    rm -f "$OUT"/*"$loader"*.jar
done

TASKS=()
for loader in "${LOADERS[@]}"; do
    TASKS+=(":${loader}:build")
done

if [ -n "$CLEAN" ]; then
    echo "Cleaning..."
    ./gradlew clean --console=plain
fi

echo "Building: ${LOADERS[*]}"
echo

if [ ${#GRADLE_ARGS[@]} -gt 0 ]; then
    ./gradlew "${TASKS[@]}" "${GRADLE_ARGS[@]}" --console=plain
else
    ./gradlew "${TASKS[@]}" --console=plain
fi

echo
echo "================== Built jars =================="

FOUND=0
for loader in "${LOADERS[@]}"; do
    # Each loader module copies its jar here via the collectJar task
    for jar in "$OUT"/*-"$loader".jar; do
        [ -e "$jar" ] || continue
        SIZE=$(du -h "$jar" | cut -f1)
        printf '  %-9s %s (%s)\n' "$loader" "$jar" "$SIZE"
        FOUND=$((FOUND + 1))
    done
done

echo "------------------------------------------------"

if [ "$FOUND" -eq 0 ]; then
    echo "  No jars were produced, the build did not generate anything." >&2
    echo "================================================"
    exit 1
fi

echo "  $FOUND jar(s) in $(pwd)/$OUT"

for loader in "${LOADERS[@]}"; do
    if [ "$loader" = "fabric" ]; then
        echo "  The fabric jar also works on Quilt."
    fi
done

echo "================================================"
