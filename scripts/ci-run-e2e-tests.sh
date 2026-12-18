#!/usr/bin/env bash
#
# Runs the end-to-end UI tests on the CI emulator (see .github/workflows/test-device.yml). For local
# runs use run-e2e-tests.sh: this one goes through Gradle, which keeps the instrumentation
# arguments, including the Seeder token, in its execution history.
#
# Needs BW_TEST_SERVER_URL, BW_SEEDER_URL and BW_SEEDER_TOKEN in the environment.
#
# Usage:
#   $ ./scripts/ci-run-e2e-tests.sh

set -euo pipefail

for name in BW_TEST_SERVER_URL BW_SEEDER_URL BW_SEEDER_TOKEN; do
  if [ -z "${!name:-}" ]; then
    echo "::error::$name is not set."
    exit 1
  fi
done

# Shows the AVD's target, which once came out as android-0 and broke the emulator.
grep -H '^target' "$HOME/.android/avd/test.ini" || true

./scripts/wait-for-stable-emulator.sh

# The test harness is the app that cross-app tests ask Bitwarden for credentials.
./gradlew :testharness:installDebug

status=0
./gradlew :app:connectedStandardDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.package=com.x8bit.bitwarden.e2e \
  -Pandroid.testInstrumentationRunnerArguments.BW_TEST_SERVER_URL="$BW_TEST_SERVER_URL" \
  -Pandroid.testInstrumentationRunnerArguments.BW_SEEDER_URL="$BW_SEEDER_URL" \
  -Pandroid.testInstrumentationRunnerArguments.BW_SEEDER_TOKEN="$BW_SEEDER_TOKEN" ||
  status=$?

# Shows whether system_server restarted during the run.
adb shell pidof system_server || echo "system_server not running after the tests"

exit "$status"
