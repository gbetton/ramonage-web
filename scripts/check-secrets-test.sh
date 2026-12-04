#!/usr/bin/env bash
# Tests scripts/check-secrets.sh on throwaway repositories: a clean one passes, one with a committed or staged
# token fails.
set -euo pipefail

readonly CHECK="$(cd "$(dirname "$0")" && pwd)/check-secrets.sh"
failures=0

# A made-up GitHub token, built at run time so that this file holds no secret itself.
fake_token() {
  echo "ghp_$(LC_ALL=C tr -dc 'A-Za-z0-9' </dev/urandom | head -c 36)"
}

new_repository() {
  local dir
  dir=$(mktemp -d)
  git -C "$dir" init --quiet
  git -C "$dir" config user.email test@example.com
  git -C "$dir" config user.name Test
  echo "hello" >"$dir/README.md"
  git -C "$dir" add README.md
  git -C "$dir" commit --quiet --message "docs: add readme"
  echo "$dir"
}

expect() {
  local expected=$1 description=$2 dir=$3 actual=pass
  "$CHECK" "$dir" >/dev/null 2>&1 || actual=fail
  if [[ $actual == "$expected" ]]; then
    echo "ok   $description"
  else
    echo "FAIL $description: expected $expected, got $actual"
    failures=$((failures + 1))
  fi
  rm -rf "$dir"
}

dir=$(new_repository)
expect pass "clean repository" "$dir"

dir=$(new_repository)
echo "token = \"$(fake_token)\"" >"$dir/config.txt"
git -C "$dir" add config.txt
git -C "$dir" commit --quiet --message "chore: add config"
expect fail "token in the history" "$dir"

dir=$(new_repository)
echo "token = \"$(fake_token)\"" >"$dir/config.txt"
git -C "$dir" add config.txt
expect fail "token in the staged changes" "$dir"

((failures == 0))
