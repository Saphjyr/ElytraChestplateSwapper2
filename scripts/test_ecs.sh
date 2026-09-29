#!/usr/bin/env bash
# Runs every automated check for the Elytra Chestplate Swapper.
#
# Three stages, in increasing cost:
#   1. JUnit          - the shared swap logic in common/, covering all loaders
#   2. Jar validation - every loader jar is built and structurally checked
#   3. Load smoke     - NeoForge and Forge clients are launched far enough to
#                       prove the mod is discovered and registers its keybind
#   4. Client tests   - the Fabric client game tests, in a real client
#
# Fabric is the only loader with a client gametest API, so stage 4 runs there
# only. Stage 3 is what catches the loader-specific manifest failures that
# build and validate cleanly and then abort before the title screen. What is
# still left for a human is listed in MANUAL_TESTS.md.
set -euo pipefail

usage() {
    cat <<'USAGE'
Runs the Elytra Chestplate Swapper test suite.

Usage:
  ./scripts/test_ecs.sh                          # all four stages
  ./scripts/test_ecs.sh --fast                   # stages 1 and 2 only, no clients
  ./scripts/test_ecs.sh --no-gametest            # skip only the Fabric client tests
  ECS_TEST_ACCEPT_EULA=1 ./scripts/test_ecs.sh   # includes the latency test
  ECS_TEST_HEADED=1 ./scripts/test_ecs.sh        # watch the client in a window

Environment:
  ECS_TEST_ACCEPT_EULA   Accept the Minecraft EULA (https://aka.ms/MinecraftEULA) so the
                         dedicated server used by the latency test is allowed to start.
  ECS_TEST_HEADED        Run against the current display instead of Xvfb.
  ECS_TEST_TIMEOUT       Seconds before the client game test run is killed. Defaults to 900.
  ECS_SMOKE_TIMEOUT      Seconds to wait for each loader client to load. Defaults to 600.

Any other arguments are passed through to the Gradle client game test run.
USAGE
}

FAST=""
NO_GAMETEST=""
GRADLE_ARGS=()

for arg in "$@"; do
    case "$arg" in
        -h|--help)
            usage
            exit 0
            ;;
        --fast)
            FAST=1
            ;;
        --no-gametest)
            NO_GAMETEST=1
            ;;
        *)
            GRADLE_ARGS+=("$arg")
            ;;
    esac
done

cd "$(dirname "$0")/.."

RUN_DIR="fabric/build/gametest"
OPTIONS="$RUN_DIR/options.txt"
LOG="$RUN_DIR/last-run.log"
LIBS="build/libs"

JUNIT_STATUS=1
JAR_STATUS=1
SMOKE_STATUS=1
SMOKE_RAN=""
CLIENT_STATUS=1
CLIENT_RAN=""

# ---------------------------------------------------------------- stage 1
echo "=============== 1/4  Shared logic (JUnit) ==============="
set +e
./gradlew :common:test --console=plain 2>&1 | tee /dev/stderr | grep -cE 'PASSED|FAILED' > /dev/null
JUNIT_STATUS=${PIPESTATUS[0]}
set -e
JUNIT_COUNT=$(find common/build/test-results/test -name 'TEST-*.xml' 2>/dev/null \
    | xargs grep -ho 'tests="[0-9]*"' 2>/dev/null | grep -o '[0-9]*' | paste -sd+ | bc 2>/dev/null || echo "?")

# ---------------------------------------------------------------- stage 2
echo
echo "=============== 2/4  Loader jars ==============="
set +e
./scripts/build_mod.sh > /tmp/ecs-build.log 2>&1
BUILD_STATUS=$?
set -e

if [ "$BUILD_STATUS" -ne 0 ]; then
    echo "  The build failed, see the output below." >&2
    tail -30 /tmp/ecs-build.log >&2
    JAR_STATUS=1
else
    set +e
    python3 scripts/validate_jars.py "$LIBS"
    JAR_STATUS=$?
    set -e
fi

# ---------------------------------------------------------------- stage 3
if [ -z "$FAST" ]; then
    echo
    echo "=============== 3/4  NeoForge and Forge load smoke ==============="
    SMOKE_RAN=1
    set +e
    ./scripts/smoke_client.sh neoforge forge
    SMOKE_STATUS=$?
    set -e
fi

# ---------------------------------------------------------------- stage 4
if [ -z "$FAST" ] && [ -z "$NO_GAMETEST" ]; then
    echo
    echo "=============== 4/4  Fabric client game tests ==============="
    CLIENT_RAN=1

    # A fresh run directory shows the accessibility onboarding overlay, which never
    # hands control back to the game test runner
    mkdir -p "$RUN_DIR"
    if [ -f "$OPTIONS" ]; then
        sed -i 's/^onboardAccessibility:true$/onboardAccessibility:false/' "$OPTIONS"
    else
        printf 'onboardAccessibility:false\n' > "$OPTIONS"
    fi

    # The latency test starts a dedicated server, which refuses to run until the
    # Minecraft EULA is accepted
    EULA="$RUN_DIR/eula.txt"
    if [ -n "${ECS_TEST_ACCEPT_EULA:-}" ]; then
        printf 'eula=true\n' > "$EULA"
    elif ! grep -qs '^eula=true$' "$EULA"; then
        echo "Note: the dedicated server latency test will fail until the Minecraft EULA is accepted." >&2
        echo "Set ECS_TEST_ACCEPT_EULA=1 to accept it (https://aka.ms/MinecraftEULA)." >&2
    fi

    # A misconfigured run sits on the title screen forever instead of failing
    TIMEOUT="${ECS_TEST_TIMEOUT:-900}"

    # timeout puts its child in a new process group by default, which makes
    # Gradle a background job for the terminal; the first time Gradle touches
    # the tty it takes SIGTTIN and is suspended, looking exactly like a hang.
    # --foreground keeps it in this process group, and </dev/null means nothing
    # reads the terminal in the first place.

    set +e
    if [ -n "${ECS_TEST_HEADED:-}" ]; then
        timeout --foreground "$TIMEOUT" \
            ./gradlew :fabric:runClientGameTest "${GRADLE_ARGS[@]}" < /dev/null 2>&1 | tee "$LOG"
    elif ! command -v xvfb-run > /dev/null; then
        echo "xvfb-run is not installed, cannot run headless." >&2
        echo "Install xorg-server-xvfb, or set ECS_TEST_HEADED=1 to use the current display." >&2
        exit 1
    else
        timeout --foreground "$TIMEOUT" xvfb-run -a -s "-screen 0 1280x720x24" \
            ./gradlew :fabric:runClientGameTest "${GRADLE_ARGS[@]}" < /dev/null 2>&1 | tee "$LOG"
    fi
    CLIENT_STATUS=${PIPESTATUS[0]}
    set -e
fi

# ---------------------------------------------------------------- summary
echo
echo "================ Test results ================"

if [ "$JUNIT_STATUS" -eq 0 ]; then
    echo "  PASS  shared logic     ${JUNIT_COUNT} JUnit tests"
else
    echo "  FAIL  shared logic     see the JUnit output above"
fi

if [ "$JAR_STATUS" -eq 0 ]; then
    echo "  PASS  loader jars      fabric, neoforge, forge built and validated"
else
    echo "  FAIL  loader jars      see the output above"
fi

if [ -z "$SMOKE_RAN" ]; then
    echo "  SKIP  loader clients   --fast was given"
elif [ "$SMOKE_STATUS" -eq 0 ]; then
    echo "  PASS  loader clients   neoforge and forge loaded the mod"
else
    echo "  FAIL  loader clients   see the output above"
fi

if [ -z "$CLIENT_RAN" ]; then
    echo "  SKIP  client tests     skipped by a flag"
elif grep -qa 'ECS-TEST-SUMMARY' "$LOG"; then
    grep -a '\[ECS-TEST\] \(PASS\|FAIL\)' "$LOG" | sed 's/^.*\[ECS-TEST\] /        /'
    grep -a 'ECS-TEST-SUMMARY.*total' "$LOG" | sed 's/^.*\[ECS-TEST-SUMMARY\] /  client tests: /'
elif [ "$CLIENT_STATUS" -eq 124 ]; then
    echo "  FAIL  client tests     timed out before reporting any results"
else
    echo "  FAIL  client tests     the client failed before finishing, see $LOG"
fi

echo "----------------------------------------------"
echo "  NeoForge and Forge are checked as far as loading and keybind"
echo "  registration. Actual swapping there is covered by MANUAL_TESTS.md."
echo "=============================================="

STATUS=0
[ "$JUNIT_STATUS" -eq 0 ] || STATUS=1
[ "$JAR_STATUS" -eq 0 ] || STATUS=1
if [ -n "$SMOKE_RAN" ] && [ "$SMOKE_STATUS" -ne 0 ]; then
    STATUS=1
fi
if [ -n "$CLIENT_RAN" ] && [ "$CLIENT_STATUS" -ne 0 ]; then
    STATUS=1
fi

exit "$STATUS"
