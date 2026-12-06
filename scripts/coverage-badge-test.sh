#!/usr/bin/env bash
# Tests scripts/coverage-badge.sh: the file it writes for a few coverage values, and its refusal of bad arguments.
set -euo pipefail

readonly BADGE="$(dirname "$0")/coverage-badge.sh"
output=$(mktemp)
trap 'rm -f "$output"' EXIT
failures=0

check() {
  local description=$1 expected=$2 actual=$3
  if [[ $actual == "$expected" ]]; then
    echo "ok   $description"
  else
    echo "FAIL $description: expected '$expected', got '$actual'"
    failures=$((failures + 1))
  fi
}

expect_badge() {
  local percent=$1 message=$2 color=$3
  "$BADGE" "back end coverage" "$percent" "$output"
  check "$percent %" \
    "{\"schemaVersion\":1,\"label\":\"back end coverage\",\"message\":\"$message\",\"color\":\"$color\"}" \
    "$(cat "$output")"
}

expect_badge 98.2382 98.2% brightgreen
expect_badge 90 90.0% brightgreen
expect_badge 89.96 90.0% brightgreen
expect_badge 85.5 85.5% green
expect_badge 80 80.0% green
expect_badge 79.9 79.9% yellowgreen
expect_badge 70 70.0% yellowgreen
expect_badge 65 65.0% yellow
expect_badge 55 55.0% orange
expect_badge 49.9 49.9% red
expect_badge 0 0.0% red

status=0
"$BADGE" "label" "not-a-number" "$output" 2>/dev/null || status=$?
check "refuses a percent that is not a number" 2 "$status"

status=0
"$BADGE" "label" 90 2>/dev/null || status=$?
check "refuses a missing argument" 2 "$status"

((failures == 0))
