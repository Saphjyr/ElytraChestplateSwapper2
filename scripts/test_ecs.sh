#!/usr/bin/env bash
# Runs the Elytra Chestplate Swapper client game tests.
set -euo pipefail

usage() {
    cat <<'USAGE'
Runs the Elytra Chestplate Swapper client game tests.

Usage:
  ./scripts/test_ecs.sh                          # 12 cases, warns about the latency test
  ECS_TEST_ACCEPT_EULA=1 ./scripts/test_ecs.sh   # all 13
  ECS_TEST_HEADED=1 ./scripts/test_ecs.sh        # watch it in a real window

Environment:
  ECS_TEST_ACCEPT_EULA   Accept the Minecraft EULA (https://aka.ms/MinecraftEULA) so the
                         dedicated server used by the latency test is allowed to start.
  ECS_TEST_HEADED        Run against the current display instead of Xvfb.
  ECS_TEST_TIMEOUT       Seconds before the run is killed. Defaults to 900.

Any other arguments are passed through to Gradle.
USAGE
}

case "${1:-}" in
    -h|--help)
        usage
        exit 0
        ;;
esac

cd "$(dirname "$0")/.."

RUN_DIR="build/gametest"
OPTIONS="$RUN_DIR/options.txt"
LOG="$RUN_DIR/last-run.log"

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

set +e
if [ -n "${ECS_TEST_HEADED:-}" ]; then
    timeout "$TIMEOUT" ./gradlew runClientGameTest "$@" 2>&1 | tee "$LOG"
elif ! command -v xvfb-run > /dev/null; then
    echo "xvfb-run is not installed, cannot run headless." >&2
    echo "Install xorg-server-xvfb, or set ECS_TEST_HEADED=1 to use the current display." >&2
    exit 1
else
    timeout "$TIMEOUT" xvfb-run -a -s "-screen 0 1280x720x24" ./gradlew runClientGameTest "$@" 2>&1 | tee "$LOG"
fi
STATUS=${PIPESTATUS[0]}
set -e

echo
echo "================ Test results ================"

if grep -qa 'ECS-TEST-SUMMARY' "$LOG"; then
    grep -a '\[ECS-TEST\] \(PASS\|FAIL\)' "$LOG" | sed 's/^.*\[ECS-TEST\] /  /'
    echo "----------------------------------------------"
    grep -a 'ECS-TEST-SUMMARY.*total' "$LOG" | sed 's/^.*\[ECS-TEST-SUMMARY\] /  /'
elif [ "$STATUS" -eq 124 ]; then
    echo "  The run timed out after ${TIMEOUT}s before reporting any results."
else
    echo "  No results were reported, the client failed before finishing the tests."
    echo "  See $LOG"
fi

echo "=============================================="
exit "$STATUS"
