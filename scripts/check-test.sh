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
expect "secrets format" README.md
expect "secrets format" .github/workflows/ci.yml
expect "secrets scripts" scripts/check.sh
expect "secrets backend" backend/src/main/kotlin/Foo.kt
expect "secrets backend" gradle/libs.versions.toml
expect "secrets backend" build.gradle.kts
expect "secrets frontend" frontend/src/App.tsx
expect "secrets backend frontend" api/openapi.yaml
expect "secrets backend frontend" .editorconfig
expect "secrets format frontend" docs/CONVENTIONS.md frontend/package.json
expect "secrets scripts backend frontend" scripts/check.sh backend/build.gradle.kts frontend/src/App.tsx

((failures == 0))
