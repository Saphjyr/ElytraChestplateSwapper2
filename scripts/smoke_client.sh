#!/usr/bin/env bash
# Launches a loader's real client and checks the mod actually loads.
#
# NeoForge and Forge have no client gametest API, so this is the cheapest way
# to catch the failures that only appear at mod discovery: a malformed
# manifest, a mod id a loader rejects, a mixin config declared the wrong way.
# Those all build and validate cleanly and then abort before the title screen.
#
# The client is started, watched until the mod logs ECSKeybind.READY_MARKER,
# and then killed. Nothing is played, so this stays quick.
set -euo pipefail

usage() {
    cat <<'USAGE'
Launches each loader's client and checks the mod loads.

Usage:
  ./scripts/smoke_client.sh                 # neoforge
  ./scripts/smoke_client.sh neoforge        # only the named loaders
  ./scripts/smoke_client.sh fabric neoforge forge

Environment:
  ECS_SMOKE_TIMEOUT   Seconds to wait for each client. Defaults to 600.
  ECS_TEST_HEADED     Use the current display instead of Xvfb.
USAGE
}

cd "$(dirname "$0")/.."

MARKER="[ECS-READY] swap keybind registered"

# Reached once resource and data packs have been loaded. Waiting for this as
# well as the marker above is what makes pack problems visible: the keybind is
# registered long before the game touches any pack.
STARTUP_DONE="Sound engine started"
TIMEOUT="${ECS_SMOKE_TIMEOUT:-600}"
OUT="build/smoke"

# Mod discovery giving up. These all happen before the game window appears.
FAILURE_PATTERN='ModFileLoadingException|Invalid modId|broken toml|Failed to load mod|Missing or unsupported mandatory dependencies|Mixin apply failed|MixinApplyError|Cannot load mixin|LoaderExceptionModCrash|Failed to start Minecraft|constructed 0 mods|classes are missing, but are reported in the mods.toml|Mod loading error has occurred|Mod Loading has failed|ModLoadingException|MixinInitialisationError|is not recognised|InvalidMixinException|Missing metadata in pack|Missing data pack|Failed to (get|read) pack'

# The client could not get a usable GL context, which says nothing about the mod
DISPLAY_PATTERN='Failed to create window|GLFW error|Requested GL version .* got version 0|No OpenGL context|glfwInit failed'

LOADERS=("$@")
if [ ${#LOADERS[@]} -eq 0 ]; then
    # Fabric is covered far more thoroughly by the client game tests, and
    # Forge has no build for the current Minecraft version
    LOADERS=(neoforge)
fi

case "${1:-}" in
    -h|--help) usage; exit 0 ;;
esac

mkdir -p "$OUT"

FAILED=0
INCONCLUSIVE=0

for loader in "${LOADERS[@]}"; do
    LOG="$OUT/$loader-client.log"
    : > "$LOG"

    echo "--- $loader: launching client (up to ${TIMEOUT}s)"

    # setsid puts the client in its own process group, so the whole tree can be
    # killed once the marker shows up. Gradle would otherwise leave the JVM.
    if [ -n "${ECS_TEST_HEADED:-}" ]; then
        setsid ./gradlew ":$loader:runClient" < /dev/null > "$LOG" 2>&1 &
    else
        setsid xvfb-run -a -s "-screen 0 1280x720x24" \
            ./gradlew ":$loader:runClient" < /dev/null > "$LOG" 2>&1 &
    fi
    PID=$!

    STATUS="timed out"
    DEADLINE=$((SECONDS + TIMEOUT))

    SEEN_MARKER=""

    while [ $SECONDS -lt $DEADLINE ]; do
        if [ -z "$SEEN_MARKER" ] && grep -qaF "$MARKER" "$LOG"; then
            SEEN_MARKER=1
        fi
        # Keep going past the keybind so pack loading is actually exercised
        if [ -n "$SEEN_MARKER" ] && grep -qaF "$STARTUP_DONE" "$LOG"; then
            STATUS="loaded"
            break
        fi
        if grep -qaE "$FAILURE_PATTERN" "$LOG"; then
            STATUS="failed to load"
            break
        fi
        if grep -qaE "$DISPLAY_PATTERN" "$LOG"; then
            STATUS="no display"
            break
        fi
        if ! kill -0 "$PID" 2>/dev/null; then
            # Gradle exited without the mod ever reporting itself
            STATUS="client exited early"
            break
        fi
        sleep 2
    done

    # Kill the whole process group, then the launcher itself
    kill -TERM -"$PID" 2>/dev/null || true
    sleep 2
    kill -KILL -"$PID" 2>/dev/null || true
    wait "$PID" 2>/dev/null || true

    case "$STATUS" in
        loaded)
            echo "    PASS  the mod loaded, registered its keybind and its packs mounted"
            ;;
        "timed out")
            if grep -qaF "$MARKER" "$LOG"; then
                echo "    FAIL  the keybind registered but startup never completed"
            else
                echo "    FAIL  the mod never registered its keybind"
            fi
            tail -5 "$LOG" | sed 's/^/            /'
            FAILED=$((FAILED + 1))
            ;;
        "no display")
            echo "    SKIP  the client could not get a GL context, this says nothing about the mod"
            INCONCLUSIVE=$((INCONCLUSIVE + 1))
            ;;
        *)
            echo "    FAIL  $STATUS"
            echo "          last lines of $LOG:"
            grep -aE "$FAILURE_PATTERN" "$LOG" | tail -3 | sed 's/^/            /' || true
            tail -5 "$LOG" | sed 's/^/            /'
            FAILED=$((FAILED + 1))
            ;;
    esac
done

echo
if [ "$FAILED" -gt 0 ]; then
    echo "$FAILED loader client(s) failed to load the mod."
    exit 1
fi
if [ "$INCONCLUSIVE" -gt 0 ]; then
    echo "$INCONCLUSIVE loader client(s) could not run here; check them by hand."
    exit 0
fi
echo "Every loader client loaded the mod."
