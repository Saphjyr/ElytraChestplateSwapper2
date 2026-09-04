#!/usr/bin/env bash
# Runs the Elytra Chestplate Swapper client game tests.
set -euo pipefail

cd "$(dirname "$0")/.."

RUN_DIR="build/gametest"
OPTIONS="$RUN_DIR/options.txt"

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

if [ -n "${ECS_TEST_HEADED:-}" ]; then
    exec timeout "$TIMEOUT" ./gradlew runClientGameTest "$@"
fi

if ! command -v xvfb-run > /dev/null; then
    echo "xvfb-run is not installed, cannot run headless." >&2
    echo "Install xorg-server-xvfb, or set ECS_TEST_HEADED=1 to use the current display." >&2
    exit 1
fi

exec timeout "$TIMEOUT" xvfb-run -a -s "-screen 0 1280x720x24" ./gradlew runClientGameTest "$@"
