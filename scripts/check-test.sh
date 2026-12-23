#!/usr/bin/env bash
# Tests the choice of checks made by scripts/check.sh for the changed paths.
set -euo pipefail

readonly CHECK="$(dirname "$0")/check.sh"
failures=0

# expect <expected checks, space-separated> <changed paths...>
expect() {
  local expected=$1 actual
  shift
  actual=$(printf '%s\n' "$@" | "$CHECK" --plan | paste -sd ' ' -)
  if [[ $actual == "$expected" ]]; then
    echo "ok   $* -> $expected"
  else
    echo "FAIL $*: expected '$expected', got '$actual'"
    failures=$((failures + 1))
  fi
}

expect "" ""
expect "secrets duplicates format" README.md
expect "secrets duplicates format" .github/workflows/ci.yml
expect "secrets duplicates scripts" scripts/check.sh
expect "secrets duplicates hosting format" firebase.json
expect "secrets duplicates scripts hosting" scripts/check-hosting.sh
expect "secrets duplicates hosting format" .github/workflows/deploy.yml
expect "secrets duplicates backup format" backup/backup.sh
expect "secrets duplicates backend" backend/src/main/kotlin/Foo.kt
expect "secrets duplicates backend" gradle/libs.versions.toml
expect "secrets duplicates backend" build.gradle.kts
expect "secrets duplicates frontend" frontend/src/App.tsx
expect "secrets duplicates backend frontend" api/openapi.yaml
expect "secrets duplicates backend frontend" .editorconfig
expect "secrets duplicates format frontend" docs/CONVENTIONS.md frontend/package.json
expect "secrets duplicates scripts backend frontend" scripts/check.sh backend/build.gradle.kts frontend/src/App.tsx

((failures == 0))
